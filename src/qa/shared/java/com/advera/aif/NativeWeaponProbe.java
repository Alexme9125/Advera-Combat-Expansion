package com.advera.aif;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/** Opt-in calibration on the dedicated flat test world. Never included in production. */
final class NativeWeaponProbe {
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;
    private static final InteractionHand OFF = InteractionHand.OFF_HAND;

    private record Trial(String name, boolean close, String effect, int charge, boolean paired) {}

    private static final List<Trial> TESTS =
            List.of(
                    new Trial("ancient_spear", false, "sandstorm_projectile", 0, false),
                    new Trial("ancient_spear", true, "sandstorm_projectile", 0, false),
                    new Trial("tidal_claws", false, "tidal_tentacle", 0, false),
                    new Trial("tidal_claws", true, "tidal_tentacle", 0, false),
                    new Trial("void_forge", false, "void_rune", -1, false),
                    new Trial("the_incinerator", false, "flame_strike", 60, false),
                    new Trial("the_annihilator", true, "", 40, true),
                    new Trial("the_immolator", true, "flame_strike", 45, true),
                    new Trial("the_annihilator", true, "", 40, false));
    private static final ArrayList<Entity> created = new ArrayList<>();
    private static NativeWeaponProbe run;
    private final ServerPlayer actor;
    private final ServerPlayerPatch patch;
    private final Vec3 home;
    private final float yaw, pitch;
    private final GameType mode;
    private final ItemStack main, off;
    private final boolean battle;
    private int t, index, passed;
    private Mob target;
    private boolean started;

    private NativeWeaponProbe(ServerPlayer p) {
        actor = p;
        patch = PoiseWeapon.patch(p);
        home = p.position();
        yaw = p.getYRot();
        pitch = p.getXRot();
        main = p.getMainHandItem();
        off = p.getOffhandItem();
        mode = p.gameMode.getGameModeForPlayer();
        battle = patch.isEpicFightMode();
    }

    static int start(MinecraftServer s) {
        if (!Boolean.getBoolean("aif.poiseTest") || run != null) return 0;
        var p = s.getPlayerList().getPlayerByName("AifTester");
        if (p == null || item("ancient_spear").isEmpty()) return 0;
        run = new NativeWeaponProbe(p);
        return 1;
    }

    private static ItemStack item(String path) {
        return new ItemStack(
                BuiltInRegistries.ITEM.get(ResourceLocation.parse("cataclysm:" + path)));
    }

    static void spawned(Entity e) {
        if (run == null || e.level() != run.actor.level() || e.distanceToSqr(run.actor) > 900)
            return;
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        if (id.getNamespace().equals("cataclysm")
                && id.getPath().equals(TESTS.get(run.index).effect())) created.add(e);
    }

    static void tick(MinecraftServer s) {
        if (run == null) return;
        if (run.actor.isRemoved() || run.actor.getServer() != s) {
            run.stop();
            return;
        }
        try {
            run.next();
        } catch (Throwable ex) {
            Fighters.LOG.error("[AIF_NATIVE] probe aborted", ex);
            run.stop();
        }
    }

    private void cleanup() {
        actor.stopUsingItem();
        patch.setAttackTarget(null);
        if (target != null) target.discard();
        created.forEach(Entity::discard);
        created.clear();
    }

    private void stop() {
        run = null;
        cleanup();
        if (actor.isRemoved()) return;
        actor.setItemInHand(MAIN, main);
        actor.setItemInHand(OFF, off);
        actor.setGameMode(mode);
        if (!battle) patch.toVanillaMode(true);
        actor.connection.teleport(home.x, home.y, home.z, yaw, pitch);
    }

    private void next() {
        var test = TESTS.get(index);
        var level = actor.serverLevel();
        if (t == 0) {
            actor.setGameMode(GameType.SURVIVAL);
            actor.connection.teleport(-5.5, 85, .5, 0, 0);
            actor.setDeltaMovement(Vec3.ZERO);
            actor.setSprinting(false);
            actor.setItemInHand(MAIN, item(test.name()));
            actor.setItemInHand(OFF, test.paired() ? item(test.name()) : ItemStack.EMPTY);
            actor.getCooldowns().removeCooldown(actor.getMainHandItem().getItem());
            patch.toEpicFightMode(true);
            target = EntityType.HUSK.create(level);
            target.setNoAi(true);
            target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(300);
            target.setHealth(300);
            target.moveTo(-5.5, 85, test.close() ? 2.12 : 7.5, 180, 0);
            level.addFreshEntity(target);
            started = false;
        }
        if (t == 28) {
            if (test.charge() == 0) {
                patch.setAttackTarget(target);
                ProbeEvents.basic(patch);
            } else if (test.charge() < 0) {
                var hit =
                        new BlockHitResult(
                                new Vec3(-5.5, 85, 1.5),
                                Direction.UP,
                                new BlockPos(-6, 84, 1),
                                false);
                actor.gameMode.useItemOn(actor, level, actor.getMainHandItem(), MAIN, hit);
            } else {
                started = actor.isUsingItem();
            }
        }
        if (test.close() && test.name().equals("tidal_claws") && t == 40) {
            // Fist 1 is a jab from the free hand. Fist 2 uses the actual claw.
            target.moveTo(actor.getX(), 85, actor.getZ() + 1.52, 180, 0);
            target.setDeltaMovement(Vec3.ZERO);
            patch.setAttackTarget(target);
            ProbeEvents.basic(patch);
        }
        if (test.charge() > 0 && t == 30 + test.charge()) {
            Fighters.LOG.info(
                    "[AIF_NATIVE] {} start={} held={}",
                    test.name(),
                    started,
                    actor.getTicksUsingItem());
            // The local test client releases use once the threshold is met.
        }
        if (t++ < 62 + Math.max(test.charge(), 0)) return;
        boolean ok =
                switch (test.name()) {
                    case "the_annihilator" ->
                            test.paired()
                                    ? started && target.getHealth() < 300
                                    : !started && target.getHealth() == 300;
                    case "ancient_spear" -> created.size() == 1;
                    default -> !created.isEmpty();
                };
        if (ok) passed++;
        Fighters.LOG.info(
                "[AIF_NATIVE] {} close={} paired={} effects={} hp={} wear={} success={}",
                test.name(),
                test.close(),
                test.paired(),
                created.size(),
                target.getHealth(),
                actor.getMainHandItem().getDamageValue(),
                ok);
        cleanup();
        actor.getCooldowns().removeCooldown(actor.getMainHandItem().getItem());
        t = 0;
        if (++index == TESTS.size()) {
            Fighters.LOG.info("[AIF_NATIVE] finished {}/{}", passed, index);
            stop();
        }
    }
}
