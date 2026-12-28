package com.advera.aif;

import static com.advera.aif.BossAccess.*;
import static com.advera.aif.BossHuntParts.Zone.*;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/** Native encounter bridge for Cataclysm and Ice and Fire. One instance per living boss. */
public final class BossHunt implements BossAdapter {
    private static final Map<Mob, DamageSource> GRAZES = new WeakHashMap<>();

    private record HurtState(Mob mob, DamageSource source, int value) {}

    private static final ArrayDeque<HurtState> HURT_STATES = new ArrayDeque<>();

    private record Limb(Entity part, DamageSource source, boolean blind) {}

    private static final ArrayDeque<Limb> PARTS = new ArrayDeque<>();

    private int previous = -1, elapsed, heads = -1;
    private Object animation;
    private boolean helmetless, crashed, carried, jumped, breath, tackle, plunge, tongueAttached;
    private boolean parrySpent, iceShot, emptied;
    private long lastHit = -100;
    private final Set<UUID> caught = new HashSet<>();
    private long until, ringDue = -1;
    private boolean steleSpent;
    private static final Set<Entity> FINAL_RING =
            java.util.Collections.newSetFromMap(new WeakHashMap<>());
    private Opening opportunity;

    private enum Opening {
        FIST,
        UPPERCUT,
        COUNTER,
        CANNON,
        JAW,
        TAIL_BASE,
        GRAB,
        ANCHOR,
        HAND,
        STORM,
        SPIN,
        CLAW,
        BURROW,
        ELBOW,
        FOOT,
        CHEST,
        SAW,
        BACK,
        SPEAR,
        MISS,
        THROW,
        SMALL_CLAW,
        FIRE,
        PASS,
        FREEZE,
        TIP,
        ARC,
        WING_ROOT,
        LEG,
        SCARE,
        BUBBLE,
        DIVE,
        STINGER
    }

    /** The bucket bypass applies only to an actual execution strike and only at its native test. */
    public static boolean bucket(Mob mob, DamageSource source, TagKey<DamageType> tag) {
        return source.is(tag)
                || !mob.level().isClientSide()
                        && tag.location().getPath().equals("bypasses_hurt_time")
                        && tag.location().getNamespace().equals("cataclysm")
                        && BossBattle.striking(mob);
    }

    /** Marks the original 0.1 damage fallback, independently of armor and absorption. */
    public static void exhausted(Mob m, DamageSource source, boolean value) {
        if (m.level().isClientSide()) return;
        if (value) GRAZES.put(m, source);
        else GRAZES.remove(m, source);
    }

    /** True inside the exhausted branch, never inferred from a small legitimate damage number. */
    public static boolean graze(Mob m, DamageSource source) {
        return source != null && GRAZES.get(m) == source;
    }

    private static BossHunt adapter(Mob m) {
        return BossBattle.adapter(m) instanceof BossHunt h ? h : null;
    }

    /** Save native delay on the first tick only. A reloaded stele must not open an old window. */
    public static void delay(Entity e) {
        if (e.level().isClientSide() || e instanceof Mob) return;
        String type = e.getClass().getSimpleName();
        if (type.equals("Ancient_Desert_Stele_Entity")
                && e.tickCount == 0
                && num(e, "getWarmUp") == 30) FINAL_RING.add(e);
        if (type.equals("Void_Rune_Entity")
                && get(e, "getCaster") instanceof Mob m
                && BossCatalog.id(m) == 20) {
            BossHunt h = adapter(m);
            if (h == null) return;
            int delay = num(e, "warmupDelayTicks");
            long now = e.level().getGameTime();
            if (e.tickCount == 0) h.ringDue = Math.max(h.ringDue, now + delay);
            if (delay == 0 && now == h.ringDue) {
                h.ringDue = -1;
                h.offer(m, Opening.HAND, 20);
            }
        }
    }

