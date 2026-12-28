package com.advera.aif;

import static com.advera.aif.BossAccess.bool;
import static com.advera.aif.BossAccess.get;
import static com.advera.aif.BossAccess.num;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Optional Twilight Forest and Aether encounters. Native callbacks never manufacture weapon hits.
 */
public final class BossRealm implements BossAdapter {
    private int previousShield = -1, layers, lichKills;
    private boolean redCharge,
            stopped,
            charging,
            collided,
            trap,
            rampage,
            tired,
            tiredHit,
            summoning;
    private int counterUntil, tiredUntil, dazeUntil, dropUntil, minions, lastContact = -1000;
    private long summonWave;
    private Direction slide;
    private final Map<UUID, Integer> jumpers = new HashMap<>();
    final BossRealmAether sky = new BossRealmAether();
    private final BossRealmHydra hydra = new BossRealmHydra();

    private record Summon(UUID owner, long wave) {}

    private static final Map<Entity, Summon> SUMMONS = new WeakHashMap<>();
    private static final Map<DamageSource, UUID> BODY = new WeakHashMap<>();

    static BossRealm of(Mob m) {
        if (m == null || m.level().isClientSide()) return null;
        return BossBattle.adapter(m) instanceof BossRealm realm ? realm : null;
    }

    private static BossRealm watch(Mob m, ServerPlayer player) {
        if (m == null || m.level().isClientSide() || !m.isAlive()) return null;
        BossBattle.watch(m, player);
        return of(m);
    }

    private static final String TOMB = "aif:knight_tomb";

    /**
     * Keep the original encounter key even when native renumbering copies a nearby leader's home.
     */
    public static void rememberTomb(Mob knight, GlobalPos home) {
        if (knight.level().isClientSide()) return;
        var data = knight.getPersistentData();
        if (!data.contains(TOMB))
            data.putString(TOMB, home.dimension().location() + "@" + home.pos().asLong());
    }

    private static String tomb(Mob knight) {
        var data = knight.getPersistentData();
        if (!data.contains(TOMB) && get(knight, "getRestrictionPoint") instanceof GlobalPos home)
            rememberTomb(knight, home);
        return data.getString(TOMB);
    }

    /** Spawner restriction points are dimension-aware. Unbound summons cannot borrow a tomb. */
    public static List<Mob> knights(Mob knight) {
        String home = tomb(knight);
        List<Mob> group = new ArrayList<>();
        group.add(knight);
        if (!home.isEmpty() && get(knight, "getNearbyKnights") instanceof List<?> nearby) {
            for (Object entry : nearby) {
                if (entry instanceof Mob other
                        && other != knight
                        && other.isAlive()
                        && other.getType() == knight.getType()
                        && other.level() == knight.level()
                        && home.equals(tomb(other))) group.add(other);
            }
        }
        group.sort(Comparator.comparingInt(Entity::getId));
        return group;
    }

    public static boolean charging(Mob m) {
        return bool(m, "isChargingAtPlayer");
    }

    static boolean grounded(Mob m) {
        // A hover controller can clear onGround with zero vertical speed even at floor level.
        return m.onGround()
                || (m.getDeltaMovement().y <= .02
                        && m.level()
                                .getBlockCollisions(
                                        m, m.getBoundingBox().deflate(.04, 0, .04).move(0, -.15, 0))
                                .iterator()
                                .hasNext());
    }

    static double facing(Mob m, ServerPlayer p) {
        Vec3 towards = p.position().subtract(m.position()).multiply(1, 0, 1).normalize();
        return m.getLookAngle().multiply(1, 0, 1).normalize().dot(towards);
    }

    private static Object pattern(Mob m) {
        Object pattern = get(m, "getMovementPattern");
        return pattern != null ? pattern : get(m, "getMovementAI");
    }

    private static String movement(Mob m) {
        return String.valueOf(get(pattern(m), "getState"));
    }

