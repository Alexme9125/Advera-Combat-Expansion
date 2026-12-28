package com.advera.aif.client;

import com.advera.aif.BossAccess;
import com.advera.aif.DragonMoves;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Sample the optional Tabula rig after this frame's native and supplemental bone transforms. */
final class DragonSockets {
    private static final Map<Mob, Sample> FRAME = new WeakHashMap<>();
    private static final boolean AUDIT = Boolean.getBoolean("aif.audit");

    private record Sample(int key, Vector3f point) {}

    private record Path(Object[] bones, Method transform, float z) {
        static Path bind(Object model, String joint, boolean tail)
                throws ReflectiveOperationException {
            Object part = model.getClass().getMethod("getCube", String.class).invoke(model, joint);
            if (part == null) return null;
            var chain = new ArrayList<>();
            for (Object p = part;
                    p != null && chain.size() < 22;
                    p = BossAccess.get(p, "getParent")) chain.add(p);
            if (chain.size() < 3 || chain.size() >= 22) return null;
            Collections.reverse(chain);
            float z = tail ? 0 : -5;
            if (BossAccess.get(part, "cubeList") instanceof Iterable<?> cubes) {
                for (Object box : cubes) {
                    var end = BossAccess.get(box, tail ? "posZ2" : "posZ1");
                    if (end instanceof Number n)
                        z = tail ? Math.max(z, n.floatValue()) : Math.min(z, n.floatValue());
                }
            }
            var transform = part.getClass().getMethod("translateAndRotate", PoseStack.class);
            var path = new Path(chain.toArray(), transform, z / 16);
            if (AUDIT)
                LogUtils.getLogger()
                        .info("[AIF_SOCKETS] joint={} depth={} z={}", joint, path.bones.length, z);
            return path;
        }

        Vector3f point(PoseStack stack, float scale) throws ReflectiveOperationException {
            stack.pushPose();
            try {
                for (Object bone : bones) transform.invoke(bone, stack);
                return stack.last().pose().transformPosition(0, 0, z * scale, new Vector3f());
            } finally {
                stack.popPose();
            }
        }
    }

    private Path head, jaw, tail;
    private boolean active;

    DragonSockets(Object model) {
        try {
            head = Path.bind(model, "Head", false);
            jaw = Path.bind(model, "Jaw", false);
            tail = Path.bind(model, "Tail4", true);
            active = true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // An alternative resource model can still use the multipart or breath coordinates.
        }
    }

    void sample(Mob m, int key, PoseStack stack) {
        if (!active) return;
        Vector3f point = null;
        try {
            if (key == DragonMoves.TAIL) {
                if (tail != null) point = tail.point(stack, 1);
            } else if (head != null && jaw != null) {
                // Project both lips a little past the snout so the charge remains visible
                // when the model opens its mouth and rolls the head back.
                point = head.point(stack, 1.26f).lerp(jaw.point(stack, 1.19f), .48f);
            }
            if (point != null && point.isFinite()) FRAME.put(m, new Sample(key, point));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            active = false;
        }
    }

    static Vec3 take(Mob m, int key, AttackFx fx, Vec3 fallback) {
        var sample = FRAME.remove(m);
        if (sample == null || sample.key != key) return fallback;
        Vec3 result = fx.fromView(sample.point);
        double distance = result.distanceToSqr(fx.origin());
        return distance > .5 && distance < 4096 ? result : fallback;
    }
}
