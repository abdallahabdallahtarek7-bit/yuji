package com.jjk.yuji;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = JJKMod.MODID, value = Dist.CLIENT)
public class ClientGameEvents {

    static final String[] LABEL = {"Z", "X", "C", "V", "R", "H", "J", "B"};
    static final String[] NAMES = {"Rush", "Fist", "Kick", "Focus", "Dismantle", "Cleave", "Fuga", "Domain"};

    private static float ease() {
        if (ClientState.cutTicks <= 0) return 0f;
        return Math.min(1f, Math.min(ClientState.cutTicks, ClientState.cutMax - ClientState.cutTicks) / 8f);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (ClientState.cutTicks > 0) ClientState.cutTicks--;
        if (ClientState.punch > 0) ClientState.punch--;

        if (mc.screen == null) {
            for (int i = 0; i < 8; i++)
                while (ClientModEvents.ABILITY[i].consumeClick())
                    Net.CH.sendToServer(new Net.AbilityMsg(i));
            while (ClientModEvents.COMBAT.consumeClick())
                Net.CH.sendToServer(new Net.AbilityMsg(20));
            while (ClientModEvents.SELECT.consumeClick())
                mc.setScreen(new CharacterScreen());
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
        e.setNewFovModifier(e.getNewFovModifier() * (1f - 0.2f * ease() - 0.015f * ClientState.punch));
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        float amp = ease() * 0.8f + ClientState.punch * 0.25f;
        if (amp > 0f) {
            float t = mc.player.tickCount + (float) e.getPartialTick();
            e.setRoll(e.getRoll() + (float) Math.sin(t * 1.9) * amp);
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
                    ClientState.fingers >= 2 || sk, ClientState.fingers >= 4 || sk,
                    ClientState.fingers >= 6 || sk, ClientState.mastery >= 100 || sk};
            for (int i = 0; i < 8; i++) {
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

            float max = ClientState.maxEnergy();
            int bx = 12, by = h - 40, bw = 200;
            int fill = (int) (bw * Math.min(1f, ClientState.energy / max));
            g.drawString(mc.font, "Cursed Energy " + (int) ClientState.energy + "/" + (int) max, bx, by - 12, 0xFFD9B8FF);
            g.fill(bx - 1, by - 1, bx + bw + 1, by + 9, 0xFF000000);
            g.fill(bx, by, bx + bw, by + 8, 0xFF1B1030);
            g.fillGradient(bx, by, bx + fill, by + 8, 0xFFB26BFF, 0xFF5A1FD0);
            int xpFill = (int) (bw * ClientState.xp / (float) Math.max(1, ClientState.xpNeed));
            g.fill(bx, by + 11, bx + bw, by + 14, 0xFF222222);
            g.fill(bx, by + 11, bx + xpFill, by + 14, 0xFF55FF88);
            g.drawString(mc.font, "Lv." + ClientState.level + "   Mastery " + ClientState.mastery
                    + "   Fingers " + ClientState.fingers + "/7", bx, by + 17, 0xFFFF7777);

            if (ClientState.combat)
                g.drawCenteredString(mc.font, "COMBAT MODE  (K)", w / 2, 8, 0xFFFF4444);
            if (ClientState.sukuna)
                g.drawCenteredString(mc.font, "SUKUNA HAS CONTROL", w / 2, 20, 0xFFCC0000);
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
}
