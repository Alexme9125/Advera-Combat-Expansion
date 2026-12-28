package com.advera.aif;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/**
 * Two real clients, three consecutive rounds, and a synchronous four-participant roster fixture.
 */
final class BossPartyProbe {
    private static BossPartyProbe run;
    private final Actor a, b;
    private Mob mob;
    private int ticks, round = 1, passed, failed;
    private long opened = -1;
    private ItemStack glass;
    private float hp;

    private static final class Actor {
        final ServerPlayer p;
        final ServerPlayerPatch patch;
        final int slot, invulnerable;
        final Vec3 home, velocity;
        final ItemStack main, off;
        final GameType game;
        final boolean battle, sprint, sneak;
        final float yaw, pitch, health, absorption, stamina;

        Actor(ServerPlayer player) {
            p = player;
            patch = PoiseWeapon.patch(p);
            slot = p.getInventory().selected;
            invulnerable = p.invulnerableTime;
            home = p.position();
            velocity = p.getDeltaMovement();
            main = p.getMainHandItem();
            off = p.getOffhandItem();
            game = p.gameMode.getGameModeForPlayer();
            battle = patch.isEpicFightMode();
            sprint = p.isSprinting();
            sneak = p.isShiftKeyDown();
            yaw = p.getYRot();
            pitch = p.getXRot();
            health = p.getHealth();
            absorption = p.getAbsorptionAmount();
            stamina = patch.getStamina();
        }

        void aim(Vec3 point, double side) {
            p.setGameMode(GameType.SURVIVAL);
            p.setSprinting(false);
            p.setShiftKeyDown(false);
            patch.toEpicFightMode(true);
            p.setDeltaMovement(Vec3.ZERO);
            double distance = 1.68;
            float yaw = (float) Math.toDegrees(Math.atan2(side, distance));
            float pitch =
                    (float) Math.toDegrees(Math.atan2(86.62 - point.y, Math.hypot(distance, side)));
            p.connection.teleport(point.x + side, 85, point.z - distance, yaw, pitch);
        }

        void equip(ItemStack stack) {
            p.setItemInHand(InteractionHand.MAIN_HAND, stack);
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        }

        boolean immune() {
            p.invulnerableTime = 0;
            float before = p.getHealth() + p.getAbsorptionAmount();
            return !p.hurt(p.damageSources().generic(), 1)
                    && before == p.getHealth() + p.getAbsorptionAmount();
        }

        void restore() {
            patch.setAttackTarget(null);
            p.getInventory().selected = slot;
            equip(main);
            p.setItemInHand(InteractionHand.OFF_HAND, off);
            p.setHealth(health);
            p.setAbsorptionAmount(absorption);
            p.invulnerableTime = invulnerable;
            if (p.isRemoved()) return;
            p.setGameMode(game);
            if (!battle) patch.toVanillaMode(true);
            patch.setStamina(stamina);
            p.setSprinting(sprint);
            p.setShiftKeyDown(sneak);
            p.connection.teleport(home.x, home.y, home.z, yaw, pitch);
            p.setDeltaMovement(velocity);
        }
    }

    static int begin(MinecraftServer server) {
        if (!Boolean.getBoolean("aif.poiseTest") || run != null) return 0;
        var p = server.getPlayerList().getPlayerByName("AifTester");
        var q = server.getPlayerList().getPlayerByName("AifWitness");
        if (p == null
                || q == null
                || p.level() != q.level()
                || p.isUsingItem()
                || q.isUsingItem()
                || !p.isAlive()
                || !q.isAlive()
                || PoiseCombat.held(p)
                || PoiseCombat.held(q)) return 0;
        run = new BossPartyProbe(p, q);
        Fighters.LOG.info("[AIF_PARTY] start");
        return 1;
    }

    private BossPartyProbe(ServerPlayer p, ServerPlayer q) {
        a = new Actor(p);
        b = new Actor(q);
    }