    /** Only a real impact of the outer ring, an actual splash, or an anchor collision counts. */
    public static void landed(Entity e) {
        if (e.level().isClientSide()) return;
        if (e instanceof Mob m && BossCatalog.id(m) == 36) {
            BossHunt h = adapter(m);
            if (h != null) h.offer(m, Opening.DIVE, 22);
        } else if (e.isVehicle()
                && get(e, "getController") instanceof Mob m
                && BossCatalog.id(m) == 19) {
            BossHunt h = adapter(m);
            if (h != null) h.carried = true;
        } else if (FINAL_RING.remove(e)
                && get(e, "getCaster") instanceof Mob m
                && BossCatalog.id(m) == 28) {
            BossHunt h = adapter(m);
            if (h != null && !h.steleSpent) {
                h.steleSpent = true;
                h.offer(m, Opening.SPEAR, 22);
            }
        }
    }

    /** The native gaze check runs in aiStep rather than the normal goal selector. */
    public static void scare(Entity e) {
        if (!e.level().isClientSide()
                && e instanceof Mob m
                && BossCatalog.id(m) == 35
                && BossBattle.open(m)) BossHuntNative.resetScare(m);
    }

    private static int state(Mob m) {
        return num(m, "getAttackState");
    }

    private static boolean anim(Mob m, String name) {
        Object a = get(m, "getAnimation");
        return a != null && a == get(m, name);
    }

    private static int clock(Mob m) {
        return num(m, "attackTicks", num(m, "getAnimationTick"));
    }

    private static boolean awake(Mob m, String name) {
        return !Boolean.FALSE.equals(get(m, name));
    }

    private static int observe(Mob mob) {
        return switch (BossCatalog.id(mob)) {
            case 14, 21 -> num(mob, "getShieldDurability");
            case 15 -> anim(mob, "STUN_ANIAMATION") ? 1 : 0;
            case 16 ->
                    anim(mob, "LEVIATHAN_STUN")
                            ? 1
                            : anim(mob, "LEVIATHAN_RUSH") && clock(mob) >= 38 && clock(mob) <= 54
                                    ? 2
                                    : 0;
            case 26 -> state(mob) == 1 ? 1 : 0;
            case 37 -> num(mob, "getSeveredHead", -1);
            default -> -1;
        };
    }

    /** Snapshot before the original shield, EMP, intercept or severing decision. */
    public static void before(Mob mob, DamageSource source) {
        if (!mob.level().isClientSide()) HURT_STATES.push(new HurtState(mob, source, observe(mob)));
    }

    private static void event(Mob mob, DamageSource source, float fraction) {
        if (!mob.isAlive() || BossBattle.striking(mob)) return;
        ServerPlayer player = source.getEntity() instanceof ServerPlayer p ? p : null;
        if (player != null) BossBattle.watch(mob, player);
        else if (!BossBattle.active(mob) && mob.getTarget() instanceof ServerPlayer target)
            BossBattle.watch(mob, target);
        if (BossBattle.active(mob)) BossBattle.bonus(mob, player, fraction, 0);
    }

    /** Rewards only the original, completed transition. A blocked axe can still remove a shield. */
    public static void after(Mob mob, DamageSource source) {
        if (mob.level().isClientSide() || HURT_STATES.isEmpty()) return;
        HurtState before = HURT_STATES.pop();
        if (before.mob != mob || before.source != source || !mob.isAlive()) return;
        int now = observe(mob), prior = before.value;
        if (now == prior) return;
        switch (BossCatalog.id(mob)) {
            case 14 -> {
                if (now > prior
                        && source.getDirectEntity() != null
                        && source.getDirectEntity()
                                .getClass()
                                .getSimpleName()
                                .equals("Ignis_Abyss_Fireball_Entity")) event(mob, source, .25f);
            }
            case 21 -> {
                if (now > prior) event(mob, source, .25f);
            }
            case 15, 26 -> {
                if (now == 1
                        && source.typeHolder()
                                .unwrapKey()
                                .map(k -> k.location().toString().equals("cataclysm:emp"))
                                .orElse(false))
                    event(mob, source, BossCatalog.id(mob) == 15 ? .6f : .4f);
            }
            case 16 -> {
                if (prior == 2 && now == 1) event(mob, source, .6f);
            }
            case 37 -> {
                if (now >= 0 && now < num(mob, "getHeadCount")) event(mob, source, .25f);
            }
        }
    }