    @Override
    public boolean active(Mob m) {
        if (BossCatalog.id(m) >= 9) return bool(m, "isBossFight");
        return m.getTarget() != null && m.getTarget().isAlive()
                || switch (BossCatalog.id(m)) {
                    case 1 -> bool(m, "isCharging") || bool(m, "isDazed");
                    case 2 -> m.isInvisible() || num(m, "getScepterTimeLeft") > 0;
                    case 3 -> bool(m, "isGroundAttackCharge") || bool(m, "isCharging");
                    case 5 -> charging(m);
                    case 6 -> bool(m, "isInTantrum") || num(m, "inTrapCounter") > 0;
                    case 7 -> bool(m, "isRampaging") || bool(m, "isTired") || m.isVehicle();
                    case 8 -> bool(m, "isBreathing");
                    default -> false;
                };
    }

    @Override
    public boolean reset(Mob m) {
        return switch (BossCatalog.id(m)) {
            case 2 -> bool(m, "isShadowClone");
            case 9, 11 -> !bool(m, "isBossFight");
            case 10 -> !bool(m, "isReady") || !bool(m, "isBossFight");
            default -> false;
        };
    }

    @Override
    public void tick(Mob m, ServerPlayer last) {
        switch (BossCatalog.id(m)) {
            case 1 -> {
                String state = movement(m);
                boolean red = "STUNLESS_CHARGE".equals(state);
                if ("DAZE".equals(state)) {
                    if (dazeUntil == 0) dazeUntil = m.tickCount + num(pattern(m), "stateCounter");
                } else dazeUntil = 0;
                if (redCharge && !red) counterUntil = m.tickCount + 20;
                if (!"DAZE".equals(state) && !"CHARGE".equals(state)) stopped = false;
                redCharge = red;
            }
            case 2 -> {
                int current = shields(m);
                if (previousShield > current && current == 0) BossBattle.bonus(m, last, 1, 0);
                previousShield = current;
            }
            case 3 -> {
                boolean runs = bool(m, "isCharging");
                if (!charging && runs) collided = false;
                if (charging && !runs && !collided) counterUntil = m.tickCount + 16;
                charging = runs;
                if (!jumpers.isEmpty())
                    jumpers.entrySet()
                            .removeIf(
                                    e -> {
                                        Entity actor =
                                                ((ServerLevel) m.level()).getEntity(e.getKey());
                                        if (!(actor instanceof ServerPlayer p) || !p.isAlive())
                                            return true;
                                        if (e.getValue() < 0 && p.onGround())
                                            e.setValue(m.tickCount + 20);
                                        return e.getValue() >= 0 && m.tickCount >= e.getValue();
                                    });
            }
            case 4 -> hydra.tick(m);
            case 6 -> {
                boolean held = num(m, "inTrapCounter") > 0;
                if (held && !trap) BossBattle.bonus(m, null, .6f, 0);
                trap = held;
            }
            case 7 -> {
                boolean resting = bool(m, "isTired");
                if (resting && !tired && rampage) {
                    tiredHit = false;
                    tiredUntil = m.tickCount + 100;
                    BossBattle.bonus(m, null, .55f, 0);
                }
                tired = resting;
                rampage = bool(m, "isRampaging");
            }
            case 8 -> {
                boolean summons = "SUMMON".equals(String.valueOf(get(m, "getCurrentPhase")));
                if (summons && !summoning) {
                    summonWave++;
                    minions = 0;
                }
                summoning = summons;
            }
            case 9 -> {
                Direction dir = get(m, "getMoveDirection") instanceof Direction d ? d : null;
                if (slide != null && dir == null) counterUntil = m.tickCount + 18;
                if (dir != null) counterUntil = 0;
                slide = dir;
            }
            case 10 -> sky.queen(m);
            case 11 -> sky.sun(m);
        }
    }

