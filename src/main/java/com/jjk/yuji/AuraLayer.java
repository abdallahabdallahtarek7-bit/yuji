package com.jjk.yuji;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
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
    static final float[] BLUE = {0.25f, 0.62f, 1.0f}, RED = {1.0f, 0.18f, 0.2f};

    public AuraLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) { super(parent); }

    /** 0 = no aura, 1 = Yuji (blue), 2 = Sukuna (red) */
    static int mode(AbstractClientPlayer p) {
        Minecraft mc = Minecraft.getInstance();
        if (p == mc.player) {
            if (!ClientState.active) return 0;
            boolean on = ClientState.combat || p.isShiftKeyDown() || ClientState.animTicks > 0 || ClientState.sukuna;
            if (!on) return 0;
            return (ClientState.sukuna || ClientState.charSukuna) ? 2 : 1;
        }
        Integer m = ClientState.SKINS.get(p.getUUID());
        return m == null ? 0 : m;
    }

    @Override
    public void render(PoseStack ps, MultiBufferSource buf, int light, AbstractClientPlayer p, float limbSwing, float limbSwingAmount,
                       float pt, float age, float yaw, float pitch) {
        int mode = mode(p);
        if (mode == 0 || p.isInvisible()) return;
        float t = p.tickCount + pt;
        float[] c = mode == 2 ? RED : BLUE;
        boolean strong = p.isShiftKeyDown();
        PlayerModel<AbstractClientPlayer> m = getParentModel();
        for (int k = 0; k < 2; k++) {
            float s = 1.06f + 0.09f * k + (strong ? 0.04f : 0f) + 0.015f * Mth.sin(t * 0.3f + k * 2f);
            ps.pushPose();
            ps.translate(0f, 1.5f, 0f);        // scale around the feet so the aura does not sink into the ground
            ps.scale(s, s, s);
            ps.translate(0f, -1.5f, 0f);
            VertexConsumer vc = buf.getBuffer(RenderType.energySwirl(TEX, (t * (0.011f + 0.008f * k)) % 1f, (-t * (0.02f + 0.014f * k)) % 1f));
            m.renderToBuffer(ps, vc, 0xF000F0, OverlayTexture.NO_OVERLAY, c[0], c[1], c[2], (strong ? 0.8f : 0.6f) - 0.2f * k);
            ps.popPose();
        }
    }
}
