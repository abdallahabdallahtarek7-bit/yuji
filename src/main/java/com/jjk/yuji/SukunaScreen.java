package com.jjk.yuji;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class SukunaScreen extends Screen {
    public SukunaScreen() { super(Component.literal("Ryomen Sukuna")); }

    @Override
    protected void init() {
        int cx = width / 2, y = height - 40;
        addRenderableWidget(Button.builder(Component.literal("Talk"),
                b -> Net.CH.sendToServer(new Net.TalkMsg(0))).bounds(cx - 160, y, 70, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Can you take my body?"),
                b -> Net.CH.sendToServer(new Net.TalkMsg(1))).bounds(cx - 85, y, 170, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Close"),
                b -> onClose()).bounds(cx + 90, y, 70, 20).build());
    }

    private static int c(int alpha, int rgb) { return (alpha << 24) | rgb; }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fillGradient(0, 0, width, height, 0xFF120000, 0xFF4A0A0A);
        float a = 0.25f + 0.75f * Math.min(7, ClientState.fingers) / 7f;
        int al = (int) (255 * a);
        int cx = width / 2, top = 28;

        // shrine
        g.fill(cx - 150, top + 10, cx - 138, height - 100, c(al, 0x3A0A0A));
        g.fill(cx + 138, top + 10, cx + 150, height - 100, c(al, 0x3A0A0A));
        g.fill(cx - 165, top, cx + 165, top + 12, c(al, 0x5A1010));
        g.fill(cx - 150, top + 26, cx + 150, top + 32, c(al, 0x5A1010));

        // Sukuna (gets clearer with every finger)
        g.fill(cx - 50, top + 150, cx + 50, height - 100, c(al, 0x1A1A1A));     // shoulders
        g.fill(cx - 12, top + 125, cx + 12, top + 150, c(al, 0xD9B08C));        // neck
        g.fill(cx - 30, top + 50, cx + 30, top + 128, c(al, 0xE2BC98));         // head
        g.fill(cx - 34, top + 38, cx + 34, top + 64, c(al, 0xE87FA0));          // pink hair
        g.fill(cx - 34, top + 38, cx - 28, top + 100, c(al, 0xE87FA0));
        g.fill(cx + 28, top + 38, cx + 34, top + 100, c(al, 0xE87FA0));
        g.fill(cx - 22, top + 80, cx - 10, top + 85, c(al, 0xCC0000));          // eyes
        g.fill(cx + 10, top + 80, cx + 22, top + 85, c(al, 0xCC0000));
        g.fill(cx - 22, top + 92, cx - 10, top + 96, c(al, 0xCC0000));
        g.fill(cx + 10, top + 92, cx + 22, top + 96, c(al, 0xCC0000));
        g.fill(cx - 26, top + 74, cx - 24, top + 100, c(al, 0x222222));         // face marks
        g.fill(cx + 24, top + 74, cx + 26, top + 100, c(al, 0x222222));
        g.fill(cx - 14, top + 112, cx + 14, top + 116, c(al, 0x220000));        // mouth

        int favor = Math.round(Math.min(7, ClientState.fingers) / 7f * 100f);
        g.drawCenteredString(font, "Ryomen Sukuna", cx, 8, 0xFFCC2222);
        g.drawCenteredString(font, "Fingers " + ClientState.fingers + "/7   -   Favor " + favor + "%", cx, height - 98, 0xFFFFAAAA);
        g.drawWordWrap(font, Component.literal("\"" + ClientState.sukunaLine + "\""), 40, height - 80, width - 80, 0xFFFFFFFF);
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