    @Override
    public float hit(Mob m, ServerPlayer p, DamageSource src, float base) {
        int id = BossCatalog.id(m);
        if (id == 11 || id == 2 && shields(m) > 0) return 0;
        if (src == null || p == null || base <= 0) return base;
        boolean direct = src.getDirectEntity() == p;
        int extra = 0;
        switch (id) {
            case 1 -> {
                if (m.getUUID().equals(BODY.get(src))) return base * .5f;
                if (m.tickCount < counterUntil) {
                    extra = 32;
                    counterUntil = 0;
                }
            }
            case 3 -> {
                if (jumpers.getOrDefault(p.getUUID(), -1) > m.tickCount
                        && Math.abs(facing(m, p)) < .76) {
                    extra = 42;
                    jumpers.clear();
                }
                if (m.tickCount < counterUntil && Math.abs(facing(m, p)) < .68) {
                    extra = Math.max(extra, 28);
                    counterUntil = 0;
                }
            }
            case 4 -> {
                return hydra.damage(src, base);
            }
            case 5 -> {
                if (!charging(m)) base *= .5f;
                if (m.tickCount < counterUntil) {
                    extra = 30;
                    counterUntil = 0;
                }
            }
            case 6 -> {
                if (bool(m, "isInTantrum")) base *= .25f;
                if (src.getDirectEntity() instanceof LargeFireball fire
                        && fire.getOwner() == p
                        && src.getEntity() == p) BossBattle.bonus(m, p, .2f, 0);
            }
            case 7 -> {
                if (tired && !tiredHit && direct && BossBattle.finisher()) {
                    tiredHit = true;
                    extra = 20;
                }
            }
            case 8 -> {
                if ("BEAM".equals(String.valueOf(get(m, "getCurrentPhase"))) && facing(m, p) < .45)
                    base *= 1.5f;
                if (m.tickCount < dropUntil) {
                    extra = 24;
                    dropUntil = 0;
                }
            }
            case 9 -> {
                // Only the tool branch of canDamageSlider can reach actuallyHurt with a direct
                // player.
                if (direct && !src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                    base *= 1.5f;
                    if (m.tickCount < counterUntil && get(m, "getMoveDirection") == null) {
                        extra = 45;
                        counterUntil = 0;
                    }
                }
            }
            case 10 -> extra = sky.queenHit(m, p, src);
        }
        if (extra > 0) {
            if (direct && (id == 1 || id == 10)) ManualRewards.feat(m, p);
            extra = ManualCombat.withBonus(m, p, extra);
            BossBattle.bonus(m, p, 0, extra);
        }
        return base;
    }

    @Override
    public float parry(Mob m, ServerPlayer p) {
        return switch (BossCatalog.id(m)) {
            case 1 -> {
                if (stopped) yield -1;
                if ("CHARGE".equals(movement(m)) && facing(m, p) > .25) {
                    stopped = true;
                    get(pattern(m), "doDaze");
                    BossBattle.bonus(m, p, .5f, 0);
                    yield -1;
                }
                yield 0;
            }
            case 2 -> shields(m) > 0 ? -1 : num(m, "getPhase") == 3 ? 18 : 0;
            case 5 -> charging(m) && bool(m, "isSwordKnight") ? 24 : 0;
            case 10 -> sky.thrust(m) ? 35 : 0;
            case 11 -> -1;
            default -> 0;
        };
    }

    @Override
    public boolean busy(Mob m) {
        if (m.isVehicle() || m.isPassenger()) return true;
        return switch (BossCatalog.id(m)) {
            case 1 -> "STUNLESS_CHARGE".equals(movement(m));
            case 2 -> m.isInvisible() || (shields(m) == 0 && num(m, "countMyClones") > 0);
            case 3 -> bool(m, "isGroundAttackCharge") || ForestMoves.planting(m);
            case 7 ->
                    bool(m, "isRampaging")
                            || tired
                                    && !m.onGround()
                                    && !m.isInWater()
                                    && !m.level()
                                            .getBlockCollisions(
                                                    m, m.getBoundingBox().move(0, -.15, 0))
                                            .iterator()
                                            .hasNext();
            case 8 ->
                    "BEAM".equals(String.valueOf(get(m, "getCurrentPhase")))
                            && num(m, "damageWhileBeaming") >= 25;
            case 9 ->
                    get(m, "getMoveDirection") instanceof Direction d
                            && d.getAxis() == Direction.Axis.Y;
            case 10 -> sky.airborne(m);
            default -> false;
        };
    }

    @Override
    public int nativeStun(Mob m) {
        return switch (BossCatalog.id(m)) {
            case 1 -> bool(m, "isDazed") ? Math.max(0, dazeUntil - m.tickCount) : 0;
            case 7 -> tired ? Math.max(0, tiredUntil - m.tickCount) : 0;
            default -> 0;
        };
    }

