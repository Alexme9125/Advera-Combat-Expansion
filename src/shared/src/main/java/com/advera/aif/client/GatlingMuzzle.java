package com.advera.aif.client;

import com.advera.aif.CatSkill;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Attach the near end of the existing Cataclysm bolt to the rendered gun. Client only. */
public final class GatlingMuzzle {
    private GatlingMuzzle() {}

    private static final boolean AUDIT = Boolean.getBoolean("aif.audit");
    // The native bolt is one block long, centred 2.5 model pixels above its entity.
    private static final double CENTRE = 2.5 / 16;

    private record Barrel(Vec3 point, double time) {}

    private static final Map<Player, Barrel> GUNS = new WeakHashMap<>();
    private static final Map<Projectile, Shot> SHOTS = new WeakHashMap<>();

    private static final class Shot {
        final Vec3 origin;
        Vec3 muzzle;

        Shot(Projectile bolt) {
            origin = bolt.position().add(0, CENTRE, 0);
        }
    }

    /**
     * Called at entity join, before the projectile has moved. Only the player weapon is corrected.
     */
    public static void spawn(Projectile bolt) {
        if (!(bolt.getOwner() instanceof Player shooter) || bolt.distanceToSqr(shooter) > 9) return;
        if (CatSkill.of(shooter.getMainHandItem()) != CatSkill.LASER_GATLING
                && CatSkill.of(shooter.getOffhandItem()) != CatSkill.LASER_GATLING) return;
        SHOTS.put(bolt, new Shot(bolt));
        if (AUDIT)
            LogUtils.getLogger()
                    .info(
                            "[AIF_MUZZLE] shot={} owner={} at={}",
                            bolt.getId(),
                            shooter.getId(),
                            bolt.position());
    }

    static Vec3 tip(Matrix4f local, ItemStack item, float partial) {
        // The item renderer flips Y and Z after the display transform. The rotating barrel
        // is centred 18 pixels below the pivot. Its housing moves back up to two pixels.
        var viewer = Minecraft.getInstance().player;
        float age =
                viewer != null && BladeCanvas.barrelTurning(item) ? viewer.tickCount + partial : 0;
        // Start at the bore, one pixel inside the outer shroud, not in front of the rim.
        float front = (15f - Mth.cos(2 * age)) / 16;
        Vector3f v = local.transformPosition(0, -18f / 16, front, new Vector3f());
        return new Vec3(v.x, v.y, v.z);
    }

    static void capture(Player shooter, Vec3 local, float partial) {
        if (local.lengthSqr() < 16)
            GUNS.put(
                    shooter,
                    new Barrel(
                            shooter.getPosition(partial).add(local),
                            shooter.tickCount + (double) partial));
    }

    /**
     * False suppresses only an unanchored birth frame if the projectile was drawn before the gun.
     */
    public static boolean place(Projectile bolt, float partial, PoseStack pose) {
        Shot shot = SHOTS.get(bolt);
        if (shot == null || !(bolt.getOwner() instanceof Player shooter)) return true;
        var mc = Minecraft.getInstance();
        if (shooter == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson())
            return true;
        Vec3 here = bolt.getPosition(partial);
        Vec3 centre = here.add(0, CENTRE, 0);
        Vec3 travel = centre.subtract(shot.origin);
        double d = travel.length();
        if (GatlingPath.tail(d) >= GatlingPath.JOIN) {
            SHOTS.remove(bolt);
            return true;
        }
        // Follow recoil only while the tail is still in the barrel. Already airborne
        // bolts keep their own world-space launch point if the player turns or strafes.
        if (d <= GatlingPath.HALF || shot.muzzle == null) {
            Barrel sample = GUNS.get(shooter);
            if (sample != null
                    && shooter.tickCount + partial - sample.time < 1.5
                    && sample.point.distanceToSqr(shot.origin) < 9) {
                if (shot.muzzle == null && AUDIT)
                    LogUtils.getLogger()
                            .info(
                                    "[AIF_MUZZLE] attach={} origin={} muzzle={} d={}",
                                    bolt.getId(),
                                    shot.origin,
                                    sample.point,
                                    d);
                shot.muzzle = sample.point;
            }
        }
        if (shot.muzzle == null) return bolt.tickCount > 2;
        float yaw = Mth.rotLerp(partial, bolt.yRotO, bolt.getYRot());
        float pitch = Mth.lerp(partial, bolt.xRotO, bolt.getXRot());
        Vec3 model = Vec3.directionFromRotation(-pitch, yaw);
        Vec3 axis = d > 1e-5 ? travel.scale(1 / d) : bolt.getDeltaMovement().normalize();
        if (axis.lengthSqr() < .5) axis = model.scale(-1);
        // Remap both endpoints. Clipping just the centre would still leave half a
        // projectile protruding behind the muzzle on the first several frames.
        Vec3 back = endpoint(shot, axis, GatlingPath.tail(d));
        Vec3 front = endpoint(shot, axis, d + GatlingPath.HALF);
        Vec3 line = front.subtract(back);
        double length = line.length();
        if (!(length > .001)) return false;
        Vec3 target = line.scale((line.dot(model) < 0 ? -1 : 1) / length);
        Vec3 offset = back.lerp(front, .5).subtract(here);
        pose.translate(offset.x, offset.y, offset.z);
        // Shorten the sprite along its own axis only. The luminous core keeps its full width.
        Quaternionf basis =
                new Quaternionf().rotationYXZ(-yaw * Mth.DEG_TO_RAD, -pitch * Mth.DEG_TO_RAD, 0);
        pose.mulPose(
                new Quaternionf().rotationTo(model.toVector3f(), target.toVector3f()).mul(basis));
        pose.scale(1, 1, (float) length);
        pose.mulPose(basis.conjugate());
        pose.translate(0, -CENTRE, 0);
        return true;
    }

    private static Vec3 endpoint(Shot shot, Vec3 axis, double distance) {
        return shot.origin
                .lerp(shot.muzzle, GatlingPath.weight(distance))
                .add(axis.scale(distance));
    }
}
