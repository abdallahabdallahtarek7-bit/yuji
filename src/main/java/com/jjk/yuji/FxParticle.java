package com.jjk.yuji;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.RandomSource;

/** Cursed-energy style particles: 0 wisp, 1 black shard, 2 red spark, 3 slash flash. */
public class FxParticle extends TextureSheetParticle {
    private final int kind;
    private final float baseSize;

    FxParticle(ClientLevel l, double x, double y, double z, double vx, double vy, double vz, SpriteSet s, int kind) {
        super(l, x, y, z);
        this.kind = kind;
        this.xd = vx; this.yd = vy; this.zd = vz;
        this.pickSprite(s);
        this.hasPhysics = false;
        RandomSource r = l.random;
        switch (kind) {
            case 0 -> { lifetime = 24 + r.nextInt(16); quadSize = 0.22f + r.nextFloat() * 0.25f; friction = 0.92f; gravity = -0.01f; setColor(1f, 1f, 1f); }
            case 1 -> { lifetime = 10 + r.nextInt(8); quadSize = 0.35f + r.nextFloat() * 0.45f; friction = 0.8f; gravity = 0f; setColor(1f, 1f, 1f); roll = r.nextFloat() * 6.28f; }
            case 2 -> { lifetime = 8 + r.nextInt(8); quadSize = 0.12f + r.nextFloat() * 0.2f; friction = 0.85f; gravity = 0.05f; setColor(1f, 1f, 1f); }
            default -> { lifetime = 5 + r.nextInt(3); quadSize = 0.9f + r.nextFloat() * 0.9f; friction = 1f; gravity = 0f; setColor(1f, 1f, 1f); roll = r.nextFloat() * 6.28f; }
        }
        this.baseSize = quadSize;
        this.oRoll = this.roll;
    }

    @Override
    public void tick() {
        xo = x; yo = y; zo = z;
        if (age++ >= lifetime) { remove(); return; }
        yd -= 0.04 * gravity;
        move(xd, yd, zd);
        xd *= friction; yd *= friction; zd *= friction;
        float t = (float) age / lifetime;
        alpha = kind == 1 ? 1f - t * t * 0.9f : 1f - t * t;
        quadSize = baseSize * (kind == 0 ? 1f - 0.4f * t : 1f - 0.7f * t);
        oRoll = roll;
        if (kind == 0) roll += 0.05f;
    }

    @Override
    public int getLightColor(float pt) { return kind == 1 ? super.getLightColor(pt) : 0xF000F0; }

    @Override
    public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }

    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites; private final int kind;
        public Provider(SpriteSet s, int kind) { this.sprites = s; this.kind = kind; }
        @Override
        public net.minecraft.client.particle.Particle createParticle(SimpleParticleType t, ClientLevel l, double x, double y, double z,
                                                                     double vx, double vy, double vz) {
            return new FxParticle(l, x, y, z, vx, vy, vz, sprites, kind);
        }
    }
}