    /** Preserve the outermost limb through nested multipart forwarding. */
    public static void partStart(Entity part, DamageSource source) {
        if (part.level().isClientSide()) return;
        boolean eye =
                source.is(DamageTypes.ARROW)
                        && part.getClass().getSimpleName().contains("CyclopsEye");
        PARTS.push(new Limb(part, source, !eye || bool(get(part, "getParent"), "isBlinded")));
    }

    /**
     * Observe the genuine first eye hit, even if the host changed animation before its hurt call.
     */
    public static void partEnd(Entity part, DamageSource source) {
        if (part.level().isClientSide() || PARTS.isEmpty()) return;
        Limb limb = PARTS.pop();
        if (limb.part == part
                && limb.source == source
                && !limb.blind
                && get(part, "getParent") instanceof Mob mob
                && bool(mob, "isBlinded")) {
            if (source.getEntity() instanceof ServerPlayer archer) ManualRewards.feat(mob, archer);
            event(mob, source, .60f);
        }
    }

    private static Entity struck(DamageSource source) {
        for (var it = PARTS.descendingIterator(); it.hasNext(); ) {
            Limb limb = it.next();
            if (limb.source == source) return limb.part;
        }
        return null;
    }

    /**
     * An actual native melee collision disqualifies a missed-swing bonus, including a shield block.
     */
    public static void contact(Mob mob, ServerPlayer player) {
        if (BossCatalog.id(mob) < 12) return;
        BossHunt h = adapter(mob);
        if (h == null) return;
        h.lastHit = mob.level().getGameTime();
        if (BossCatalog.id(mob) == 13 && h.uppercut(mob)) h.caught.add(player.getUUID());
    }

    /** Successful entity addition, not a guessed charge animation timestamp. */
    public static void launched(Mob mob, Projectile shot) {
        int id = BossCatalog.id(mob);
        if (id == 23
                && anim(mob, "CRAB_SMASH_THREE")
                && shot.getClass().getSimpleName().equals("EarthQuake_Entity"))
            ManualRewards.launchQuake(mob, shot, clock(mob));
        if (id != 12 && id != 32) return;
        BossHunt h = adapter(mob);
        if (h == null) return;
        String name = shot.getClass().getSimpleName();
        if (id == 12
                && name.equals("Lava_Bomb_Entity")
                && state(mob) == 6
                && num(mob, "getMagazine") + 1 >= BossHuntNative.magazine(mob)) h.emptied = true;
        if (id == 32
                && !h.iceShot
                && (name.equals("EntityDragonIceCharge") || name.equals("IceDragonChargeEntity"))) {
            h.iceShot = true;
            h.offer(mob, Opening.FREEZE, 18);
        }
    }

    @Override
    public boolean reset(Mob m) {
        int id = BossCatalog.id(m);
        if (BossCatalog.friendly(m, id)) return true;
        return switch (id) {
            case 12 -> bool(m, "isSleep") || !awake(m, "getIsAwaken");
            case 15 -> !awake(m, "getIsAct");
            case 17, 19, 27 -> bool(m, "isSleep");
            case 20 -> !awake(m, "getIsAwaken");
            case 28 -> !awake(m, "getAwaken") || state(m) == 1;
            case 31, 32, 33 -> m instanceof TamableAnimal pet && pet.isTame();
            case 38 -> !(m.getTarget() instanceof ServerPlayer p) || m.isAlliedTo(p);
            default -> false;
        };
    }

    @Override
    public boolean active(Mob m) {
        return !reset(m)
                && (m.getTarget() instanceof ServerPlayer
                        || BossBattle.active(m)
                                && (state(m) > 0
                                        || clock(m) > 0
                                        || m.isVehicle()
                                        || bool(m, "isBreathingFire")
                                        || bool(m, "isBreathing")));
    }

    @Override
    public int phase(Mob m) {
        return switch (BossCatalog.id(m)) {
            case 12 -> bool(m, "getIsBerserk") ? 1 : 0;
            case 13 -> bool(m, "getIsHelmetless") ? 1 : 0;
            case 14 -> num(m, "getBossPhase");
            case 16 -> bool(m, "getMeltDown") ? 1 : 0;
            case 17 -> bool(m, "getIsPower") ? 1 : 0;
            case 19 -> num(m, "isPhase");
            default -> 0;
        };
    }

