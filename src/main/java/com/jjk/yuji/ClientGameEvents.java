package com.jjk.yuji;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = JJKMod.MODID, value = Dist.CLIENT)
public class ClientGameEvents {

    static final String[] LABEL = {"Z", "X", "C", "V", "R", "H", "J", "B", "Y", "U"};
    static final String[] NAMES = {"Rush", "Fist", "Kick", "Focus", "Dismantle", "Cleave", "Fuga", "Domain", "Soul Hit", "Soul Sense"};
    private static boolean pushed = false;

    private static float ease() {
        if (ClientState.cutTicks <= 0) return 0f;
        return Math.min(1f, Math.min(ClientState.cutTicks, ClientState.cutMax - ClientState.cutTicks) / 8f);
    }

    /** strike curve: the hit snaps out in the first third, then recovers slowly (punchier than a plain sine wave) */
    private static float snap(float p) {
        if (p < 0.3f) { float u = p / 0.3f; return 1f - (1f - u) * (1f - u); }
        float u = (p - 0.3f) / 0.7f;
        return 1f - u * u * (3f - 2f * u);
    }

    private static float animProg(float pt) {
        if (ClientState.animTicks <= 0) return 0f;
        return Mth.clamp(1f - (ClientState.animTicks - pt) / ClientState.animMax, 0f, 1f);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (ClientState.cutTicks > 0) ClientState.cutTicks--;
        if (ClientState.punch > 0) ClientState.punch--;
        if (ClientState.animTicks > 0) ClientState.animTicks--;
        if (ClientState.bfTicks > 0) ClientState.bfTicks--;
        if (ClientState.dashCd > 0) ClientState.dashCd--;
        if (ClientState.burstCd > 0) ClientState.burstCd--;
        AuraFx.tick(mc);

        if (ClientState.openDeal) {
            ClientState.openDeal = false;
            ClientState.dialogEntity = -1;
            mc.setScreen(new SukunaScreen(0, true));
        }
        if (ClientState.openDialog >= 0) {
            int npc = ClientState.openDialog;
            ClientState.openDialog = -1;
            mc.setScreen(new SukunaScreen(npc, false));
        }
        if (mc.screen == null) {
            for (int i = 0; i < ClientState.NA; i++)
                while (ClientModEvents.ABILITY[i].consumeClick())
                    Net.CH.sendToServer(new Net.AbilityMsg(i));
            while (ClientModEvents.COMBAT.consumeClick())
                Net.CH.sendToServer(new Net.AbilityMsg(20));
            while (ClientModEvents.SELECT.consumeClick())
                mc.setScreen(new HubScreen());
            while (ClientModEvents.RCT.consumeClick())
                Net.CH.sendToServer(new Net.AbilityMsg(22));
            while (ClientModEvents.TRAIN.consumeClick())
                Net.CH.sendToServer(new Net.AbilityMsg(23));
            while (ClientModEvents.DASH.consumeClick()) {
                if (ClientState.active && ClientState.dashCd <= 0) { Net.CH.sendToServer(new Net.AbilityMsg(26)); ClientState.dashCd = 30; }
            }
            while (ClientModEvents.BURST.consumeClick()) {
                if (ClientState.active && ClientState.burstCd <= 0) { Net.CH.sendToServer(new Net.AbilityMsg(27)); ClientState.burstCd = 200; }
            }
        }
    }

    @SubscribeEvent
    public static void onClick(InputEvent.InteractionKeyMappingTriggered e) {
        if (e.isAttack() && ClientState.active && ClientState.combat) {
            e.setCanceled(true);
            e.setSwingHand(true);
            Net.CH.sendToServer(new Net.AbilityMsg(21));
        }
    }

