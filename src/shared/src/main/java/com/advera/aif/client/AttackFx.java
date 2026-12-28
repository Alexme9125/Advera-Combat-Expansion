package com.advera.aif.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Ribbon geometry in world units. Subtract the entity origin in doubles before transforming. */
final class AttackFx {
    private static final Vec3 UP = new Vec3(0, 1, 0), SIDE = new Vec3(1, 0, 0);
    private final Vec3 origin, eye;
    private final Matrix4f basis;
    private final MultiBufferSource buffers;
    private final boolean simple;
    private final double gain;
    private BladeTrail.Ink ink;
    private int budget;

    AttackFx(
            Vec3 origin, double x, double y, double z, PoseStack stack, MultiBufferSource buffers) {
        this.origin = origin;
        this.buffers = buffers;
        basis = new Matrix4f(stack.last().pose()).translate((float) x, (float) y, (float) z);
        Vector3f v = new Matrix4f(basis).invert().transformPosition(0, 0, 0, new Vector3f());
        eye = new Vec3(v.x, v.y, v.z);
        var setting = Minecraft.getInstance().options.particles().get();
        double distance = eye.length();
        simple = setting != ParticleStatus.ALL || distance > 26;
        budget = setting == ParticleStatus.MINIMAL ? 210 : simple ? 390 : 970;
        gain =
                (!v.isFinite() ? 0 : Math.min(1, (96 - distance) / 22))
                        * (setting == ParticleStatus.MINIMAL ? .76 : 1);
    }

    Vec3 origin() {
        return origin;
    }

    Vec3 fromView(Vector3f point) {
        var local = new Matrix4f(basis).invert().transformPosition(point, new Vector3f());
        return origin.add(local.x, local.y, local.z);
    }

    boolean drawn() {
        return ink != null;
    }

    private void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb, double start, double end) {
        if (budget <= 0 || gain <= 0 || Math.max(start, end) < .004) return;
        if (ink == null)
            ink =
                    new BladeTrail.Ink(
                            new BladeCanvas(buffers.getBuffer(BladeCanvas.LIGHT), basis),
                            eye,
                            gain);
        budget--;
        ink.quad(a, b, c, d, rgb, start, rgb, start, rgb, end, rgb, end);
    }

    private static Vec3 cross(Vec3 dir) {
        return dir.cross(Math.abs(dir.y) > .91 ? SIDE : UP).normalize();
    }

    private void stroke(Vec3 a, Vec3 b, double radius, int color, double alpha) {
        if (budget <= 0 || radius <= 0 || alpha <= .003) return;
        Vec3 axis = b.subtract(a);
        if (axis.lengthSqr() < 1e-10) return;
        Vec3 normal = axis.cross(eye.subtract(a)).normalize();
        if (normal.lengthSqr() < .1) normal = cross(axis.normalize());
        Vec3 side = normal.scale(radius * .5);
        Vec3 left = a.subtract(side), right = b.subtract(side), l = a.add(side), r = b.add(side);
        quad(left, right, r, l, color, alpha, alpha);
        if (simple || alpha < .11) return;
        Vec3 glow = side.scale(2.65);
        quad(l, r, b.add(glow), a.add(glow), color, alpha * .41, 0);
        quad(left, right, b.subtract(glow), a.subtract(glow), color, alpha * .41, 0);
    }

    void ribbon(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int tint, float alpha) {
        quad(
                a.subtract(origin),
                b.subtract(origin),
                c.subtract(origin),
                d.subtract(origin),
                tint,
                alpha,
                0);
    }

    void line(Vec3 a, Vec3 b, float width, int rgb, float alpha) {
        stroke(a.subtract(origin), b.subtract(origin), width, rgb, alpha);
    }

    void arc(
            Vec3 center,
            Vec3 axisA,
            Vec3 axisB,
            double fromDeg,
            double toDeg,
            float width,
            int rgb,
            float alpha) {
        if (budget <= 0 || width <= 0 || alpha <= .003 || fromDeg == toDeg) return;
        double begin = Math.toRadians(fromDeg);
        int pieces =
                Math.max(
                        2,
                        Math.min(
                                simple ? 24 : 52,
                                (int) Math.ceil(Math.abs(toDeg - fromDeg) / (simple ? 16 : 8))));
        Vec3 offset = center.subtract(origin), prev = null;
        double span = Math.toRadians(toDeg - fromDeg);
        for (int i = 0; i <= pieces && budget > 0; i++) {
            double a = begin + span * i / pieces;
            Vec3 point = offset.add(axisA.scale(Math.cos(a))).add(axisB.scale(Math.sin(a)));
            if (prev != null) stroke(prev, point, width, rgb, alpha);
            prev = point;
        }
    }

    void ring(Vec3 center, Vec3 normal, double radius, float width, int rgb, float alpha) {
        if (radius <= 0 || alpha <= .003) return;
        Vec3 n = normal.normalize();
        if (n.lengthSqr() < .1) n = UP;
        Vec3 a = cross(n);
        arc(center, a.scale(radius), n.cross(a).scale(radius), 0, 360, width, rgb, alpha);
    }

    void glow(Vec3 point, float radius, int rgb, float alpha) {
        if (radius <= 0 || budget <= 0 || alpha <= .003) return;
        Vec3 center = point.subtract(origin), delta = eye.subtract(center);
        double dist = delta.length();
        if (dist < .18) return;
        double fade = Math.min(1, (dist - .18) / Math.max(.25, radius * 2));
        Vec3 n = delta.normalize(), u = cross(n), v = n.cross(u);
        int count = simple ? 7 : 12;
        Vec3 prev = u.scale(radius);
        for (int i = 1; i <= count && budget > 0; i++) {
            double angle = i * Math.PI * 2 / count;
            Vec3 next = u.scale(radius * Math.cos(angle)).add(v.scale(radius * Math.sin(angle)));
            Vec3 a = center.add(prev), b = center.add(next);
            quad(a, b, center, center, rgb, 0, alpha * fade * .84);
            if (!simple)
                quad(
                        center.add(prev.scale(.35)),
                        center.add(next.scale(.35)),
                        center,
                        center,
                        0xfff7eb,
                        0,
                        alpha * fade * .73);
            prev = next;
        }
    }
}
