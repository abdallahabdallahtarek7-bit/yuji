package com.jjk.yuji;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Jujutsu Hub: fighters, skill tree, missions, shop and Sukuna's Inner World. */
public class HubScreen extends Screen {
    private int tab = 0;
    private static final String[] TABS = {"Fighters", "Skill Tree", "Missions", "Shop", "Inner World"};

    public HubScreen() { super(Component.literal("Jujutsu Hub")); }

    @Override
    protected void init() {
        ClientState.hubRefresh = this::rebuild;
        Net.CH.sendToServer(new Net.MenuMsg(6, 0));
        rebuild();
    }

    @Override
    public void onClose() {
        ClientState.hubRefresh = null;
        super.onClose();
    }

    private int top() { return 56; }

    void rebuild() {
        clearWidgets();
        int tw = 90, x0 = width / 2 - (TABS.length * tw) / 2;
        for (int i = 0; i < TABS.length; i++) {
            final int t = i;
            Button b = Button.builder(Component.literal(TABS[i]), bt -> { tab = t; rebuild(); })
                    .bounds(x0 + i * tw, 22, tw - 2, 20).build();
            b.active = (i != tab);
            addRenderableWidget(b);
        }
        switch (tab) {
            case 0 -> fighters();
            case 1 -> tree();
            case 2 -> missions();
            case 3 -> shop();
            default -> inner();
        }
    }

    private void btn(String label, int x, int y, int w, boolean on, Runnable r) {
        Button b = Button.builder(Component.literal(label), bt -> r.run()).bounds(x, y, w, 20).build();
        b.active = on;
        addRenderableWidget(b);
    }

    private void pick(int ch) {
        Net.CH.sendToServer(new Net.SelectMsg(ch));
        onClose();
    }

    private static final int CARD_W = 176, CARD_H = 150;

    private int cardX(int i) { return width / 2 + (i == 0 ? -CARD_W - 8 : 8); }

    private void fighters() {
        int y = top() + 8 + CARD_H - 26;
        boolean yujiOn = ClientState.charYuji, sukOn = ClientState.charSukuna;
        btn(yujiOn ? "Selected" : "Select Yuji", cardX(0) + 18, y, CARD_W - 36, !yujiOn, () -> pick(0));
        btn(sukOn ? "Selected" : (ClientState.fingers > 0 ? "Select Sukuna" : "Needs a finger"), cardX(1) + 18, y, CARD_W - 36,
                !sukOn && ClientState.fingers > 0, () -> pick(1));
    }

    private void portrait(GuiGraphics g, ResourceLocation tex, int texSize, int x, int y, int size) {
        int s = texSize / 64;
        RenderSystem.enableBlend();
        g.blit(tex, x, y, size, size, 8 * s, 8 * s, 8 * s, 8 * s, texSize, texSize);   // face
        g.blit(tex, x, y, size, size, 40 * s, 8 * s, 8 * s, 8 * s, texSize, texSize);  // hair layer
    }

    private void card(GuiGraphics g, int i, String name, String role, String l1, String l2, int accent, boolean chosen,
                      ResourceLocation tex, int texSize) {
        int x = cardX(i), y = top() + 8;
        g.fill(x - 1, y - 1, x + CARD_W + 1, y + CARD_H + 1, chosen ? accent : 0xFF3A2A55);
        g.fill(x, y, x + CARD_W, y + CARD_H, 0xE0120C20);
        g.fillGradient(x, y, x + CARD_W, y + 70, 0x00000000, (accent & 0xFFFFFF) | 0x55000000);
        g.fill(x + CARD_W / 2 - 34, y + 8, x + CARD_W / 2 + 34, y + 76, accent);
        portrait(g, tex, texSize, x + CARD_W / 2 - 32, y + 10, 64);
        g.drawCenteredString(font, name, x + CARD_W / 2, y + 82, 0xFFFFFFFF);
        g.drawCenteredString(font, role, x + CARD_W / 2, y + 94, accent);
        g.drawCenteredString(font, l1, x + CARD_W / 2, y + 108, 0xFFAAAAAA);
        g.drawCenteredString(font, l2, x + CARD_W / 2, y + 118, 0xFFAAAAAA);
    }

    private void node(int idx, int cx, int y) {
        int rank = ClientState.ranks[idx];
        int par = Skills.PARENT[idx];
        boolean parentOk = par < 0 || ClientState.ranks[par] > 0;
        boolean can = idx != 5 && rank < Skills.MAX[idx] && parentOk && ClientState.sp > 0;
        btn(Skills.NAME[idx] + "  " + rank + "/" + Skills.MAX[idx], cx - 62, y, 124, can,
                () -> Net.CH.sendToServer(new Net.MenuMsg(1, idx)));
    }

    private void tree() {
        int cx = width / 2, y1 = top() + 40, y2 = top() + 116;
        int[] xs = {cx - 150, cx, cx + 150};
        for (int i = 0; i < 3; i++) {
            node(i, xs[i], y1);
            node(i + 3, xs[i], y2);
        }
    }

