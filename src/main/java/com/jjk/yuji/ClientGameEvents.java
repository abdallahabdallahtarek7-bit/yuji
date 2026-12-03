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
        if (ClientState.zoneLeft > 0) ClientState.zoneLeft--;
        if (ClientState.dashCd > 0) ClientState.dashCd--;
        if (ClientState.burstCd > 0) ClientState.burstCd--;
        if (ClientState.bwCd > 0) ClientState.bwCd--;
        if (ClientState.guardCd > 0) ClientState.guardCd--;
        if (ClientState.formCd > 0) ClientState.formCd--;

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
            while (ClientModEvents.GUARD.consumeClick()) {
                if (ClientState.active && ClientState.guardCd <= 0) { Net.CH.sendToServer(new Net.AbilityMsg(29)); ClientState.guardCd = 30; }
            }
            while (ClientModEvents.FORM.consumeClick()) {
                if (ClientState.active && ClientState.formCd <= 0) { Net.CH.sendToServer(new Net.AbilityMsg(30)); ClientState.formCd = 100; }
            }
            while (ClientModEvents.BOOGIE.consumeClick()) {
                if (ClientState.active && ClientState.bwCd <= 0) { Net.CH.sendToServer(new Net.AbilityMsg(28)); ClientState.bwCd = 400; }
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
            float s = (float) Math.sin(Math.PI * prog);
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
        float s = (float) Math.sin(Math.PI * prog);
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

    /** Black Flash screen tint (kept calm: no flash frames, no streaks). */
    private static void drawBlackFlash(GuiGraphics g, int w, int h, float pt) {
        float f = ClientState.bfTicks / (float) Math.max(1, ClientState.bfMax);
        g.fillGradient(0, 0, w, h, ((int) (60 * f) << 24), ((int) (110 * f) << 24) | 0x200008);   // a soft dark-red vignette, no flicker
    }

    static final String[] SHORT = {"RUSH", "FIST", "KICK", "FOCUS", "DISM", "CLEAVE", "FUGA", "DOMAIN", "SOUL", "SENSE", "PIERCE", "HOLD"};
    static final int[] GROUP_GAP = {0, 0, 0, 0, 8, 0, 0, 0, 8, 0, 8, 0};

    private static String keyName(int i) {
        String n = ClientModEvents.ABILITY[i].getTranslatedKeyMessage().getString().toUpperCase();
        return n.length() > 3 ? n.substring(0, 3) : n;
    }

    /** HUD: a character plate (top-left) with level badge, segmented energy bar, XP and control; and an ability bar (bottom-centre)
     *  with glowing ready slots, cooldown wipes, key caps and the Zone banner. */
    private static void drawHud(GuiGraphics g, Minecraft mc, int w, int h) {
        boolean sk = ClientState.sukuna || ClientState.charSukuna;
        int accent = sk ? 0xFFE02848 : 0xFF3AA0FF, accent2 = sk ? 0xFF5A0814 : 0xFF1B3FB8, glow = sk ? 0x00E02848 : 0x003AA0FF;
        long tk = mc.player.tickCount;
        float pulse = 0.5f + 0.5f * (float) Math.sin(tk * 0.15);
        boolean zone = ClientState.zone;
        if (zone) { accent = 0xFFB65CFF; accent2 = 0xFF5A1FB8; glow = 0x00B65CFF; }

        // ---------------- character plate
        int x0 = 10, y0 = 10, pw = 236, ph = 62;
        g.fillGradient(x0 - 4, y0 - 4, x0 + pw + 4, y0 + ph, 0xE0120A1E, 0xE0040208);
        g.fill(x0 - 4, y0 - 4, x0 - 1, y0 + ph, accent);
        g.fill(x0 - 4, y0 - 4, x0 + pw + 4, y0 - 3, (accent & 0xFFFFFF) | 0x99000000);
        g.fill(x0 - 4, y0 + ph - 1, x0 + pw + 4, y0 + ph, (accent & 0xFFFFFF) | 0x55000000);
        // level badge
        g.fill(x0 + 1, y0, x0 + 31, y0 + 26, 0xFF000000);
        g.fillGradient(x0 + 2, y0 + 1, x0 + 30, y0 + 25, accent, accent2);
        g.drawCenteredString(mc.font, "LV", x0 + 16, y0 + 3, 0xFFFFFFFF);
        g.pose().pushPose(); g.pose().translate(x0 + 16, y0 + 12, 0); g.pose().scale(1.3f, 1.3f, 1f);
        g.drawCenteredString(mc.font, String.valueOf(ClientState.level), 0, 0, 0xFFFFFFFF); g.pose().popPose();
        // name + stats
        String name = sk ? "RYOMEN SUKUNA" : "YUJI ITADORI";
        g.drawString(mc.font, name, x0 + 38, y0 + 1, accent, true);
        if (ClientState.form > 0 && !sk) g.drawString(mc.font, FORM_NAMES[ClientState.form], x0 + 38 + mc.font.width(name) + 6, y0 + 1, 0xFFFFD84D, true);
        g.pose().pushPose(); g.pose().translate(x0 + 38, y0 + 12, 0); g.pose().scale(0.72f, 0.72f, 1f);
        g.drawString(mc.font, "CP " + ClientState.cp + "   Fingers " + ClientState.fingers + "/20   Mastery " + ClientState.mastery, 0, 0, 0xFFC8C8DC, false);
        g.pose().popPose();
        // energy: segmented bar with a moving shine
        int bx = x0 + 38, by = y0 + 24, bw = pw - 42, bh = 11;
        float fr = Math.min(1f, ClientState.energy / Math.max(1f, ClientState.maxEn));
        g.fill(bx - 1, by - 1, bx + bw + 1, by + bh + 1, 0xFF000000);
        g.fill(bx, by, bx + bw, by + bh, 0xFF120A22);
        int fw = (int) (bw * fr);
        g.fillGradient(bx, by, bx + fw, by + bh, accent, accent2);
        g.fill(bx, by, bx + fw, by + 2, 0x66FFFFFF);
        int shine = (int) ((tk * 3) % (bw + 40)) - 20;
        if (shine < fw) g.fill(Math.max(bx, bx + shine), by, Math.min(bx + fw, bx + shine + 10), by + bh, 0x33FFFFFF);
        for (int i = 1; i < 20; i++) g.fill(bx + bw * i / 20, by, bx + bw * i / 20 + 1, by + bh, 0x66000000);   // segments
        g.pose().pushPose(); g.pose().translate(bx + 3, by + 2, 0); g.pose().scale(0.8f, 0.8f, 1f);
        g.drawString(mc.font, "CURSED ENERGY  " + (int) ClientState.energy + " / " + (int) ClientState.maxEn, 0, 0, 0xFFFFFFFF, true); g.pose().popPose();
        if (fr < 0.2f) g.fill(bx - 1, by - 1, bx + bw + 1, by + bh + 1, ((int) (40 + 90 * pulse) << 24) | 0xFF2020);
        // xp + cursed-energy control
        float xr = Math.min(1f, ClientState.xp / (float) Math.max(1, ClientState.xpNeed));
        g.fill(bx, by + bh + 4, bx + bw, by + bh + 7, 0xFF1A1A22);
        g.fillGradient(bx, by + bh + 4, bx + (int) (bw * xr), by + bh + 7, 0xFF7DFFA0, 0xFF1FA050);
        g.fill(bx, by + bh + 9, bx + bw, by + bh + 11, 0xFF1A1A22);
        g.fill(bx, by + bh + 9, bx + (int) (bw * ClientState.ctrl / 100f), by + bh + 11, 0xFFFFD84D);
        if (!sk) {   // the Yuji/Sukuna blend: a thin blood-red bar that pulses once the blend is deep
            g.fill(bx, by + bh + 13, bx + bw, by + bh + 15, 0xFF1A1A22);
            int bl = (int) (bw * ClientState.blend / 100f);
            g.fill(bx, by + bh + 13, bx + bl, by + bh + 15, ClientState.blend >= 75 ? (0xFF000000 | (int) (150 + 100 * pulse) << 16 | 0x1030) : 0xFFB02040);
            g.pose().pushPose(); g.pose().translate(x0 + 3, y0 + 29 + 28, 0); g.pose().scale(0.6f, 0.6f, 1f);
            g.drawString(mc.font, "BLEND", 0, 0, 0xFFFF6070, false); g.pose().popPose();
        }
        g.pose().pushPose(); g.pose().translate(x0 + 3, y0 + 29, 0); g.pose().scale(0.6f, 0.6f, 1f);
        g.drawString(mc.font, "XP", 0, 0, 0xFF7DFFA0, false); g.drawString(mc.font, "CTRL", 0, 14, 0xFFFFD84D, false); g.pose().popPose();

        // ---------------- ability bar (bottom centre, above the hotbar)
        java.util.List<Integer> idx = new java.util.ArrayList<>();
        for (int i = 0; i < ClientState.NA; i++) { if (i >= 4 && i <= 7 && !sk) continue; idx.add(i); }
        idx.add(12); idx.add(13); idx.add(14); idx.add(15); idx.add(16);   // virtual: Dash, Burst/Web, Swap, Guard, Form
        boolean[] open = {true, true, true, true, true, true, true, true, ClientState.soul, ClientState.soul, ClientState.blood, ClientState.blood, true, true, true, true, true};
        int slot = 24, gap = 3, n = idx.size();
        int total = n * (slot + gap) - gap;
        int sx = (w - total) / 2, sy = h - 66;
        g.fillGradient(sx - 6, sy - 6, sx + total + 6, sy + slot + 8, 0xB0100818, 0xB0040208);
        g.fill(sx - 6, sy + slot + 7, sx + total + 6, sy + slot + 8, accent);
        int x = sx;
        for (int i : idx) {
            boolean on = open[i];
            int cd = i < ClientState.NA ? ClientState.cd[i] : ClientState.vcd(i);
            int cdMax = i < ClientState.NA ? ClientState.CD_MAX[i] : ClientState.vmax(i);
            boolean ready = on && cd <= 0;
            boolean flash = i == 1 && ClientState.dfWindow;
            int border = flash ? 0xFFFFD84D : (ready ? accent : (on ? 0xFF555566 : 0xFF333333));
            if (ready) g.fill(x - 2, y(sy) - 2, x + slot + 2, sy + slot + 2, ((int) (50 + 60 * pulse) << 24) | glow);   // glow
            g.fill(x - 1, sy - 1, x + slot + 1, sy + slot + 1, border);
            g.fillGradient(x, sy, x + slot, sy + slot, on ? 0xF0201838 : 0xF0101010, on ? 0xF00A0618 : 0xF0080808);
            if (flash) g.fill(x, sy, x + slot, sy + slot, ((int) (70 * pulse) << 24) | 0xFFD84D);
            String key = i < ClientState.NA ? keyName(i) : (i == 12 ? shortKey(ClientModEvents.DASH) : i == 13 ? shortKey(ClientModEvents.BURST) : i == 14 ? shortKey(ClientModEvents.BOOGIE) : i == 15 ? shortKey(ClientModEvents.GUARD) : shortKey(ClientModEvents.FORM));
            g.pose().pushPose(); g.pose().translate(x + 2, sy + 2, 0); g.pose().scale(0.7f, 0.7f, 1f);
            g.drawString(mc.font, key, 0, 0, on ? 0xFFFFE9A0 : 0xFF666666, false); g.pose().popPose();
            g.pose().pushPose(); g.pose().translate(x + slot / 2f, sy + slot - 9, 0); g.pose().scale(0.6f, 0.6f, 1f);
            g.drawCenteredString(mc.font, on ? (i == 13 && sk ? "WEB" : SHORT2[i]) : "LOCK", 0, 0, on ? 0xFFFFFFFF : 0xFF777777); g.pose().popPose();
            if (cd > 0) {
                float f = Math.min(1f, cd / (float) cdMax);
                g.fill(x, sy + slot - (int) (slot * f), x + slot, sy + slot, 0xC0000000);
                g.pose().pushPose(); g.pose().translate(x + slot / 2f, sy + 7, 0); g.pose().scale(0.85f, 0.85f, 1f);
                g.drawCenteredString(mc.font, String.valueOf((cd + 19) / 20), 0, 0, 0xFFFFFFFF); g.pose().popPose();
            }
            x += slot + gap;
        }
        g.pose().pushPose(); g.pose().translate(sx, sy + slot + 11, 0); g.pose().scale(0.65f, 0.65f, 1f);
        g.drawString(mc.font, "I hub  K combat  G heal  O train  hold SHIFT charge  (rebind in Controls > JJK)", 0, 0, 0xFF8A8AA0, false); g.pose().popPose();

        // ---------------- banners
        if (ClientState.combat) g.drawCenteredString(mc.font, "COMBAT MODE  (K)", w / 2, 8, 0xFFFF4444);
        if (ClientState.sukuna) g.drawCenteredString(mc.font, "SUKUNA HAS CONTROL", w / 2, 20, 0xFFCC0000);
        if (zone) {
            float sc = 1.6f + 0.15f * pulse;
            g.pose().pushPose(); g.pose().translate(w / 2f, 30, 0); g.pose().scale(sc, sc, 1f);
            g.drawCenteredString(mc.font, "THE ZONE", 0, 0, 0xFFC890FF); g.pose().popPose();
        }
        if (ClientState.zoneLeft > 0) {   // the Zone timer
            int zw = 120, zx = (w - zw) / 2, zy = 58;
            float zf = Math.min(1f, ClientState.zoneLeft / (float) Math.max(60, ClientState.zoneMax));
            g.fill(zx - 1, zy - 1, zx + zw + 1, zy + 5, 0xFF000000);
            g.fillGradient(zx, zy, zx + (int) (zw * zf), zy + 4, 0xFFC890FF, 0xFF6A2BD8);
        }
        if (ClientState.bfStreak > 0) {   // Black Flash chain: eight pips, the fifth onward glow
            int pw2 = 8, pg = 3, tot = 8 * (pw2 + pg) - pg, px = (w - tot) / 2, py = 68;
            g.drawCenteredString(mc.font, "BLACK FLASH  x" + ClientState.bfStreak, w / 2, py - 11, ClientState.bfStreak >= 3 ? 0xFFFF4060 : 0xFFE0E0E0);
            for (int i = 0; i < 8; i++) {
                int col = i < ClientState.bfStreak ? (i >= 2 ? 0xFFFF2040 : 0xFFFFFFFF) : 0xFF2A2030;
                g.fill(px + i * (pw2 + pg) - 1, py - 1, px + i * (pw2 + pg) + pw2 + 1, py + 6, 0xFF000000);
                g.fill(px + i * (pw2 + pg), py, px + i * (pw2 + pg) + pw2, py + 5, col);
            }
        }
    }

    private static int y(int v) { return v; }

    static final String[] FORM_NAMES = {"", "[SUKUNA'S MARK]", "[OVERDRIVE]", "[BLACK ZONE FORM]"};

    static final String[] SHORT2 = {"ROAD", "TEAR", "KICK", "FOCUS", "DISM", "CLEAVE", "FUGA", "DOMAIN", "SOUL", "SENSE", "PIERCE", "HOLD", "DASH", "BURST", "NUKE", "GUARD", "FORM"};

    private static String shortKey(net.minecraft.client.KeyMapping k) {
        String n = k.getTranslatedKeyMessage().getString().toUpperCase();
        return n.length() > 3 ? n.substring(0, 3) : n;
    }
}
