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
 * The cursed-energy aura: two translucent shells of swirling energy that wrap the whole body and flow upwards.
 * Blue for Yuji, red for Sukuna.
 */
public class AuraLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    static final ResourceLocation TEX = new ResourceLocation(JJKMod.MODID, "textures/entity/aura.png");
    static final float[] BLUE = {0.30f, 0.62f, 1.0f}, RED = {0.80f, 0.12f, 0.20f}, WHITE = {0.85f, 0.95f, 1.0f}, ZONE = {0.75f, 0.25f, 0.95f};   // Yuji: blue flame with a white core, Sukuna: blood-red/black

    public AuraLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) { super(parent); }

    /** 0 = no aura, 1 = Yuji (blue), 2 = Sukuna (red) */
    static int mode(AbstractClientPlayer p) {
        Minecraft mc = Minecraft.getInstance();
        if (p == mc.player) {
            if (!ClientState.active) return 0;
            boolean on = ClientState.combat || p.isShiftKeyDown() || ClientState.animTicks > 0 || ClientState.sukuna || ClientState.zone;
            if (!on) return 0;
            return (ClientState.sukuna || ClientState.charSukuna) ? 2 : 1;
        }
        Integer m = ClientState.SKINS.get(p.getUUID());
        return m == null ? 0 : m;
    }

    /** Tuning: how see-through the aura is (it is additive, so low values read as a soft translucent veil, not a glow). */
    static final float ALPHA_IDLE = 0.24f, ALPHA_CHARGE = 0.42f;

    @Override
    public void render(PoseStack ps, MultiBufferSource buf, int light, AbstractClientPlayer p, float limbSwing, float limbSwingAmount,
                       float pt, float age, float yaw, float pitch) {
        int mode = mode(p);
        if (mode == 0 || p.isInvisible()) return;
        float t = p.tickCount + pt;
        float[] c = mode == 2 ? RED : BLUE;
        boolean zoneOn = p == Minecraft.getInstance().player && ClientState.zone;
        boolean strong = p.isShiftKeyDown() || zoneOn;
        float pulse = 0.82f + 0.18f * Mth.sin(t * 0.22f);
        // follows the world light a little (no full-bright glow around the body)
        int lt = LightTexture.pack(Math.max(LightTexture.block(light), 9), Math.max(LightTexture.sky(light), 9));
        PlayerModel<AbstractClientPlayer> m = getParentModel();
        for (int k = 0; k < 5; k++) {   // five layers: a flickering, upward-licking flame like the anime's cursed energy
            float s = 1.06f + 0.06f * k + (strong ? 0.05f : 0f) + 0.025f * Mth.sin(t * (0.31f + 0.09f * k) + k * 2f);
            float sy = s + 0.05f * k + 0.04f * Mth.sin(t * (0.45f + 0.1f * k) + k);   // taller than wide, flickers up and down
            ps.pushPose();
            ps.translate(0f, 1.5f, 0f);        // scale around the feet so the aura does not sink into the ground
            ps.scale(s, sy, s);
            ps.translate(0f, -1.5f, 0f);
            // the swirl flows upwards; every shell drifts sideways at its own speed so the veil keeps moving
            float u = (t * (0.003f + 0.003f * k) * (k % 2 == 0 ? 1f : -1f)) % 1f;
            float v = (-t * (0.008f + 0.006f * k)) % 1f;
            VertexConsumer vc = buf.getBuffer(RenderType.energySwirl(TEX, u, v));
            float a = (strong ? ALPHA_CHARGE : ALPHA_IDLE) * pulse * (1f - 0.2f * k);
            float[] cc = (k == 0 && mode == 1) ? WHITE : c;   // bright core
            if (zoneOn && mode == 1 && k % 2 == 1) cc = ZONE;   // in the Zone the aura crackles red-violet
            m.renderToBuffer(ps, vc, lt, OverlayTexture.NO_OVERLAY, cc[0], cc[1], cc[2], a);
            ps.popPose();
        }
    }
}
