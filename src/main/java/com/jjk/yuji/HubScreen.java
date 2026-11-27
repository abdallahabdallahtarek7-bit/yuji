package com.jjk.yuji;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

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
        int tw = 92, x0 = width / 2 - (TABS.length * tw) / 2;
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

    private void fighters() {
        int cx = width / 2, y = top() + 30;
        btn("Yuji Itadori  -  Strike Rush / Divergent Fist / Black Flash", cx - 170, y, 340, true, () -> pick(0));
        btn("Ryomen Sukuna  -  needs a finger (asks to take your body)", cx - 170, y + 26, 340, ClientState.fingers > 0, () -> pick(1));
        btn("Satoru Gojo  -  coming soon", cx - 170, y + 52, 340, false, () -> {});
        btn("Megumi Fushiguro  -  coming soon", cx - 170, y + 78, 340, false, () -> {});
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
        g.fillGradient(0, 0, width, height, 0xE0100018, 0xE03A0A4A);
        int cx = width / 2, top = top();
        g.drawString(font, "CP: " + ClientState.cp + "    Skill Points: " + ClientState.sp + "    Lv." + ClientState.level
                + "    Fingers " + ClientState.fingers + "/20", cx - 200, 8, 0xFFD9B8FF);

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
            g.drawCenteredString(font, "Choose your fighter", cx, top + 10, 0xFFFFFFFF);
        }
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