    @Override
    public boolean transition(Mob m) {
        int s = state(m);
        float hp = m.getHealth() / m.getMaxHealth();
        return switch (BossCatalog.id(m)) {
            case 12 -> s == 4 || phase(m) == 0 && hp <= .4f;
            case 13 -> anim(m, "GUARDIAN_MASS_DESTRUCTION") || phase(m) == 0 && hp <= .5f;
            case 14 ->
                    anim(m, "PHASE_2")
                            || anim(m, "PHASE_3")
                            || phase(m) < 2 && hp <= (2 - phase(m)) / 3f;
            case 16 -> anim(m, "LEVIATHAN_PHASE2") || phase(m) == 0 && hp <= .5f;
            case 17 -> s == 7 || phase(m) == 0 && hp <= .5f;
            case 19 -> s == 21 || s == 22 || phase(m) < 2 && hp <= (2 - phase(m)) / 3f;
            default -> false;
        };
    }

    private boolean uppercut(Mob m) {
        return anim(m, "GUARDIAN_UPPERCUT_AND_BULLET") || anim(m, "GUARDIAN_RAGE_UPPERCUT");
    }

    private boolean counter(Mob m) {
        return anim(m, "COUNTER") || anim(m, "SHIELD_BREAK_COUNTER");
    }

    @Override
    public boolean busy(Mob m) {
        if (m.isVehicle() || m.isPassenger()) return true;
        int s = state(m), t = clock(m);
        return switch (BossCatalog.id(m)) {
            case 12 -> s == 8 && t < 49;
            case 13 ->
                    uppercut(m)
                            || anim(m, "GUARDIAN_AIR_STRIKE1")
                            || anim(m, "GUARDIAN_AIR_STRIKE2");
            case 14 ->
                    anim(m, "POKED_ATTACK")
                            || anim(m, "STRIKE")
                            || anim(m, "SHIELD_BREAK_STRIKE")
                            || anim(m, "BREAK_THE_SHIELD")
                            || counter(m)
                            || anim(m, "SMASH_IN_AIR")
                            || anim(m, "REINFORCED_SMASH_IN_AIR")
                            || anim(m, "REINFORCED_SMASH_IN_AIR_SOUL");
            case 15 -> anim(m, "DEATHLASER_ANIMATION");
            case 16 ->
                    get(m, "getTongue") != null
                            || anim(m, "LEVIATHAN_GRAB_BITE")
                            || anim(m, "LEVIATHAN_ABYSS_BLAST")
                            || anim(m, "LEVIATHAN_ABYSS_BLAST_FIRE")
                            || anim(m, "LEVIATHAN_ABYSS_BLAST_PORTAL")
                            || anim(m, "LEVIATHAN_TENTACLE_HOLD_BLAST")
                            || anim(m, "LEVIATHAN_BREAK_DIMENSION");
            case 17 -> s == 10 || s == 11;
            case 18 -> s >= 28 && s <= 33 || s == 3 || s == 4 || s == 8 || s == 24;
            case 19 -> s == 19 || s >= 15 && s <= 17 || s == 27 || s == 13 || s == 14;
            case 20 -> anim(m, "VOID_RUNE_ATTACK") && t <= 28;
            case 23 -> anim(m, "CRAB_BURROW") && t <= 51 || anim(m, "CRAB_SMASH_THREE") && t <= 56;
            case 24 -> anim(m, "CORAL_GOLEM_LEAP") || anim(m, "CORAL_GOLEM_SMASH") && t <= 2;
            case 25 -> s == 2 && t <= 42 || s == 5 || s == 6 || s == 7 && t <= 3;
            case 26 -> s == 2 || s == 7 && t <= 64;
            case 27 -> s == 4 && t <= 65 || s == 5 || s == 6 || s == 7 && t <= 5;
            case 28 -> s == 4 && t <= 15 || s == 2;
            case 29 -> s >= 3 && s <= 6;
            case 30 -> s == 2 && t <= 53 || s == 7 && t <= 31 || s == 9;
            case 31, 32, 33 -> anim(m, "ANIMATION_SHAKEPREY");
            case 34 -> anim(m, "ANIMATION_EATPLAYER") || anim(m, "ANIMATION_ROAR");
            case 35 -> anim(m, "ANIMATION_SCARE");
            case 36 -> bool(m, "isJumpingOutOfWater");
            case 38 -> anim(m, "ANIMATION_DIGNEST");
            default -> false;
        };
    }

