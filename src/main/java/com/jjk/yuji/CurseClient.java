package com.jjk.yuji;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.Map;
import java.util.Set;

/**
 * Curses are vanilla mobs for AI/hitboxes, but on the client they are drawn as cursed-energy
 * creatures: 5 grade palettes, humanoid / beast bodies, horns + extra arms by grade.
 * Sukuna (boss / inner-world NPC) is drawn with the Sukuna skin.
 */
@Mod.EventBusSubscriber(modid = JJKMod.MODID, value = Dist.CLIENT)
public class CurseClient {
    public static final ModelLayerLocation[] LAYERS = new ModelLayerLocation[CurseModels.COUNT];
    static {
        for (int i = 0; i < CurseModels.COUNT; i++)
            LAYERS[i] = new ModelLayerLocation(new ResourceLocation(JJKMod.MODID, "curse_" + i), "main");
    }

    static EntityRendererProvider.Context ctx;
    static final ModelPart[] ROOTS = new ModelPart[CurseModels.COUNT];
    static PlayerModel<LivingEntity> sukunaModel;

    private static final ResourceLocation[] TEX = new ResourceLocation[5], GLOW = new ResourceLocation[5];
    static {
        for (int i = 0; i < 5; i++) {
            TEX[i] = new ResourceLocation(JJKMod.MODID, "textures/entity/curse_g" + i + ".png");
            GLOW[i] = new ResourceLocation(JJKMod.MODID, "textures/entity/curse_g" + i + "_glow.png");
        }
    }

    /** colour variants: each curse is tinted a bit differently */
    static final float[][] PALETTE = {{1f, 1f, 1f}, {1.25f, 0.8f, 0.8f}, {0.8f, 1.2f, 0.9f}, {0.85f, 0.9f, 1.3f}, {1.2f, 1.1f, 0.7f}, {1.1f, 0.8f, 1.25f}};

    private static final Set<EntityType<?>> BEASTS = Set.of(EntityType.SPIDER, EntityType.CAVE_SPIDER, EntityType.RAVAGER,
            EntityType.ZOGLIN, EntityType.SILVERFISH, EntityType.ENDERMITE);

    public static void reset(EntityRendererProvider.Context c) { ctx = c; java.util.Arrays.fill(ROOTS, null); sukunaModel = null; }

