package com.advera.aif;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.gameasset.Animations;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/** One pass through real server-side basic attacks in the disposable AifTester arena. */
final class RadiantProbe {
    private static final String ID = "avera:radiant_copper_sword";
    private static final int Y = 85, READY = 24, INTERVAL = 14;
    private static final double X = 6.5, Z = .5;
    private static final float HEALTH = 200;
    private static RadiantProbe running;

    private enum Trial {
        IRON(0, 0, 0),
        SINGLE(4, 4, 4),
        DUAL(4, 4, 8),
        RADIANT_MAIN(4, 0, 4),
        RADIANT_OFF(0, 4, 4),
        MELEE(4),
        WALL(0),
        VANILLA(4);

        final int[] waves;

        Trial(int... damage) {
            waves = damage;
        }

        boolean dual() {
            return this == DUAL || this == RADIANT_MAIN || this == RADIANT_OFF;
        }
    }

    private final ServerPlayer player;
    private final ServerLevel level;
    private final ServerPlayerPatch patch;
    private final Item radiant;
    private final GameType gameMode;
    private final Vec3 position, velocity;
    private final float yaw, pitch, stamina;
    private final boolean combat;
    private final LivingEntity oldTarget;
    private final Map<EquipmentSlot, ItemStack> equipment = new EnumMap<>(EquipmentSlot.class);
    private final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
    private Trial trial = Trial.IRON;
    private Mob victim;
    private Mob left, right;
    private int elapsed, firstHit, checks, failures;
    private float startHealth,
            expectedMelee,
            sampled,
            playback,
            ironSpeed,
            ironPlayback,
            ironSample;

    private RadiantProbe(ServerPlayer p, ServerPlayerPatch ef, Item item) {
        player = p;
        level = p.serverLevel();
        patch = ef;
        radiant = item;
        gameMode = p.gameMode.getGameModeForPlayer();
        position = p.position();
        velocity = p.getDeltaMovement();
        yaw = p.getYRot();
        pitch = p.getXRot();
        combat = ef.isEpicFightMode();
        stamina = ef.getStamina();
        oldTarget = ef.getTarget();
        for (var slot :
                new EquipmentSlot[] {
                    EquipmentSlot.HEAD,
                    EquipmentSlot.CHEST,
                    EquipmentSlot.LEGS,
                    EquipmentSlot.FEET,
                    EquipmentSlot.MAINHAND,
                    EquipmentSlot.OFFHAND
                }) equipment.put(slot, p.getItemBySlot(slot));
    }

    static int begin(MinecraftServer s) {
        if (running != null) {
            if (running.level.getServer() == s) return 0;
            running = null;
        }
        var p = s.getPlayerList().getPlayerByName("AifTester");
        var sword = BuiltInRegistries.ITEM.get(ResourceLocation.parse(ID));
        if (p == null
                || !p.isAlive()
                || p.isPassenger()
                || p.isUsingItem()
                || PoiseCombat.held(p)
                || PoiseWeapon.patch(p) == null
                || sword == null
                || sword == Items.AIR) {
            Fighters.LOG.warn("[AIF_RADIANT] requires an idle AifTester and {}", ID);
            return 0;
        }
        running = new RadiantProbe(p, PoiseWeapon.patch(p), sword);
        Fighters.LOG.info("[AIF_RADIANT] started player={} weapon={}", p.getName().getString(), ID);
        return 1;
    }

    static void cancel() {
        if (running == null) return;
        var test = running;
        running = null;
        test.restore();
    }

    static void tick(MinecraftServer s) {
        var test = running;
        if (test == null || test.level.getServer() != s) return;
        try {
            if (s.getPlayerList().getPlayerByName("AifTester") != test.player
                    || test.player.serverLevel() != test.level
                    || !test.player.isAlive())
                throw new IllegalStateException("tester left the arena");
            if (test.advance()) {
                cancel();
                Fighters.LOG.info(
                        "[AIF_RADIANT] finished checks={} failures={}", test.checks, test.failures);
            }
        } catch (Throwable failure) {
            Fighters.LOG.error(
                    "[AIF_RADIANT] aborted trial={} tick={} checks={}",
                    test.trial,
                    test.elapsed,
                    test.checks,
                    failure);
            cancel();
        }
    }

    private void restore() {
        // Cancel an in-flight test shot as well if the operator used aifqa clear.
        RadiantWaves.leave(player);
        discardTargets();
        blocks.forEach(level::setBlockAndUpdate);
        equipment.forEach(player::setItemSlot);
        if (player.isRemoved()) return;
        player.setGameMode(gameMode);
        if (combat) patch.toEpicFightMode(true);
        else patch.toVanillaMode(true);
        patch.setStamina(stamina);
        patch.setAttackTarget(oldTarget != null && oldTarget.isAlive() ? oldTarget : null);
        if (player.serverLevel() == level) {
            player.connection.teleport(position.x, position.y, position.z, yaw, pitch);
            player.setDeltaMovement(velocity);
        }
    }

