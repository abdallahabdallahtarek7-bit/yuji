package com.jjk.yuji;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import org.joml.Vector3f;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Server-side VFX helpers built from the custom cursed-energy particles. */
public class Fx {
    // technique colours: every kind of attack has its own colour
    public static final float[] BLUE = {0.25f, 0.6f, 1f}, CYAN = {0.4f, 0.95f, 1f}, WHITE = {1f, 1f, 1f}, RED = {1f, 0.12f, 0.15f},
            CRIMSON = {0.75f, 0f, 0.1f}, GOLD = {1f, 0.8f, 0.2f}, GREEN = {0.3f, 1f, 0.4f}, ORANGE = {1f, 0.5f, 0.1f},
            PURPLE = {0.7f, 0.3f, 1f}, TEAL = {0.2f, 0.9f, 0.8f}, PINK = {1f, 0.4f, 0.7f}, BLACK = {0.04f, 0.04f, 0.06f};

    /** coloured dust burst (vanilla dust particle with our own colours) */
    public static void dust(ServerLevel l, Vec3 v, float[] c, float size, int n, double spread, double speed) {
        l.sendParticles(new DustParticleOptions(new Vector3f(c[0], c[1], c[2]), size), v.x, v.y, v.z, n, spread, spread, spread, speed);
    }

