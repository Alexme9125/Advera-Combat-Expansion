package com.advera.aif;

import static com.advera.aif.BossAccess.*;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/** Opt-in checks for the isolated, disposable boss arena. Never included in release builds. */
final class BossHuntProbe {
    private static BossHuntProbe run;
    private final ServerPlayer p;
    private final ServerPlayerPatch patch;
    private final ItemStack main, off;
    private final Vec3 start, velocity;
    private final double attack;
    private final GameType game;
    private final float yaw, pitch, stamina;
    private final boolean battle, sprint, sneak;
    private final List<Entity> spawned = new ArrayList<>();
    private int index, time, passed, failed, open = -1, claim = -1;
    private Mob mob;
    private float cap, original, bucket, first;

    private BossHuntProbe(ServerPlayer player) {
        p = player;
        patch = PoiseWeapon.patch(player);
        main = p.getMainHandItem();
        off = p.getOffhandItem();
        game = p.gameMode.getGameModeForPlayer();
        start = p.position();
        velocity = p.getDeltaMovement();
        attack = p.getAttribute(Attributes.ATTACK_DAMAGE).getBaseValue();
        yaw = p.getYRot();
        pitch = p.getXRot();
        battle = patch.isEpicFightMode();
        stamina = patch.getStamina();
        sprint = p.isSprinting();
        sneak = p.isShiftKeyDown();
    }

    static int begin(MinecraftServer s) {
        if (run != null || !Boolean.getBoolean("aif.poiseTest")) return 0;
        var player = s.getPlayerList().getPlayerByName("AifTester");
        if (player == null || !player.isAlive() || PoiseCombat.held(player) || player.isUsingItem())
            return 0;
        run = new BossHuntProbe(player);
        Fighters.LOG.info("[AIF_HUNT] start");
        return 1;
    }

    static void tick(MinecraftServer s) {
        if (run == null) return;
        var test = run;
        try {
            if (test.p.isRemoved() || !test.p.isAlive() || test.p.getServer() != s) {
                test.finish();
                return;
            }
            test.step();
        } catch (Throwable error) {
            Fighters.LOG.error(
                    "[AIF_HUNT] exception case=" + test.index + " tick=" + test.time, error);
            test.failed++;
            if (test.index == 0) test.finish();
            else test.next();
        }
    }

    private void check(boolean ok, String label) {
        if (ok) {
            passed++;
            Fighters.LOG.info("[AIF_HUNT] pass {}", label);
        } else {
            failed++;
            Fighters.LOG.error("[AIF_HUNT] FAIL {} case={} tick={}", label, index, time);
        }
    }

    private static boolean near(double value, double target) {
        return Math.abs(value - target) < .025;
    }

    private static void set(Mob m, String method, Object value)
            throws ReflectiveOperationException {
        m.getClass()
                .getMethod(method, value instanceof Boolean ? boolean.class : int.class)
                .invoke(m, value);
    }

    private static float value(Mob m, String member) {
        Object v = get(m, member);
        if (!(v instanceof Number n)) throw new AssertionError("Missing " + member);
        return n.floatValue();
    }