    @Override
    public int phase(Mob m) {
        // The last shield must not turn into a forced-transition debt.
        return BossCatalog.id(m) == 2 && num(m, "getPhase") == 3 ? 1 : 0;
    }

    @Override
    public int shields(Mob m) {
        if (BossCatalog.id(m) != 2) return 0;
        int count = Math.max(0, num(m, "getShieldStrength"));
        layers = Math.max(layers, count);
        return count;
    }

    @Override
    public int layers(Mob m) {
        shields(m);
        return Math.max(1, layers);
    }

    @Override
    public int hint(Mob m) {
        return switch (BossCatalog.id(m)) {
            case 2 -> shields(m) > 0 ? 6 : 0;
            case 10 -> sky.stance(m);
            case 11 -> BossBattle.open(m) ? 0 : 5;
            default -> 0;
        };
    }

    boolean headReady() {
        return hydra.ready();
    }

    @Override
    public void land(Mob m) {
        if (BossCatalog.id(m) == 4) hydra.lower(m);
        if (BossCatalog.id(m) == 11) sky.lower(m);
    }

    @Override
    public Entity part(Mob m, ServerPlayer p) {
        return BossCatalog.id(m) == 4 ? hydra.target(m, p) : null;
    }

    @Override
    public boolean canExecute(Mob m, ServerPlayer p, String weapon) {
        int id = BossCatalog.id(m);
        if (id >= 9 && (!BossRealmAether.room(m, p) || reset(m))) return false;
        if (id == 4) return hydra.target(m, p) != null;
        return id != 2 || shields(m) == 0 && !m.isInvisible();
    }

    @Override
    public boolean stagger(Mob m, int ticks) {
        sky.moves.interrupt();
        if (BossCatalog.id(m) == 4) {
            hydra.stagger(m, ticks);
            return true;
        }
        if (BossCatalog.id(m) == 10) sky.stopGuard();
        return false;
    }

    @Override
    public void broken(Mob m, ServerPlayer p) {
        sky.moves.interrupt();
        if (BossCatalog.id(m) == 4) hydra.open(m, p);
        if (BossCatalog.id(m) == 10) sky.stopGuard();
        if (m instanceof Sun sun) sun.aif$freeze(175, false);
    }

    @Override
    public void recover(Mob m) {
        sky.moves.interrupt();
        lichKills = 0;
        counterUntil = dropUntil = 0;
        jumpers.clear();
        if (BossCatalog.id(m) == 1
                && dazeUntil != 0
                && m.tickCount >= dazeUntil
                && "DAZE".equals(movement(m))) get(pattern(m), "forceCircle");
        hydra.release(m);
        if (m instanceof Sun sun) sky.recover(sun);
    }

    public static void nagaBlock(Mob m, ServerPlayer p) {
        if (!"DAZE".equals(movement(m))) return;
        var state = watch(m, p);
        if (state != null && !state.stopped) {
            state.stopped = true;
            BossBattle.bonus(m, p, .5f, 0);
        }
    }

    public static void segment(Entity part, DamageSource src, boolean before) {
        if (part.level().isClientSide()) return;
        if (!before) BODY.remove(src);
        else if (get(part, "getParent") instanceof Mob naga) BODY.put(src, naga.getUUID());
    }

    public static void shield(Mob m, DamageSource src, int before, int remaining) {
        if (bool(m, "isShadowClone")) return;
        var p = src.getEntity() instanceof ServerPlayer actor ? actor : null;
        var realm = watch(m, p);
        if (realm == null) return;
        realm.layers = Math.max(realm.layers, before);
        realm.previousShield = remaining;
        if (before > remaining
                && src.getDirectEntity()
                        instanceof net.minecraft.world.entity.projectile.Projectile shot
                && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                        .getKey(shot.getType())
                        .toString()
                        .equals("twilightforest:lich_bolt")) ManualRewards.feat(m, p);
        BossBattle.bonus(
                m, p, remaining == 0 ? 1f : (before - remaining) / (float) realm.layers, 0);
    }

