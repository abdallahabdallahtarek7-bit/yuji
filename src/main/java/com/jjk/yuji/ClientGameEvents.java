package com.jjk.yuji;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = JJKMod.MODID, value = Dist.CLIENT)
public class ClientGameEvents {

    private static float ease() {
        if (ClientState.cutTicks <= 0) return 0f;
        return Math.min(1f, Math.min(ClientState.cutTicks, ClientState.cutMax - ClientState.cutTicks) / 8f);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        for (int i = 0; i < ClientModEvents.KEYS.length; i++)
            while (ClientModEvents.KEYS[i].consumeClick())
                Net.CH.sendToServer(new Net.AbilityMsg(i));
        if (ClientState.cutTicks > 0) ClientState.cutTicks--;
    }

    @SubscribeEvent
    public static void onFov(ComputeFovModifierEvent e) {
        e.setNewFovModifier(e.getNewFovModifier() * (1f - 0.2f * ease()));
    }

    @SubscribeEvent
    public static void onRender(RenderGuiEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = e.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();

        if (ClientState.yuji) {
            int x = 10, y = h - 40, bw = 100;
            g.fill(x - 1, y - 1, x + bw + 1, y + 7, 0xFF000000);
            g.fill(x, y, x + (int) (bw * ClientState.energy / 100f), y + 6, 0xFF7A1CFF);
            g.drawString(mc.font, "Cursed Energy", x, y - 11, 0xFFFFFF);
            g.drawString(mc.font, "Mastery Lv." + ClientState.mastery, x, y + 10, 0xFF5555);
        }

        float ease = ease();
        if (ease > 0f) {
            int bar = (int) (h * 0.12f * ease);
            g.fill(0, 0, w, h, ((int) (60 * ease) << 24) | 0x990000);
            g.fill(0, 0, w, bar, 0xFF000000);
            g.fill(0, h - bar, w, h, 0xFF000000);
            g.pose().pushPose();
            g.pose().translate(w / 2f, h / 2f, 0);
            g.pose().scale(3f, 3f, 1f);
            g.drawCenteredString(mc.font, ClientState.cutText, 0, -4, 0xFFFF2020);
            g.pose().popPose();
        }
    }
}