    static void tick(MinecraftServer server) {
        if (run == null) return;
        var test = run;
        try {
            if (test.a.p.isRemoved()
                    || test.b.p.isRemoved()
                    || test.a.p.getServer() != server
                    || test.b.p.getServer() != server
                    || ++test.ticks > 265) throw new AssertionError("timeout or disconnect");
            if (test.ticks == 1 && Math.min(test.a.p.tickCount, test.b.p.tickCount) < 70) {
                test.ticks = 0;
                return;
            }
            test.step();
        } catch (Throwable ex) {
            Fighters.LOG.error(
                    "[AIF_PARTY] aborted tick=" + test.ticks + " round=" + test.round, ex);
            test.failed++;
            test.finish();
        }
    }

    private void check(boolean value, String label) {
        if (value) {
            passed++;
            Fighters.LOG.info("[AIF_PARTY] pass {}", label);
        } else {
            failed++;
            Fighters.LOG.error(
                    "[AIF_PARTY] FAIL {} tick={} round={} max={} left={}",
                    label,
                    ticks,
                    round,
                    BossBattle.maximum(mob),
                    BossBattle.current(mob));
        }
    }

    private Mob create() {
        var world = a.p.serverLevel();
        var type =
                BuiltInRegistries.ENTITY_TYPE.get(
                        ResourceLocation.parse("cataclysm:ignited_berserker"));
        Mob m = (Mob) type.create(world);
        m.setNoAi(true);
        m.setPersistenceRequired();
        m.moveTo(.5, 85, .5, 180, 0);
        m.yBodyRot = m.yHeadRot = m.yBodyRotO = m.yRotO = 180;
        m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(600);
        m.setHealth(m.getMaxHealth());
        if (!world.addFreshEntity(m)) throw new AssertionError("summon failed");
        return m;
    }

    private void four() {
        var level = a.p.serverLevel();
        var third = ProbeEvents.player(level, new GameProfile(UUID.randomUUID(), "AifPartyThree"));
        var fourth = ProbeEvents.player(level, new GameProfile(UUID.randomUUID(), "AifPartyFour"));
        Mob sample = create();
        // The fake clients have no network sessions. Expose them for the one synchronous level
        // roster lookup, remove them before the next server tick, never touch the boss roster.
        var players = level.players();
        try {
            third.moveTo(4, 85, 1, 0, 0);
            fourth.moveTo(5, 85, 1, 0, 0);
            third.setLastHurtMob(sample);
            fourth.setLastHurtMob(sample);
            players.add(third);
            players.add(fourth);
            sample.setLastHurtByMob(b.p);
            sample.setTarget(a.p);
            BossBattle.watch(sample, b.p);
            check(
                    BossBattle.maximum(sample) == 280,
                    "two clients plus two recorded attackers give 2.8x");
        } finally {
            players.remove(third);
            players.remove(fourth);
            third.setLastHurtMob(null);
            fourth.setLastHurtMob(null);
            sample.discard();
        }
    }

    private boolean claim(Actor actor) {
        actor.patch.setAttackTarget(mob);
        return PoiseCombat.replaceAttack(actor.patch);
    }

    private void setup() {
        Vec3 center = new Vec3(.5, 86, .5);
        a.aim(center, -.65);
        b.aim(center, .65);
        a.equip(new ItemStack(Items.IRON_SWORD));
        glass =
                new ItemStack(
                        BuiltInRegistries.ITEM.get(
                                ResourceLocation.parse("twilightforest:glass_sword")));
        b.equip(glass);
        a.p.setHealth(a.p.getMaxHealth());
        b.p.setHealth(b.p.getMaxHealth());
    }

    private void step() {
        if (ticks == 1) setup();
        if (ticks == 5) {
            mob = create();
            mob.setTarget(a.p);
            BossBattle.watch(mob, a.p);
            check(BossBattle.maximum(mob) == 100, "observer does not count");
            try {
                four();
            } catch (RuntimeException ex) {
                check(false, "four-player fixture");
                Fighters.LOG.error("[AIF_PARTY] four-player fixture failed", ex);
            }
            check(
                    "glass".equals(PoiseWeapon.kind(b.p)) && !claim(b) && !glass.isEmpty(),
                    "glass cannot bypass boss");
            PoiseCombat.reduce(mob, b.p, 10);
            check(
                    BossBattle.maximum(mob) == 100 && BossBattle.current(mob) == 90,
                    "late arrival contributes without rescaling");
        }
        if (ticks == 8) BossBattle.bonus(mob, a.p, 1, 0);
        if (mob == null) return;
        if (opened < 0 && BossBattle.open(mob)) {
            opened = mob.getPersistentData().getCompound("aif:encounter").getLong("end") - 65;
            Vec3 point = BossBattle.anchor(mob);
            a.aim(point, -.65);
            b.aim(point, .65);
            hp = mob.getHealth();
            Fighters.LOG.info(
                    "[AIF_PARTY] round={} max={} start={}", round, BossBattle.maximum(mob), opened);
        }
        if (opened < 0) return;
        int age = (int) (mob.level().getGameTime() - opened);
        if (round == 1) first(age);
        else if (round == 2) second(age);
        else third(age);
    }