    private Mob spawn(String key, int age) throws ReflectiveOperationException {
        var level = p.serverLevel();
        var type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(key));
        Mob m = (Mob) type.create(level);
        spawned.add(m);
        m.setNoAi(true); // Also freezes Cataclysm's natural damageBucket decay.
        m.setPersistenceRequired();
        m.moveTo(.5, 85, .5, 180, 0);
        m.yBodyRot = m.yHeadRot = m.yBodyRotO = m.yRotO = 180;
        if (age > 0) set(m, "setAgeInDays", age);
        if (key.endsWith(":the_harbinger")) {
            set(m, "setIsAct", true);
            m.getClass().getField("deactivateProgress").setFloat(m, 0);
        }
        m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(600);
        m.setHealth(m.getMaxHealth());
        m.getAttribute(Attributes.ARMOR).setBaseValue(0);
        m.getAttribute(Attributes.ARMOR_TOUGHNESS).setBaseValue(0);
        if (!level.addFreshEntity(m)) throw new AssertionError("spawn " + key);
        m.setTarget(p);
        BossBattle.watch(m, p);
        return m;
    }

    private void removeAll() {
        patch.setAttackTarget(null);
        for (Entity e : spawned) if (!e.isRemoved()) e.discard();
        spawned.clear();
        mob = null;
    }

    private void next() {
        removeAll();
        ++index;
        time = 0;
        open = claim = -1;
        first = 0;
        if (index > 4) finish();
    }

    private void finish() {
        run = null;
        removeAll();
        p.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(attack);
        p.setItemInHand(InteractionHand.MAIN_HAND, main);
        p.setItemInHand(InteractionHand.OFF_HAND, off);
        p.setGameMode(game);
        if (!battle) patch.toVanillaMode(true);
        patch.setStamina(stamina);
        p.setSprinting(sprint);
        p.setShiftKeyDown(sneak);
        if (!p.isRemoved() && p.isAlive()) {
            p.connection.teleport(start.x, start.y, start.z, yaw, pitch);
            p.setDeltaMovement(velocity);
        }
        Fighters.LOG.info("[AIF_HUNT] finished passed={} failed={}", passed, failed);
    }

    private void seat() {
        p.setDeltaMovement(Vec3.ZERO);
        p.connection.teleport(.5, 85, -2.5, 0, 0);
        p.setSprinting(false);
        p.setShiftKeyDown(false);
        patch.toEpicFightMode(true);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
    }

    private void step() throws Exception {
        if (++time > 110) {
            check(false, "timeout");
            next();
            return;
        }
        if (index == 0) {
            p.setGameMode(GameType.SURVIVAL);
            seat();
            next();
        } else if (index == 1) {
            states();
            next();
        } else if (index == 2) phase();
        else caps(index == 3 ? "cataclysm:ender_guardian" : "cataclysm:maledictus");
    }

    private void states() throws Exception {
        Mob low = spawn("iceandfire:fire_dragon", 28);
        check(
                BossCatalog.stage(low) == 2 && !BossBattle.active(low),
                "juvenile uses ordinary rules");
        removeAll();
        Mob dragon = spawn("iceandfire:fire_dragon", 110);
        check(
                BossCatalog.stage(dragon) == 5 && BossBattle.maximum(dragon) == 520,
                "stage five 520");
        ((TamableAnimal) dragon).tame(p);
        check(
                BossBattle.adapter(dragon).reset(dragon) && !PoiseTargets.eligible(dragon, p),
                "tame ends battle");
        removeAll();
        Mob hydra = spawn("iceandfire:hydra", 0);
        set(hydra, "setHeadCount", 3);
        set(hydra, "setSeveredHead", -1);
        hydra.hurt(hydra.damageSources().generic(), value(hydra, "headDamageThreshold") + 1);
        check(
                num(hydra, "getSeveredHead") >= 0 && near(BossBattle.ratio(hydra), .75),
                "native sever event awards 25 percent without a weapon hit");
        hydra.setHealth(7);
        check(
                num(hydra, "getHeadCount") > 1
                        && !BossBattle.adapter(hydra).canExecute(hydra, p, "sword"),
                "multiple heads protect low health");
        set(hydra, "setHeadCount", 1);
        check(
                BossBattle.adapter(hydra).canExecute(hydra, p, "sword"),
                "one head accepts execution");
        removeAll();

        for (boolean wall : new boolean[] {false, true}) {
            Mob relic = spawn("cataclysm:ancient_remnant", 0);
            set(relic, "setNecklace", true);
            set(relic, "setAttackState", 11);
            set(relic, "setCrash", wall);
            var bridge = BossBattle.adapter(relic);
            bridge.tick(relic, p);
            set(relic, "setAttackState", 12);
            set(relic, "setCrash", false);
            bridge.tick(relic, p);
            bridge.tick(relic, p);
            check(
                    near(BossBattle.ratio(relic), wall ? .4 : .6)
                            && bridge.nativeStun(relic) == 120,
                    "charge end once wall=" + wall);
            removeAll();
        }

        var key =
                ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.parse("cataclysm:emp"));
        var emp =
                new DamageSource(
                        p.level()
                                .registryAccess()
                                .registryOrThrow(Registries.DAMAGE_TYPE)
                                .getHolderOrThrow(key));
        for (int id : new int[] {15, 26}) {
            Mob target = spawn(id == 15 ? "cataclysm:the_harbinger" : "cataclysm:the_prowler", 0);
            int max = BossBattle.maximum(target);
            target.hurt(emp, 1);
            float left = BossBattle.current(target);
            check(
                    max > 0 && near(left, max * (id == 15 ? .4 : .6)) && !BossBattle.open(target),
                    "EMP " + id + " left=" + left);
            check(
                    BossBattle.adapter(target).nativeStun(target) == (id == 15 ? 105 : 60),
                    "native stun " + id);
            target.invulnerableTime = 0;
            target.hurt(emp, 1);
            check(near(BossBattle.current(target), left), "repeat EMP ignored " + id);
            removeAll();
        }
        Mob grab = spawn("cataclysm:maledictus", 0);
        set(grab, "setAttackState", 31);
        float initial = grab.getHealth();
        grab.hurt(p.damageSources().playerAttack(p), 8);
        check(
                near(initial, grab.getHealth())
                        && near(BossBattle.ratio(grab), 1)
                        && BossBattle.adapter(grab).busy(grab),
                "protected grab blocks health and poise");
        removeAll();
        Mob shield = spawn("cataclysm:ignited_revenant", 0);
        set(shield, "setIsAnger", true);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
        float hp = shield.getHealth();
        for (int n = 1; n <= 4; n++) {
            boolean hurt = shield.hurt(p.damageSources().playerAttack(p), 512);
            check(
                    !hurt
                            && near(hp, shield.getHealth())
                            && num(shield, "getShieldDurability") == n
                            && near(
                                    BossBattle.current(shield),
                                    BossBattle.maximum(shield) * (1 - n * .25)),
                    "axe shield " + n);
        }
    }

    private void phase() throws Exception {
        if (time == 1) {
            seat();
            mob = spawn("cataclysm:ender_guardian", 0);
        } else if (time == 4) {
            BossBattle.bonus(mob, p, 1, 0);
            set(mob, "setIsHelmetless", true);
        } else if (time == 7) {
            check(!BossBattle.open(mob) && near(BossBattle.current(mob), 1), "phase retains one");
            BossBattle.bonus(mob, p, 1, 0);
            check(near(BossBattle.current(mob), 1), "old event cannot spend final point");
            mob.invulnerableTime = 0;
            mob.hurt(p.damageSources().playerAttack(p), 3);
            check(near(BossBattle.current(mob), 0), "fresh direct attack clears final point");
        } else if (time == 13) {
            check(BossBattle.open(mob), "window after transition");
            next();
        }
    }

    private void caps(String key) throws Exception {
        if (time == 1) {
            seat();
            p.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(160);
            mob = spawn(key, 0);
            cap = value(mob, "DamageCap");
        }
        if (time == 6) {
            check(
                    cap > 0 && cap < 200 && near(mob.getArmorValue(), 0),
                    "real cap and zero armor " + key);
            float hp = mob.getHealth();
            mob.hurt(p.damageSources().playerAttack(p), cap * 4);
            bucket = value(mob, "damageBucket");
            check(
                    near(hp - mob.getHealth(), cap) && near(bucket, cap),
                    "ordinary cap " + key + " value=" + cap);
            float poise = BossBattle.current(mob);
            hp = mob.getHealth();
            mob.invulnerableTime = 0;
            mob.hurt(p.damageSources().playerAttack(p), cap);
            check(
                    near(hp - mob.getHealth(), .1) && near(BossBattle.current(mob), poise),
                    "graze no poise " + key);
            BossBattle.bonus(mob, p, 1, 0);
        }
        if (open < 0 && BossBattle.open(mob)) {
            open = time;
            original = mob.getHealth();
            Vec3 at = BossBattle.anchor(mob);
            p.connection.teleport(
                    at.x,
                    85,
                    at.z - 1.85,
                    0,
                    (float) Math.toDegrees(Math.atan2(86.55 - at.y, 1.85)));
        }
        if (open >= 0 && time == open + 6) {
            patch.setAttackTarget(mob);
            boolean got = BossBattle.replace(patch, mob);
            check(got && BossBattle.performer(mob) == p, "claim " + key);
            if (!got) {
                next();
                return;
            }
            claim = time;
        }
        if (claim < 0) return;
        float dealt = original - mob.getHealth();
        if (first == 0 && dealt > 0) first = dealt;
        if (time - claim >= 24 && BossBattle.performer(mob) == null) {
            float amount = value(mob, "damageBucket");
            Fighters.LOG.info(
                    "[AIF_HUNT] target={} cap={} attack={} strikeOne={} total={} bucketBefore={}"
                            + " bucketAfter={}",
                    key,
                    cap,
                    p.getAttributeValue(Attributes.ATTACK_DAMAGE),
                    first,
                    dealt,
                    bucket,
                    amount);
            check(near(first, cap * 2.5 * .36), "first contact 36% " + key);
            check(near(dealt, cap * 2.5), "two contacts total 2.5C " + key);
            check(near(amount, bucket), "ordinary bucket preserved " + key);
            float hp = mob.getHealth();
            mob.invulnerableTime = 0;
            mob.hurt(p.damageSources().playerAttack(p), cap);
            check(near(hp - mob.getHealth(), .1), "post execution still exhausted " + key);
            next();
        }
    }
}
