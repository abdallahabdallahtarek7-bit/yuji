package com.jjk.yuji;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Malevolent Shrine domain: standing platform, bone tusks, shrine behind the caster, camera cuts. */
@Mod.EventBusSubscriber(modid = JJKMod.MODID, value = Dist.CLIENT)
public class DomainClient {
    private static CameraType prevCam = null;
    private static boolean own = false;

    static float age(float pt) { return ClientState.domAge + pt; }

    /** FOV delta: zoom in on the hand sign, then pull wide for the reveal. */
    public static float fov() {
        if (!ClientState.domActive || !own) return 0f;
        float a = ClientState.domAge;
        if (a < 22) return -0.25f * (a / 22f);
        if (a < 28) return 0.15f;
        return 0.08f * Mth.clamp((ClientState.domMax - a) / 10f, 0f, 1f);
    }

    public static float yawSweep(float pt) {
        if (!ClientState.domActive || !own) return 0f;
        float a = age(pt);
        if (a < 28) return 0f;
        return Mth.sin((a - 28f) * 0.045f) * 22f;
    }

    public static float pitchOff(float pt) {
        if (!ClientState.domActive || !own) return 0f;
        float a = age(pt);
        return a < 28 ? 4f : -5f + Mth.sin(a * 0.05f) * 2f;
    }

    /** 0..1 white flash at the moment the shrine appears (a hard anime cut). */
    public static float flash(float pt) {
        if (!ClientState.domActive) return 0f;
        float a = age(pt);
        if (a >= 20f && a < 24f) return 1f - (a - 20f) / 4f;
        return 0f;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (!ClientState.domActive) return;
        if (mc.player == null) { ClientState.domActive = false; return; }
        if (ClientState.domAge == 0) {
            own = mc.player.distanceToSqr(ClientState.domX, ClientState.domY, ClientState.domZ) < 4.0;
            if (own) { prevCam = mc.options.getCameraType(); mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT); }
        }
        ClientState.domAge++;
        if (ClientState.domAge >= ClientState.domMax) {
            ClientState.domActive = false;
            if (own && prevCam != null) mc.options.setCameraType(prevCam);
            own = false;
        }
    }

    private static void blk(PoseStack ps, MultiBufferSource bs, Block b, double x, double y, double z, double sx, double sy, double sz) {
        ps.pushPose();
        ps.translate(x, y, z);
        ps.scale((float) sx, (float) sy, (float) sz);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(b.defaultBlockState(), ps, bs, 0xF000F0, OverlayTexture.NO_OVERLAY);
        ps.popPose();
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || !ClientState.domActive) return;
        Minecraft mc = Minecraft.getInstance();
        float t = age(e.getPartialTick());
        float rise = Mth.clamp((t - 18f) / 22f, 0f, 1f);
        rise = 1f - (1f - rise) * (1f - rise);
        float fall = Mth.clamp((ClientState.domMax - t) / 10f, 0f, 1f);
        float k = rise * fall;
        if (k <= 0.01f) return;
        Vec3 cam = e.getCamera().getPosition();
        PoseStack ps = e.getPoseStack();
        MultiBufferSource.BufferSource bs = mc.renderBuffers().bufferSource();
        float dx = ClientState.domDx, dz = ClientState.domDz;

        ps.pushPose();
        ps.translate(ClientState.domX - cam.x, ClientState.domY - cam.y, ClientState.domZ - cam.z);

        // standing platform: blood-red disc with a dark rim under the caster
        ps.pushPose();
        ps.scale(1f, k, 1f);
        blk(ps, bs, Blocks.POLISHED_BLACKSTONE_BRICKS, -13, 0.01, -13, 26, 0.12, 26);
        blk(ps, bs, Blocks.RED_NETHER_BRICKS, -10, 0.13, -10, 20, 0.05, 20);
        blk(ps, bs, Blocks.CRYING_OBSIDIAN, -2, 0.18, -2, 4, 0.04, 4);

        // bone tusks ring
        for (int i = 0; i < 16; i++) {
            double a = Math.PI * 2 * i / 16;
            double h = 3.5 + (i % 3) * 1.6;
            ps.pushPose();
            ps.translate(Math.cos(a) * 12, 0, Math.sin(a) * 12);
            ps.mulPose(Axis.XP.rotationDegrees(-8f));
            blk(ps, bs, Blocks.BONE_BLOCK, -0.4, 0, -0.4, 0.8, h, 0.8);
            blk(ps, bs, Blocks.BONE_BLOCK, -0.25, h, -0.25, 0.5, 0.9, 0.5);
            ps.popPose();
        }

        // the shrine, behind the caster, facing them
        ps.pushPose();
        ps.translate(-dx * 18, 0, -dz * 18);
        ps.mulPose(Axis.YP.rotationDegrees((float) Math.toDegrees(Math.atan2(dx, dz))));
        blk(ps, bs, Blocks.POLISHED_BLACKSTONE_BRICKS, -9, 0, -6.5, 18, 1, 13);
        blk(ps, bs, Blocks.BLACKSTONE, -7, 1, -5, 14, 1, 10);
        blk(ps, bs, Blocks.RED_NETHER_BRICKS, -5, 2, -4, 10, 4.6, 8);
        blk(ps, bs, Blocks.BLACKSTONE, -1.3, 2, 3.9, 2.6, 3.4, 0.3);        // doorway
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2)
                blk(ps, bs, Blocks.BONE_BLOCK, sx * 5.4 - 0.5, 2, sz * 4.4 - 0.5, 1, 5.2, 1);
        blk(ps, bs, Blocks.BLACKSTONE, -8, 6.6, -6, 16, 0.8, 12);            // roof tier 1
        blk(ps, bs, Blocks.POLISHED_BLACKSTONE_BRICKS, -6, 7.4, -4.6, 12, 0.8, 9.2);
        blk(ps, bs, Blocks.BLACKSTONE, -4, 8.2, -3.2, 8, 0.8, 6.4);
        blk(ps, bs, Blocks.GILDED_BLACKSTONE, -0.6, 9.0, -3.6, 1.2, 1.2, 7.2); // ridge
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2)
                blk(ps, bs, Blocks.BONE_BLOCK, sx * 8 - 0.5, 7.2, sz * 6 - 0.5, 1, 1.4, 1); // upturned eaves
        ps.popPose();
        ps.popPose();

        ps.popPose();
        bs.endBatch();
    }
}