    @Override
    public int nativeStun(Mob m) {
        int s = state(m);
        int duration =
                switch (BossCatalog.id(m)) {
                    case 15 -> anim(m, "STUN_ANIAMATION") ? 105 : 0;
                    case 16 -> anim(m, "LEVIATHAN_STUN") ? 90 : 0;
                    case 17 -> s == 12 ? 120 : 0;
                    case 22 -> s == 4 ? 40 : 0;
                    case 26 -> s == 1 ? 60 : 0;
                    default -> 0;
                };
        return Math.max(0, duration - clock(m));
    }

    private boolean left(Mob m, String name) {
        return animation != null
                && animation == get(m, name)
                && animation != get(m, "getAnimation");
    }

    private void offer(Mob m, Opening value, int duration) {
        if (!BossBattle.active(m) || BossBattle.current(m) <= 0) return;
        opportunity = value;
        until = m.level().getGameTime() + duration;
    }

    private boolean crossed(int t, int frame, boolean changed) {
        return t == frame || !changed && elapsed < frame && t > frame;
    }

    @Override
    public void tick(Mob m, ServerPlayer last) {
        int id = BossCatalog.id(m), s = state(m), t = clock(m);
        Object action = get(m, "getAnimation");
        boolean changed = action != animation || s != previous || t < elapsed;
        long now = m.level().getGameTime();
        if (changed) parrySpent = false;
        if (now >= until || !BossBattle.active(m) || transition(m)) opportunity = null;
        switch (id) {
            case 12 -> {
                if (s == 7 && t >= 24 || reset(m)) emptied = false;
                if (s == 3 && crossed(t, 19, changed)) offer(m, Opening.FIST, 20);
            }
            case 13 -> {
                boolean lost = bool(m, "getIsHelmetless");
                if (lost && !helmetless && previous != -1 && BossBattle.active(m))
                    BossBattle.bonus(m, last, .30f, 0);
                helmetless = lost;
                if (uppercut(m) && changed) caught.clear();
                if (uppercut(m) && crossed(t, 27, changed)) offer(m, Opening.UPPERCUT, 18);
            }
            case 14 -> {
                if ((left(m, "COUNTER") || left(m, "SHIELD_BREAK_COUNTER"))
                        && !anim(m, "STRIKE")
                        && !anim(m, "SHIELD_BREAK_STRIKE")
                        && elapsed >= 37) offer(m, Opening.COUNTER, 18);
                if ((left(m, "STRIKE") || left(m, "SHIELD_BREAK_STRIKE"))
                        && now - lastHit > elapsed) offer(m, Opening.COUNTER, 18);
            }
            case 15 -> {
                if (left(m, "DEATHLASER_ANIMATION") && elapsed >= 120) offer(m, Opening.CANNON, 20);
            }
            case 16 -> {
                if (changed && anim(m, "LEVIATHAN_GRAB")) tongueAttached = false;
                if (get(m, "getTongue") instanceof Entity tongue && tongue.isVehicle())
                    tongueAttached = true;
                if (left(m, "LEVIATHAN_GRAB")
                        && !anim(m, "LEVIATHAN_GRAB_BITE")
                        && get(m, "getTongue") == null
                        && !tongueAttached
                        && elapsed > 25) offer(m, Opening.JAW, 20);
            }
            case 17 -> {
                if (s == 11 && (m.horizontalCollision || bool(m, "getCrash"))) crashed = true;
                if (s == 12 && previous == 11 && BossBattle.active(m))
                    BossBattle.bonus(m, null, crashed ? .6f : .4f, 0);
                if (s != 11) crashed = false;
                if (previous == 5 && s != 5 && elapsed >= 30) offer(m, Opening.TAIL_BASE, 18);
            }
            case 18 -> {
                if (s == 30 && m.onGround() && (previous != 30 || !jumped))
                    offer(m, Opening.GRAB, 24);
                jumped = m.onGround();
            }
            case 19 -> {
                if (previous == 19 && s != 19 && elapsed >= 10 && now - lastHit > elapsed)
                    offer(m, Opening.COUNTER, 18);
                if (s == 13 && changed) carried = false;
                if (s == 13 || s == 14)
                    carried |=
                            m.isVehicle()
                                    || get(m, "getAnchor") instanceof Entity chain
                                            && chain.isVehicle();
                if (previous == 14 && s != 14 && !carried && now - lastHit > elapsed)
                    offer(m, Opening.ANCHOR, 16);
            }
            case 21 -> {
                if (anim(m, "BONE_STORM_ATTACK") && crossed(t, 20, changed))
                    offer(m, Opening.STORM, 16);
            }
            case 22 -> {
                if (s == 4 && previous == 3) offer(m, Opening.SPIN, 40);
            }
            case 23 -> {
                if (anim(m, "CRAB_SMASH_THREE") && crossed(t, 56, changed))
                    offer(m, Opening.CLAW, 20);
                if (anim(m, "CRAB_BURROW") && crossed(t, 52, changed)) offer(m, Opening.BURROW, 20);
            }
            case 24 -> {
                if (anim(m, "CORAL_GOLEM_SMASH") && crossed(t, 2, changed))
                    offer(m, Opening.ELBOW, 18);
            }
            case 25 -> {
                if (s == 2 && crossed(t, 42, changed)) offer(m, Opening.FOOT, 20);
                if (s == 7 && crossed(t, 3, changed)) offer(m, Opening.CHEST, 18);
            }
            case 26 -> {
                if (s == 7 && crossed(t, 64, changed)) offer(m, Opening.SAW, 18);
            }
            case 27 -> {
                if ((s == 4 && crossed(t, 65, changed) || s == 7 && crossed(t, 5, changed))
                        && now != lastHit) offer(m, Opening.BACK, 20);
            }
            case 28 -> {
                if (s == 4 && changed) steleSpent = false;
            }
            case 29 -> {
                if (s == 3) carried = false;
                if (s == 4) carried |= m.isVehicle();
                if ((previous == 5 || previous == 6) && s == 0)
                    offer(
                            m,
                            carried || previous == 6 ? Opening.THROW : Opening.MISS,
                            carried || previous == 6 ? 18 : 20);
            }
            case 30 -> {
                if (s == 2 && crossed(t, 53, changed)) offer(m, Opening.SMALL_CLAW, 20);
            }
            case 31, 32, 33 -> {
                boolean breathing = bool(m, "isActuallyBreathingFire");
                if (breath && !breathing)
                    offer(
                            m,
                            id == 31 ? Opening.FIRE : id == 32 ? Opening.TIP : Opening.ARC,
                            id == 33 ? 20 : 24);
                breath = breathing;
                boolean attacking = bool(m, "isTackling");
                if (attacking) plunge = true;
                if (id == 31 && tackle && !attacking && now - lastHit > 5)
                    offer(m, Opening.PASS, 20);
                if (id == 33
                        && (anim(m, "ANIMATION_WINGBLAST")
                                        && ImpactTravel.wingOpening(elapsed, t, changed)
                                || plunge && m.onGround())) offer(m, Opening.WING_ROOT, 16);
                if (m.onGround()) plunge = false;
                tackle = attacking;
                if (!anim(m, "ANIMATION_FIRECHARGE")) iceShot = false;
            }
            case 34 -> {
                if (anim(m, "ANIMATION_STOMP") && crossed(t, 14, changed))
                    offer(m, Opening.LEG, 20);
            }
            case 35 -> {
                if (left(m, "ANIMATION_SCARE")
                        && elapsed >= 28
                        && num(m, "playerStatueCooldown") == 0) offer(m, Opening.SCARE, 18);
            }
            case 36 -> {
                if (breath && !bool(m, "isBreathing")) offer(m, Opening.BUBBLE, 18);
                jumped = bool(m, "isJumpingOutOfWater");
                breath = bool(m, "isBreathing");
            }
            case 37 -> {
                int count = num(m, "getHeadCount");
                if (heads > count && m.isOnFire() && BossBattle.active(m))
                    BossBattle.bonus(m, null, .35f, 0);
                heads = count;
            }
            case 38 -> {
                if (left(m, "ANIMATION_STING") && elapsed >= 12) offer(m, Opening.STINGER, 18);
            }
        }
        previous = s;
        animation = action;
        elapsed = t;
    }

