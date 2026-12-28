package com.advera.aif;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/** Opt-in test of native gates in the disposable server arena. No production code depends on it. */
final class BossMechanicsProbe {
    private static BossMechanicsProbe running;
    private final ServerPlayer tester;
    private final ServerPlayerPatch patch;
    private final ServerLevel level;
    private final GameType mode;
    private final Vec3 at, velocity;
    private final float yaw, pitch, stamina, hp;
    private final boolean combat, invulnerable;
    private final ItemStack main, off;
    private final LivingEntity target;
    private final List<BlockPos> temporaryFloor = new ArrayList<>();
    private final List<Entity> mine = new ArrayList<>();
    private final List<Mob> team = new ArrayList<>();
    private final Set<UUID> previous = new HashSet<>();
    private final List<String> launches = new ArrayList<>();
    private static final AABB LANE = new AABB(-9, 83, -5, 10, 96, 14);
    private Mob boss;
    private Projectile first, stale;
    private int checks, failures, opened = -1, claimed = -1, riposte = -1;
    private int phase, tick = -1;
    private float initial;
    private boolean windup;

    private BossMechanicsProbe(ServerPlayer p) {
        tester = p;
        patch = PoiseWeapon.patch(p);
        level = p.serverLevel();
        mode = p.gameMode.getGameModeForPlayer();
        at = p.position();
        velocity = p.getDeltaMovement();
        yaw = p.getYRot();
        pitch = p.getXRot();
        stamina = patch.getStamina();
        hp = p.getHealth();
        combat = patch.isEpicFightMode();
        invulnerable = p.isInvulnerable();
        main = p.getMainHandItem();
        off = p.getOffhandItem();
        target = patch.getTarget();
    }

    static int begin(MinecraftServer server) {
        var p = server.getPlayerList().getPlayerByName("AifTester");
        if (running != null && running.level.getServer() == server
                || p == null
                || !p.isAlive()
                || p.isPassenger()
                || p.isUsingItem()
                || PoiseCombat.held(p)
                || PoiseWeapon.patch(p) == null) return 0;
        running = new BossMechanicsProbe(p);
        Fighters.LOG.info("[AIF_MECHANICS] started");
        return 1;
    }

    static void tick(MinecraftServer server) {
        var t = running;
        if (t == null || server != t.level.getServer()) return;
        try {
            if (t.tester.isRemoved() || t.tester.serverLevel() != t.level || !t.tester.isAlive())
                throw new IllegalStateException("AifTester left");
            if (t.advance()) {
                cancel();
                Fighters.LOG.info(
                        "[AIF_MECHANICS] finished checks={} failures={} launches={}",
                        t.checks,
                        t.failures,
                        t.launches);
            }
        } catch (Throwable ex) {
            Fighters.LOG.error("[AIF_MECHANICS] aborted phase={} tick={}", t.phase, t.tick, ex);
            cancel();
        }
    }

    static void cancel() {
        var t = running;
        running = null;
        if (t == null) return;
        t.clear();
        for (BlockPos b : t.temporaryFloor)
            if (t.level.getBlockState(b).is(Blocks.STONE))
                t.level.setBlockAndUpdate(b, Blocks.AIR.defaultBlockState());
        var p = t.tester;
        p.setItemInHand(InteractionHand.MAIN_HAND, t.main);
        p.setItemInHand(InteractionHand.OFF_HAND, t.off);
        p.setInvulnerable(t.invulnerable);
        if (p.isRemoved()) return;
        p.setGameMode(t.mode);
        if (t.combat) t.patch.toEpicFightMode(true);
        else t.patch.toVanillaMode(true);
        t.patch.setAttackTarget(t.target != null && t.target.isAlive() ? t.target : null);
        t.patch.setStamina(t.stamina);
        if (p.isAlive() && p.serverLevel() == t.level) {
            p.connection.teleport(t.at.x, t.at.y, t.at.z, t.yaw, t.pitch);
            p.setDeltaMovement(t.velocity);
            p.setHealth(t.hp);
        }
    }

    private void clear() {
        for (Entity e : mine) if (!e.isRemoved()) e.discard();
        mine.clear();
        team.clear();
        boss = null;
    }

    private void resetTester() {
        tester.connection.teleport(.5, 85, .5, 0, 0);
        tester.setDeltaMovement(Vec3.ZERO);
        tester.setOnGround(true);
        tester.setSprinting(false);
        tester.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        tester.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        patch.toEpicFightMode(true);
    }