    public static void quake(Mob m) {
        if (!bool(m, "isGroundAttackCharge")) return;
        var state = of(m);
        if (state == null) return;
        state.jumpers.clear();
        var pos = m.blockPosition();
        AABB box =
                new AABB(
                        pos.getX() - 7.5,
                        pos.getY(),
                        pos.getZ() - 7.5,
                        pos.getX() + 7.5,
                        pos.getY() + 3,
                        pos.getZ() + 7.5);
        for (var p : m.level().getEntitiesOfClass(ServerPlayer.class, box))
            if (!p.onGround() && !p.isSpectator() && !p.isFallFlying() && !p.getAbilities().flying)
                state.jumpers.put(p.getUUID(), -1);
    }

    public static void thrown(Mob m) {
        var r = of(m);
        if (r != null) r.counterUntil = m.tickCount + 18;
    }

    public static void contact(Mob m, ServerPlayer player) {
        if (BossCatalog.id(m) != 3 && BossCatalog.id(m) != 8) return;
        var r = of(m);
        if (r == null) return;
        r.lastContact = m.tickCount;
        if (bool(m, "isCharging")) r.collided = true;
    }

    public static void drop(Mob m) {
        var r = of(m);
        if (r != null && m.tickCount - r.lastContact > 14) r.dropUntil = m.tickCount + 16;
    }

    public static void summon(Mob m, Entity entity) {
        var r = of(m);
        if (r != null) SUMMONS.put(entity, new Summon(m.getUUID(), r.summonWave));
    }

    public static void minion(Mob m, ServerPlayer player) {
        if (!(m.level() instanceof ServerLevel level)) return;
        Summon summon = SUMMONS.remove(m);
        if (summon != null && level.getEntity(summon.owner()) instanceof Mob queen) {
            var r = of(queen);
            if (r != null && r.summonWave == summon.wave() && r.minions < 6) {
                r.minions++;
                BossBattle.bonus(queen, player, 0, 8);
            }
        } else if (BuiltInRegistries.ENTITY_TYPE
                        .getKey(m.getType())
                        .toString()
                        .equals("twilightforest:lich_minion")
                && get(m, "master") instanceof Mob owner
                && owner.isAlive()) {
            var r = of(owner);
            if (r != null && r.lichKills < 3 && r.shields(owner) == 0) {
                r.lichKills++;
                BossBattle.bonus(owner, player, 0, 12);
            }
        }
    }

    public interface Head {
        void aif$hold(boolean held);

        void aif$stagger(int time);

        float aif$openness();
    }

    public static boolean liveHead(Object head) {
        return BossRealmHydra.alive(head);
    }

    public static void hydra(
            Mob m, Entity part, DamageSource source, boolean before, boolean applied) {
        var state = of(m);
        if (state == null && before && source.getEntity() instanceof ServerPlayer p)
            state = watch(m, p);
        if (state != null) state.hydra.track(m, part, source, before, applied);
    }

    public interface Sun {
        void aif$bind(Shot gun);

        void aif$fire(boolean ice);

        void aif$freeze(int ticks, boolean first);
    }

    public interface Shot {
        void aif$shoot(boolean ice);
    }

    public interface Crystal {
        boolean aif$consume(Object round, ServerPlayer actor);
    }

    public static Object firing(Mob m) {
        var r = of(m);
        return r != null && m instanceof Sun && bool(m, "isBossFight") ? r.sky.round : null;
    }

    public static void reflect(Mob m, DamageSource src, Crystal crystal) {
        if (!(src.getEntity() instanceof ServerPlayer p) || !bool(m, "isBossFight")) return;
        var r = watch(m, p);
        if (r != null) r.sky.reflect(m, p, crystal);
    }

    public static boolean immune(Mob m, DamageSource src) {
        return !src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && !(BossBattle.open(m)
                        || (BossBattle.striking(m)
                                && src.getDirectEntity() instanceof ServerPlayer p
                                && BossBattle.performer(m) == p));
    }

    public static boolean guard(Mob m, DamageSource src) {
        var r = of(m);
        return r != null && r.sky.intercept(m, src);
    }

    public static boolean preparing(Mob m) {
        var r = of(m);
        return r != null && r.sky.holding(m);
    }

    public static void lunge(Mob m) {
        if (BossCatalog.id(m) != 10) return;
        var r = of(m);
        if (r != null) r.sky.lunge = m.tickCount + 3;
    }
}