    private void missions() {
        int left = width / 2 - 200;
        for (int i = 0; i < 8; i++) {
            final int idx = i;
            boolean claimed = (ClientState.claimed & (1 << i)) != 0;
            boolean done = ClientState.prog[i] >= Missions.TARGET[i];
            String label = claimed ? "Claimed" : (done ? "Claim" : "In progress");
            btn(label, left + 300, top() + 4 + i * 24, 100, done && !claimed,
                    () -> Net.CH.sendToServer(new Net.MenuMsg(2, idx)));
        }
    }

    private void shop() {
        int left = width / 2 - 200;
        for (int i = 0; i < 8; i++) {
            final int idx = i;
            btn("Buy - " + Missions.SHOP_PRICE[i] + " CP", left + 300, top() + 4 + i * 24, 100,
                    ClientState.cp >= Missions.SHOP_PRICE[i], () -> Net.CH.sendToServer(new Net.MenuMsg(3, idx)));
        }
    }

    private void inner() {
        int cx = width / 2, y = top() + 90;
        if (ClientState.inner)
            btn("Return to the world", cx - 120, y, 240, true, () -> { Net.CH.sendToServer(new Net.MenuMsg(5, 0)); onClose(); });
        else
            btn("Enter Sukuna's Inner World", cx - 120, y, 240, ClientState.fingers > 0, () -> { Net.CH.sendToServer(new Net.MenuMsg(4, 0)); onClose(); });
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fillGradient(0, 0, width, height, 0xF0080010, 0xF03A0A4A);
        int cx = width / 2, top = top();
        g.fill(cx - 214, top - 8, cx + 214, height - 12, 0x88000000);
        g.fill(cx - 214, top - 8, cx + 214, top - 6, 0xFFB26BFF);
        g.fill(0, 0, width, 18, 0xCC000000);
        g.fill(0, 17, width, 18, 0xFFB26BFF);
        g.drawString(font, "JUJUTSU HUB", 8, 5, 0xFFB26BFF);
        g.drawString(font, "CP " + ClientState.cp + "   SP " + ClientState.sp + "   Lv." + ClientState.level
                + "   Fingers " + ClientState.fingers + "/20", cx - 80, 5, 0xFFD9B8FF);

        if (tab == 1) {
            int y1 = top + 40, y2 = top + 116;
            g.drawCenteredString(font, "YUJI ITADORI", cx, top + 4, 0xFFFF6666);
            g.fill(cx - 150, top + 22, cx + 150, top + 24, 0xFF8855CC);
            for (int dx : new int[]{-150, 0, 150}) {
                g.fill(cx + dx - 1, top + 14, cx + dx + 1, y1, 0xFF8855CC);
                g.fill(cx + dx - 1, y1 + 20, cx + dx + 1, y2, 0xFF8855CC);
            }
            g.fill(cx - 1, top + 14, cx + 1, top + 24, 0xFF8855CC);
            for (int i = 0; i < 3; i++) {
                int x = cx + (i - 1) * 150;
                g.drawCenteredString(font, Skills.DESC[i], x, y1 + 24, 0xFFAAAAAA);
                g.drawCenteredString(font, Skills.DESC[i + 3], x, y2 + 24, 0xFFAAAAAA);
            }
            g.drawCenteredString(font, "Earn Skill Points by levelling up and completing missions.", cx, y2 + 50, 0xFFFFFFFF);
        } else if (tab == 2) {
            int left = cx - 200;
            for (int i = 0; i < 8; i++) {
                boolean claimed = (ClientState.claimed & (1 << i)) != 0;
                int pr = Math.min(ClientState.prog[i], Missions.TARGET[i]);
                g.drawString(font, Missions.NAME[i] + "  [" + pr + "/" + Missions.TARGET[i] + "]  +" + Missions.SP[i] + "SP +" + Missions.CP[i] + "CP",
                        left, top + 10 + i * 24, claimed ? 0xFF66AA66 : 0xFFFFFFFF);
            }
        } else if (tab == 3) {
            int left = cx - 200;
            for (int i = 0; i < 8; i++)
                g.drawString(font, Missions.SHOP_NAME[i], left, top + 10 + i * 24, 0xFFFFFFFF);
            g.drawString(font, "Earn Cursed Points (CP) by exorcising curses.", left, top + 10 + 8 * 24, 0xFFAAAAAA);
        } else if (tab == 4) {
            g.drawCenteredString(font, "Sukuna's Malevolent Shrine", cx, top + 20, 0xFFCC2222);
            g.drawCenteredString(font, "20 finger altars glow for every finger you eat.", cx, top + 40, 0xFFFFFFFF);
            g.drawCenteredString(font, "Eat all 20 and the King of Curses returns (Heian Era).", cx, top + 54, 0xFFFFAAAA);
        } else {
            card(g, 0, "Yuji Itadori", "Fighter", "Divergent Fist, Black Flash,", "Manji Kick, evolving combo", 0xFFE0707A,
                    ClientState.charYuji, JJKPlayerRenderer.YUJI, 256);
            card(g, 1, "Ryomen Sukuna", "King of Curses", "Dismantle, Cleave, Fuga, Domain", "needs 1+ finger  -  x1.6 damage", 0xFFE02848,
                    ClientState.charSukuna, JJKPlayerRenderer.SUKUNA, 64);
            g.drawCenteredString(font, "Your skin changes to the chosen fighter (press F5 to see it).", cx, top + CARD_H + 18, 0xFF9A9AB0);
        }
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