    @SubscribeEvent
    public static void onFov(ComputeFovModifierEvent e) {
        float rush = 0f;
        if (ClientState.animKind == 3 && ClientState.animTicks > 0)
            rush = (float) Math.sin(Math.PI * (1f - ClientState.animTicks / (float) ClientState.animMax));
        float bf = ClientState.bfTicks > 0 ? ClientState.bfTicks / (float) ClientState.bfMax : 0f;
        float f = 1f - 0.2f * ease() - 0.015f * ClientState.punch + 0.10f * rush - 0.28f * bf * bf + DomainClient.fov() + CineClient.fov();
        e.setNewFovModifier(e.getNewFovModifier() * Math.max(0.2f, f));
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        float bf = ClientState.bfTicks > 0 ? ClientState.bfTicks / (float) ClientState.bfMax : 0f;
        float amp = ease() * 0.8f + ClientState.punch * 0.25f + bf * 5f;
        float t = mc.player.tickCount + (float) e.getPartialTick();
        if (amp > 0f) e.setRoll(e.getRoll() + (float) Math.sin(t * 1.9) * amp);
        if (bf > 0f) e.setPitch(e.getPitch() + (float) Math.sin(t * 3.1) * bf * 2f);
        if (ClientState.domActive) {
            e.setYaw(e.getYaw() + DomainClient.yawSweep((float) e.getPartialTick()));
            e.setPitch(e.getPitch() + DomainClient.pitchOff((float) e.getPartialTick()));
        }
    }

    private static boolean rendering = false;

    /** Local player: JJK skin + fight animations via our own renderer (anime-style lean / dash / spin). */
    @SubscribeEvent
    public static void onPlayerPre(RenderPlayerEvent.Pre e) {
        if (rendering) return;
        Minecraft mc = Minecraft.getInstance();
        if (e.getEntity() != mc.player) { // other players (multiplayer): swap their skin
            if (!(e.getEntity() instanceof net.minecraft.client.player.AbstractClientPlayer other)) return;
            if (!ClientState.SKINS.containsKey(other.getUUID())) return;
            JJKPlayerRenderer rr = JJKPlayerRenderer.get(false);
            if (rr == null) return;
            e.setCanceled(true);
            rendering = true;
            try {
                rr.render(other, Mth.lerp(e.getPartialTick(), other.yRotO, other.getYRot()), e.getPartialTick(), e.getPoseStack(),
                        e.getMultiBufferSource(), e.getPackedLight());
            } finally { rendering = false; }
            return;
        }
        if (!JJKPlayerRenderer.skinActive() && ClientState.animTicks <= 0 && !ClientState.training && !(ClientState.active && ClientState.combat)) return;
        if (!(e.getEntity() instanceof net.minecraft.client.player.AbstractClientPlayer pl)) return;
        boolean slim = !JJKPlayerRenderer.skinActive() && "slim".equals(pl.getModelName());
        JJKPlayerRenderer r = JJKPlayerRenderer.get(slim);
        if (r == null) return;
        e.setCanceled(true);
        float pt = e.getPartialTick();
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
        if (ClientState.training) {   // push-up pose: face down, bobbing with the timing marker
            float yawT = Mth.rotLerp(pt, pl.yBodyRotO, pl.yBodyRot);
            float aT = 180f - yawT;
            ps.mulPose(Axis.YP.rotationDegrees(aT));
            ps.mulPose(Axis.XP.rotationDegrees(-84f));
            ps.translate(0f, 0.1f - 0.12f * TrainingClient.bob(pt), 0f);
            ps.mulPose(Axis.YP.rotationDegrees(-aT));
        }
        if (ClientState.animTicks > 0) {
            float prog = animProg(pt);
            float s = snap(prog);
            float yaw = Mth.rotLerp(pt, pl.yBodyRotO, pl.yBodyRot);
            float a = 180f - yaw;
            ps.mulPose(Axis.YP.rotationDegrees(a));
            switch (ClientState.animKind) {
                case 3 -> ps.mulPose(Axis.XP.rotationDegrees(-28f * s));
                case 2 -> ps.mulPose(Axis.XP.rotationDegrees(40f * s));
                case 12 -> { ps.mulPose(Axis.YP.rotationDegrees(360f * prog)); ps.mulPose(Axis.XP.rotationDegrees(-12f * s)); }
                case 11 -> { ps.mulPose(Axis.XP.rotationDegrees(-20f * s)); ps.translate(0f, 0.3f * s, 0f); }
                case 4 -> { ps.mulPose(Axis.XP.rotationDegrees(-18f * s)); ps.mulPose(Axis.YP.rotationDegrees(-25f * s)); }
                case 1 -> ps.mulPose(Axis.XP.rotationDegrees(-10f * s));
                case 8 -> ps.mulPose(Axis.XP.rotationDegrees(-10f * s));
                case 5 -> ps.mulPose(Axis.ZP.rotationDegrees(12f * s));
                case 6, 7 -> ps.translate(0f, 0.25f * s, 0f);
                case 9 -> ps.translate(0f, 0.08f * s, 0f);
                case 14 -> { // fall to the ground
                    float lay = Mth.clamp(prog / 0.25f, 0f, 1f);
                    ps.mulPose(Axis.XP.rotationDegrees(-88f * lay)); ps.translate(0f, 0.12f * lay, 0f);
                }
                case 10 -> ps.mulPose(Axis.XP.rotationDegrees(-8f * s));
                case 25 -> { ps.mulPose(Axis.XP.rotationDegrees(-35f * Mth.clamp((prog - 0.5f) / 0.2f, 0f, 1f))); }
                case 23 -> { ps.mulPose(Axis.XP.rotationDegrees(-32f * s)); ps.translate(0f, -0.05f * s, 0f); }   // flicker dash: low forward lean
                case 24 -> { ps.translate(0f, 0.2f * s, 0f); ps.mulPose(Axis.XP.rotationDegrees(-6f * s)); }       // cursed burst: rises on the blast
                case 15 -> ps.mulPose(Axis.ZP.rotationDegrees(10f * s));
                case 16 -> ps.mulPose(Axis.ZP.rotationDegrees(-10f * s));
                case 17 -> ps.mulPose(Axis.XP.rotationDegrees(-14f * s));
                case 18 -> ps.mulPose(Axis.YP.rotationDegrees(200f * prog));
                case 19 -> { ps.mulPose(Axis.XP.rotationDegrees(-16f * s)); ps.translate(0f, 0.05f * s, 0f); }
                default -> { }
            }
            ps.mulPose(Axis.YP.rotationDegrees(-a));
        }
        rendering = true;
        try {
            r.render(pl, Mth.lerp(pt, pl.yRotO, pl.getYRot()), pt, ps, e.getMultiBufferSource(), e.getPackedLight());
        } finally {
            rendering = false;
            ps.popPose();
        }
    }

