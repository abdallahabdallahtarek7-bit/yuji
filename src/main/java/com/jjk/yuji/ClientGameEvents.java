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

        if (ClientState.openDeal) {
            ClientState.openDeal = false;
            mc.setScreen(new SukunaScreen(true));
        }
        if (mc.screen == null) {
            for (int i = 0; i < 10; i++)
                while (ClientModEvents.ABILITY[i].consumeClick())
                    Net.CH.sendToServer(new Net.AbilityMsg(i));
            while (ClientModEvents.COMBAT.consumeClick())
                Net.CH.sendToServer(new Net.AbilityMsg(20));
            while (ClientModEvents.SELECT.consumeClick())
                mc.setScreen(new HubScreen());
            while (ClientModEvents.SUKUNA.consumeClick()) {
                if (ClientState.fingers > 0) mc.setScreen(new SukunaScreen());
                else mc.player.displayClientMessage(Component.literal("Eat a Sukuna Finger first..."), true);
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
        e.setNewFovModifier(e.getNewFovModifier() * Math.max(0.3f, f));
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
        if (e.getEntity() != mc.player) return;
        if (!JJKPlayerRenderer.skinActive() && ClientState.animTicks <= 0) return;
        if (!(e.getEntity() instanceof net.minecraft.client.player.AbstractClientPlayer pl)) return;
        boolean slim = !JJKPlayerRenderer.skinActive() && "slim".equals(pl.getModelName());
        JJKPlayerRenderer r = JJKPlayerRenderer.get(slim);
        if (r == null) return;
        e.setCanceled(true);
        float pt = e.getPartialTick();
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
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

        if (ClientState.active) drawHud(g, mc, w, h);

        float pt = e.getPartialTick();
        PoseStack ps = e.getPoseStack();
        ps.pushPose();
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

        if (ClientState.active) {
            int sx = 12, sy = h - 86;
            boolean sk = ClientState.sukuna;
            boolean[] open = {true, true, true, true,
                    ClientState.fingers >= 2 || sk, ClientState.fingers >= 5 || sk,
                    ClientState.fingers >= 8 || sk, ClientState.mastery >= 100 || sk,
                    ClientState.soul, ClientState.soul};
            for (int i = 0; i < 10; i++) {
                int x = sx + i * 26;
                boolean flash = i == 1 && ClientState.dfWindow;
                g.fill(x - 1, sy - 1, x + 23, sy + 23, flash ? 0xFFFFD84D : (open[i] ? 0xFFB26BFF : 0xFF444444));
                g.fill(x, sy, x + 22, sy + 22, 0xCC10101A);
                g.drawCenteredString(mc.font, LABEL[i], x + 11, sy + 7, open[i] ? 0xFFFFFF : 0x777777);
                if (ClientState.cd[i] > 0) {
                    float f = Math.min(1f, ClientState.cd[i] / (float) ClientState.CD_MAX[i]);
                    g.fill(x, sy, x + 22, sy + (int) (22 * f), 0xAA000000);
                }
                g.pose().pushPose();
                g.pose().translate(x + 11, sy + 25, 0);
                g.pose().scale(0.6f, 0.6f, 1f);
                g.drawCenteredString(mc.font, NAMES[i], 0, 0, 0xFFCCCCCC);
                g.pose().popPose();
            }

            float max = ClientState.maxEn;
            int bx = 12, by = h - 40, bw = 200;
            int fill = (int) (bw * Math.min(1f, ClientState.energy / Math.max(1f, max)));
            g.drawString(mc.font, "Cursed Energy " + (int) ClientState.energy + "/" + (int) max, bx, by - 12, 0xFFD9B8FF);
            g.fill(bx - 1, by - 1, bx + bw + 1, by + 9, 0xFF000000);
            g.fill(bx, by, bx + bw, by + 8, 0xFF1B1030);
            g.fillGradient(bx, by, bx + fill, by + 8, 0xFFB26BFF, 0xFF5A1FD0);
            int xpFill = (int) (bw * ClientState.xp / (float) Math.max(1, ClientState.xpNeed));
            g.fill(bx, by + 11, bx + bw, by + 14, 0xFF222222);
            g.fill(bx, by + 11, bx + xpFill, by + 14, 0xFF55FF88);
            g.drawString(mc.font, "Lv." + ClientState.level + "   Mastery " + ClientState.mastery
                    + "   Fingers " + ClientState.fingers + "/20", bx, by + 17, 0xFFFF7777);

            if (ClientState.combat)
                g.drawCenteredString(mc.font, "COMBAT MODE  (K)", w / 2, 8, 0xFFFF4444);
            if (ClientState.sukuna)
                g.drawCenteredString(mc.font, "SUKUNA HAS CONTROL", w / 2, 20, 0xFFCC0000);
        }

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
            g.pose().pushPose();
            g.pose().translate(w / 2f, h / 2f, 0);
            g.pose().scale(scale, scale, 1f);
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

    static final String[] SHORT = {"RUSH", "FIST", "KICK", "FOCUS", "DISM", "CLEAVE", "FUGA", "DOMAIN", "SOUL", "SENSE"};
    static final int[] GROUP_GAP = {0, 0, 0, 0, 8, 0, 0, 0, 8, 0};

    private static String keyName(int i) {
        String n = ClientModEvents.ABILITY[i].getTranslatedKeyMessage().getString().toUpperCase();
        return n.length() > 3 ? n.substring(0, 3) : n;
    }

    /** Compact stacked HUD (top-left): identity, energy, xp, then the ability bar with live key names. */
    private static void drawHud(GuiGraphics g, Minecraft mc, int w, int h) {
        boolean sk = ClientState.sukuna || ClientState.charSukuna;
        int accent = sk ? 0xFFE02848 : 0xFFB26BFF, accent2 = sk ? 0xFF6A0A18 : 0xFF4A1FB8;
        int x0 = 8, y0 = 8, slot = 22, gap = 2;
        int pw = 10 * (slot + gap) + 16 + 6;
        // panel
        g.fill(x0 - 3, y0 - 3, x0 + pw + 3, y0 + 80, 0xA0080810);
        g.fill(x0 - 3, y0 - 3, x0 - 1, y0 + 80, accent);
        // identity row
        String name = sk ? "RYOMEN SUKUNA" : "YUJI ITADORI";
        g.drawString(mc.font, name, x0 + 2, y0, accent, true);
        String stats = "Lv." + ClientState.level + "  CP " + ClientState.cp + "  Fingers " + ClientState.fingers + "/20  Mastery " + ClientState.mastery;
        g.pose().pushPose(); g.pose().translate(x0 + 2, y0 + 11, 0); g.pose().scale(0.75f, 0.75f, 1f);
        g.drawString(mc.font, stats, 0, 0, 0xFFCCCCDD, false); g.pose().popPose();
        // energy (stacked) + xp
        int by = y0 + 22, bw = pw - 4;
        float fr = Math.min(1f, ClientState.energy / Math.max(1f, ClientState.maxEn));
        g.fill(x0 + 1, by - 1, x0 + bw + 3, by + 11, 0xFF000000);
        g.fill(x0 + 2, by, x0 + bw + 2, by + 10, 0xFF150A26);
        g.fillGradient(x0 + 2, by, x0 + 2 + (int) (bw * fr), by + 10, accent, accent2);
        g.fill(x0 + 2, by, x0 + 2 + (int) (bw * fr), by + 2, 0x55FFFFFF);
        g.pose().pushPose(); g.pose().translate(x0 + 5, by + 2, 0); g.pose().scale(0.8f, 0.8f, 1f);
        g.drawString(mc.font, "CURSED ENERGY  " + (int) ClientState.energy + " / " + (int) ClientState.maxEn, 0, 0, 0xFFFFFFFF, true); g.pose().popPose();
        float xr = Math.min(1f, ClientState.xp / (float) Math.max(1, ClientState.xpNeed));
        g.fill(x0 + 2, by + 13, x0 + bw + 2, by + 16, 0xFF1A1A22);
        g.fill(x0 + 2, by + 13, x0 + 2 + (int) (bw * xr), by + 16, 0xFF55FF88);
        // ability slots
        boolean[] open = {true, true, true, true,
                ClientState.fingers >= 2 || sk, ClientState.fingers >= 5 || sk, ClientState.fingers >= 8 || sk,
                ClientState.mastery >= 100 || ClientState.sukuna, ClientState.soul, ClientState.soul};
        int sy = by + 22, x = x0 + 2;
        for (int i = 0; i < 10; i++) {
            x += GROUP_GAP[i];
            boolean flash = i == 1 && ClientState.dfWindow;
            int border = flash ? 0xFFFFD84D : (open[i] ? accent : 0xFF444444);
            g.fill(x - 1, sy - 1, x + slot + 1, sy + slot + 1, border);
            g.fill(x, sy, x + slot, sy + slot, open[i] ? 0xE0141024 : 0xE0101010);
            if (open[i]) g.fillGradient(x, sy + slot / 2, x + slot, sy + slot, 0x00000000, 0x55000000 | (accent & 0xFFFFFF));
            g.pose().pushPose(); g.pose().translate(x + 2, sy + 2, 0); g.pose().scale(0.7f, 0.7f, 1f);
            g.drawString(mc.font, keyName(i), 0, 0, open[i] ? 0xFFFFE9A0 : 0xFF666666, false); g.pose().popPose();
            g.pose().pushPose(); g.pose().translate(x + slot / 2f, sy + slot - 9, 0); g.pose().scale(0.6f, 0.6f, 1f);
            g.drawCenteredString(mc.font, open[i] ? SHORT[i] : "LOCK", 0, 0, open[i] ? 0xFFFFFFFF : 0xFF777777); g.pose().popPose();
            if (ClientState.cd[i] > 0) {
                float f = Math.min(1f, ClientState.cd[i] / (float) ClientState.CD_MAX[i]);
                g.fill(x, sy + slot - (int) (slot * f), x + slot, sy + slot, 0xB0000000);
                g.pose().pushPose(); g.pose().translate(x + slot / 2f, sy + 8, 0); g.pose().scale(0.8f, 0.8f, 1f);
                g.drawCenteredString(mc.font, String.valueOf((ClientState.cd[i] + 19) / 20), 0, 0, 0xFFFFFFFF); g.pose().popPose();
            }
            x += slot + gap;
        }
        g.pose().pushPose(); g.pose().translate(x0 + 2, sy + slot + 4, 0); g.pose().scale(0.7f, 0.7f, 1f);
        g.drawString(mc.font, "G hub   K combat   hold SHIFT = charge   (rebind in Controls > JJK)", 0, 0, 0xFF9A9AB0, false); g.pose().popPose();

        if (ClientState.combat) g.drawCenteredString(mc.font, "COMBAT MODE  (K)", w / 2, 8, 0xFFFF4444);
        if (ClientState.sukuna) g.drawCenteredString(mc.font, "SUKUNA HAS CONTROL", w / 2, 20, 0xFFCC0000);
    }
}
