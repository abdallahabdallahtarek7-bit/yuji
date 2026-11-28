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
    public static final ModelLayerLocation HUMAN = new ModelLayerLocation(new ResourceLocation(JJKMod.MODID, "curse_humanoid"), "main");
    public static final ModelLayerLocation BEAST = new ModelLayerLocation(new ResourceLocation(JJKMod.MODID, "curse_beast"), "main");

    static EntityRendererProvider.Context ctx;
    static ModelPart human, beast;
    static PlayerModel<LivingEntity> sukunaModel;

    private static final ResourceLocation[] TEX = new ResourceLocation[5], GLOW = new ResourceLocation[5];
    static {
        for (int i = 0; i < 5; i++) {
            TEX[i] = new ResourceLocation(JJKMod.MODID, "textures/entity/curse_g" + i + ".png");
            GLOW[i] = new ResourceLocation(JJKMod.MODID, "textures/entity/curse_g" + i + "_glow.png");
        }
    }

    private static final Set<EntityType<?>> BEASTS = Set.of(EntityType.SPIDER, EntityType.CAVE_SPIDER, EntityType.RAVAGER,
            EntityType.ZOGLIN, EntityType.SILVERFISH, EntityType.ENDERMITE);

    public static void reset(EntityRendererProvider.Context c) { ctx = c; human = null; beast = null; sukunaModel = null; }

    // ---------------------------------------------------------------- model definitions
    public static LayerDefinition humanDef() {
        MeshDefinition m = new MeshDefinition();
        PartDefinition r = m.getRoot();
        PartDefinition head = r.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -8, -4, 8, 8, 8), PartPose.ZERO);
        head.addOrReplaceChild("hornR", CubeListBuilder.create().texOffs(32, 0).addBox(-1, -5, -1, 2, 5, 2), PartPose.offsetAndRotation(-3, -7, -1, -0.5f, 0, -0.35f));
        head.addOrReplaceChild("hornL", CubeListBuilder.create().texOffs(32, 0).addBox(-1, -5, -1, 2, 5, 2), PartPose.offsetAndRotation(3, -7, -1, -0.5f, 0, 0.35f));
        head.addOrReplaceChild("crown", CubeListBuilder.create().texOffs(24, 32).addBox(-1, -6, -1, 2, 6, 2), PartPose.offset(0, -8, 0));
        PartDefinition body = r.addOrReplaceChild("body", CubeListBuilder.create().texOffs(16, 16).addBox(-4, 0, -2, 8, 12, 4), PartPose.ZERO);
        body.addOrReplaceChild("ridge", CubeListBuilder.create().texOffs(24, 32).addBox(-1, 1, 2, 2, 10, 2), PartPose.ZERO);
        body.addOrReplaceChild("armR2", CubeListBuilder.create().texOffs(40, 16).addBox(-1, 0, -2, 3, 11, 3), PartPose.offset(-5, 5, 0));
        body.addOrReplaceChild("armL2", CubeListBuilder.create().texOffs(40, 16).mirror().addBox(-2, 0, -2, 3, 11, 3), PartPose.offset(5, 5, 0));
        r.addOrReplaceChild("armR", CubeListBuilder.create().texOffs(40, 16).addBox(-3, -2, -2, 4, 12, 4), PartPose.offset(-5, 2, 0));
        r.addOrReplaceChild("armL", CubeListBuilder.create().texOffs(40, 16).mirror().addBox(-1, -2, -2, 4, 12, 4), PartPose.offset(5, 2, 0));
        r.addOrReplaceChild("legR", CubeListBuilder.create().texOffs(0, 16).addBox(-2, 0, -2, 4, 12, 4), PartPose.offset(-1.9f, 12, 0));
        r.addOrReplaceChild("legL", CubeListBuilder.create().texOffs(0, 16).mirror().addBox(-2, 0, -2, 4, 12, 4), PartPose.offset(1.9f, 12, 0));
        return LayerDefinition.create(m, 64, 64);
    }

    public static LayerDefinition beastDef() {
        MeshDefinition m = new MeshDefinition();
        PartDefinition r = m.getRoot();
        r.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-4, -3, -7, 8, 6, 14), PartPose.offset(0, 16, 0));
        PartDefinition head = r.addOrReplaceChild("head", CubeListBuilder.create().texOffs(32, 0).addBox(-3, -3, -6, 6, 6, 6), PartPose.offset(0, 15, -7));
        head.addOrReplaceChild("hornR", CubeListBuilder.create().texOffs(32, 0).addBox(-1, -5, -1, 2, 5, 2), PartPose.offsetAndRotation(-2, -2, -4, -0.4f, 0, -0.3f));
        head.addOrReplaceChild("hornL", CubeListBuilder.create().texOffs(32, 0).addBox(-1, -5, -1, 2, 5, 2), PartPose.offsetAndRotation(2, -2, -4, -0.4f, 0, 0.3f));
        r.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(0, 22).addBox(-1.5f, -1.5f, 0, 3, 3, 12), PartPose.offset(0, 15, 7));
        r.addOrReplaceChild("spikes", CubeListBuilder.create().texOffs(24, 32).addBox(-1, -7, -4, 2, 5, 2).texOffs(24, 32).addBox(-1, -7, 1, 2, 5, 2), PartPose.offset(0, 13, 0));
        String[] n = {"legFR", "legFL", "legBR", "legBL"};
        float[][] pos = {{-3.5f, 17, -5}, {3.5f, 17, -5}, {-3.5f, 17, 5}, {3.5f, 17, 5}};
        for (int i = 0; i < 4; i++)
            r.addOrReplaceChild(n[i], CubeListBuilder.create().texOffs(0, 40).addBox(-1, 0, -1, 2, 7, 2), PartPose.offset(pos[i][0], pos[i][1], pos[i][2]));
        return LayerDefinition.create(m, 64, 64);
    }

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
            if (mc.level.random.nextInt(g >= 3 ? 1 : 2) != 0) continue;
            double w = le.getBbWidth() * 0.6;
            mc.level.addParticle(g >= 3 ? ModParticles.RED.get() : ModParticles.CURSED.get(),
                    le.getX() + (mc.level.random.nextDouble() - 0.5) * w * 2, le.getY() + mc.level.random.nextDouble() * le.getBbHeight(),
                    le.getZ() + (mc.level.random.nextDouble() - 0.5) * w * 2, 0, 0.03 + g * 0.01, 0);
            if (g == 4 && mc.level.random.nextInt(3) == 0)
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
        if (human == null) { human = ctx.bakeLayer(HUMAN); beast = ctx.bakeLayer(BEAST); }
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

        if (variant >= 7) { // Sukuna himself
            float s = le.getBbHeight() / 1.9f;
            ps.scale(0.9375f * s, 0.9375f * s, 0.9375f * s);
            ps.translate(0, -1.501f, 0);
            if (sukunaModel == null) sukunaModel = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false);
            sukunaModel.young = false;
            sukunaModel.attackTime = att;
            sukunaModel.setupAnim(le, swing, speed, age, headYaw, headPitch);
            if (angry || variant == 7) { sukunaModel.rightArm.xRot -= 0.6f; sukunaModel.leftArm.xRot -= 0.3f; }
            sukunaModel.renderToBuffer(ps, buf.getBuffer(RenderType.entityTranslucent(JJKPlayerRenderer.SUKUNA)), light, overlay, 1f, 1f, 1f, 1f);
            ps.popPose();
            return;
        }

        boolean beastBody = BEASTS.contains(le.getType());
        ModelPart root = beastBody ? beast : human;
        float s = beastBody ? Mth.clamp(le.getBbWidth() / 0.75f, 0.45f, 3.2f) : Mth.clamp(le.getBbHeight() / 2.0f, 0.5f, 1.5f);
        if (variant == 6) s *= 1.1f;
        ps.scale(s, s, s);
        ps.translate(0, -1.501f, 0);

        animate(root, beastBody, grade, variant, age, swing, speed, att, angry, headYaw, headPitch);

        float alpha = le.isInvisible() ? 0.3f : 0.92f;
        VertexConsumer main = buf.getBuffer(RenderType.entityTranslucent(TEX[grade]));
        root.render(ps, main, light, overlay, 1f, 1f, 1f, alpha);
        VertexConsumer glow = buf.getBuffer(RenderType.eyes(GLOW[grade]));
        root.render(ps, glow, 0xF000F0, OverlayTexture.NO_OVERLAY, 1f, 1f, 1f, 1f);
        ps.popPose();
    }

    private static void animate(ModelPart r, boolean beastBody, int g, int variant, float age, float swing, float speed, float att,
                                boolean angry, float headYaw, float headPitch) {
        ModelPart head = r.getChild("head");
        head.yRot = headYaw * ((float) Math.PI / 180f);
        head.xRot = headPitch * ((float) Math.PI / 180f);
        head.getChild("hornR").visible = g >= 2; head.getChild("hornL").visible = g >= 2;
        if (!beastBody) head.getChild("crown").visible = g >= 4;
        float breathe = Mth.sin(age * 0.12f) * 0.04f;
        if (beastBody) {
            r.getChild("spikes").visible = g >= 3;
            r.getChild("legFR").xRot = Mth.cos(swing) * 1.2f * speed; r.getChild("legBL").xRot = Mth.cos(swing) * 1.2f * speed;
            r.getChild("legFL").xRot = -Mth.cos(swing) * 1.2f * speed; r.getChild("legBR").xRot = -Mth.cos(swing) * 1.2f * speed;
            r.getChild("tail").yRot = Mth.sin(age * 0.2f) * 0.4f; r.getChild("tail").xRot = -0.3f + breathe;
            r.getChild("body").xRot = breathe;
            head.xRot += att > 0 ? -Mth.sin(att * (float) Math.PI) * 0.7f : 0f;
            return;
        }
        ModelPart body = r.getChild("body");
        body.getChild("armR2").visible = g >= 3; body.getChild("armL2").visible = g >= 3;
        body.getChild("ridge").visible = g >= 1;
        float sw = Mth.sin(att * (float) Math.PI);
        float base = angry ? -1.15f : 0f;
        ModelPart aR = r.getChild("armR"), aL = r.getChild("armL");
        aR.xRot = base + Mth.cos(swing + (float) Math.PI) * 1.0f * speed - sw * 1.8f + breathe;
        aL.xRot = base + Mth.cos(swing) * 1.0f * speed - sw * 1.2f - breathe;
        aR.zRot = 0.05f + Mth.cos(age * 0.09f) * 0.05f; aL.zRot = -0.05f - Mth.cos(age * 0.09f) * 0.05f;
        r.getChild("legR").xRot = Mth.cos(swing) * 1.3f * speed; r.getChild("legL").xRot = -Mth.cos(swing) * 1.3f * speed;
        body.getChild("armR2").xRot = -0.9f + Mth.sin(age * 0.2f) * 0.25f + (angry ? -0.4f : 0f);
        body.getChild("armL2").xRot = -0.9f - Mth.sin(age * 0.2f) * 0.25f + (angry ? -0.4f : 0f);
        body.getChild("armR2").zRot = 0.5f; body.getChild("armL2").zRot = -0.5f;
    }
}