    private void first(int age) {
        if (age == 29)
            check(
                    !claim(b) && !glass.isEmpty() && !PoiseCombat.held(b.p),
                    "tick 29 rejects teammate glass");
        if (age == 30) {
            check(claim(b) && BossBattle.performer(mob) == b.p, "tick 30 accepts teammate");
            check(!claim(a) && !PoiseCombat.held(a.p), "same-tick first claim wins");
        }
        if (age == 32) {
            check(b.immune() && !a.immune(), "only performer immune");
            b.p.getInventory().selected = (b.slot + 1) % 9;
        }
        if (age == 35) {
            check(
                    b.p.getInventory().selected == b.slot && PoiseCombat.held(b.p),
                    "hotbar switch cannot transfer claim");
            b.p.getInventory().selected = b.slot;
            b.equip(new ItemStack(Items.IRON_SWORD));
        }
        if (age == 39) {
            check(
                    !PoiseCombat.held(b.p)
                            && !b.immune()
                            && !glass.isEmpty()
                            && hp == mob.getHealth(),
                    "weapon replacement aborts before shatter and releases immunity");
            check(!claim(a) && !claim(b), "interrupted claim remains spent");
        }
        if (age == 69)
            check(
                    BossBattle.maximum(mob) == 160 && BossBattle.current(mob) == 160,
                    "next round counts two real participants");
        if (age == 90) {
            round = 2;
            opened = -1;
            BossBattle.bonus(mob, a.p, 1, 0);
        }
    }

    private void second(int age) {
        if (age == 4) {
            b.p.setGameMode(GameType.SPECTATOR);
            check(claim(a) && BossBattle.performer(mob) == a.p, "breaker claims during priority");
        }
        if (age == 15)
            check(a.immune() && mob.getHealth() < hp, "sword first contact and immunity");
        if (age == 39)
            check(
                    BossBattle.maximum(mob) == 160
                            && BossBattle.open(mob)
                            && !PoiseCombat.held(a.p)
                            && !claim(a)
                            && !a.immune(),
                    "completed claim shared once and departure does not rescale");
        if (age == 69)
            check(
                    BossBattle.maximum(mob) == 100 && BossBattle.current(mob) == 100,
                    "departure counted next round");
        if (age == 90) {
            b.aim(new Vec3(.5, 86, .5), .65);
            PoiseCombat.reduce(mob, b.p, 10);
            check(
                    BossBattle.maximum(mob) == 100 && BossBattle.current(mob) == 90,
                    "returning teammate participates immediately");
            round = 3;
            opened = -1;
            BossBattle.bonus(mob, a.p, 1, 0);
        }
    }

    private void third(int age) {
        if (age == 4) a.p.setGameMode(GameType.SPECTATOR);
        if (age == 8) {
            check(
                    claim(b) && BossBattle.performer(mob) == b.p,
                    "departed breaker releases remaining priority");
            a.aim(BossBattle.anchor(mob), -.65);
        }
        if (age == 18) {
            check(mob.getHealth() < hp && PoiseCombat.held(b.p), "intervene between contacts");
            mob.invulnerableTime = 0;
            check(
                    mob.hurt(a.p.damageSources().playerAttack(a.p), 2000) && !mob.isAlive(),
                    "teammate can kill");
            check(!PoiseCombat.held(b.p) && !b.immune(), "death immediately releases performer");
            finish();
        }
    }

    private void finish() {
        run = null;
        if (mob != null) mob.discard();
        a.restore();
        b.restore();
        Fighters.LOG.info("[AIF_PARTY] finished passed={} failed={}", passed, failed);
    }
}
