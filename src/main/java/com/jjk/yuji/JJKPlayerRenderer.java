package com.jjk.yuji;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Player renderer used for the local player when a JJK skin or a combat animation is active. */
public class JJKPlayerRenderer extends PlayerRenderer {
    public static final ResourceLocation YUJI = new ResourceLocation(JJKMod.MODID, "textures/skin/yuji.png");
    public static final ResourceLocation YUJI_MARKED = new ResourceLocation(JJKMod.MODID, "textures/skin/yuji_marked.png");
    public static final ResourceLocation YUJI_MARKS_RED = new ResourceLocation(JJKMod.MODID, "textures/skin/yuji_marks_red.png");
    public static final ResourceLocation YUJI_RED = new ResourceLocation(JJKMod.MODID, "textures/skin/yuji_red.png");
    public static final ResourceLocation SUKUNA = new ResourceLocation(JJKMod.MODID, "textures/skin/sukuna.png");
    public static final ResourceLocation GOJO = new ResourceLocation(JJKMod.MODID, "textures/skin/gojo.png");
    public static final ResourceLocation SHOKO = new ResourceLocation(JJKMod.MODID, "textures/skin/shoko.png");
    /** NPC / boss skins by variant id: 7,8 Sukuna, 9 Gojo, 10 Shoko, 11 Yaga, 12 Nanami, 13 Megumi, 14 Nobara, 15 Maki, 16 Todo, 17 Hanami, 18 Jogo, 19 Mahito, 20 Choso */
    public static final ResourceLocation[] NPC_SKIN = new ResourceLocation[25];
    public static final float[] NPC_SCALE = {1, 1, 1, 1, 1, 1, 1, 1, 1, 1.1f, 0.95f, 1f, 1.1f, 0.98f, 0.92f, 1f, 1.2f, 1.1f, 1f, 1f, 1.08f, 1.04f, 1f, 1.0f, 1.12f};
    static {
        String[] n = {null, null, null, null, null, null, null, "sukuna", "sukuna", "gojo", "shoko", "yaga", "nanami", "megumi", "nobara", "maki", "todo", "hanami", "jogo", "mahito", "choso", "yuki", "meguna", "eso", "kechizu"};
        for (int i = 7; i < 25; i++) NPC_SKIN[i] = new ResourceLocation(JJKMod.MODID, "textures/skin/" + n[i] + ".png");
    }

    static EntityRendererProvider.Context ctx;
    private static JJKPlayerRenderer wide, slim;

    public static void reset(EntityRendererProvider.Context c) { ctx = c; wide = null; slim = null; }

    public static boolean skinActive() { return ClientState.sukuna || ClientState.charSukuna || ClientState.charYuji || ClientState.tfTicks > 0 || ClientState.mgTicks > 0; }

    public static JJKPlayerRenderer get(boolean isSlim) {
        if (ctx == null) return null;
        if (isSlim) { if (slim == null) slim = new JJKPlayerRenderer(ctx, true); return slim; }
        if (wide == null) wide = new JJKPlayerRenderer(ctx, false);
        return wide;
    }

    private JJKPlayerRenderer(EntityRendererProvider.Context c, boolean s) {
        super(c, s);
        this.model = new JJKModel(c.bakeLayer(s ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), s);
        this.addLayer(new AuraLayer(this));
    }

    @Override
    public ResourceLocation getTextureLocation(AbstractClientPlayer p) {
        if (p == Minecraft.getInstance().player) {
            if (ClientState.tfTicks > 0) { int st = CineClient.tfStage(); return st == 0 ? YUJI : (st == 1 ? YUJI_MARKED : (st == 2 ? YUJI_RED : SUKUNA)); }
            if (ClientState.mgTicks > 0) { int st = CineClient.mgStage(); return st == 0 ? YUJI : (st == 1 ? YUJI_MARKS_RED : SUKUNA); }
            if (ClientState.sukuna || ClientState.charSukuna) return SUKUNA;
            if (ClientState.charYuji) return ClientState.form == 1 ? YUJI_MARKED : ClientState.form == 2 ? YUJI_RED : ClientState.form == 3 ? YUJI_MARKS_RED : YUJI;
        }
        else if (p != null) {
            Integer mode = ClientState.SKINS.get(p.getUUID());
            if (mode != null) return mode == 2 ? SUKUNA : YUJI;
        }
        return super.getTextureLocation(p);
    }

    /** Player model with fight poses: jabs, uppercut, kicks, slash, hand signs, bow draw. */
    public static class JJKModel extends PlayerModel<AbstractClientPlayer> {
        public JJKModel(ModelPart root, boolean slim) { super(root, slim); }