    /** First-person arm animation: thrust forward on punches and slashes. */
    @SubscribeEvent
    public static void onHand(RenderHandEvent e) {
        if (e.getHand() != InteractionHand.MAIN_HAND || ClientState.animTicks <= 0) return;
        float prog = animProg(e.getPartialTick());
        float s = snap(prog);
        PoseStack ps = e.getPoseStack();
        switch (ClientState.animKind) {
            case 1, 8 -> {
                ps.translate((ClientState.animKind == 1 ? 0.1f : -0.1f) * s, -0.1f * s, -0.45f * s);
                ps.mulPose(Axis.XP.rotationDegrees(-25f * s));
                ps.mulPose(Axis.ZP.rotationDegrees(-15f * s));
            }
            case 2, 12 -> {
                ps.translate(0f, -0.3f * s, -0.15f * s);
                ps.mulPose(Axis.XP.rotationDegrees(40f * s));
            }
            case 11 -> {
                ps.translate(0f, 0.25f * s, -0.4f * s);
                ps.mulPose(Axis.XP.rotationDegrees(-60f * s));
            }
            case 3 -> ps.translate(0.05f * (float) Math.sin(prog * 40f), -0.05f, -0.55f * s);
            case 4, 5 -> {
                ps.translate(0.3f * s, -0.2f * s, -0.5f * s);
                ps.mulPose(Axis.YP.rotationDegrees(-40f * s));
                ps.mulPose(Axis.ZP.rotationDegrees(-25f * s));
            }
            case 15, 16, 19 -> {
                float side = ClientState.animKind == 16 ? -1f : 1f;
                ps.translate(0.3f * s * side, -0.2f * s, -0.5f * s);
                ps.mulPose(Axis.YP.rotationDegrees(-40f * s * side));
                ps.mulPose(Axis.ZP.rotationDegrees(-25f * s * side));
            }
            case 17 -> {
                ps.translate(0.05f * s, -0.1f * s, -0.55f * s);
                ps.mulPose(Axis.XP.rotationDegrees(-30f * s));
            }
            case 18 -> {
                ps.translate(0f, -0.3f * s, -0.15f * s);
                ps.mulPose(Axis.XP.rotationDegrees(40f * s));
            }
            case 6, 7, 9, 10 -> {
                ps.translate(0f, 0.15f * s, -0.3f * s);
                ps.mulPose(Axis.XP.rotationDegrees(-35f * s));
            }
            default -> { }
        }
    }