    // ---------------------------------------------------------------- events
    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent e) {
        if (e.getLevel().isClientSide()) ClientState.CURSES.remove(e.getEntity().getId());
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) { ClientState.CURSES.clear(); }

    /** Cursed-energy aura around every curse. */
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || ClientState.CURSES.isEmpty()) return;
        for (Map.Entry<Integer, int[]> en : ClientState.CURSES.entrySet()) {
            net.minecraft.world.entity.Entity ent = mc.level.getEntity(en.getKey());
            if (!(ent instanceof LivingEntity le) || !le.isAlive() || le.distanceToSqr(mc.player) > 48 * 48) continue;
            int g = en.getValue()[0];
            if (en.getValue()[1] >= 9) continue;
            if (g < 3 || mc.level.random.nextInt(5) != 0) continue;   // only strong curses leak a little dark energy
            double w = le.getBbWidth() * 0.6;
            mc.level.addParticle(ModParticles.BLACK.get(), le.getX() + (mc.level.random.nextDouble() - 0.5) * w * 2,
                    le.getY() + mc.level.random.nextDouble() * le.getBbHeight(), le.getZ() + (mc.level.random.nextDouble() - 0.5) * w * 2, 0, 0.02, 0);
        }
    }

    @SubscribeEvent
    public static void onRenderLiving(RenderLivingEvent.Pre<?, ?> e) {
        LivingEntity le = e.getEntity();
        if (le instanceof Player || ctx == null) return;
        int[] info = ClientState.CURSES.get(le.getId());
        if (info == null) return;
        e.setCanceled(true);
        render(le, info[0], info[1], e.getPartialTick(), e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight());
    }

    // ---------------------------------------------------------------- rendering
    static void render(LivingEntity le, int grade, int variant, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        Minecraft mc = Minecraft.getInstance();
        grade = Mth.clamp(grade, 0, 4);
        float body = Mth.rotLerp(pt, le.yBodyRotO, le.yBodyRot);
        float headYaw = Mth.rotLerp(pt, le.yHeadRotO, le.yHeadRot) - body;
        float headPitch = Mth.lerp(pt, le.xRotO, le.getXRot());
        float age = le.tickCount + pt;
        Vec3 mv = le.getDeltaMovement();
        float speed = Math.min(1f, (float) Math.sqrt(mv.x * mv.x + mv.z * mv.z) * 4.5f);
        float swing = age * 0.75f;
        float att = le.getAttackAnim(pt);
        boolean angry = le instanceof Mob mob && mob.getTarget() != null;
        int overlay = LivingEntityRenderer.getOverlayCoords(le, 0f);

        // name tag
        if (le.isCustomNameVisible() && mc.getEntityRenderDispatcher().distanceToSqr(le) < 576) {
            ps.pushPose();
            ps.translate(0, le.getBbHeight() + 0.5f, 0);
            ps.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
            ps.scale(-0.025f, -0.025f, 0.025f);
            Matrix4f mat = ps.last().pose();
            Font f = mc.font;
            Component c = le.getDisplayName();
            f.drawInBatch(c, -f.width(c) / 2f, 0, 0xFFFFFFFF, false, mat, buf, Font.DisplayMode.NORMAL, 0x40000000, light);
            ps.popPose();
        }

        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(180f - body));
        if (le.deathTime > 0) {
            float f = (le.deathTime + pt - 1f) / 20f * 1.6f;
            ps.mulPose(Axis.ZP.rotationDegrees(Math.min(1f, (float) Math.sqrt(f)) * 90f));
        }
        ps.scale(-1f, -1f, 1f);

        if (variant >= 7) { // Sukuna himself and the friendly NPCs (Gojo, Shoko) use the player model + their skin
            if (le.isInvisible()) { ps.popPose(); return; }   // the original NPC hides while its sparring double fights
            float s = variant <= 8 ? le.getBbHeight() / 1.9f : JJKPlayerRenderer.NPC_SCALE[Math.min(variant, 22)];
            ps.scale(0.9375f * s, 0.9375f * s, 0.9375f * s);
            ps.translate(0, -1.501f, 0);
            if (sukunaModel == null) sukunaModel = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false);
            sukunaModel.young = false;
            sukunaModel.attackTime = att;
            sukunaModel.setupAnim(le, swing, speed, age, headYaw, headPitch);
            if (variant == 7) { sukunaModel.rightArm.xRot -= 0.6f; sukunaModel.leftArm.xRot -= 0.3f; }
            ResourceLocation skin = JJKPlayerRenderer.NPC_SKIN[Math.min(variant, 22)];
            sukunaModel.renderToBuffer(ps, buf.getBuffer(RenderType.entityTranslucent(skin)), light, overlay, 1f, 1f, 1f, 1f);
            ps.popPose();
            return;
        }

        int idx = CurseModels.index(grade, variant);
        CurseModels.Rec rec = CurseModels.rec(idx);
        if (ROOTS[idx] == null) ROOTS[idx] = ctx.bakeLayer(LAYERS[idx]);
        ModelPart root = ROOTS[idx];
        float sH = le.getBbHeight() * 16f / rec.h, sW = le.getBbWidth() * 16f / rec.w;
        float s = Mth.clamp(0.5f * (sH + sW), 0.35f, 4f);
        int eid = le.getId();
        s *= (0.85f + 0.1f * grade) * (0.92f + 0.017f * Math.floorMod(eid, 10));   // stronger grade = bigger, every curse a bit different
        ps.scale(s, s, s);
        ps.translate(0, -1.501f, 0);

        animate(root, rec, age, swing, speed, att, angry, headYaw, headPitch);

        float alpha = le.isInvisible() ? 0.3f : 1.0f;
        VertexConsumer main = buf.getBuffer(RenderType.entityTranslucent(TEX[grade]));
        float[] pal = PALETTE[Math.floorMod(eid / 3, PALETTE.length)];
        root.render(ps, main, light, overlay, Math.min(1f, rec.tint[0] * 0.8f * pal[0]), Math.min(1f, rec.tint[1] * 0.8f * pal[1]), Math.min(1f, rec.tint[2] * 0.8f * pal[2]), alpha);
        VertexConsumer glow = buf.getBuffer(RenderType.eyes(GLOW[grade]));
        root.render(ps, glow, 0xF000F0, OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f);
        ps.popPose();
    }

    /** Data-driven animation: every part knows its kind (arm, leg, wing, tentacle, head...). */
    private static void animate(ModelPart root, CurseModels.Rec rec, float age, float swing, float speed, float att,
                                boolean angry, float headYaw, float headPitch) {
        float sw = Mth.sin(att * (float) Math.PI);
        float breathe = Mth.sin(age * 0.12f) * 0.04f;
        float hov = rec.hover ? -(4f + 1.5f * Mth.sin(age * 0.1f)) : 0f;
        float rad = (float) Math.PI / 180f;
        for (int i = 0; i < rec.names.size(); i++) {
            ModelPart m = root.getChild(rec.names.get(i));
            float[] b = rec.base.get(i);
            m.x = b[0]; m.y = b[1] + hov; m.z = b[2];
            m.xRot = b[3]; m.yRot = b[4]; m.zRot = b[5];
            float ph = i * 0.9f;
            switch (rec.kinds.get(i)) {
                case CurseModels.ARM_R -> {
                    m.xRot += Mth.cos(swing + (float) Math.PI) * speed - sw * 1.8f + breathe + (angry ? -1.0f : 0f);
                    m.zRot += 0.05f + Mth.cos(age * 0.09f) * 0.05f;
                }
                case CurseModels.ARM_L -> {
                    m.xRot += Mth.cos(swing) * speed - sw * 1.2f - breathe + (angry ? -1.0f : 0f);
                    m.zRot += -0.05f - Mth.cos(age * 0.09f) * 0.05f;
                }
                case CurseModels.LEG_A -> m.xRot += Mth.cos(swing) * 1.3f * speed;
                case CurseModels.LEG_B -> m.xRot += -Mth.cos(swing) * 1.3f * speed;
                case CurseModels.SWAY -> { m.zRot += Mth.sin(age * 0.11f + ph) * 0.18f; m.xRot += Mth.sin(age * 0.13f + ph * 1.7f) * 0.12f; }
                case CurseModels.FLAP -> m.zRot += (b[0] < 0 ? 1f : -1f) * Mth.sin(age * 0.8f + (i % 2) * 0.6f) * 0.5f;
                case CurseModels.SPIN -> m.yRot += age * 0.07f;
                case CurseModels.HEAD -> { m.yRot += headYaw * rad; m.xRot += headPitch * rad + (att > 0 ? -sw * 0.6f : 0f); }
                case CurseModels.TAIL -> m.yRot += Mth.sin(age * 0.2f + ph) * 0.4f;
                case CurseModels.SEG -> m.yRot += Mth.sin(age * 0.25f - ph) * 0.3f;
                default -> { }
            }
        }
    }
}