        @Override
        public void setupAnim(AbstractClientPlayer e, float ls, float lsp, float age, float hy, float hp) {
            super.setupAnim(e, ls, lsp, age, hy, hp);
            if (e == Minecraft.getInstance().player && ClientState.training) {   // push-up arms
                float bb = TrainingClient.bob(age - (float) Math.floor(age));
                rightArm.xRot = -(float) Math.PI / 2f + 0.5f * bb; leftArm.xRot = -(float) Math.PI / 2f + 0.5f * bb;
                rightArm.zRot = 0.08f; leftArm.zRot = -0.08f;
                rightSleeve.copyFrom(rightArm); leftSleeve.copyFrom(leftArm);
                return;
            }
            if (e == Minecraft.getInstance().player && ClientState.animTicks <= 0 && ClientState.active && ClientState.combat) {   // fighting stance
                boolean sk = ClientState.sukuna || ClientState.charSukuna;
                float br = Mth.sin(age * 0.12f);
                if (sk) {   // Sukuna: loose, unbothered, one hand lifted
                    rightArm.xRot = -0.35f + 0.04f * br; rightArm.zRot = 0.35f; leftArm.xRot = 0.1f; leftArm.zRot = -0.18f - 0.03f * br;
                    head.zRot = 0.07f; body.yRot = 0.1f;
                } else {    // Yuji: fists up, weight shifting
                    float sh = Mth.sin(age * 0.2f);
                    rightArm.xRot = -1.05f + 0.05f * sh; rightArm.yRot = -0.45f; leftArm.xRot = -1.3f - 0.05f * sh; leftArm.yRot = 0.5f;
                    body.yRot = -0.22f; body.xRot = 0.08f + 0.02f * br; head.xRot += 0.06f;
                    rightLeg.xRot += 0.25f; leftLeg.xRot -= 0.25f; rightLeg.yRot = -0.1f; leftLeg.yRot = 0.12f;
                }
                leftSleeve.copyFrom(leftArm); rightSleeve.copyFrom(rightArm); leftPants.copyFrom(leftLeg); rightPants.copyFrom(rightLeg); jacket.copyFrom(body);
                return;
            }
            if (e != Minecraft.getInstance().player || ClientState.animTicks <= 0) return;
            float pt = age - (float) Math.floor(age);
            float t = ClientState.animProg(pt);
            float k = Mth.sin((float) Math.PI * t);
            float HALF = (float) Math.PI / 2f;
            switch (ClientState.animKind) {
                case 1 -> { // right punch: draw the arm back like the anime, left hand on the fist, then thrust
                    float wd = Mth.clamp(t / 0.4f, 0f, 1f), th = Mth.clamp((t - 0.4f) / 0.3f, 0f, 1f), coil = wd * (1f - th);
                    rightArm.xRot = Mth.lerp(th, 0.75f * coil, -HALF - 0.15f); rightArm.yRot = Mth.lerp(th, -0.4f * coil, -0.25f);
                    body.yRot = 0.6f * coil - 0.45f * th * (1f - 0.4f * (t - 0.7f > 0 ? 1f : 0f));
                    leftArm.xRot = -1.15f * coil - 0.7f * th * (1f - th); leftArm.yRot = -1.0f * coil + 0.4f * th;
                    head.xRot += 0.08f * coil;
                }
                case 8 -> { // left punch, same wind-up mirrored
                    float wd = Mth.clamp(t / 0.4f, 0f, 1f), th = Mth.clamp((t - 0.4f) / 0.3f, 0f, 1f), coil = wd * (1f - th);
                    leftArm.xRot = Mth.lerp(th, 0.75f * coil, -HALF - 0.15f); leftArm.yRot = Mth.lerp(th, 0.4f * coil, 0.25f);
                    body.yRot = -0.6f * coil + 0.45f * th;
                    rightArm.xRot = -1.15f * coil - 0.7f * th * (1f - th); rightArm.yRot = 1.0f * coil - 0.4f * th;
                }
                case 11 -> { // uppercut: crouch then rising arm
                    float lift = t < 0.3f ? -t / 0.3f : (t - 0.3f) / 0.7f;
                    rightArm.xRot = -2.9f * Mth.clamp(lift + 0.6f, 0f, 1f) * k * 1.2f; body.xRot = 0.35f * (1f - t) * k;
                    rightLeg.xRot = -0.5f * k; leftLeg.xRot = 0.6f * k; leftArm.xRot = -0.8f * k;
                }
                case 12, 2 -> { // spin / flying kick
                    rightLeg.xRot = -1.75f * k; leftLeg.xRot = 0.5f * k;
                    leftArm.zRot = -1.2f * k; rightArm.zRot = 1.2f * k; body.xRot = 0.2f * k;
                }
                case 3 -> { // strike rush: rapid alternating punches
                    float w = Mth.sin(t * 40f);
                    rightArm.xRot = -HALF + 0.4f * w; leftArm.xRot = -HALF - 0.4f * w; body.yRot = 0.3f * w;
                }
                case 4 -> { // black flash: big wind-up then cross
                    float wind = Mth.clamp(t / 0.35f, 0f, 1f), thrust = Mth.clamp((t - 0.35f) / 0.25f, 0f, 1f);
                    float rot = wind * (1f - thrust);
                    rightArm.xRot = Mth.lerp(thrust, 1.1f * rot, -HALF - 0.1f);
                    rightArm.yRot = -0.5f * thrust; body.yRot = 0.6f * rot - 0.7f * thrust;
                    leftArm.xRot = -1.15f * rot - 0.5f * k * thrust; leftArm.yRot = -1.0f * rot + 0.6f * thrust;   // left hand rests on the right fist while it charges
                    head.xRot += 0.1f * rot;
                }
                case 5 -> { // slash sweep (Dismantle / Cleave)
                    rightArm.xRot = -1.4f; rightArm.zRot = 1.6f - 2.3f * t; rightArm.yRot = -0.4f * k;
                    body.yRot = -0.5f + 1.0f * t;
                }
                case 6 -> { rightArm.xRot = -1.1f * k; leftArm.xRot = -1.1f * k; rightArm.yRot = -0.6f * k; leftArm.yRot = 0.6f * k; }
                case 7 -> { rightArm.xRot = -HALF * k; rightArm.zRot = 0.2f * k; }
                case 9 -> { // domain hand sign: hands raised and pressed together
                    float up = Mth.clamp(t / 0.15f, 0f, 1f) * (1f - Mth.clamp((t - 0.9f) / 0.1f, 0f, 1f));
                    rightArm.xRot = -1.25f * up; leftArm.xRot = -1.25f * up;
                    rightArm.yRot = -0.62f * up; leftArm.yRot = 0.62f * up;
                    rightArm.zRot = 0.1f * up; leftArm.zRot = -0.1f * up;
                    head.xRot += 0.1f * up;
                }
                case 10 -> { // Fuga: left arm points, right hand draws the string, then releases
                    float draw = Mth.clamp(t / 0.66f, 0f, 1f), rel = t > 0.66f ? Mth.clamp((t - 0.66f) / 0.12f, 0f, 1f) : 0f;
                    leftArm.xRot = -HALF + 0.05f; leftArm.yRot = 0.15f;
                    rightArm.xRot = -HALF + 0.1f; rightArm.yRot = -1.0f * draw * (1f - rel) - 0.1f;
                    body.yRot = -0.35f * (1f - rel * 0.6f);
                }
                case 15 -> { // Sukuna: diagonal open-hand cut, right hand
                    rightArm.xRot = -1.3f; rightArm.zRot = 1.7f - 2.4f * t; rightArm.yRot = -0.3f * k;
                    body.yRot = -0.5f + 0.9f * t; leftArm.xRot = 0.4f * k;
                }
                case 16 -> { // Sukuna: reverse cut, left hand
                    leftArm.xRot = -1.3f; leftArm.zRot = -1.7f + 2.4f * t; leftArm.yRot = 0.3f * k;
                    body.yRot = 0.5f - 0.9f * t; rightArm.xRot = 0.4f * k;
                }
                case 17 -> { // Sukuna: palm thrust
                    rightArm.xRot = -HALF * k - 0.1f; rightArm.yRot = -0.15f * k; body.xRot = 0.12f * k; body.yRot = -0.3f * k;
                    leftArm.xRot = 0.6f * k; leftArm.zRot = -0.5f * k;
                }
                case 18 -> { // Sukuna: low sweeping kick
                    rightLeg.xRot = -1.45f * k; rightLeg.yRot = 0.9f * k; leftLeg.xRot = 0.35f * k;
                    leftArm.zRot = -1.0f * k; rightArm.zRot = 1.0f * k; body.yRot = -0.9f * k;
                }
                case 19 -> { // Sukuna: crossed cleave
                    float cr = Mth.clamp(t / 0.4f, 0f, 1f);
                    rightArm.xRot = -1.5f; rightArm.zRot = 1.7f - 2.3f * cr; rightArm.yRot = -0.2f * k;
                    leftArm.xRot = -1.5f; leftArm.zRot = -1.7f + 2.3f * cr; leftArm.yRot = 0.2f * k;
                    body.xRot = 0.15f * k;
                }
                case 20 -> { // hand on the ground (soul ground cut)
                    rightArm.xRot = -0.4f - 1.1f * k; body.xRot = 0.85f * k; head.xRot = -0.5f * k;
                    rightLeg.xRot = -0.9f * k; leftLeg.xRot = -0.2f * k; leftArm.xRot = 0.5f * k;
                }
                case 21 -> { // hand over the face, head thrown back: the laugh
                    float sh = Mth.sin(age * 1.6f) * 0.05f;
                    rightArm.xRot = -2.7f; rightArm.yRot = -0.55f; rightArm.zRot = 0.15f;
                    head.xRot = -0.5f + sh; body.xRot = -0.12f + sh; leftArm.zRot = -0.25f;
                }
                case 27 -> { // perfect block: forearms crossed in front of the face, braced
                    float br2 = Mth.clamp(t / 0.25f, 0f, 1f);
                    rightArm.xRot = -1.5f * br2; leftArm.xRot = -1.5f * br2;
                    rightArm.yRot = 0.9f * br2; leftArm.yRot = -0.9f * br2;
                    body.xRot = 0.15f * br2; head.xRot += 0.1f * br2;
                    rightLeg.xRot = -0.3f * br2; leftLeg.xRot = 0.4f * br2;
                }
                case 28 -> { // transformation: arms thrown back and down, chest out, head up while the energy erupts
                    float up2 = Mth.clamp(t / 0.35f, 0f, 1f);
                    rightArm.xRot = 0.4f * up2; leftArm.xRot = 0.4f * up2;
                    rightArm.zRot = 0.9f * up2; leftArm.zRot = -0.9f * up2;
                    head.xRot -= 0.6f * up2; body.xRot = -0.15f * up2;
                    rightLeg.zRot = 0.2f * up2; leftLeg.zRot = -0.2f * up2;
                }
                case 26 -> { // cursed nuke: palms pushed out front while the energy gathers, body braced back, then a recoil on release
                    float ch = Mth.clamp(t / 0.6f, 0f, 1f), rc = Mth.clamp((t - 0.6f) / 0.15f, 0f, 1f);
                    rightArm.xRot = -1.5f; leftArm.xRot = -1.5f;
                    rightArm.yRot = 0.12f - 0.1f * ch; leftArm.yRot = -0.12f + 0.1f * ch;
                    body.xRot = -0.1f * ch + 0.25f * rc; head.xRot += 0.05f;
                    rightLeg.xRot = -0.4f; leftLeg.xRot = 0.5f;
                }
                case 25 -> { // rush finisher: both hands raised overhead, then brought down hard
                    float up = Mth.clamp(t / 0.5f, 0f, 1f), sl = Mth.clamp((t - 0.5f) / 0.2f, 0f, 1f);
                    float arm = Mth.lerp(sl, -2.9f * up, -0.4f);
                    rightArm.xRot = arm; leftArm.xRot = arm;
                    rightArm.zRot = 0.15f * (1f - sl); leftArm.zRot = -0.15f * (1f - sl);
                    body.xRot = Mth.lerp(sl, -0.2f * up, 0.55f); head.xRot += 0.3f * sl;
                    rightLeg.xRot = -0.5f * up; leftLeg.xRot = 0.5f * up;
                }
                case 23 -> { // flicker dash: arms swept back, body horizontal
                    rightArm.xRot = 0.9f * k; leftArm.xRot = 0.9f * k; body.xRot = 0.35f * k;
                    rightLeg.xRot = -0.6f * k; leftLeg.xRot = 0.8f * k;
                }
                case 24 -> { // cursed burst: arms thrown open
                    rightArm.zRot = 1.5f * k; leftArm.zRot = -1.5f * k; rightArm.xRot = -0.3f * k; leftArm.xRot = -0.3f * k; head.xRot -= 0.3f * k;
                }
                case 13 -> { // possession: arms clench, head jerks, body shudders
                    float sh = Mth.sin(age * 2.6f) * 0.06f;
                    rightArm.xRot = -0.5f + sh; leftArm.xRot = -0.5f - sh; rightArm.zRot = 0.25f; leftArm.zRot = -0.25f;
                    head.xRot = 0.35f + sh * 2f; head.zRot = sh * 3f; body.xRot = 0.15f;
                }
                case 14 -> { // collapse: limp limbs
                    rightArm.xRot = 0.2f; leftArm.xRot = 0.2f; rightArm.zRot = 0.5f; leftArm.zRot = -0.5f;
                    head.xRot = -0.3f; rightLeg.xRot = 0.1f; leftLeg.xRot = -0.1f;
                }
                default -> { }
            }
            leftSleeve.copyFrom(leftArm); rightSleeve.copyFrom(rightArm);
            leftPants.copyFrom(leftLeg); rightPants.copyFrom(rightLeg);
            jacket.copyFrom(body);
        }
    }
}