    @SubscribeEvent
    public static void onRender(RenderGuiEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        GuiGraphics g = e.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();

        if (ClientState.active && ClientState.tfTicks <= 0) drawHud(g, mc, w, h);
        if (ClientState.training) TrainingClient.overlay(g, mc, w, h, e.getPartialTick());

        float pt = e.getPartialTick();
        if (ClientState.bfTicks > 0) drawBlackFlash(g, w, h, pt);
        CineClient.overlay(g, w, h, pt);
        if (ClientState.domActive) {
            float da = Math.min(1f, ClientState.domAge / 20f) * Math.min(1f, (ClientState.domMax - ClientState.domAge) / 10f);
            g.fill(0, 0, w, h, ((int) (70 * da) << 24) | 0x1A0000);
            float fl = DomainClient.flash(pt);
            if (fl > 0f) g.fill(0, 0, w, h, ((int) (255 * fl) << 24) | 0xFFFFFF);
        }

        float ease = ease();
        if (ease > 0f) {
            int bar = (int) (h * 0.12f * ease);
            g.fill(0, 0, w, h, ((int) (60 * ease) << 24) | 0x990000);
            g.fill(0, 0, w, bar, 0xFF000000);
            g.fill(0, h - bar, w, h, 0xFF000000);
            float scale = Math.min(3f, (w * 0.9f) / Math.max(1, mc.font.width(ClientState.cutText)));
            g.fill(0, bar, w, bar + 1, 0xFFFF2020);
            g.fill(0, h - bar - 1, w, h - bar, 0xFFFF2020);
            g.pose().pushPose();
            g.pose().translate(w / 2f + (1f - ease) * 60f, h / 2f, 0);
            g.pose().scale(scale, scale, 1f);
            g.drawCenteredString(mc.font, ClientState.cutText, 1, -3, 0xFF400000);      // dark shadow
            g.drawCenteredString(mc.font, ClientState.cutText, 0, -4, 0xFFFF2020);
            g.pose().popPose();
        }
    }

    /** Anime Black Flash: negative flash frames, dark vignette and red lightning streaks. */
    private static void drawBlackFlash(GuiGraphics g, int w, int h, float pt) {
        int t = ClientState.bfTicks, max = ClientState.bfMax;
        float f = t / (float) max;
        int since = max - t;
        if (since <= 1) g.fill(0, 0, w, h, 0xFFFFFFFF);          // white frame
        else if (since == 2) g.fill(0, 0, w, h, 0xFF000000);     // black frame
        else if (since == 3) g.fill(0, 0, w, h, 0xCCFFFFFF);
        g.fillGradient(0, 0, w, h, ((int) (150 * f) << 24) | 0x000000, ((int) (190 * f) << 24) | 0x300008);
        java.util.Random rnd = new java.util.Random(t * 7919L);
        int bolts = 7;
        for (int i = 0; i < bolts; i++) {
            int x = rnd.nextInt(w), y = rnd.nextInt(h / 2);
            int len = 6 + rnd.nextInt(8);
            for (int k = 0; k < len; k++) {
                int nx = x + rnd.nextInt(21) - 10, ny = y + 8 + rnd.nextInt(10);
                int x0 = Math.min(x, nx), x1 = Math.max(x, nx) + 2;
                int a = (int) (255 * f);
                g.fill(x0 - 1, y, x1 + 1, ny, (a / 2 << 24) | 0xFF1030);
                g.fill(x0, y, x1, ny, (a << 24) | 0x000000);
                x = nx; y = ny;
                if (y > h) break;
            }
        }
    }

