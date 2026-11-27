package com.jjk.yuji;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class CharacterScreen extends Screen {
    public CharacterScreen() { super(Component.literal("Choose your fighter")); }

    @Override
    protected void init() {
        int cx = width / 2, y = height / 2 - 50;
        addBtn("Yuji Itadori  -  Strike Rush / Divergent Fist / Black Flash", cx, y, true, () -> pick(0));
        addBtn("Ryomen Sukuna  -  needs a finger (asks to take your body)", cx, y + 26, ClientState.fingers > 0, () -> pick(1));
        addBtn("Satoru Gojo  -  coming soon", cx, y + 52, false, () -> {});
        addBtn("Megumi Fushiguro  -  coming soon", cx, y + 78, false, () -> {});
    }

    private void addBtn(String label, int cx, int y, boolean on, Runnable r) {
        Button b = Button.builder(Component.literal(label), btn -> r.run()).bounds(cx - 170, y, 340, 20).build();
        b.active = on;
        addRenderableWidget(b);
    }

    private void pick(int ch) {
        Net.CH.sendToServer(new Net.SelectMsg(ch));
        onClose();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fillGradient(0, 0, width, height, 0xE0100018, 0xE03A0A4A);
        g.drawCenteredString(font, "JUJUTSU KAISEN", width / 2, height / 2 - 90, 0xFFB26BFF);
        g.drawCenteredString(font, "Choose your fighter", width / 2, height / 2 - 74, 0xFFFFFF);
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
