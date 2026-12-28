package com.advera.aif.client;

import com.advera.aif.client.BladeTrail.Ink;
import com.advera.aif.client.BladeTrail.Ray;
import net.minecraft.client.ParticleStatus;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

/**
 * Small weapon-bound accents for native skills. Ground effects and projectiles stay with Cataclysm.
 */
enum CatLight {
    EMBER(0xfff4ac, 0xffa326, 0xd43112, .28, 1.86, 3.6),
    REAPER(0xfff4cd, 0xbd9bff, 0x54278e, .72, 1.61, 3.7),
    ANVIL(0xffefbb, 0xff8e26, 0xbc2514, .68, 1.38, 2.8),
    RIFT(0xf7cdff, 0xb277ff, 0x5408df, .68, 1.38, 2.8),
    RUIN(0xffffdc, 0xe4b960, 0x8053b1, .56, 1.11, 3.0),
    PYRE(0xfff4be, 0xffa135, 0xd0220a, .56, 1.11, 3.2),
    GUARD(0xf9e5ff, 0xba75ff, 0x5405cf, .03, .43, 1.7),
    BRAND(0xffecb4, 0xff921d, 0xac2c15, .04, .44, 2.5),
    VORTEX(0xffefff, 0x9066ff, 0x4120cb, .02, .42, 2.2),
    TENDRIL(0xc8ffff, 0x9774ff, 0x4735a1, .06, .42, 1.9),
    DUNE(0xfff4bc, 0xffbe49, 0xb06634, .61, 1.42, 2.6),
    SAW(0xffecd0, 0xfb6928, 0xee2721, .22, .88, 1.4),
    THUNDER(0xe4ffff, 0x7adeff, 0x2763c5, .71, 1.38, 2.7),
    BOLT(0xf4ffff, 0x77f4ec, 0x367eeb, .68, 1.53, 2.5),
    WAVE(0xe3ffff, 0x62dfed, 0x1e75b0, .47, 1.21, 2.5),
    CORAL(0xffffdf, 0x66dfd0, 0x2673a7, .66, 1.33, 1.9),
    CORE(0xefceff, 0xa255ff, 0x4e24b9, .02, .34, 1.5),
    HEX(0xf2f0ff, 0xb057eb, 0x613797, .06, .36, 1.2),
    SAND(0xffedd2, 0xffbf65, 0xad6b31, .07, .38, 1.5),
    BEAM(0xffeee1, 0xf94736, 0x921922, .41, .69, .9),
    WITHER(0xfffdce, 0xbbd76e, 0x506a36, .4, .73, 1.3),
    VOID(0xffddff, 0xab57ef, 0x7e22d5, .4, .73, 1.3),
    SURF(0xd6ffff, 0x4ebcf3, 0x183ca4, -.17, .34, 1.7),
    FLARE(0xffefaf, 0xff8b23, 0xbe2d15, -.17, .34, 1.8);
    final int hot, bright, dark;
    final float start, end;
    final double life;

    CatLight(int hot, int bright, int dark, double start, double end, double life) {
        this.hot = hot;
        this.bright = bright;
        this.dark = dark;
        this.start = (float) start;
        this.end = (float) end;
        this.life = life;
    }

    static CatLight forHand(CatPoseState state, InteractionHand hand) {
        if (state.hand() != hand
                && !state.weapon().equals("the_annihilator")
                && !state.weapon().equals("the_immolator")) return null;
        return switch (state.weapon()) {
            case "the_incinerator" -> EMBER;
            case "soul_render" -> REAPER;
            case "void_forge" -> RIFT;
            case "infernal_forge" -> ANVIL;
            case "the_annihilator" -> RUIN;
            case "the_immolator" -> PYRE;
            case "gauntlet_of_guard" -> GUARD;
            case "gauntlet_of_bulwark" -> BRAND;
            case "gauntlet_of_maelstrom" -> VORTEX;
            case "tidal_claws" -> TENDRIL;
            case "ancient_spear" -> DUNE;
            case "meat_shredder" -> SAW;
            case "brontes" -> THUNDER;
            case "astrape" -> BOLT;
            case "ceraunus" -> WAVE;
            case "coral_spear", "coral_bardiche" -> CORAL;
            case "void_core" -> CORE;
            case "cursed_bow" -> HEX;
            case "wrath_of_the_desert" -> SAND;
            case "laser_gatling" -> BEAM;
            case "wither_assault_shoulder_weapon" -> WITHER;
            case "void_assault_shoulder_weapon" -> VOID;
            case "azure_sea_shield" -> state.releasing() ? SURF : null;
            case "bulwark_of_the_flame" -> state.releasing() ? FLARE : null;
            default -> null;
        };
    }

    private static Vec3 radial(Vec3 x, Vec3 y, double angle) {
        return x.scale(Math.cos(angle)).add(y.scale(Math.sin(angle)));
    }