    private int reward(Mob mob, ServerPlayer player, BossHuntParts.Contact c) {
        if (opportunity == null || mob.level().getGameTime() >= until) return 0;
        return switch (opportunity) {
            case FIST -> c.arm() ? 40 : 0;
            case UPPERCUT -> caught.contains(player.getUUID()) ? 0 : 44;
            case COUNTER -> c.flank() ? 60 : 0;
            case CANNON -> c.front() > .25 ? 52 : 0;
            case JAW -> c.head() || c.front() > .6 ? 45 : 0;
            case TAIL_BASE -> c.front() < -.4 ? 40 : 0;
            case GRAB ->
                    c.close() ? 52 + 6 * Math.min(5, Math.max(0, num(mob, "getRageMeter"))) : 0;
            case ANCHOR -> c.side() < -.3 ? 42 : 0;
            case HAND -> c.arm() ? 44 : 0;
            case STORM -> 25;
            case SPIN -> c.close() ? 35 : 0;
            case CLAW -> c.arm() ? 48 : 0;
            case BURROW -> c.front() < 0 || c.height() > .65 ? 35 : 0;
            case ELBOW -> c.arm() ? 34 : 0;
            case FOOT -> c.front() > 0 && c.height() < .5 ? 46 : 0;
            case CHEST -> c.chest() ? 32 : 0;
            case SAW -> Math.abs(c.side()) > .55 ? 48 : 0;
            case BACK -> c.front() < -.4 ? 50 : 0;
            case SPEAR -> c.close() && Math.abs(c.side()) > .35 ? 45 : 0;
            case MISS -> 45;
            case THROW -> c.flank() ? 32 : 0;
            case SMALL_CLAW -> c.side() > .3 ? 45 : 0;
            case FIRE -> c.head() ? 52 : 0;
            case PASS -> c.zone() == ROOT ? 38 : 0;
            case FREEZE -> c.zone() == HEAD ? 46 : 0;
            case TIP -> c.zone() == TIP ? 40 : 0;
            case ARC -> c.zone() == HEAD ? 48 : 0;
            case WING_ROOT -> c.zone() == ROOT ? 45 : 0;
            case LEG -> c.height() < .50 ? 36 : 0;
            case SCARE -> c.flank() ? 32 : 0;
            case BUBBLE -> c.zone() == HEAD ? 25 : 0;
            case DIVE -> c.zone() == NECK ? 38 : 0;
            case STINGER -> c.flank() ? 38 : 0;
        };
    }

