package com.advera.aif;

import static com.advera.aif.Manual.*;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.network.EpicFightNetworkManager;
import yesman.epicfight.skill.SkillSlots;
import yesman.epicfight.skill.guard.GuardSkill;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;

/** Timed server assertions for an AifTester client in an isolated flat arena. */
final class ManualProbe {
    private static ManualProbe current;
    private final ServerPlayer p;
    private final ServerPlayerPatch ef;
    private int age, failures;
    private Mob target, extra;
    private ServerPlayer witness;
    private AbstractArrow arrow;
    private net.minecraft.world.entity.projectile.Projectile bolt;
    private long energy;
    private double x, z;
    private final List<Mob> spawned = new ArrayList<>();

    private ManualProbe(ServerPlayer p) {
        this.p = p;
        ef = PoiseWeapon.patch(p);
    }

    static int begin(MinecraftServer server) {
        var p = server.getPlayerList().getPlayerByName("AifTester");
        if (p == null || !Boolean.getBoolean("aif.manualTest") || current != null) return 0;
        current = new ManualProbe(p);
        return 1;
    }

    static void tick(MinecraftServer server) {
        if (current == null || current.p.isRemoved()) {
            current = null;
            return;
        }
        try {
            current.frame(current.age++);
        } catch (Throwable t) {
            Fighters.LOG.error("[AIF_MANUAL] FAIL tick=" + current.age, t);
            current = null;
        }
    }

    private void equip(Manual m) {
        SkillSlots slot =
                switch (m.category) {
                    case DODGE -> SkillSlots.DODGE;
                    case GUARD -> SkillSlots.GUARD;
                    case MOVER -> SkillSlots.MOVER;
                    case IDENTITY -> SkillSlots.IDENTITY;
                    default ->
                            m == WEDGE
                                    ? SkillSlots.PASSIVE2
                                    : m == PRISM ? SkillSlots.PASSIVE3 : SkillSlots.PASSIVE1;
                };
        var c = ef.getSkill(slot);
        c.setSkill(m.skill());
        EpicFightNetworkManager.sendToPlayer(c.createSyncPacketToLocalPlayer(), p);
        if (!m.worn(p)) throw new AssertionError("equip " + m);
    }

    private void check(boolean ok, String label) {
        if (!ok) failures++;
        Fighters.LOG.info(
                "[AIF_MANUAL] {} t={} {} pos={} stamina={}",
                ok ? "ok" : "MISS",
                age - 1,
                label,
                p.position(),
                ef.getStamina());
    }

    private Mob mob(double offset, double range) {
        var m = EntityType.HUSK.create(p.serverLevel());
        m.setNoAi(true);
        m.setPersistenceRequired();
        m.moveTo(.5 + offset, 85, .5 + range, 180, 0);
        m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        m.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        m.getAttribute(Attributes.ARMOR).setBaseValue(0);
        m.setHealth(200);
        p.serverLevel().addFreshEntity(m);
        spawned.add(m);
        return m;
    }

    private float poise(Mob m) {
        var stats = PoiseCombat.state(m);
        return stats == null ? 100 : stats.current;
    }

    private void teleport(double dx, double dz) {
        p.setDeltaMovement(Vec3.ZERO);
        p.connection.teleport(.5 + dx, 85, .5 + dz, 0, 0);
    }

    private void reset() {
        if (ef.isHoldingAny()) ef.resetHolding();
        for (var m : spawned) m.discard();
        spawned.clear();
        if (arrow != null) arrow.discard();
        p.setGameMode(GameType.SURVIVAL);
        p.setHealth(p.getMaxHealth());
        p.setShiftKeyDown(false);
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        teleport(0, 0);
        ef.toEpicFightMode(true);
        ef.setStamina(ef.getMaxStamina());
    }

    private void press(int key, int forward, int left) {
        ManualCombat.press(p, new ManualInput(key, forward, left));
    }

    private void art() {
        press(ManualInput.ART, 0, 0);
    }

    private AbstractArrow incoming(double x, double z) {
        var a = EntityType.ARROW.create(p.serverLevel());
        a.setOwner(target);
        a.setPos(x, 86, z);
        a.setDeltaMovement(0, 0, -1.35);
        p.serverLevel().addFreshEntity(a);
        return a;
    }