    static final String[] SHORT = {"RUSH", "FIST", "KICK", "FOCUS", "DISM", "CLEAVE", "FUGA", "DOMAIN", "SOUL", "SENSE", "PIERCE", "HOLD"};
    static final int[] GROUP_GAP = {0, 0, 0, 0, 8, 0, 0, 0, 8, 0, 8, 0};

    private static String keyName(int i) {
        String n = ClientModEvents.ABILITY[i].getTranslatedKeyMessage().getString().toUpperCase();
        return n.length() > 3 ? n.substring(0, 3) : n;
    }

    private static int al(int rgb, float a) { return ((int) (Mth.clamp(a, 0f, 1f) * 255f) << 24) | (rgb & 0xFFFFFF); }

    private static void small(GuiGraphics g, Minecraft mc, String s, float x, float y, float sc, int col, boolean shadow) {
        g.pose().pushPose(); g.pose().translate(x, y, 0); g.pose().scale(sc, sc, 1f);
        g.drawString(mc.font, s, 0, 0, col, shadow); g.pose().popPose();
    }

    private static void smallRight(GuiGraphics g, Minecraft mc, String s, float xr, float y, float sc, int col) {
        small(g, mc, s, xr - mc.font.width(s) * sc, y, sc, col, false);
    }

    /** four L-shaped corner brackets around a rectangle */
    private static void brackets(GuiGraphics g, int x1, int y1, int x2, int y2, int len, int col) {
        g.fill(x1, y1, x1 + len, y1 + 1, col); g.fill(x1, y1, x1 + 1, y1 + len, col);
        g.fill(x2 - len, y1, x2, y1 + 1, col); g.fill(x2 - 1, y1, x2, y1 + len, col);
        g.fill(x1, y2 - 1, x1 + len, y2, col); g.fill(x1, y2 - len, x1 + 1, y2, col);
        g.fill(x2 - len, y2 - 1, x2, y2, col); g.fill(x2 - 1, y2 - len, x2, y2, col);
    }