    @Override
    public float hit(Mob m, ServerPlayer player, DamageSource source, float base) {
        if (source == null) return base;
        if (graze(m, source)) return 0;
        int id = BossCatalog.id(m);
        var c = BossHuntParts.read(m, player, source, struck(source));
        float scale =
                switch (id) {
                    case 30 -> state(m) == 5 && c.close() && c.flank() ? 1.5f : 1;
                    case 31, 32, 33 ->
                            switch (c.zone()) {
                                case HEAD, TIP -> 1;
                                case ROOT -> bool(m, "isFlying") || bool(m, "isHovering") ? 1 : .6f;
                                case WING, TAIL -> .6f;
                                default -> .8f;
                            };
                    case 37 -> c.zone() == HEAD ? 1.25f : .5f;
                    default -> 1;
                };
        if (id == 12 && emptied && c.chest()) {
            emptied = false;
            if (opportunity == Opening.FIST) opportunity = null;
            BossBattle.bonus(m, player, .2f, 0);
        } else {
            int extra = reward(m, player, c);
            if (extra > 0) {
                if ((opportunity == Opening.ANCHOR && source.getDirectEntity() == player)
                        || opportunity == Opening.FIRE
                        || opportunity == Opening.TIP
                        || opportunity == Opening.WING_ROOT && anim(m, "ANIMATION_WINGBLAST"))
                    ManualRewards.feat(m, player);
                extra = ManualCombat.withBonus(m, player, extra);
                opportunity = null;
                base = base * scale + (PoiseWeapon.battle(player) ? extra : extra * .5f);
                return base;
            }
        }
        return base * scale;
    }