    // Never replace an existing block or a block entity. The flat arena usually has this floor.
    private void stone(BlockPos pos) {
        var before = level.getBlockState(pos);
        if (!before.isAir()) throw new IllegalStateException("lane obstructed at " + pos);
        blocks.put(pos, before);
        if (!level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState()))
            throw new IllegalStateException("cannot place block at " + pos);
    }

    private void prepareLane() {
        for (int x = 5; x <= 7; x++) {
            for (int z = -1; z <= 10; z++) {
                var floor = new BlockPos(x, Y - 1, z);
                if (level.getBlockState(floor).isAir()) stone(floor);
                for (int h = 1; h <= 3; h++)
                    if (!level.getBlockState(floor.above(h)).isAir())
                        throw new IllegalStateException("lane obstructed above " + floor);
            }
        }
        player.setGameMode(GameType.SURVIVAL);
        equipment.keySet().forEach(slot -> player.setItemSlot(slot, ItemStack.EMPTY));
    }

    private void check(boolean ok, String label) {
        checks++;
        if (!ok) {
            failures++;
            Fighters.LOG.error("[AIF_RADIANT] FAIL trial={} tick={} {}", trial, elapsed, label);
        }
    }

    private void setup() {
        if (trial == Trial.IRON) prepareLane();
        if (trial == Trial.WALL) {
            for (int x = 5; x <= 7; x++)
                for (int h = 0; h < 3; h++) stone(new BlockPos(x, Y + h, 3));
        }
        if (trial == Trial.VANILLA) {
            // Only the wall changes before the normal-mode control. Keep the floor under the
            // player.
            blocks.forEach(
                    (pos, state) -> {
                        if (pos.getY() >= Y) level.setBlockAndUpdate(pos, state);
                    });
        }
        player.connection.teleport(X, Y, Z, 0, 0);
        player.setSprinting(false);
        player.setDeltaMovement(Vec3.ZERO);
        Item main = trial == Trial.IRON || trial == Trial.RADIANT_OFF ? Items.IRON_SWORD : radiant;
        Item off = trial == Trial.RADIANT_MAIN ? Items.IRON_SWORD : radiant;
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(main));
        player.setItemInHand(
                InteractionHand.OFF_HAND, trial.dual() ? new ItemStack(off) : ItemStack.EMPTY);
        if (trial == Trial.VANILLA) patch.toVanillaMode(true);
        else patch.toEpicFightMode(true);

        victim = spawn(0);
        if (trial == Trial.MELEE) {
            left = spawn(-.75);
            right = spawn(.75);
        }
    }

    private Mob spawn(double offset) {
        var husk = EntityType.HUSK.create(level);
        if (husk == null) throw new IllegalStateException("no husk type");
        husk.setNoAi(true);
        husk.setPersistenceRequired();
        husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(HEALTH);
        husk.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        // Remove the husk's natural armor so melee has a known unmodified control value.
        husk.getAttribute(Attributes.ARMOR).setBaseValue(0);
        husk.setHealth(HEALTH);
        place(husk, offset);
        if (!level.addFreshEntity(husk)) throw new IllegalStateException("husk spawn denied");
        return husk;
    }

    private void discardTargets() {
        if (victim != null) victim.discard();
        if (left != null) left.discard();
        if (right != null) right.discard();
        victim = left = right = null;
    }

    private void place(Mob target, double offset) {
        double range = trial == Trial.MELEE ? 1.58 : 6;
        target.moveTo(player.getX() + offset, Y, player.getZ() + range, 180, 0);
        target.setDeltaMovement(Vec3.ZERO);
    }

    private void swing(int index) {
        check(player.onGround(), "expected grounded attacker");
        if (!victim.isAlive() || Math.abs(player.getX() - X) > 1 || Math.abs(player.getZ() - Z) > 3)
            throw new IllegalStateException("attacker or husk outside test lane");
        // EF clients can step forward during a combo. Reset range between swings only.
        place(victim, 0);
        if (trial == Trial.MELEE) {
            place(left, -.75);
            place(right, .75);
            check(patch.getMaxStrikes(InteractionHand.MAIN_HAND) == 2, "melee target limit");
        }
        player.setYRot(0);
        player.setXRot(0);
        player.setYHeadRot(0);
        patch.setAttackTarget(victim);
        startHealth = victim.getHealth();
        firstHit = -1;
        sampled = 0;
        expectedMelee =
                trial == Trial.MELEE
                        ? (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE)
                        : 0;
        if (trial == Trial.VANILLA) {
            patch.toVanillaMode(true);
            check(
                    !patch.isEpicFightMode() && player.getAttackStrengthScale(.5f) == 1,
                    "normal-mode cooldown");
            RadiantWaves.swingInAir(player);
            RadiantWaves.swingInAir(player);
            return;
        }

        check(
                patch.isEpicFightMode() && PoiseHits.nextAttack(patch) == index,
                "combo expected=" + index + " actual=" + PoiseHits.nextAttack(patch));
        ProbeEvents.basic(patch);
        var expected =
                switch (index) {
                    case 0 -> trial.dual() ? Animations.SWORD_DUAL_AUTO1 : Animations.SWORD_AUTO1;
                    case 1 -> trial.dual() ? Animations.SWORD_DUAL_AUTO2 : Animations.SWORD_AUTO2;
                    default -> trial.dual() ? Animations.SWORD_DUAL_AUTO3 : Animations.SWORD_AUTO3;
                };
        var active = patch.getAnimator().getPlayerFor(null).getRealAnimation();
        check(
                active.get() == expected.get(),
                "expected " + expected.registryName() + " got " + active);
        playback = active.get().getPlaySpeed(patch, active.get());
        float main = patch.getAttackSpeed(InteractionHand.MAIN_HAND);
        float off = patch.getAttackSpeed(InteractionHand.OFF_HAND);
        Fighters.LOG.info(
                "[AIF_RADIANT] trial={} swing={} animation={} attribute={} main={} off={} playback={}",
                trial,
                index + 1,
                expected.registryName(),
                player.getAttributeValue(Attributes.ATTACK_SPEED),
                main,
                off,
                playback);
        if (trial == Trial.IRON && index == 0) {
            ironSpeed = main;
            ironPlayback = playback;
        }
        if (trial == Trial.SINGLE && index == 0) {
            check(main > ironSpeed, "effective speed " + main + " vs iron " + ironSpeed);
            check(playback > ironPlayback, "playback " + playback + " vs iron " + ironPlayback);
        }
        if (trial == Trial.DUAL && index == 1) {
            check(off > ironSpeed, "offhand speed " + off + " vs iron " + ironSpeed);
            check(
                    playback > ironPlayback,
                    "offhand playback " + playback + " vs iron " + ironPlayback);
        }
    }

    private void sample(int age) {
        if (firstHit < 0 && victim.getHealth() < startHealth) firstHit = age;
        if (trial == Trial.VANILLA) return;
        var play = patch.getAnimator().getPlayerFor(null);
        // Skip the initial blend, the handoff into the real clip and any clamped last tick.
        if (!play.getAnimation().get().isLinkAnimation()
                && play.getPrevElapsedTime() > 0
                && !play.isEnd()
                && sampled == 0) {
            float rate = (play.getElapsedTime() - play.getPrevElapsedTime()) * 20;
            if (rate > 0) sampled = rate;
        }
    }

    private void verify(int index) {
        float damage = startHealth - victim.getHealth();
        float expected = trial.waves[index] + expectedMelee;
        var st = PoiseCombat.state(victim);
        float poise = st == null ? 100 : st.current;
        Fighters.LOG.info(
                "[AIF_RADIANT] trial={} swing={} damage={} expectedWave={} expectedMelee={} total={} poise={} firstHitTick={} measuredRate={}",
                trial,
                index + 1,
                damage,
                trial.waves[index],
                expectedMelee,
                HEALTH - victim.getHealth(),
                poise,
                firstHit,
                sampled);
        check(
                Math.abs(damage - expected) < .01f,
                "damage expected=" + expected + " actual=" + damage);
        check(poise == (trial == Trial.MELEE ? 86 : 100), "poise=" + poise);
        if (trial == Trial.MELEE) {
            // The centre takes melee plus the wave. Exactly one neighbour takes melee alone.
            float a = HEALTH - left.getHealth(), b = HEALTH - right.getHealth();
            Fighters.LOG.info("[AIF_RADIANT] melee left={} centre={} right={}", a, damage, b);
            check(
                    Math.min(a, b) == 0 && Math.abs(Math.max(a, b) - expectedMelee) < .01f,
                    "side damage left=" + a + " right=" + b);
        }
        // At six blocks even a point on the leading edge needs five advances. Server-end
        // events may advance the first step on the issuing tick, hence a lower bound of four.
        if (trial != Trial.MELEE && expected > 0)
            check(firstHit >= 4, "remote damage arrived at " + firstHit);
        if (trial == Trial.VANILLA) return;
        check(
                sampled > 0 && Math.abs(sampled - playback) < .005f,
                "measured playback " + sampled + " vs " + playback);
        if (trial == Trial.IRON && index == 0) ironSample = sampled;
        if (trial == Trial.SINGLE && index == 0)
            check(sampled > ironSample, "observed " + sampled + " vs iron " + ironSample);
    }

    private boolean advance() {
        for (var other : level.players()) {
            if (other != player
                    && Math.abs(other.getX() - X) < 1.7
                    && Math.abs(other.getY() - Y) < 3
                    && other.getZ() > Z - 2
                    && other.getZ() < Z + 16)
                throw new IllegalStateException("another player is in the test lane");
        }
        if (elapsed == 0) setup();
        int t = elapsed++ - READY;
        if (t < 0) return false;
        int index = t / INTERVAL;
        if (t % INTERVAL == 0) {
            if (index > 0) {
                sample(INTERVAL);
                verify(index - 1);
            }
            if (index == trial.waves.length) {
                patch.setAttackTarget(null);
                discardTargets();
                if (trial == Trial.VANILLA) return true;
                trial = Trial.values()[trial.ordinal() + 1];
                elapsed = 0;
            } else swing(index);
        } else sample(t % INTERVAL);
        return false;
    }
}