    private ItemStack item(String key) {
        var s = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(key)));
        if (s.isEmpty()) throw new AssertionError(key);
        return s;
    }

    private Mob linked(String key) {
        Mob m =
                (Mob)
                        BuiltInRegistries.ENTITY_TYPE
                                .getOptional(ResourceLocation.parse(key))
                                .orElseThrow()
                                .create(p.serverLevel());
        m.setPersistenceRequired();
        m.setNoAi(true);
        m.setOnGround(true);
        m.moveTo(.5, 85, 4.5, 180, 0);
        spawned.add(m);
        if (!p.serverLevel().addFreshEntity(m)) throw new AssertionError(key);
        return m;
    }

    private boolean book(Manual type) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++)
            if (Manual.inBook(p.getInventory().getItem(i)) == type) return true;
        return false;
    }

    private long stored() throws Exception {
        return (long)
                Class.forName("com.machinera.mhera.power.FeItems")
                        .getMethod("stored", ItemStack.class)
                        .invoke(null, p.getMainHandItem());
    }

    private void finish() {
        Fighters.LOG.info("[AIF_MANUAL] DONE missed={}", failures);
        current = null;
    }

    private void lessons(int t) {
        if (t == 0) {
            reset();
            p.getInventory().clearContent();
        }
        if (t < 10) return;
        int n = (t - 10) / 25, elapsed = (t - 10) % 25;
        if (n == 16) {
            finish();
            return;
        }
        Manual m = n == 0 ? MIRROR : n == 1 ? ARC : n < 4 ? null : values()[n - 4];
        if (elapsed == 0) {
            p.setItemInHand(
                    InteractionHand.MAIN_HAND,
                    m == null ? ProbeEvents.prerequisite(n == 2) : ManualPlatform.book(m, null));
            p.setExperienceLevels(120 + n);
        }
        if (elapsed == 21) {
            if (n < 2)
                check(
                        Manual.inBook(p.getMainHandItem()) == m
                                && !ManualPlatform.learned(ef, m.skill()),
                        "missing prerequisite " + m);
            else if (m == null) check(p.getMainHandItem().isEmpty(), "prior learned " + n);
            else
                check(
                        ManualPlatform.learned(ef, m.skill())
                                && m.worn(p)
                                && p.getMainHandItem().isEmpty(),
                        "book learned, equipped and consumed " + m);
        }
    }

    private void frame(int t) throws Exception {
        if (Boolean.getBoolean("aif.lessons")) {
            lessons(t);
            return;
        }
        switch (t) {
            case 0 -> {
                reset();
                int count = 1;
                for (var m : values()) {
                    ItemStack book = ManualPlatform.book(m, null);
                    if (m.skill() == null
                            || m.skill().getCategory() != m.category
                            || Manual.inBook(book) != m) throw new AssertionError("skill " + m);
                    p.getInventory().setItem(m == COIL ? 0 : count++, book);
                }
                check(count == 12, "registered + 12 book round trips");
                p.setExperienceLevels(111);
            }
            case 60 -> {
                check(
                        COIL.worn(p)
                                && ManualPlatform.learned(ef, COIL.skill())
                                && p.getMainHandItem().isEmpty(),
                        "native skill book learned and consumed");
                if (!COIL.worn(p)) equip(COIL);
                p.setExperienceLevels(112);
            }
            case 89 ->
                    check(
                            Math.abs(p.getX() - 2.3) < .22 && Math.abs(p.getZ() - 2.1) < .22,
                            "coil two directions");
            case 96 -> {
                reset();
                equip(LISTEN);
                equip(WEDGE);
                target = mob(0, 6);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOW));
            }
            case 102 -> {
                PoiseDamage.loose(p, 20);
                arrow = EntityType.ARROW.create(p.serverLevel());
                arrow.setOwner(p);
                arrow.setPos(.5, 86, .7);
                arrow.setDeltaMovement(0, 0, 3);
                p.serverLevel().addFreshEntity(arrow);
            }
            case 110 -> {
                check(poise(target) == 88, "full arrow left=" + poise(target));
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                teleport(0, 4.2);
            }
            case 122 -> {
                check(Manual.forecast(p) == 14, "listen expected 14 got=" + Manual.forecast(p));
                ProbeEvents.basic(ef);
            }
            case 134 -> {
                check(poise(target) == 56, "wedge expected 56 got=" + poise(target));
                p.setExperienceLevels(113);
            }
            case 153 -> {
                reset();
                equip(CLOSE);
                target = mob(0, 5.8);
            }
            case 158 -> {
                PoiseCombat.reduce(target, p, 100);
                press(ManualInput.MOVE, 1, 0);
            }
            case 168 -> {
                check(
                        PoiseTargets.inReach(p, target) && !PoiseCombat.held(p),
                        "close without stealing execution");
                ProbeEvents.basic(ef);
            }
            case 193 ->
                    check(
                            target.getHealth() < 200
                                    && ManualRewards.data(p).getInt("issued") % 4 == 3,
                            "execution + both ordinary books " + ManualRewards.data(p));
            case 210 -> {
                reset();
                equip(ANCHOR);
            }
            case 214 -> art();
            case 217 -> teleport(0, 4);
            case 222 -> art();
            case 231 ->
                    check(
                            Math.abs(p.getZ() - .5) < .15 && !ManualCombat.ready(p, ANCHOR),
                            "anchor return");
            case 238 -> {
                reset();
                equip(CRAB);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
                target = mob(0, 1.8);
            }
            case 246 -> {
                art();
                p.setExperienceLevels(114);
            }
            case 264, 276 -> art();
            case 285 ->
                    check(
                            poise(target) == 16 && target.getHealth() < 200,
                            "crystal 84 poise left=" + poise(target) + " hp=" + target.getHealth());
            case 301 -> {
                reset();
                equip(TAIL);
                target = mob(0, -1.7);
                extra = mob(0, 1.7);
            }
            case 306 -> p.setExperienceLevels(116);
            case 321 ->
                    check(
                            poise(target) == 76 && poise(extra) == 100,
                            "rear cone back=" + poise(target) + " front=" + poise(extra));
            case 335 -> {
                reset();
                equip(MIRROR);
                target = mob(0, 4.7);
            }
            case 343 -> {
                ef.startSkillHolding((GuardSkill) MIRROR.skill());
                arrow = incoming(.5, 1.8);
            }
            case 346 -> {
                check(arrow.getOwner() == p && ManualProjectiles.returned(arrow), "mirror arrow");
                ef.resetHolding();
            }
            case 357 -> {
                reset();
                equip(SILVER);
                target = mob(0, 2.2);
            }
            case 365 -> {
                ef.startSkillHolding((GuardSkill) SILVER.skill());
                p.hurt(p.damageSources().mobAttack(target), 2);
            }
            case 369 -> {
                ef.resetHolding();
                press(ManualInput.COUNTER, 1, 0);
            }
            case 379 ->
                    check(
                            poise(target) == 58,
                            "silver guard left=" + poise(target) + " hp=" + p.getHealth());
            case 392 -> {
                reset();
                equip(WIND);
                target = mob(0, 2);
            }
            case 399 -> {
                p.hurt(p.damageSources().mobAttack(target), 1);
                p.knockback(.6, 0, 1);
                p.setDeltaMovement(0, .58, -.22);
                p.hurtMarked = true;
            }
            case 405 -> {
                x = p.getX();
                press(ManualInput.MOVE, 0, 1);
            }
            case 414 -> check(p.getX() - x > 2.5, "wind after knockback");
            case 435 -> {
                reset();
                equip(PRISM);
                p.setItemInHand(InteractionHand.MAIN_HAND, item("avera:radiant_copper_sword"));
                for (int y = 85; y <= 88; y++)
                    for (int q = 1; q <= 6; q++)
                        p.serverLevel()
                                .setBlockAndUpdate(
                                        new BlockPos(4, y, q), Blocks.STONE.defaultBlockState());
                target = mob(0, 7);
                p.connection.teleport(.5, 85, .5, -45, 0);
            }
            case 447 -> {
                p.setShiftKeyDown(true);
                ProbeEvents.basic(ef);
            }
            case 448, 449, 450, 451, 452, 453, 454, 455, 456, 457 -> p.setShiftKeyDown(true);
            case 472 ->
                    check(
                            target.getHealth() == 196 && poise(target) == 100 && book(PRISM),
                            "prism wall bounce hp=" + target.getHealth());
            case 482 -> {
                reset();
                equip(ARC);
                var blade = item("mhera:quantum_saber");
                p.setItemInHand(InteractionHand.MAIN_HAND, blade);
                var charge =
                        Class.forName("com.machinera.mhera.power.FeItems")
                                .getMethod("charge", ItemStack.class, long.class);
                for (int i = 0; i < 14; i++) charge.invoke(null, blade, 100000L);
                p.gameMode.useItem(p, p.serverLevel(), blade, InteractionHand.MAIN_HAND);
                target = mob(0, 5);
            }
            case 493 -> {
                ProbeEvents.step(ef);
                p.setExperienceLevels(115);
            }
            case 502 -> {
                energy = stored();
                arrow = incoming((p.getX() + .5) * .5, 1.55);
                Fighters.LOG.info(
                        "[AIF_MANUAL] arc blade={} x={} screen={}",
                        energy,
                        p.getX(),
                        ManualCombat.state(p).screen);
            }
            case 504 ->
                    check(
                            arrow.isRemoved()
                                    && (energy - stored() == 800 || energy - stored() == 1056),
                            "arc stopped arrow cost=" + (energy - stored()));
            case 507 -> {
                target.discard();
                target = mob(p.getX() - .5, 1.85);
                PoiseCombat.reduce(target, p, 100);
            }
            case 513 -> ProbeEvents.basic(ef);
            case 540 -> {
                check(book(ARC), "energized saber execution awarded arc");
            }
            case 552 -> {
                reset();
                target = mob(0, 2);
                PoiseCombat.reduce(target, p, 100);
                check(Manual.inBook(p.getInventory().getItem(1)) == LISTEN, "replacement delivery");
                check(
                        !ManualPlatform.owned(
                                p.getInventory().getItem(1), new java.util.UUID(7, 8)),
                        "replacement bound");
                p.getInventory().setItem(1, ItemStack.EMPTY);
                ManualRewards.give(p, LISTEN, target);
                check(!book(LISTEN), "same encounter duplicate blocked");
                target.discard();
                target = linked("aether:zephyr");
            }
            case 556 -> {
                for (int i = 1; i < 36; i++)
                    p.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
                target.hurt(p.damageSources().playerAttack(p), 200);
            }
            case 561 -> {
                check(
                        !target.isAlive()
                                && (ManualRewards.data(p).getInt("pending") & (1 << WIND.ordinal()))
                                        != 0,
                        "zephyr reward pending on full inventory");
                p.getInventory().setItem(7, ItemStack.EMPTY);
            }
            case 576 -> {
                check(book(WIND), "zephyr book delivered on free slot");
                reset();
                target = linked("iceandfire:cyclops");
            }
            case 582 -> {
                target.setHealth(1);
                target.hurt(p.damageSources().playerAttack(p), 18);
            }
            case 589 -> {
                check(!target.isAlive() && book(WEDGE), "cyclops player kill awards wedge");
                reset();
                target = linked("cataclysm:amethyst_crab");
            }
            case 595 -> {
                target.setHealth(1);
                target.hurt(p.damageSources().generic(), 50);
            }
            case 601 -> {
                check(!target.isAlive() && !book(CRAB), "no unattended reward");
                reset();
                target = linked("cataclysm:amethyst_crab");
            }
            case 606 -> {
                target.setHealth(1);
                target.hurt(p.damageSources().playerAttack(p), 100);
            }
            case 615 -> {
                check(!target.isAlive() && book(CRAB), "crab player kill awards cadence");
                reset();
                target = mob(0, 5);
                equip(CLOSE);
                PoiseCombat.reduce(target, p, 100);
                p.serverLevel()
                        .setBlockAndUpdate(
                                new BlockPos(0, 86, 3), Blocks.STONE.defaultBlockState());
            }
            case 622 -> {
                press(ManualInput.MOVE, 1, 0);
            }
            case 630 -> {
                check(
                        Math.abs(p.getZ() - .5) < .07 && !ManualCombat.locked(p),
                        "blocked path cannot dash");
                p.serverLevel()
                        .setBlockAndUpdate(new BlockPos(0, 86, 3), Blocks.AIR.defaultBlockState());
                reset();
                equip(CRAB);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
                target = mob(0, 1.6);
            }
            case 637 -> art();
            case 663 -> {
                check(
                        poise(target) == 70 && !ManualCombat.locked(p),
                        "single press only first hit");
                art();
                check(!ManualCombat.locked(p), "swap cannot bypass cooldown");
                reset();
                witness = p.getServer().getPlayerList().getPlayerByName("AifWitness");
                if (witness == null) {
                    finish();
                    return;
                }
                witness.setGameMode(GameType.SURVIVAL);
                witness.getInventory().clearContent();
                witness.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                witness.connection.teleport(2.5, 85, 4.8, 0, 0);
                PoiseWeapon.patch(witness).toEpicFightMode(true);
                target = mob(0, 6);
                p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOW));
                equip(WEDGE);
            }
            case 674 -> {
                PoiseDamage.loose(p, 20);
                arrow = EntityType.ARROW.create(p.serverLevel());
                arrow.setOwner(p);
                arrow.setPos(.5, 86, .7);
                arrow.setDeltaMovement(0, 0, 3);
                p.serverLevel().addFreshEntity(arrow);
            }
            case 679 -> witness.connection.teleport(.5, 85, 4.8, 0, 0);
            case 684 -> {
                check(p.isAlliedTo(witness) && poise(target) == 88, "team shot");
                ProbeEvents.basic(PoiseWeapon.patch(witness));
            }
            case 698 -> {
                check(poise(target) == 56, "ally consumed wedge left=" + poise(target));
                target.moveTo(.5, 85, 6.5, 180, 0);
                witness.connection.teleport(.5, 85, 4.8, 0, 0);
            }
            case 702 -> ProbeEvents.basic(PoiseWeapon.patch(witness));
            case 716 -> {
                check(poise(target) == 38, "wedge once per volley left=" + poise(target));
                target.moveTo(.5, 85, 6.5, 180, 0);
                witness.connection.teleport(.5, 85, 4.8, 0, 0);
            }
            case 720 -> ProbeEvents.basic(PoiseWeapon.patch(witness));
            case 734 -> {
                check(
                        poise(target) == 0
                                && PoiseCombat.state(target)
                                        .canExecute(ManualCombat.now(p), witness.getUUID())
                                && !PoiseCombat.state(target)
                                        .canExecute(ManualCombat.now(p), p.getUUID()),
                        "100 poise break reserved for melee ally, left=" + poise(target));
                reset();
                target = linked("twilightforest:naga");
                witness.connection.teleport(1.5, 85, .5, 0, 0);
            }
            case 742 -> {
                target.hurt(p.damageSources().playerAttack(witness), 3);
                check(target.getHealth() < target.getMaxHealth(), "naga witness participation");
            }
            case 759 -> {
                target.setHealth(1);
                target.hurt(p.damageSources().playerAttack(p), 16);
            }
            case 765 -> {
                boolean shared = false;
                for (int i = 0; i < 36; i++)
                    if (Manual.inBook(witness.getInventory().getItem(i)) == COIL) shared = true;
                check(
                        !target.isAlive() && shared && !book(COIL),
                        "naga reward for non-killer, no duplicate learned book");
                reset();
                equip(MIRROR);
                target = linked("twilightforest:lich");
            }
            case 770 -> {
                ef.startSkillHolding((GuardSkill) MIRROR.skill());
                var entity =
                        (net.minecraft.world.entity.projectile.Projectile)
                                BuiltInRegistries.ENTITY_TYPE
                                        .getOptional(
                                                ResourceLocation.parse("twilightforest:lich_bolt"))
                                        .orElseThrow()
                                        .create(p.serverLevel());
                entity.setOwner(target);
                entity.setPos(.5, 86.1, 1.65);
                entity.setDeltaMovement(0, 0, -1.4);
                p.serverLevel().addFreshEntity(entity);
                bolt = entity;
            }
            case 772 -> {
                check(bolt.getOwner() == p, "native lich bolt reflected");
                ef.resetHolding();
            }
            case 783 -> {
                if (!bolt.isRemoved()) bolt.discard();
                target.die(p.damageSources().playerAttack(p));
                check(book(MIRROR), "lich death event award");
                reset();
                target = linked("aether:valkyrie_queen");
            }
            case 789 -> {
                target.die(p.damageSources().playerAttack(p));
                check(book(SILVER), "queen death event award");
                reset();
                target = linked("cataclysm:scylla");
            }
            case 794 -> {
                target.die(p.damageSources().playerAttack(p));
                check(book(ANCHOR), "scylla death event award");
                reset();
                target = linked("iceandfire:fire_dragon");
                var growth = target.getClass().getMethod("setAgeInDays", int.class);
                growth.invoke(target, 20);
                check(ManualRewards.prize(target) == null, "juvenile dragon excluded");
                growth.invoke(target, 82);
            }
            case 801 -> {
                check(ManualRewards.prize(target) == TAIL, "grown dragon tracked");
                target.die(p.damageSources().playerAttack(p));
                check(book(TAIL), "dragon death event award");
                finish();
            }
        }
    }
}