    @Override
    public float parry(Mob m, ServerPlayer player) {
        int s = state(m), t = clock(m);
        if (parrySpent) return 0;
        int extra =
                switch (BossCatalog.id(m)) {
                    case 14 ->
                            bool(m, "getIsShieldBreak")
                                            && (anim(m, "COMBO1") && t >= 75
                                                    || anim(m, "COMBO2") && t >= 107)
                                    ? 30
                                    : 0;
                    case 18 -> s == 17 && t >= 15 ? 28 : 0;
                    case 20 ->
                            anim(m, "ANIMATION_ATTACK1") || anim(m, "ANIMATION_ATTACK2") ? 20 : 0;
                    case 22 -> s == 5 && t >= 29 || s == 6 && t >= 34 ? 24 : 0;
                    case 24 ->
                            anim(m, "CORAL_GOLEM_LEFT_SMASH") || anim(m, "CORAL_GOLEM_RIGHT_SMASH")
                                    ? 16
                                    : 0;
                    case 27 -> s == 4 && Math.abs(t - 36) <= 1 ? 20 : 0;
                    case 28 -> s == 5 && Math.abs(t - 37) <= 1 ? 20 : 0;
                    case 35 -> anim(m, "ANIMATION_HIT") ? 22 : 0;
                    case 38 -> anim(m, "ANIMATION_BITE") ? 20 : 0;
                    default -> 0;
                };
        if (extra > 0) parrySpent = true;
        return extra;
    }

    @Override
    public void land(Mob m) {
        if (bool(m, "isFlying")) BossHuntNative.stop(m, "setFlying");
        if (bool(m, "isHovering")) BossHuntNative.stop(m, "setHovering");
        if (bool(m, "isTackling")) BossHuntNative.stop(m, "setTackling");
        m.fallDistance = 0;
    }

    @Override
    public Entity part(Mob m, ServerPlayer player) {
        return BossHuntParts.best(m, player);
    }

    @Override
    public Vec3 point(Mob m, ServerPlayer player) {
        return BossHuntParts.point(m, player);
    }

    @Override
    public boolean canExecute(Mob m, ServerPlayer player, String weapon) {
        if (reset(m) || transition(m) || BossHuntNative.frozen(player)) return false;
        int id = BossCatalog.id(m);
        if (id == 16 && BossHuntNative.waterShield(m)) return false;
        if (id == 37 && num(m, "getHeadCount") > 1) {
            float projected =
                    (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE)
                            * ExecutionBeats.forWeapon(weapon).multiplier();
            return m.getHealth() > projected + 5;
        }
        return true;
    }

    @Override
    public void broken(Mob m, ServerPlayer breaker) {
        opportunity = null;
        emptied = false;
        ringDue = -1;
        if (BossCatalog.id(m) >= 31 && BossCatalog.id(m) <= 33) {
            land(m);
            BossHuntNative.stop(m, "setBreathingFire");
        }
    }

    @Override
    public void recover(Mob m) {
        opportunity = null;
        if (BossCatalog.id(m) == 35) BossHuntNative.resetScare(m);
    }

    @Override
    public int hint(Mob m) {
        int id = BossCatalog.id(m);
        if (id == 37 && num(m, "getHeadCount") > 1 && (m.getHealth() <= 10 || BossBattle.open(m)))
            return 4;
        if (transition(m) || reset(m)) return 5;
        if (id == 14 && counter(m) || id == 19 && state(m) == 19) return 2;
        if (id == 21 && shields(m) > 0) return 6;
        return opportunity != null || emptied ? 3 : 0;
    }

    @Override
    public int shields(Mob m) {
        return BossCatalog.id(m) == 21 ? Math.max(0, 4 - num(m, "getShieldDurability")) : 0;
    }

    @Override
    public int layers(Mob m) {
        return 4;
    }
}