    /** HUD: a character plate (top-left) and the strike list, stacked on the RIGHT edge in small type (key, name, cooldown wipe). */
    private static void drawHud(GuiGraphics g, Minecraft mc, int w, int h) {
        boolean sk = ClientState.sukuna || ClientState.charSukuna;
        int accent = sk ? 0xFFE02848 : 0xFF3AA0FF, accent2 = sk ? 0xFF5A0814 : 0xFF1B3FB8;
        long tk = mc.player.tickCount;
        float pulse = 0.5f + 0.5f * (float) Math.sin(tk * 0.15);
        boolean zone = ClientState.zone;
        if (zone) { accent = 0xFFB65CFF; accent2 = 0xFF5A1FB8; }
        float fr = Math.min(1f, ClientState.energy / Math.max(1f, ClientState.maxEn));
        boolean low = fr < 0.2f;

        // ---------------- character plate
        int x0 = 12, y0 = 10, pw = 232, ph = 58;
        g.fillGradient(x0, y0, x0 + pw, y0 + ph, 0xE6100818, 0xE6030206);
        g.fill(x0, y0, x0 + 3, y0 + ph, accent);
        g.fill(x0 + 3, y0, x0 + 4, y0 + ph, al(accent, 0.35f));
        g.fill(x0, y0, x0 + pw, y0 + 1, al(accent, 0.85f));
        g.fill(x0, y0 + ph - 1, x0 + pw, y0 + ph, al(accent, 0.35f));
        brackets(g, x0 - 3, y0 - 3, x0 + pw + 3, y0 + ph + 3, 7, al(accent, 0.55f + 0.35f * pulse));
        int sl = (int) ((tk * 2) % (ph + 24)) - 12;                                       // slow scanline
        if (sl > 1 && sl < ph - 1) g.fill(x0 + 4, y0 + sl, x0 + pw, y0 + sl + 1, al(accent, 0.12f));
        for (int i = 0; i < 5; i++) g.fill(x0 + pw - 22 + i * 4, y0 + 3, x0 + pw - 20 + i * 4, y0 + 6, al(accent, 0.2f + 0.12f * i));   // slanted-stripe motif

        // level badge
        int bx0 = x0 + 8, by0 = y0 + 8;
        g.fill(bx0 - 1, by0 - 1, bx0 + 31, by0 + 33, al(accent, 0.5f + 0.4f * pulse));
        g.fill(bx0, by0, bx0 + 30, by0 + 32, 0xFF000000);
        g.fillGradient(bx0 + 1, by0 + 1, bx0 + 29, by0 + 31, accent, accent2);
        g.fill(bx0 + 1, by0 + 1, bx0 + 29, by0 + 2, 0x55FFFFFF);
        small(g, mc, "LV", bx0 + 15 - mc.font.width("LV") * 0.7f / 2f, by0 + 4, 0.7f, 0xFFFFFFFF, false);
        String lv = String.valueOf(ClientState.level);
        small(g, mc, lv, bx0 + 15 - mc.font.width(lv) * 1.7f / 2f, by0 + 14, 1.7f, 0xFFFFFFFF, true);

        // name + stats
        int cx = x0 + 46, cw = pw - 46 - 34;
        String name = sk ? "RYOMEN SUKUNA" : "YUJI ITADORI";
        g.drawString(mc.font, name, cx, y0 + 6, accent, true);
        small(g, mc, "CP " + ClientState.cp + "   FINGERS " + ClientState.fingers + "/20   MASTERY " + ClientState.mastery, cx, y0 + 17, 0.62f, 0xFFB8B8D0, false);

        // energy: gradient bar, shine, segment ticks, glow outline when full, red pulse when low
        int by = y0 + 27, bh = 11;
        int ec = low ? (((tk / 5) % 2 == 0) ? 0xFFFF3030 : 0xFF901818) : accent;
        g.fill(cx - 1, by - 1, cx + cw + 1, by + bh + 1, fr >= 0.999f ? al(accent, 0.45f + 0.4f * pulse) : 0xFF000000);
        g.fill(cx, by, cx + cw, by + bh, 0xFF0E0818);
        int fw = (int) (cw * fr);
        g.fillGradient(cx, by, cx + fw, by + bh, ec, low ? 0xFF501010 : accent2);
        g.fill(cx, by, cx + fw, by + 2, 0x55FFFFFF);
        int shine = (int) ((tk * 3) % (cw + 40)) - 20;
        if (shine < fw) g.fill(Math.max(cx, cx + shine), by, Math.min(cx + fw, cx + shine + 10), by + bh, 0x30FFFFFF);
        for (int i = 1; i < 20; i++) g.fill(cx + cw * i / 20, by, cx + cw * i / 20 + 1, by + bh, 0x66000000);
        small(g, mc, "CURSED ENERGY  " + (int) ClientState.energy + " / " + (int) ClientState.maxEn, cx + 4, by + 2, 0.78f, 0xFFFFFFFF, true);

        // xp + cursed-energy control
        float xr = Math.min(1f, ClientState.xp / (float) Math.max(1, ClientState.xpNeed));
        g.fill(cx, by + bh + 4, cx + cw, by + bh + 7, 0xFF1A1A22);
        g.fillGradient(cx, by + bh + 4, cx + (int) (cw * xr), by + bh + 7, 0xFF7DFFA0, 0xFF1FA050);
        g.fill(cx, by + bh + 9, cx + cw, by + bh + 11, 0xFF1A1A22);
        g.fill(cx, by + bh + 9, cx + (int) (cw * ClientState.ctrl / 100f), by + bh + 11, 0xFFFFD84D);
        small(g, mc, "XP", cx + cw + 4, by + bh + 3, 0.55f, 0xFF7DFFA0, false);
        small(g, mc, "CTRL", cx + cw + 4, by + bh + 8, 0.55f, 0xFFFFD84D, false);

        // ---------------- strikes: stacked on the right, small type
        java.util.List<Integer> idx = new java.util.ArrayList<>();
        for (int i = 0; i < ClientState.NA; i++) { if (i >= 4 && i <= 7 && !sk) continue; idx.add(i); }
        idx.add(12); idx.add(13);   // virtual: Flicker Dash, Cursed Burst
        boolean[] open = {true, true, true, true, true, true, true, true, ClientState.soul, ClientState.soul, ClientState.blood, ClientState.blood, true, true};
        int rw = 84, rh = 11, gap = 2;
        int total = idx.size() * (rh + gap) - gap;
        int rx = w - rw - 8, ry = Math.max(80, (h - total) / 2 - 10);
        g.fillGradient(rx - 6, ry - 8, rx + rw + 5, ry + total + 6, 0x90100818, 0x90040208);
        g.fill(rx + rw + 3, ry - 8, rx + rw + 5, ry + total + 6, al(accent, 0.8f));
        g.fill(rx - 6, ry - 8, rx + rw + 5, ry - 7, al(accent, 0.5f));
        small(g, mc, "STRIKES", rx - 2, ry - 6, 0.5f, al(accent, 0.9f), false);
        int yy = ry;
        for (int i : idx) {
            boolean on = open[i];
            int cd = i < ClientState.NA ? ClientState.cd[i] : (i == 12 ? ClientState.dashCd : ClientState.burstCd);
            int cdMax = i < ClientState.NA ? ClientState.CD_MAX[i] : (i == 12 ? 30 : 200);
            boolean ready = on && cd <= 0;
            boolean flash = i == 1 && ClientState.dfWindow;
            int edge = flash ? 0xFFFFD84D : (ready ? accent : (on ? 0xFF555566 : 0xFF2A2A2A));
            g.fill(rx, yy, rx + rw, yy + rh, on ? 0xB0141020 : 0x80101010);
            if (cd > 0) g.fill(rx, yy, rx + (int) (rw * Math.min(1f, cd / (float) cdMax)), yy + rh, 0x90000000);          // cooldown wipe
            if (flash) g.fill(rx, yy, rx + rw, yy + rh, al(0xFFD84D, 0.2f + 0.25f * pulse));
            g.fill(rx, yy, rx + 2, yy + rh, edge);
            if (ready) g.fill(rx + 2, yy + rh - 1, rx + rw, yy + rh, al(accent, 0.25f + 0.25f * pulse));
            String key = i < ClientState.NA ? keyName(i) : (i == 12 ? shortKey(ClientModEvents.DASH) : shortKey(ClientModEvents.BURST));
            small(g, mc, key, rx + 5, yy + 2.5f, 0.62f, on ? 0xFFFFE9A0 : 0xFF666666, false);
            small(g, mc, on ? SHORT2[i] : "LOCK", rx + 24, yy + 2.5f, 0.62f, on ? 0xFFFFFFFF : 0xFF6A6A6A, false);
            if (cd > 0) smallRight(g, mc, String.valueOf((cd + 19) / 20), rx + rw - 4, yy + 2.5f, 0.62f, 0xFFFFFFFF);
            yy += rh + gap;
        }
        small(g, mc, "I hub  K combat  G heal  O train  SHIFT charge", rx - 2, ry + total + 8, 0.45f, 0xFF8A8AA0, false);

        // ---------------- banners
        if (ClientState.combat) {
            String s = "COMBAT MODE  (K)";
            small(g, mc, s, w / 2f - mc.font.width(s) * 0.8f / 2f, 8, 0.8f, al(0xFF4444, 0.75f + 0.25f * pulse), true);
        }
        if (ClientState.sukuna) g.drawCenteredString(mc.font, "SUKUNA HAS CONTROL", w / 2, 20, 0xFFCC0000);
        if (zone) {
            float sc = 1.4f + 0.12f * pulse;
            g.pose().pushPose(); g.pose().translate(w / 2f, 30, 0); g.pose().scale(sc, sc, 1f);
            g.drawCenteredString(mc.font, "THE ZONE", 0, 0, 0xFFC890FF); g.pose().popPose();
        }
    }

    static final String[] SHORT2 = {"RUSH", "FIST", "KICK", "FOCUS", "DISM", "CLEAVE", "FUGA", "DOMAIN", "SOUL", "SENSE", "PIERCE", "HOLD", "DASH", "BURST"};

    private static String shortKey(net.minecraft.client.KeyMapping k) {
        String n = k.getTranslatedKeyMessage().getString().toUpperCase();
        return n.length() > 3 ? n.substring(0, 3) : n;
    }
}