    private void check(boolean ok, String label) {
        ++checks;
        if (!ok) ++failures;
        Fighters.LOG.info(
                "[AIF_MECHANICS] {} phase={} tick={} {} hp={} current={} max={}",
                ok ? "PASS" : "FAIL",
                phase,
                tick,
                label,
                boss.getHealth(),
                BossBattle.current(boss),
                BossBattle.maximum(boss));
    }

    private static String id(Entity e) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString();
    }

    private static void set(Object o, String name, Class<?> arg, Object value) throws Exception {
        o.getClass().getMethod(name, arg).invoke(o, value);
    }

    private Mob spawn(String name, double x, double z) {
        var type =
                BuiltInRegistries.ENTITY_TYPE
                        .getOptional(ResourceLocation.parse(name))
                        .orElseThrow();
        Mob m = (Mob) type.create(level);
        m.setPersistenceRequired();
        m.setNoAi(true);
        m.setNoGravity(true);
        m.moveTo(x, 85, z, 180, 0);
        m.setYHeadRot(180);
        m.setYBodyRot(180);
        m.setOnGround(true);
        mine.add(m);
        if (!level.addFreshEntity(m)) throw new IllegalStateException("cannot spawn " + name);
        return m;
    }

    private void start() throws Exception {
        if (phase == 0) {
            for (int x = -5; x <= 5; x++)
                for (int z = -2; z <= 9; z++) {
                    var b = new BlockPos(x, 84, z);
                    if (level.getBlockState(b).isAir()) {
                        temporaryFloor.add(b);
                        level.setBlockAndUpdate(b, Blocks.STONE.defaultBlockState());
                    }
                }
            for (Entity e : level.getEntities(null, LANE)) previous.add(e.getUUID());
            tester.setGameMode(GameType.SURVIVAL);
            tester.setInvulnerable(true);
        }
        resetTester();
        switch (phase) {
            case 0 -> {
                boss = spawn("aether:sun_spirit", .5, 5.5);
                set(boss, "setBossFight", boolean.class, true);
            }
            case 1 -> boss = spawn("aether:slider", .5, 3.2);
            case 2 -> {
                for (int i = 0; i < 7; i++) {
                    Mob k =
                            spawn(
                                    "twilightforest:knight_phantom",
                                    (i % 3 - 1) * 3 + .5,
                                    3 + i / 3 * 2);
                    var home =
                            GlobalPos.of(level.dimension(), new BlockPos(i == 6 ? 25 : 0, 85, 4));
                    set(k, "setRestrictionPoint", GlobalPos.class, home);
                    set(k, "setNumber", int.class, i % 6);
                    team.add(k);
                }
                boss = team.get(0);
                for (Mob k : team) {
                    Object f = BossAccess.get(k, "getCurrentFormation");
                    Class<?> type = f.getClass();
                    for (Object value : type.getEnumConstants())
                        if (value.toString()
                                .equals(k == team.get(1) ? "ATTACK_PLAYER_ATTACK" : "HOVER"))
                            set(k, "switchToFormation", type, value);
                }
            }
            case 3 -> boss = spawn("twilightforest:lich", .5, 3.5);
            case 4 -> {
                boss = spawn("aether:valkyrie_queen", .5, 3);
                set(boss, "setReady", boolean.class, true);
            }
        }
        initial = boss.getHealth();
    }

    private boolean hit(float amount) {
        boss.invulnerableTime = 0;
        return boss.hurt(level.damageSources().playerAttack(tester), amount);
    }

    private void crystal(Projectile shot) throws Exception {
        boolean ice = id(shot).equals("aether:ice_crystal");
        mine.add(shot);
        launches.add(tick + (ice ? "I" : "F"));
        if (!ice) {
            shot.discard();
            return;
        }
        if (tick > 130) {
            shot.discard();
            return;
        }
        var damage = shot.getClass().getMethod("doDamage", Entity.class);
        float before = BossBattle.current(boss);
        damage.invoke(shot, boss);
        check(
                BossBattle.current(boss) == before && boss.getHealth() == initial,
                "unreturned ice ignored");
        boolean valid = shot.hurt(level.damageSources().playerAttack(tester), 1);
        check(
                valid && shot.getOwner() == tester && Math.abs(shot.getDeltaMovement().y) < .001,
                "native horizontal return");
        shot.setPos(boss.position());
        damage.invoke(shot, boss);
        float after = BossBattle.current(boss);
        check(
                after == before - BossBattle.maximum(boss) * .5f && boss.getHealth() == initial,
                "one half, no HP loss");
        damage.invoke(shot, boss);
        check(BossBattle.current(boss) == after && shot.isRemoved(), "same crystal counted once");
        if (first == null) {
            first = shot;
            // Keep an unconsumed, player-returned native crystal from this same round off-world.
            // Replaying only the already spent shot would not verify epoch separation.
            stale =
                    (Projectile)
                            shot.getClass()
                                    .getConstructor(
                                            net.minecraft.world.level.Level.class, Entity.class)
                                    .newInstance(level, boss);
            mine.add(stale);
            stale.hurt(level.damageSources().playerAttack(tester), 1);
        }
        int adds = 0;
        for (var mob : level.getEntitiesOfClass(Mob.class, LANE)) {
            if (!id(mob).equals("aether:fire_minion") || previous.contains(mob.getUUID())) continue;
            if (mob.distanceToSqr(boss) > .1) continue;
            adds++;
            mine.add(mob);
            mob.setNoAi(true);
        }
        check(
                adds == (after == 0 ? 1 : 0) && BossAccess.bool(boss, "isFrozen") == (after == 0),
                "freeze and minion on second hit, adds=" + adds);
    }

    private boolean sun() throws Exception {
        if (tick == 1) {
            check(BossBattle.maximum(boss) >= 200, "native encounter opened");
            check(
                    !hit(4)
                            && !boss.hurt(level.damageSources().generic(), 5)
                            && initial == boss.getHealth(),
                    "normal damage gated");
        }
        for (var shot : level.getEntitiesOfClass(Projectile.class, LANE, e -> e.getOwner() == boss))
            if (!shot.isRemoved() && !mine.contains(shot)) crystal(shot);
        if (tick == 55)
            check(
                    !BossBattle.open(boss) && !hit(5) && boss.getHealth() == initial,
                    "half shield still closed");
        if (tick == 111)
            check(
                    launches.equals(List.of("20F", "50I", "80F", "110I")),
                    "actual projectile schedule " + launches);
        if (opened < 0 && BossBattle.open(boss)) {
            opened = tick;
            check(
                    tick >= 111 && tick <= 115 && boss.getHealth() == initial,
                    "execution window starts after arrival");
            check(
                    boss.hurt(level.damageSources().generic(), 4) && boss.getHealth() < initial,
                    "sourceless damage allowed");
        }
        if (opened >= 0) {
            int elapsed = tick - opened;
            if (elapsed == 15) {
                float hp = boss.getHealth();
                check(hit(5) && boss.getHealth() < hp, "player damage allowed");
            }
            if (elapsed == 174)
                check(
                        BossBattle.open(boss) && launches.size() == 4,
                        "frozen through tick 174, no new projectiles");
            if (elapsed == 175) {
                check(
                        !BossBattle.open(boss)
                                && BossBattle.current(boss) == BossBattle.maximum(boss)
                                && !BossAccess.bool(boss, "isFrozen"),
                        "recovered on tick 175");
                float hp = boss.getHealth();
                if (first != null) set(first, "doDamage", Entity.class, boss);
                check(
                        !hit(4) && boss.getHealth() == hp && BossBattle.ratio(boss) == 1,
                        "shield restored and stale return ignored");
            }
            if (elapsed == 195) {
                if (stale != null) set(stale, "doDamage", Entity.class, boss);
                check(
                        stale != null && !stale.isRemoved() && BossBattle.ratio(boss) == 1,
                        "unspent old-round return rejected after recovery protection");
                check(
                        launches.size() == 5 && launches.get(4).equals(tick + "F"),
                        "fire restarts 20 ticks after recovery");
                return true;
            }
        }
        if (opened < 0 && tick > 145 || tick >= 325) {
            check(false, "sun timeout");
            return true;
        }
        return false;
    }

    private boolean slider() {
        if (tick == 1) {
            check(!hit(5) && !BossAccess.bool(boss, "isBossFight"), "sword cannot wake Slider");
            tester.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
            check(
                    hit(5) && BossAccess.bool(boss, "isBossFight") && boss.getHealth() == initial,
                    "native pickaxe wake and heal");
        }
        if (tick == 15) {
            check(
                    BossBattle.maximum(boss) >= 360 && BossBattle.ratio(boss) == 1,
                    "fresh gauge after wake");
            check(
                    hit(5) && boss.getHealth() < initial && BossBattle.ratio(boss) < 1,
                    "pickaxe damages and reduces awake Slider");
        }
        if (tick == 23) {
            tester.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            check(!hit(5), "sword still blocked before break");
            BossBattle.bonus(boss, tester, 1, 0);
        }
        if (tick >= 26 && claimed < 0 && BossBattle.open(boss)) {
            claimed = tick;
            initial = boss.getHealth();
            check(
                    !hit(5) && boss.getHealth() == initial,
                    "unclaimed sword remains blocked in window");
            patch.setAttackTarget(boss);
            tester.setOnGround(true);
            Vec3 target = BossBattle.anchor(boss);
            var delta = target.subtract(tester.getEyePosition());
            tester.setYRot((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)));
            tester.setXRot(
                    (float) -Math.toDegrees(Math.atan2(delta.y, delta.horizontalDistance())));
            boolean accepted = BossBattle.replace(patch, boss);
            check(
                    accepted && BossBattle.performer(boss) == tester,
                    "claim iron sword on exposed core");
        }
        if (claimed >= 0 && tick - claimed == 42) {
            check(
                    boss.getHealth() < initial && !PoiseCombat.held(tester),
                    "execution dealt actual HP damage");
            check(
                    !hit(5) && !BossBattle.replace(patch, boss),
                    "tool exception expired, opportunity spent");
            return true;
        }
        if (tick > 94) {
            check(false, "Slider timeout");
            return true;
        }
        return false;
    }

    private boolean knights() {
        if (tick == 2) {
            check(
                    BossRealm.knights(boss).size() == 6
                            && !BossRealm.knights(boss).contains(team.get(6)),
                    "same tomb only");
            BossBattle.watch(boss, tester);
            BossBattle.bonus(boss, tester, .25f, 0);
            check(
                    team.subList(0, 6).stream().allMatch(k -> BossBattle.ratio(k) == .75f)
                            && BossBattle.ratio(team.get(6)) == 1,
                    "six share a gauge, neighbour separate");
            BossBattle.bonus(boss, tester, 1, 0);
        }
        if (tick == 7) {
            check(
                    BossBattle.open(team.get(1))
                            && team.stream().filter(BossBattle::open).count() == 1,
                    "only charging knight opens");
            return true;
        }
        return false;
    }

    private boolean lich() {
        if (tick == 1) {
            int layers = BossAccess.num(boss, "getShieldStrength");
            check(layers > 0, "native shield present");
            hit(4);
            check(
                    BossAccess.num(boss, "getShieldStrength") == layers,
                    "plain sword does not break layer");
            for (int i = layers; i > 0; i--) {
                boss.hurt(level.damageSources().indirectMagic(tester, tester), 4);
                check(
                        BossAccess.num(boss, "getShieldStrength") == i - 1
                                && boss.getHealth() == initial
                                && Math.abs(BossBattle.ratio(boss) - (i - 1f) / layers) < .001,
                        "shield " + i + " -> " + (i - 1));
            }
        }
        if (tick >= 2 && BossBattle.open(boss)) {
            check(true, "last shield opens first break");
            return true;
        }
        if (tick > 32) {
            check(false, "lich timeout");
            return true;
        }
        return false;
    }

    private boolean queen() throws Exception {
        // This duel uses native gravity. Relocating the queen without removing the previous
        // upward knockback velocity can otherwise repeat the same takeoff every server tick.
        boss.setPos(.5, 85, 3);
        boss.setDeltaMovement(Vec3.ZERO);
        boss.setOnGround(true);
        boss.setYRot(180);
        boss.setYHeadRot(180);
        boss.setYBodyRot(180);
        if (tick == 1)
            check(hit(2) && BossAccess.bool(boss, "isBossFight"), "ready Queen awakened");
        if (tick == 6 || tick == 20) check(hit(3), "front hit accepted");
        if (tick == 21) {
            boss.setNoGravity(false);
            boss.setNoAi(false);
        }
        var adapter = BossBattle.adapter(boss);
        if (adapter != null && adapter.hint(boss) == 1) windup = true;
        if (adapter != null && adapter.hint(boss) == 2 && riposte < 0) {
            riposte = tick;
            float hp = boss.getHealth();
            check(windup && !hit(3) && boss.getHealth() == hp, "guard catches one frontal blow");
        }
        if (riposte >= 0 && tick - riposte >= 9) {
            check(adapter.hint(boss) == 0, "Queen left guard after counter");
            return true;
        }
        if (tick >= 100) {
            check(false, "Queen timeout");
            return true;
        }
        return false;
    }

    private boolean advance() throws Exception {
        if (++tick == 0) {
            start();
            return false;
        }
        boolean done =
                switch (phase) {
                    case 0 -> sun();
                    case 1 -> slider();
                    case 2 -> knights();
                    case 3 -> lich();
                    default -> queen();
                };
        if (done) {
            clear();
            phase++;
            tick = -1;
        }
        return phase == 5;
    }
}
