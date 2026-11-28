package com.jjk.yuji;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Server-side VFX helpers built from the custom cursed-energy particles. */
public class Fx {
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
        p(l, ModParticles.RED.get(), v, heavy ? 24 : 10, heavy ? 0.35 : 0.22, 0.15);
        p(l, ModParticles.CURSED.get(), v, heavy ? 14 : 6, 0.12, 0.25);
        l.sendParticles(ModParticles.SLASH.get(), v.x, v.y, v.z, heavy ? 3 : 1, 0.15, 0.15, 0.15, 0);
        if (heavy) ring(l, v, ModParticles.CURSED.get(), 18, 0.35);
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
    }

    /** A straight Dismantle slash line. */
    public static void slashLine(ServerLevel l, Vec3 from, Vec3 dir, double len) {
        Vec3 d = dir.normalize();
        for (double s = 0.5; s <= len; s += 0.6) {
            Vec3 pt = from.add(d.scale(s));
            l.sendParticles(ModParticles.SLASH.get(), pt.x, pt.y, pt.z, 1, 0.05, 0.05, 0.05, 0);
            if (((int) (s / 0.6)) % 2 == 0) l.sendParticles(ModParticles.RED.get(), pt.x, pt.y, pt.z, 2, 0.1, 0.1, 0.1, 0.05);
        }
    }

    /** Cleave: crossed slashes on a target. */
    public static void slashX(ServerLevel l, Vec3 c) {
        for (int i = -4; i <= 4; i++) {
            double o = i * 0.28;
            l.sendParticles(ModParticles.SLASH.get(), c.x + o, c.y + o, c.z, 1, 0, 0, 0, 0);
            l.sendParticles(ModParticles.SLASH.get(), c.x + o, c.y - o, c.z, 1, 0, 0, 0, 0);
            l.sendParticles(ModParticles.RED.get(), c.x + o, c.y + o, c.z, 1, 0.05, 0.05, 0.05, 0.05);
        }
        p(l, ModParticles.BLACK.get(), c, 10, 0.3, 0.3);
    }

    /** Hold-Shift charging: spiralling cursed energy that rises around the player (red/black for Sukuna). */
    public static void charge(ServerLevel l, Vec3 base, int tick, boolean sukuna) {
        for (int k = 0; k < 3; k++) {
            double a = tick * 0.35 + k * Math.PI * 2 / 3, h = (tick * 0.08 + k * 0.6) % 2.2;
            double r = 0.9 - h * 0.15;
            l.sendParticles(sukuna ? ModParticles.RED.get() : ModParticles.CURSED.get(), base.x + Math.cos(a) * r, base.y + h, base.z + Math.sin(a) * r,
                    0, -Math.sin(a) * 0.3, 0.8, Math.cos(a) * 0.3, 0.06);
        }
        if (tick % 10 == 0) {
            ring(l, base.add(0, 0.1, 0), ModParticles.CURSED.get(), 14, 0.2);
            if (sukuna) l.sendParticles(ModParticles.BLACK.get(), base.x, base.y + 1, base.z, 4, 0.5, 0.6, 0.5, 0.02);
        }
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
        l.sendParticles(ModParticles.CURSED.get(), center.x, center.y, center.z, 3, 1.2, 1.0, 1.2, 0.0);
    }
}