    void emit(Ink draw, Ray ray, CatPoseState state, ParticleStatus detail, InteractionHand hand) {
        if (detail == ParticleStatus.MINIMAL) return;
        boolean dense = detail == ParticleStatus.ALL;
        boolean release = state.releasing();
        double t = state.ticks();
        double amount = release ? 1 - state.progress() : state.progress();
        Vec3 forward = ray.tip().subtract(ray.root()).normalize();
        Vec3 x =
                forward.cross(Math.abs(forward.y) > .96 ? new Vec3(1, 0, 0) : PoiseImpact.UP)
                        .normalize();
        Vec3 y = forward.cross(x);
        double flip = hand == InteractionHand.MAIN_HAND ? 1 : -1;
        double orbit = t * flip * .41;
        Vec3 center = ray.at(.87);
        switch (this) {
            case GUARD, VORTEX, CORE, TENDRIL, REAPER -> {
                // Helices draw inward while gathering, then peel away on a confirmed release.
                int count = state.alternate() ? 3 : 2;
                double radius = (this == REAPER ? .18 : .13) + amount * .15;
                int pieces = dense ? 12 : 6;
                for (int i = 0; i < count; i++) {
                    Vec3 last = null;
                    for (int j = 0; j <= pieces; j++) {
                        double s = j / (double) pieces;
                        double angle =
                                orbit + Math.PI * 2 * i / count + (this == VORTEX ? 4.9 : 2.4) * s;
                        Vec3 point =
                                center.add(radial(x, y, angle).scale(radius * (1 - .66 * s)))
                                        .add(forward.scale((release ? -1 : 1) * (.5 - s) * .24));
                        if (last != null)
                            draw.spark(last, point, .022 * s, hot, bright, amount * .83);
                        last = point;
                    }
                }
            }
            case BOLT, THUNDER -> {
                // A broken electric filament changes only on game ticks, independent of frame rate.
                for (int k = 0; k < (dense ? 2 : 1); k++) {
                    Vec3 a = ray.root();
                    for (int i = 1; i <= 6; i++) {
                        Vec3 b =
                                ray.at(i / 6d)
                                        .add(
                                                radial(
                                                                x,
                                                                y,
                                                                k * Math.PI
                                                                        + Math.floor(t) * .83
                                                                        + i * 2.34)
                                                        .scale((i % 2 == 1 ? .15 : .045) * amount));
                        draw.spark(a, b, .024, hot, bright, .88 * amount);
                        a = b;
                    }
                }
            }
            case EMBER, PYRE, ANVIL, BRAND, SAW -> {
                int count = dense ? 9 : 4;
                for (int i = 0; i < count; i++) {
                    double s = (t * (this == SAW ? .39 : .18) + i * .618) % 1;
                    Vec3 p =
                            ray.at(.22 + .77 * i / count)
                                    .add(radial(x, y, i * 2.4).scale(.06 + s * .09))
                                    .add(0, .25 * s, 0);
                    Vec3 tail =
                            this == SAW ? forward.scale(-.17) : new Vec3(.016, .1 + s * .075, 0);
                    draw.spark(p, p.add(tail), .023, hot, bright, (1 - s) * amount);
                }
            }
            default -> {
                // Keep the muzzle clear. Short converging strokes frame the original projectile.
                int count = this == RIFT ? 7 : this == WAVE && state.alternate() ? 4 : 3;
                for (int i = 0; i < count; i++) {
                    Vec3 side = radial(x, y, 2 * Math.PI * i / count + orbit);
                    Vec3 p = center.add(side.scale(.14));
                    Vec3 q = p.add(forward.scale(.14 + .07 * amount)).subtract(side.scale(.08));
                    draw.spark(p, q, .023, hot, bright, .67 * amount);
                }
            }
        }
        double impact =
                release
                        ? switch (this) {
                            case EMBER, RUIN, RIFT -> 4;
                            case PYRE, ANVIL, BOLT, THUNDER, CORAL, WAVE, BRAND -> 3;
                            case REAPER -> state.alternate() ? 4 : 3;
                            case VORTEX, SURF -> 3.5;
                            case FLARE -> 2.6;
                            default -> 2;
                        }
                        : this == BRAND ? 20 : Double.POSITIVE_INFINITY;
        if (t >= impact && t < impact + 4) {
            double v = (t - impact) / 4;
            boolean heavy =
                    this == ANVIL || this == RIFT || this == RUIN || this == PYRE || this == EMBER;
            int count = (dense ? 2 : 1) * (heavy ? 7 : 4);
            for (int i = 0; i < count; i++) {
                Vec3 dir =
                        radial(x, y, 2.39996 * i)
                                .add(forward.scale(Math.sin(i * 3.7) * .41))
                                .normalize();
                double length = (heavy ? .67 : .38) * (.82 + .18 * Math.cos(i * 17));
                Vec3 a = center.add(dir.scale(v * length));
                Vec3 b = a.add(dir.scale((1 - v) * length * .42));
                draw.spark(a, b, .035 * (1 - v), hot, bright, 1 - v);
            }
        }
    }
}
