package com.jjk.yuji;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Body effects (no more big flame shells that looked ugly from behind):
 *  - GLITCH: while a strike animation plays the body stutters: split ghost copies jump left/right and drop in and out for a few frames,
 *    like the cut frames of the anime (Rush gets the heaviest version).
 *  - A thin, flickering skin of energy only while charging, in the Zone, or when Sukuna has the body (red, crackling).
 */
public class AuraLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    static final ResourceLocation TEX = new ResourceLocation(JJKMod.MODID, "textures/entity/aura.png");
    static final float[] BLUE = {0.30f, 0.62f, 1.0f}, RED = {0.80f, 0.12f, 0.20f}, WHITE = {0.85f, 0.95f, 1.0f}, ZONE = {0.75f, 0.25f, 0.95f},
            CYAN = {0.35f, 0.95f, 1f}, BLACK = {0.12f, 0.02f, 0.05f};

    public AuraLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) { super(parent); }

    /** attack animations that get the glitch (everything except Focus, Burst, cutscene falls, etc.) */
    static boolean glitchKind(int k) {
        return k == 1 || k == 2 || k == 3 || k == 4 || k == 5 || k == 8 || k == 11 || k == 12 || k == 15 || k == 16 || k == 17 || k == 18 || k == 19 || k == 23;
    }

    /** 0 = nothing, 1 = Yuji, 2 = Sukuna. Only the local player's state is known exactly; others are shown only as Sukuna. */
    static int mode(AbstractClientPlayer p) {
        Minecraft mc = Minecraft.getInstance();
        if (p == mc.player) {
            if (!ClientState.active) return 0;
            boolean glitch = ClientState.animTicks > 0 && glitchKind(ClientState.animKind);
            boolean on = AuraFx.charging(mc) || ClientState.sukuna || ClientState.charSukuna || ClientState.zone || glitch;
            if (!on) return 0;
            return (ClientState.sukuna || ClientState.charSukuna) ? 2 : 1;
        }
        Integer m = ClientState.SKINS.get(p.getUUID());
        return m != null && m == 2 ? 2 : 0;
    }

    private void shell(PoseStack ps, MultiBufferSource buf, int lt, float s, float sy, float u, float v, float[] c, float a, float dx) {
        PlayerModel<AbstractClientPlayer> m = getParentModel();
        ps.pushPose();
        ps.translate(dx, 1.5f, 0f);
        ps.scale(s, sy, s);
        ps.translate(0f, -1.5f, 0f);
        VertexConsumer vc = buf.getBuffer(RenderType.energySwirl(TEX, u, v));
        m.renderToBuffer(ps, vc, lt, OverlayTexture.NO_OVERLAY, c[0], c[1], c[2], a);
        ps.popPose();
    }

    @Override
    public void render(PoseStack ps, MultiBufferSource buf, int light, AbstractClientPlayer p, float limbSwing, float limbSwingAmount,
                       float pt, float age, float yaw, float pitch) {
        int mode = mode(p);
        if (mode == 0 || p.isInvisible()) return;
        Minecraft mc = Minecraft.getInstance();
        boolean local = p == mc.player;
        float t = p.tickCount + pt;
        int tick = p.tickCount;
        int lt = LightTexture.pack(Math.max(LightTexture.block(light), 9), Math.max(LightTexture.sky(light), 9));
        float[] c = mode == 2 ? RED : BLUE;
        boolean sk = mode == 2;
        boolean zone = local && ClientState.zone;
        boolean charging = local && AuraFx.charging(mc);
        boolean glitch = local && ClientState.animTicks > 0 && glitchKind(ClientState.animKind);

        // random per-tick flicker value (stable within one tick, so frames visibly "cut")
        int hsh = (tick * 73856093) ^ (tick >> 2) * 19349663;
        float rnd = ((hsh >>> 8) & 255) / 255f;

        // 1) the thin skin of energy
        if (charging || zone || sk) {
            float a = charging ? 0.20f : (sk ? 0.13f : 0.12f);
            if (sk || zone) a *= rnd > 0.3f ? 1f : 0.2f;                       // crackling: drops out for a frame now and then
            a *= 0.85f + 0.15f * Mth.sin(t * 0.3f);
            float[] cc = zone && !sk ? ZONE : (sk ? RED : WHITE);
            shell(ps, buf, lt, 1.045f, 1.05f, (t * 0.004f) % 1f, (-t * 0.012f) % 1f, cc, a, 0f);
        }

        // 2) the glitch: ghost copies split left / right and stutter in and out
        if (glitch) {
            int kind = ClientState.animKind;
            boolean heavy = kind == 3 || kind == 15 || kind == 23;   // Rush / flurry / dash
            float prog = ClientState.animProg(pt);
            float fade = 1f - 0.5f * prog;
            int n = heavy ? 3 : 2;
            for (int k = 0; k < n; k++) {
                int h2 = tick * (k + 3) * 40503 + k * 977;
                float r2 = ((h2 >>> 6) & 255) / 255f;
                if (r2 < (heavy ? 0.25f : 0.4f)) continue;                     // this ghost is cut out this frame
                float off = (0.05f + 0.07f * k + 0.08f * r2) * (k % 2 == 0 ? 1f : -1f) * (heavy ? 1.6f : 1f);
                float[] gc = k % 2 == 0 ? (sk ? RED : CYAN) : (sk ? BLACK : BLUE);
                shell(ps, buf, lt, 1.02f, 1.02f, (t * 0.01f * (k + 1)) % 1f, (-t * 0.02f) % 1f, gc, (heavy ? 0.42f : 0.30f) * fade, off);
            }
        }
    }
}