    /** coloured ring of dust */
    public static void dustRing(ServerLevel l, Vec3 v, float[] c, float size, int n, double radius) {
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            l.sendParticles(new DustParticleOptions(new Vector3f(c[0], c[1], c[2]), size), v.x + Math.cos(a) * radius, v.y, v.z + Math.sin(a) * radius, 1, 0, 0.02, 0, 0);
        }
    }

    static void p(ServerLevel l, ParticleOptions t, Vec3 v, int n, double speed, double spread) {
        l.sendParticles(t, v.x, v.y, v.z, n, spread, spread, spread, speed);
    }

    public static void ring(ServerLevel l, Vec3 v, ParticleOptions t, int n, double speed) {
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            l.sendParticles(t, v.x, v.y, v.z, 0, Math.cos(a), 0.03, Math.sin(a), speed);
        }
    }

    /** Normal impact: red sparks + wisps + slash flash. */
    public static void hit(ServerLevel l, Vec3 v, boolean heavy) {
        p(l, ParticleTypes.CRIT, v, heavy ? 20 : 6, heavy ? 0.45 : 0.3, 0.12);
        p(l, ParticleTypes.ELECTRIC_SPARK, v, heavy ? 8 : 3, 0.25, 0.1);
        p(l, ModParticles.CURSED.get(), v, heavy ? 8 : 3, 0.12, 0.25);
        dust(l, v, BLUE, 1.1f, heavy ? 10 : 4, 0.22, 0.1);
        dust(l, v, WHITE, 0.8f, heavy ? 8 : 3, 0.15, 0.2);
        l.sendParticles(ModParticles.SLASH.get(), v.x, v.y, v.z, heavy ? 2 : 1, 0.12, 0.12, 0.12, 0);
        if (heavy) ring(l, v, ModParticles.CURSED.get(), 14, 0.35);
    }

    /** One thin anime "cut" across a point: a bright white core with a coloured edge, tilted at random. Used on every strike. */
    public static void cut(ServerLevel l, Vec3 c, Vec3 look, float[] col, double len) {
        RandomSource r = l.random;
        Vec3 right = ServerLogic.flat(look).cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : right.normalize();
        double ang = (r.nextDouble() - 0.5) * 2.2;
        Vec3 dir = right.scale(Math.cos(ang)).add(0, Math.sin(ang), 0).normalize();
        int i = 0;
        for (double s = -len / 2; s <= len / 2; s += 0.16, i++) {
            Vec3 pt = c.add(dir.scale(s));
            float f = (float) (1.0 - Math.abs(s) / (len / 2));
            dust(l, pt, WHITE, 0.45f + 0.55f * f, 1, 0.0, 0);
            if ((i & 1) == 0) dust(l, pt.add(0, 0.05, 0), col, 0.3f + 0.6f * f, 1, 0.01, 0);
        }
        l.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 3, 0.15, 0.15, 0.15, 0.2);
    }

    /** Jagged black/red lightning arcs radiating from a point. */
    public static void bolts(ServerLevel l, Vec3 c, int n, double len) {
        RandomSource r = l.random;
        for (int b = 0; b < n; b++) {
            Vec3 d = new Vec3(r.nextGaussian(), r.nextGaussian() * 0.6, r.nextGaussian()).normalize();
            Vec3 pos = c;
            int seg = 9;
            for (int s = 0; s < seg; s++) {
                pos = pos.add(d.scale(len / seg)).add(r.nextGaussian() * 0.18, r.nextGaussian() * 0.18, r.nextGaussian() * 0.18);
                l.sendParticles(ModParticles.BLACK.get(), pos.x, pos.y, pos.z, 1, 0, 0, 0, 0);
                if ((s & 1) == 0) l.sendParticles(ModParticles.RED.get(), pos.x, pos.y, pos.z, 1, 0.02, 0.02, 0.02, 0.01);
            }
        }
    }

    /** The anime Black Flash: white flash, black-red lightning, shock rings. */
    public static void blackFlash(ServerLevel l, Vec3 c) {
        l.sendParticles(ParticleTypes.FLASH, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        bolts(l, c, 10, 3.4);
        ring(l, c, ModParticles.BLACK.get(), 28, 0.55);
        ring(l, c, ModParticles.RED.get(), 20, 0.4);
        p(l, ModParticles.BLACK.get(), c, 40, 0.5, 0.3);
        p(l, ModParticles.RED.get(), c, 50, 0.7, 0.2);
        p(l, ModParticles.CURSED.get(), c, 20, 0.25, 0.4);
        for (int i = 0; i < 6; i++)
            l.sendParticles(ModParticles.BLACK.get(), c.x, c.y + i * 0.45, c.z, 3, 0.15, 0.1, 0.15, 0.02);
        l.sendParticles(ModParticles.SLASH.get(), c.x, c.y, c.z, 6, 0.2, 0.2, 0.2, 0);
        dust(l, c, WHITE, 1.6f, 30, 0.4, 0.3);
        dust(l, c, PURPLE, 1.3f, 24, 0.5, 0.35);
        dustRing(l, c, RED, 1.4f, 20, 1.2);
    }

    /** Sukuna's strikes are black and white only. */
    public static void hit(ServerLevel l, Vec3 v, boolean heavy, boolean mono) {
        if (!mono) { hit(l, v, heavy); return; }
        p(l, ParticleTypes.CRIT, v, heavy ? 22 : 8, heavy ? 0.4 : 0.28, 0.12);
        p(l, ParticleTypes.END_ROD, v, heavy ? 10 : 4, 0.2, 0.1);
        p(l, ModParticles.BLACK.get(), v, heavy ? 10 : 4, 0.2, 0.2);
        dust(l, v, WHITE, 1.2f, heavy ? 14 : 6, 0.25, 0.1);
        dust(l, v, BLACK, 1.4f, heavy ? 14 : 6, 0.25, 0.1);
        if (heavy) ring(l, v, ModParticles.BLACK.get(), 16, 0.35);
    }

    public static void slashLine(ServerLevel l, Vec3 from, Vec3 dir, double len, boolean mono) {
        if (!mono) { slashLine(l, from, dir, len); return; }
        Vec3 d = dir.normalize();
        for (double s = 0.5; s <= len; s += 0.5) {
            Vec3 pt = from.add(d.scale(s));
            dust(l, pt, BLACK, 1.2f, 1, 0.04, 0);
            dust(l, pt.add(0, 0.05, 0), WHITE, 0.8f, 1, 0.03, 0);
            if (((int) (s / 0.5)) % 2 == 0) l.sendParticles(ParticleTypes.END_ROD, pt.x, pt.y, pt.z, 1, 0.03, 0.03, 0.03, 0.01);
            if (((int) (s / 0.5)) % 3 == 0) l.sendParticles(ModParticles.BLACK.get(), pt.x, pt.y, pt.z, 1, 0.05, 0.05, 0.05, 0);
        }
    }

    public static void slashX(ServerLevel l, Vec3 c, boolean mono) {
        if (!mono) { slashX(l, c); return; }
        for (int i = -4; i <= 4; i++) {
            double o = i * 0.28;
            dust(l, new Vec3(c.x + o, c.y + o, c.z), BLACK, 1.2f, 1, 0.03, 0);
            dust(l, new Vec3(c.x + o, c.y - o, c.z), WHITE, 1.0f, 1, 0.03, 0);
            if ((i & 1) == 0) l.sendParticles(ParticleTypes.END_ROD, c.x + o, c.y + o, c.z, 1, 0.02, 0.02, 0.02, 0.01);
        }
        p(l, ModParticles.BLACK.get(), c, 10, 0.3, 0.3);
    }

    /** Scissor-like cross cut in a vertical plane facing 'look' (soul strikes). */
    public static void scissor(ServerLevel l, Vec3 c, Vec3 look) {
        Vec3 right = ServerLogic.flat(look).cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : right.normalize();
        for (int i = -5; i <= 5; i++) {
            double o = i * 0.22;
            Vec3 a = c.add(right.scale(o)).add(0, o, 0), b = c.add(right.scale(o)).add(0, -o, 0);
            dust(l, a, i % 2 == 0 ? BLACK : WHITE, 1.1f, 1, 0.02, 0);
            dust(l, b, i % 2 == 0 ? WHITE : BLACK, 1.1f, 1, 0.02, 0);
            if (i % 3 == 0) { l.sendParticles(ParticleTypes.END_ROD, a.x, a.y, a.z, 1, 0.02, 0.02, 0.02, 0.01); }
        }
        dust(l, c, WHITE, 1.8f, 4, 0.08, 0);
    }

    /** Cuts carved into the ground, with a dotted line from cut to cut. */
    public static void groundCuts(ServerLevel l, Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        double len = Math.max(0.1, Math.sqrt(d.x * d.x + d.z * d.z));
        Vec3 u = new Vec3(d.x / len, 0, d.z / len), side = new Vec3(-u.z, 0, u.x);
        int n = (int) Math.max(2, Math.min(6, len / 1.6));
        Vec3 prev = null;
        for (int k = 0; k <= n; k++) {
            Vec3 c = from.add(u.scale(len * k / n)).add(0, 0.08, 0);
            for (int i = -3; i <= 3; i++) {                         // the X of one cut on the floor
                double o = i * 0.2;
                dust(l, c.add(u.scale(o)).add(side.scale(o)), BLACK, 1.1f, 1, 0.01, 0);
                dust(l, c.add(u.scale(o)).add(side.scale(-o)), WHITE, 1.1f, 1, 0.01, 0);
            }
            if (prev != null) {                                     // dots from cut to cut
                Vec3 seg = c.subtract(prev);
                double sl = seg.length();
                for (double s = 0.5; s < sl - 0.3; s += 0.4) dust(l, prev.add(seg.scale(s / sl)), WHITE, 0.7f, 1, 0, 0);
            }
            prev = c;
        }
    }

    /** a mark above a target so you can see who the next strike is aimed at */
    public static void mark(ServerLevel l, net.minecraft.world.entity.LivingEntity t) {
        Vec3 top = t.position().add(0, t.getBbHeight() + 0.35, 0);
        dustRing(l, top, WHITE, 1.1f, 12, 0.35);
        dustRing(l, top.add(0, 0.12, 0), BLACK, 1.1f, 12, 0.25);
        dust(l, top, WHITE, 1.4f, 3, 0.05, 0);
    }

    /** A straight Dismantle slash line. */
    public static void slashLine(ServerLevel l, Vec3 from, Vec3 dir, double len) {
        Vec3 d = dir.normalize();
        for (double s = 0.5; s <= len; s += 0.6) {
            Vec3 pt = from.add(d.scale(s));
            l.sendParticles(ModParticles.SLASH.get(), pt.x, pt.y, pt.z, 1, 0.05, 0.05, 0.05, 0);
            if (((int) (s / 0.6)) % 2 == 0) l.sendParticles(ModParticles.RED.get(), pt.x, pt.y, pt.z, 2, 0.1, 0.1, 0.1, 0.05);
            dust(l, pt, CRIMSON, 0.9f, 1, 0.05, 0);
            if (((int) (s / 0.6)) % 3 == 0) dust(l, pt, WHITE, 0.6f, 1, 0.03, 0);
        }
    }

    /** Cleave: crossed slashes on a target. */
    public static void slashX(ServerLevel l, Vec3 c) {
        for (int i = -4; i <= 4; i++) {
            double o = i * 0.28;
            l.sendParticles(ModParticles.SLASH.get(), c.x + o, c.y + o, c.z, 1, 0, 0, 0, 0);
            l.sendParticles(ModParticles.SLASH.get(), c.x + o, c.y - o, c.z, 1, 0, 0, 0, 0);
            l.sendParticles(ModParticles.RED.get(), c.x + o, c.y + o, c.z, 1, 0.05, 0.05, 0.05, 0.05);
            dust(l, new Vec3(c.x + o, c.y + o, c.z), CRIMSON, 1.0f, 1, 0.04, 0);
            dust(l, new Vec3(c.x + o, c.y - o, c.z), GOLD, 0.8f, 1, 0.04, 0);
        }
        p(l, ModParticles.BLACK.get(), c, 10, 0.3, 0.3);
    }

    // ------------------------------------------------------------------ more strike shapes
    /** Radial streaks flying out of an impact point (anime impact star). */
    public static void burst(ServerLevel l, Vec3 c, float[] col, int n) {
        RandomSource r = l.random;
        for (int i = 0; i < n; i++) {
            Vec3 d = new Vec3(r.nextGaussian(), r.nextGaussian() * 0.7, r.nextGaussian());
            if (d.lengthSqr() < 1e-4) continue;
            d = d.normalize();
            for (int k = 1; k <= 4; k++) {
                Vec3 pt = c.add(d.scale(0.25 * k));
                dust(l, pt, k < 3 ? col : WHITE, 0.9f - 0.12f * k, 1, 0.01, 0);
            }
            l.sendParticles(ModParticles.RED.get(), c.x, c.y, c.z, 0, d.x, d.y, d.z, 0.5);
        }
    }

    /** Flat shock ring(s) expanding along the ground / in a plane. */
    public static void shockwave(ServerLevel l, Vec3 c, float[] col, double radius) {
        for (int ring = 1; ring <= 3; ring++) {
            double rr = radius * ring / 3.0;
            int n = 10 + ring * 6;
            for (int i = 0; i < n; i++) {
                double a = Math.PI * 2 * i / n;
                dust(l, c.add(Math.cos(a) * rr, 0.05 * ring, Math.sin(a) * rr), ring == 3 ? col : WHITE, 1.1f - 0.2f * ring, 1, 0, 0);
            }
        }
        ring(l, c, ModParticles.CURSED.get(), 14, 0.4);
    }

    /** A rising column of energy (uppercuts, Black Flash). */
    public static void column(ServerLevel l, Vec3 base, float[] col, double height, int n) {
        for (int i = 0; i < n; i++) {
            double h = height * i / n, a = i * 0.9;
            dust(l, base.add(Math.cos(a) * 0.35, h, Math.sin(a) * 0.35), col, 1.2f, 1, 0.02, 0.01);
            if (i % 3 == 0) l.sendParticles(ModParticles.CURSED.get(), base.x, base.y + h, base.z, 1, 0.2, 0.05, 0.2, 0.02);
        }
    }

    /** Crescent sweep: an arc of slash particles around 'forward', from angle a0 to a1 (degrees). */
    public static void arc(ServerLevel l, Vec3 from, Vec3 forward, double radius, double a0, double a1, float[] col) {
        Vec3 f = ServerLogic.flat(forward);
        if (f.lengthSqr() < 1e-4) f = new Vec3(0, 0, 1);
        double step = a1 >= a0 ? 14 : -14;
        int n = (int) Math.min(40, Math.abs(a1 - a0) / 14);
        for (int i = 0; i <= n; i++) {
            double a = a0 + step * i;
            Vec3 v = ServerLogic.rotY(f, a).scale(radius);
            Vec3 pt = from.add(v.x, Math.sin(Math.toRadians(a)) * 0.35, v.z);
            dust(l, pt, col, 1.1f, 1, 0.02, 0);
            if (i % 2 == 0) l.sendParticles(ModParticles.SLASH.get(), pt.x, pt.y, pt.z, 1, 0, 0, 0, 0);
        }
    }

    /** After-image: a streak behind a fast-moving fighter ('dir' = direction of travel). */
    public static void trail(ServerLevel l, Vec3 from, Vec3 dir, double len, float[] col) {
        if (dir.lengthSqr() < 1e-4) return;
        Vec3 d = dir.normalize();
        for (double s = 0.3; s <= len; s += 0.35)
            dust(l, from.subtract(d.scale(s)), s < len * 0.5 ? col : WHITE, (float) (1.2 - s / (len * 1.6)), 1, 0.05, 0);
    }

    /** Straight line of dust between two points (chains, beams). */
    public static void line(ServerLevel l, Vec3 a, Vec3 b, float[] col, float size, double spacing) {
        Vec3 d = b.subtract(a);
        double len = d.length();
        if (len < 1e-3) return;
        Vec3 u = d.scale(1.0 / len);
        for (double s = 0; s <= len; s += spacing) dust(l, a.add(u.scale(s)), col, size, 1, 0.02, 0);
    }

    /** Cursed-energy aura swirling around an entity. */
    public static void aura(ServerLevel l, Vec3 base, int n) {
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            l.sendParticles(ModParticles.CURSED.get(), base.x + Math.cos(a) * 0.7, base.y + 0.1, base.z + Math.sin(a) * 0.7, 0,
                    -Math.sin(a) * 0.5, 0.9, Math.cos(a) * 0.5, 0.12);
        }
    }

    /** Fuga charge: a vertical flame bow + arrow gathering in front of the caster. */
    public static void fugaCharge(ServerLevel l, Vec3 center, Vec3 look, float prog) {
        Vec3 up = new Vec3(0, 1, 0);
        for (double th = -1.2; th <= 1.2; th += 0.2) {
            Vec3 pt = center.add(up.scale(Math.sin(th) * 1.2)).add(look.scale((Math.cos(th) - 1) * 0.6));
            l.sendParticles(ParticleTypes.FLAME, pt.x, pt.y, pt.z, 1, 0.02, 0.02, 0.02, 0);
        }
        double back = prog * 1.4;
        for (double s = 0; s <= back; s += 0.25) {
            Vec3 pt = center.subtract(look.scale(s));
            l.sendParticles(ModParticles.RED.get(), pt.x, pt.y, pt.z, 1, 0.02, 0.02, 0.02, 0);
        }
        Vec3 tip = center.add(look.scale(0.4));
        l.sendParticles(ModParticles.SLASH.get(), tip.x, tip.y, tip.z, 1, 0, 0, 0, 0);
        dust(l, tip, ORANGE, 1.4f, 6, 0.3, 0.05);
        dust(l, tip, GOLD, 1.0f, 4, 0.2, 0.05);
    }

    /** Cursed energy gathered around a hand. Yuji's is NOT well controlled: it leaks, flickers violet and sparks red. Sukuna's (mono) is thin and still. */
    public static void fist(ServerLevel l, net.minecraft.server.level.ServerPlayer p, boolean right, boolean mono, int power) {
        Vec3 look = p.getLookAngle();
        double fx = look.x, fz = look.z, len = Math.sqrt(fx * fx + fz * fz);
        if (len < 1e-3) { fx = 0; fz = 1; len = 1; }
        fx /= len; fz /= len;
        double side = right ? 1 : -1;
        Vec3 hand = p.position().add(-fz * 0.38 * side + fx * 0.3, 1.05, fx * 0.38 * side + fz * 0.3);
        java.util.Random r = new java.util.Random();
        float[] main = mono ? WHITE : CYAN, alt = mono ? BLACK : BLUE;
        int n = 3 + power * 2;
        double j = mono ? 0.07 : 0.16 + 0.04 * power;
        for (int k = 0; k < n; k++) {
            Vec3 pt = hand.add(r.nextGaussian() * j, r.nextGaussian() * j, r.nextGaussian() * j);
            dust(l, pt, k % 3 == 0 ? alt : main, 1.0f + 0.2f * power, 1, 0.05, 0.02);
        }
        if (!mono) {   // uncontrolled: leaks out of the fist, flares violet and red
            if (r.nextFloat() < 0.5f) dust(l, hand.add(r.nextGaussian() * 0.35, r.nextGaussian() * 0.35, r.nextGaussian() * 0.35), PURPLE, 1.3f, 2, 0.2, 0.08);
            if (r.nextFloat() < 0.3f) l.sendParticles(ParticleTypes.ELECTRIC_SPARK, hand.x, hand.y, hand.z, 3, 0.2, 0.2, 0.2, 0.25);
            if (r.nextFloat() < 0.2f) dust(l, hand, RED, 1.5f, 3, 0.3, 0.1);
        } else if (r.nextFloat() < 0.4f) l.sendParticles(ModParticles.BLACK.get(), hand.x, hand.y, hand.z, 1, 0.05, 0.05, 0.05, 0.01);
    }
}
