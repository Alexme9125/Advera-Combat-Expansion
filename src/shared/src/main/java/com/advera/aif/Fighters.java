package com.advera.aif;

import com.google.gson.Gson;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import org.slf4j.Logger;
import yesman.epicfight.api.animation.AnimationManager.AnimationAccessor;
import yesman.epicfight.api.animation.AnimationManager.AnimationRegistryEvent;
import yesman.epicfight.api.animation.types.StaticAnimation;
import yesman.epicfight.api.asset.AssetAccessor;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.gameasset.Armatures;

/**
 * Read a fixed, versioned catalog on both sides, even when an optional owner is absent. The
 * animation order is a network contract. Entity registrations alone are conditional.
 */
public final class Fighters {
    static final Logger LOG = LogUtils.getLogger();
    private static final Map<ResourceLocation, Spec> ALL = new LinkedHashMap<>();

    public static final class Spec {
        public String id, mode, rig, signal, nativeMelee;
        public int[] versions, states;
        public String[] goals;
        public double speed, reach;
        public int cooldown;
        public float impact;
        public List<Move> moves;
        public Move variant;
        transient String namespace;

        Move alternative() {
            return variant != null ? variant : moves.get(1);
        }

        List<Move> attacks() {
            return variant == null ? moves : List.of(moves.get(0), variant);
        }

        boolean bridged() {
            return "native".equals(mode);
        }

        boolean ranged() {
            return "ranged".equals(mode);
        }

        String key() {
            return namespace + ":" + id;
        }

        AssetAccessor<? extends Armature> armature() {
            return switch (rig) {
                case "biped" -> Armatures.BIPED;
                case "spider" -> Armatures.SPIDER;
                case "golem" -> Armatures.IRON_GOLEM;
                case "hoglin" -> Armatures.HOGLIN;
                case "ravager" -> Armatures.RAVAGER;
                case "vex" -> Armatures.VEX;
                default -> throw new IllegalStateException("Unknown combat rig " + rig);
            };
        }
    }

    public static final class Move {
        public String name;
        public String secondary;
        public boolean projectile, warning;
        public MobMotion.Style style;
        public int[] repeats;
        public int windup, active, recovery;
        public float yaw, pitch, roll, lunge;
        public Map<String, float[]> bones;
        public String[] animation;
        public int[] states;
        transient AnimationAccessor<? extends StaticAnimation> clip;
        transient AnimationAccessor<? extends StaticAnimation> prepare;

        public int duration() {
            return windup + active + recovery;
        }
    }

    static void load(int version) {
        Gson gson = new Gson();
        for (String namespace : List.of("twilightforest", "aether", "cataclysm", "iceandfire")) {
            String path = "/aif_mobs/" + namespace + ".json";
            try (var reader =
                    new InputStreamReader(
                            Objects.requireNonNull(Fighters.class.getResourceAsStream(path), path),
                            StandardCharsets.UTF_8)) {
                for (Spec spec : gson.fromJson(reader, Spec[].class)) {
                    if (!contains(spec.versions, version)) continue;
                    spec.namespace = namespace;
                    ResourceLocation id = ResourceLocation.parse(spec.key());
                    if (spec.moves.isEmpty() || ALL.put(id, spec) != null)
                        throw new IllegalArgumentException("Invalid fighter " + id);
                    if ("melee".equals(spec.mode)
                            && spec.moves.size() + (spec.variant == null ? 0 : 1) != 2)
                        throw new IllegalArgumentException("Expected two attack choices for " + id);
                    if (spec.variant != null
                            && (!"melee".equals(spec.mode)
                                    || spec.variant.style == null
                                    || spec.variant.duration() > spec.cooldown
                                    || !spec.moves
                                            .get(0)
                                            .bones
                                            .keySet()
                                            .containsAll(spec.variant.bones.keySet())))
                        throw new IllegalArgumentException("Invalid variant " + id);
                    for (Move move : spec.moves) {
                        Objects.requireNonNull(move.style, move.name);
                        if (move.repeats != null) {
                            int last = move.windup;
                            for (int repeat : move.repeats) {
                                if (!spec.bridged() || repeat <= last || repeat >= move.duration())
                                    throw new IllegalArgumentException("Invalid beat " + move.name);
                                last = repeat;
                            }
                        }
                    }
                }
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
        }
    }

    static boolean contains(int[] values, int wanted) {
        if (values != null) for (int v : values) if (v == wanted) return true;
        return false;
    }

    static void animations(AnimationRegistryEvent event) {
        event.newBuilder(
                "aif",
                builder -> {
                    Recoil.register(builder);
                    ExecutionMotions.register(builder);
                    ManualMotions.register(builder);
                    for (Spec spec : ALL.values()) {
                        for (Move move : spec.moves) {
                            String path =
                                    "battle/" + spec.namespace + "/" + spec.id + "/" + move.name;
                            if (spec.bridged()) {
                                move.clip =
                                        builder.<BattleClips.Echo>nextAccessor(
                                                path,
                                                a -> new BattleClips.Echo(a, spec, move, false));
                            } else
                                move.clip =
                                        builder.<BattleClips.Strike>nextAccessor(
                                                path, a -> new BattleClips.Strike(a, spec, move));
                        }
                    }
                    // Appending these keeps the base clip IDs and their registration order stable.
                    for (Spec spec : ALL.values()) {
                        String path = "battle/" + spec.namespace + "/" + spec.id + "/";
                        for (Move move : spec.moves) {
                            if (move.warning)
                                move.prepare =
                                        builder.<BattleClips.Echo>nextAccessor(
                                                path + move.name + "_ready",
                                                a -> new BattleClips.Echo(a, spec, move, true));
                        }
                        if (spec.variant != null)
                            spec.variant.clip =
                                    builder.<BattleClips.Strike>nextAccessor(
                                            path + spec.variant.name,
                                            a -> new BattleClips.Strike(a, spec, spec.variant));
                    }
                    LOG.info(
                            "[aif] {} combat profiles, {} moves, {} melee variants",
                            ALL.size(),
                            ALL.values().stream().mapToInt(s -> s.moves.size()).sum(),
                            ALL.values().stream().filter(s -> s.variant != null).count());
                });
    }

    @SuppressWarnings("unchecked")
    static void installed(BiConsumer<EntityType<? extends LivingEntity>, Spec> register) {
        ALL.forEach(
                (id, spec) ->
                        BuiltInRegistries.ENTITY_TYPE
                                .getOptional(id)
                                .ifPresent(
                                        type ->
                                                register.accept(
                                                        (EntityType<? extends LivingEntity>) type,
                                                        spec)));
    }

    public static boolean managed(EntityType<?> type) {
        return ALL.containsKey(BuiltInRegistries.ENTITY_TYPE.getKey(type));
    }

    static void bind(BiConsumer<EntityType<? extends LivingEntity>, Spec> register) {
        List<String> ids = new ArrayList<>();
        installed(
                (type, spec) -> {
                    register.accept(type, spec);
                    ids.add(spec.key());
                });
        LOG.info("[aif] {} installed fighters {}", ids.size(), ids);
    }
}
