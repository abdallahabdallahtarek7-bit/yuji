package com.jjk.yuji;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Client-side particles for the cursed-energy look:
 *  - holding Shift gathers energy into the right hand as a growing ball (like charging a ki blast),
 *  - Sukuna's body crackles with red/black sparks and little lightning arcs (a lot right after he takes over),
 *  - the Zone gives Yuji a violet-blue crackle.
 * No big body-sized shells any more: the old aura looked ugly from behind.
 */
public class AuraFx {
    static final Vector3f CYAN = new Vector3f(0.45f, 0.85f, 1f), BLUE = new Vector3f(0.2f, 0.5f, 1f), WHITE = new Vector3f(1f, 1f, 1f),
            PURPLE = new Vector3f(0.7f, 0.3f, 1f);
    static int charge, sukunaAge;

    /** is the local player holding Shift to charge energy? */
    static boolean charging(Minecraft mc) {
        LocalPlayer p = mc.player;
        return p != null && ClientState.active && p.isShiftKeyDown() && p.onGround() && !ClientState.sukuna
                && ClientState.tfTicks <= 0 && !ClientState.training;
    }

    /** a point next to the body: forward / side (positive = right hand) / up, relative to where the body faces */
    static Vec3 at(LocalPlayer p, double forward, double side, double up) {
        double yaw = Math.toRadians(p.yBodyRot);
        double fx = -Math.sin(yaw), fz = Math.cos(yaw), rx = -Math.cos(yaw), rz = -Math.sin(yaw);
        return new Vec3(p.getX() + fx * forward + rx * side, p.getY() + up, p.getZ() + fz * forward + rz * side);
    }

    public static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        ClientLevel l = mc.level;
        if (p == null || l == null || mc.isPaused()) return;
        if (!ClientState.active) { charge = 0; sukunaAge = 0; return; }
        RandomSource r = l.random;
        boolean sk = ClientState.sukuna || ClientState.charSukuna;

        // ---- charging: energy streams in from around the body and gathers into one ball in the hand
        if (charging(mc)) {
            charge = Math.min(40, charge + 1);
            float f = charge / 40f;
            Vec3 h = at(p, 0.32, 0.34, 0.95);
            for (int i = 0; i < 2; i++) {
                double a = r.nextDouble() * Math.PI * 2, rad = 0.9 + r.nextDouble() * 0.9, hy = (r.nextDouble() - 0.3) * 1.5;
                double sx = h.x + Math.cos(a) * rad, sy = h.y + hy, sz = h.z + Math.sin(a) * rad;
                if (i == 0)
                    l.addParticle(ModParticles.CURSED.get(), sx, sy, sz, (h.x - sx) * 0.075, (h.y - sy) * 0.075, (h.z - sz) * 0.075);
                else
                    l.addParticle(new DustParticleOptions(r.nextFloat() < 0.5f ? CYAN : BLUE, 0.8f), sx, sy, sz,
                            (h.x - sx) * 0.04, (h.y - sy) * 0.04, (h.z - sz) * 0.04);
            }
            // the ball itself: a bright white core with a blue shell that grows while you keep charging
            double j = 0.03 + 0.07 * f;
            for (int i = 0; i < 2 + (int) (4 * f); i++)
                l.addParticle(new DustParticleOptions(i % 3 == 0 ? WHITE : CYAN, 0.7f + 0.9f * f),
                        h.x + r.nextGaussian() * j, h.y + r.nextGaussian() * j, h.z + r.nextGaussian() * j, 0, 0, 0);
            if (r.nextFloat() < 0.35f + 0.4f * f)
                l.addParticle(ParticleTypes.END_ROD, h.x, h.y, h.z, r.nextGaussian() * 0.03, r.nextGaussian() * 0.03, r.nextGaussian() * 0.03);
            if (f > 0.5f && r.nextFloat() < 0.25f)
                l.addParticle(ParticleTypes.ELECTRIC_SPARK, h.x, h.y, h.z, r.nextGaussian() * 0.12, r.nextGaussian() * 0.12, r.nextGaussian() * 0.12);
        } else charge = 0;

        // ---- Sukuna: the body crackles. Right after the takeover it is violent, later just restless.
        if (sk) {
            sukunaAge++;
            int n = sukunaAge < 70 ? 4 : 1;
            for (int k = 0; k < n; k++) {
                double bx = p.getX() + r.nextGaussian() * 0.3, by = p.getY() + 0.1 + r.nextDouble() * 1.8, bz = p.getZ() + r.nextGaussian() * 0.3;
                l.addParticle(ParticleTypes.ELECTRIC_SPARK, bx, by, bz, r.nextGaussian() * 0.18, r.nextGaussian() * 0.18, r.nextGaussian() * 0.18);
                if (r.nextFloat() < 0.6f) l.addParticle(ModParticles.RED.get(), bx, by, bz, r.nextGaussian() * 0.06, 0.03 + r.nextFloat() * 0.05, r.nextGaussian() * 0.06);
                if (r.nextFloat() < 0.2f) l.addParticle(ModParticles.BLACK.get(), bx, by, bz, 0, 0.02, 0);
            }
            if (r.nextFloat() < (sukunaAge < 70 ? 0.9f : 0.3f)) arc(l, r, p, ModParticles.RED.get());   // a short crackling lightning arc
        } else sukunaAge = 0;

        // ---- the Zone: violet crackle around Yuji
        if (ClientState.zone && !sk) {
            double bx = p.getX() + r.nextGaussian() * 0.3, by = p.getY() + 0.2 + r.nextDouble() * 1.6, bz = p.getZ() + r.nextGaussian() * 0.3;
            l.addParticle(ParticleTypes.ELECTRIC_SPARK, bx, by, bz, r.nextGaussian() * 0.15, r.nextGaussian() * 0.15, r.nextGaussian() * 0.15);
            if (r.nextFloat() < 0.5f) l.addParticle(new DustParticleOptions(PURPLE, 0.9f), bx, by, bz, 0, 0.02, 0);
        }
    }

    /** a 5-step zig-zag line of sparks, like a small lightning arc along the body */
    private static void arc(ClientLevel l, RandomSource r, LocalPlayer p, net.minecraft.core.particles.SimpleParticleType t) {
        double x = p.getX() + r.nextGaussian() * 0.35, y = p.getY() + 0.2 + r.nextDouble() * 1.5, z = p.getZ() + r.nextGaussian() * 0.35;
        double dx = r.nextGaussian(), dy = r.nextGaussian() * 0.6, dz = r.nextGaussian();
        double len = Math.max(0.1, Math.sqrt(dx * dx + dy * dy + dz * dz));
        dx = dx / len * 0.16; dy = dy / len * 0.16; dz = dz / len * 0.16;
        for (int s = 0; s < 5; s++) {
            x += dx + r.nextGaussian() * 0.05; y += dy + r.nextGaussian() * 0.05; z += dz + r.nextGaussian() * 0.05;
            l.addParticle(t, x, y, z, 0, 0, 0);
        }
    }
}
