package com.jjk.yuji;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Jujutsu Hub: fighters, skill tree, missions, shop, Sukuna's Inner World and the achievements ("Awards"). */
public class HubScreen extends Screen {
    private int tab = 0, page = 0;
    private static final String[] TABS = {"Fighters", "Skills", "Missions", "Shop", "Inner World", "Awards"};
    private static final int PURPLE = 0xFFB26BFF, ROW = 26, PER_PAGE = 6;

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

    private int top() { return 52; }
    private int left() { return width / 2 - 200; }

    void rebuild() {
        clearWidgets();
        int tw = 70, x0 = width / 2 - (TABS.length * tw) / 2;
        for (int i = 0; i < TABS.length; i++) {
            final int t = i;
            Button b = Button.builder(Component.literal(TABS[i]), bt -> { tab = t; page = 0; rebuild(); })
                    .bounds(x0 + i * tw, 22, tw - 2, 20).build();
            b.active = (i != tab);
            addRenderableWidget(b);
        }
        switch (tab) {
            case 0 -> fighters();
            case 1 -> tree();
            case 2 -> missions();
            case 3 -> shop();
            case 4 -> inner();
            default -> { }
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

    private static final int CARD_W = 176, CARD_H = 148;

    private int cardX(int i) { return width / 2 + (i == 0 ? -CARD_W - 8 : 8); }

    // ---------------------------------------------------------------- fighters
    private void fighters() {
        int y = top() + 6 + CARD_H - 28;
        boolean yujiOn = ClientState.charYuji, sukOn = ClientState.charSukuna;
        btn(yujiOn ? "Selected" : "Select Yuji", cardX(0) + 18, y, CARD_W - 36, !yujiOn, () -> pick(0));
        btn("Not selectable: he is in his own world", cardX(1) + 18, y, CARD_W - 36, false, () -> { });
    }

    private void portrait(GuiGraphics g, ResourceLocation tex, int texSize, int x, int y, int size) {
        int s = texSize / 64;
        RenderSystem.enableBlend();
        g.blit(tex, x, y, size, size, 8 * s, 8 * s, 8 * s, 8 * s, texSize, texSize);   // face
        g.blit(tex, x, y, size, size, 40 * s, 8 * s, 8 * s, 8 * s, texSize, texSize);  // hair layer
    }

    private void card(GuiGraphics g, int i, String name, String role, String l1, String l2, int accent, boolean chosen,
                      ResourceLocation tex, int texSize) {
        int x = cardX(i), y = top() + 6;
        g.fill(x - 1, y - 1, x + CARD_W + 1, y + CARD_H + 1, chosen ? accent : 0xFF3A2A55);
        g.fill(x, y, x + CARD_W, y + CARD_H, 0xE0120C20);
        g.fillGradient(x, y, x + CARD_W, y + 66, 0x00000000, (accent & 0xFFFFFF) | 0x55000000);
        g.fill(x + CARD_W / 2 - 30, y + 6, x + CARD_W / 2 + 30, y + 66, accent);
        g.fill(x + CARD_W / 2 - 28, y + 8, x + CARD_W / 2 + 28, y + 64, 0xFF000000);
        portrait(g, tex, texSize, x + CARD_W / 2 - 28, y + 8, 56);
        g.drawCenteredString(font, name, x + CARD_W / 2, y + 70, 0xFFFFFFFF);
        g.drawCenteredString(font, role, x + CARD_W / 2, y + 81, accent);
        g.drawCenteredString(font, l1, x + CARD_W / 2, y + 93, 0xFFAAAAAA);
        g.drawCenteredString(font, l2, x + CARD_W / 2, y + 103, 0xFFAAAAAA);
    }

    // ---------------------------------------------------------------- skill tree
    private void node(int idx, int cx, int y) {
        int rank = ClientState.ranks[idx];
        int par = Skills.PARENT[idx];
        boolean parentOk = par < 0 || ClientState.ranks[par] > 0;
        boolean can = idx != 5 && rank < Skills.MAX[idx] && parentOk && ClientState.sp > 0;
        btn(Skills.NAME[idx] + "  " + rank + "/" + Skills.MAX[idx], cx - 62, y, 124, can,
                () -> Net.CH.sendToServer(new Net.MenuMsg(1, idx)));
    }

    private void tree() {
        int cx = width / 2, y1 = top() + 34, y2 = top() + 98;
        int[] xs = {cx - 150, cx, cx + 150};
        for (int i = 0; i < 3; i++) {
            node(i, xs[i], y1);
            node(i + 3, xs[i], y2);
        }
    }

    // ---------------------------------------------------------------- missions / shop (paged)
    private int pages(int n) { return Math.max(1, (n + PER_PAGE - 1) / PER_PAGE); }

    private void pager(int n) {
        int y = top() + 6 + PER_PAGE * ROW + 2, cx = width / 2;
        btn("<", cx - 60, y, 24, page > 0, () -> { page--; rebuild(); });
        btn(">", cx + 36, y, 24, page < pages(n) - 1, () -> { page++; rebuild(); });
    }

    private void missions() {
        int n = Missions.NAME.length;
        for (int r = 0; r < PER_PAGE; r++) {
            final int idx = page * PER_PAGE + r;
            if (idx >= n) break;
            boolean claimed = (ClientState.claimed & (1 << idx)) != 0;
            boolean done = ClientState.prog[idx] >= Missions.TARGET[idx];
            btn(claimed ? "Claimed" : (done ? "Claim" : "In progress"), left() + 310, top() + 6 + r * ROW, 90, done && !claimed,
                    () -> Net.CH.sendToServer(new Net.MenuMsg(2, idx)));
        }
        pager(n);
    }

    private void shop() {
        int n = Missions.SHOP_NAME.length;
        for (int r = 0; r < PER_PAGE; r++) {
            final int idx = page * PER_PAGE + r;
            if (idx >= n) break;
            btn("Buy - " + Missions.SHOP_PRICE[idx] + " CP", left() + 310, top() + 6 + r * ROW, 90,
                    ClientState.cp >= Missions.SHOP_PRICE[idx], () -> Net.CH.sendToServer(new Net.MenuMsg(3, idx)));
        }
        pager(n);
    }

    private void inner() {
        int cx = width / 2, y = top() + 96;
        if (ClientState.inner)
            btn(ClientState.trapped ? "Locked: make a Binding Vow with Sukuna" : "Return to the world", cx - 120, y, 240, !ClientState.trapped, () -> { Net.CH.sendToServer(new Net.MenuMsg(5, 0)); onClose(); });
        else
            btn("Enter Sukuna's Inner World", cx - 120, y, 240, ClientState.fingers > 0, () -> { Net.CH.sendToServer(new Net.MenuMsg(4, 0)); onClose(); });
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (tab == 2 || tab == 3) {
            int n = tab == 2 ? Missions.NAME.length : Missions.SHOP_NAME.length;
            int np = Math.max(0, Math.min(pages(n) - 1, page + (delta < 0 ? 1 : -1)));
            if (np != page) { page = np; rebuild(); }
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    private void small(GuiGraphics g, String s, int x, int y, int col, float sc) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(sc, sc, 1f);
        g.drawString(font, s, 0, 0, col, false);
        g.pose().popPose();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fillGradient(0, 0, width, height, 0xF0050008, 0xF03A0A4A);
        long tk = System.currentTimeMillis() / 40;
        for (int i = 0; i < 26; i++) {   // slow rising cursed-energy motes
            int mx2 = (int) ((i * 97 + Math.sin((tk + i * 13) * 0.03) * 30 + 400) % Math.max(1, width));
            int my2 = height - (int) (((tk * (1 + i % 3) + i * 53) % (height + 20)));
            g.fill(mx2, my2, mx2 + 2, my2 + 2, 0x66000000 | (i % 2 == 0 ? 0x8855CC : 0x3AA0FF));
        }
        int cx = width / 2, top = top();
        g.fillGradient(cx - 214, top - 8, cx + 214, height - 6, 0xAA120A22, 0xAA040208);
        g.fill(cx - 214, top - 8, cx + 214, top - 6, PURPLE);
        g.fill(cx - 214, top - 8, cx - 212, height - 6, 0x88FFFFFF & PURPLE | 0x66000000);
        g.fill(cx + 212, top - 8, cx + 214, height - 6, 0x66000000 | (PURPLE & 0xFFFFFF));
        g.fillGradient(0, 0, width, 18, 0xEE000000, 0xCC12081E);
        g.fill(0, 17, width, 18, PURPLE);
        g.drawString(font, "JUJUTSU HUB", 8, 5, PURPLE);
        g.drawString(font, "CP " + ClientState.cp + "   SP " + ClientState.sp + "   Lv." + ClientState.level
                + "   Fingers " + ClientState.fingers + "/20", cx - 80, 5, 0xFFD9B8FF);

        if (tab == 1) {
            int y1 = top + 34, y2 = top + 98;
            g.drawCenteredString(font, "YUJI ITADORI", cx, top - 2, 0xFFFF6666);
            g.fill(cx - 150, top + 16, cx + 150, top + 18, 0xFF8855CC);
            for (int dx : new int[]{-150, 0, 150}) {
                g.fill(cx + dx - 1, top + 10, cx + dx + 1, y1, 0xFF8855CC);
                g.fill(cx + dx - 1, y1 + 20, cx + dx + 1, y2, 0xFF8855CC);
            }
            g.fill(cx - 1, top + 8, cx + 1, top + 18, 0xFF8855CC);
            for (int i = 0; i < 3; i++) {
                int x = cx + (i - 1) * 150;
                g.drawCenteredString(font, Skills.DESC[i], x, y1 + 24, 0xFFAAAAAA);
                g.drawCenteredString(font, Skills.DESC[i + 3], x, y2 + 24, 0xFFAAAAAA);
            }
            int by = y2 + 46;
            g.fill(cx - 200, by, cx + 200, by + 40, 0x66200010);
            g.fill(cx - 200, by, cx - 198, by + 40, ClientState.blood ? 0xFFE02848 : 0xFF444444);
            g.drawString(font, "BLOOD MANIPULATION  " + (ClientState.blood ? "UNLOCKED" : "LOCKED"), cx - 190, by + 4, ClientState.blood ? 0xFFFF5566 : 0xFF888888);
            small(g, "N  Piercing Blood: a spiral beam that pierces everything in a line", cx - 190, by + 17, 0xFFCCCCDD, 0.8f);
            small(g, "M  Blood Hold: chains bind and bleed every enemy near you", cx - 190, by + 27, 0xFFCCCCDD, 0.8f);
            g.drawCenteredString(font, ClientState.blood ? "Earn Skill Points by levelling up and completing missions."
                    : "Unlock: Binding Vow (Lv.40), then cut down Choso with 3 Dismantles.", cx, by + 46, 0xFFFFFFFF);
        } else if (tab == 2) {
            int n = Missions.NAME.length;
            for (int r = 0; r < PER_PAGE; r++) {
                int idx = page * PER_PAGE + r;
                if (idx >= n) break;
                boolean claimed = (ClientState.claimed & (1 << idx)) != 0;
                int pr = Math.min(ClientState.prog[idx], Missions.TARGET[idx]);
                int y = top + 6 + r * ROW;
                g.drawString(font, Missions.NAME[idx], left(), y, claimed ? 0xFF66AA66 : 0xFFFFFFFF);
                String rw = pr + "/" + Missions.TARGET[idx] + "  +" + Missions.SP[idx] + "SP +" + Missions.CP[idx] + "CP";
                g.drawString(font, rw, left() + 300 - font.width(rw), y, 0xFFD9B8FF, false);
                float f = pr / (float) Missions.TARGET[idx];
                g.fill(left(), y + 11, left() + 300, y + 14, 0xFF1A1A22);
                g.fill(left(), y + 11, left() + (int) (300 * f), y + 14, claimed ? 0xFF66AA66 : PURPLE);
                small(g, Missions.HINT[idx], left(), y + 16, 0xFF8888A0, 0.7f);
            }
            g.drawCenteredString(font, "Page " + (page + 1) + "/" + pages(n) + "  (mouse wheel)", cx, top + 10 + PER_PAGE * ROW, 0xFF9A9AB0);
        } else if (tab == 3) {
            int n = Missions.SHOP_NAME.length;
            for (int r = 0; r < PER_PAGE; r++) {
                int idx = page * PER_PAGE + r;
                if (idx >= n) break;
                g.drawString(font, Missions.SHOP_NAME[idx], left(), top + 12 + r * ROW, 0xFFFFFFFF);
            }
            g.drawCenteredString(font, "Earn Cursed Points (CP) by exorcising curses and winning spars.  Page " + (page + 1) + "/" + pages(n),
                    cx, top + 10 + PER_PAGE * ROW, 0xFF9A9AB0);
        } else if (tab == 4) {
            g.drawCenteredString(font, "Sukuna's Malevolent Shrine", cx, top + 16, 0xFFCC2222);
            g.drawCenteredString(font, "20 finger altars glow for every finger you eat.", cx, top + 34, 0xFFFFFFFF);
            g.drawCenteredString(font, "Eat all 20 and the King of Curses returns (Heian Era).", cx, top + 48, 0xFFFFAAAA);
            g.drawCenteredString(font, ClientState.trapped ? "You died. The only way out: talk to Sukuna and make a Binding Vow (no level needed)." : "Binding Vow (Lv.40) opens Choso's mission. The soul is taught by Yuki Tsukumo.", cx, top + 66, 0xFFD9B8FF);
        } else if (tab == 5) {
            int got = 0;
            for (int i = 0; i < Achievements.COUNT; i++) if ((ClientState.ach & (1 << i)) != 0) got++;
            g.drawCenteredString(font, "ACHIEVEMENTS  " + got + "/" + Achievements.COUNT + "   (also in the Advancements screen)", cx, top - 2, 0xFFFFD84D);
            for (int i = 0; i < Achievements.COUNT; i++) {
                boolean have = (ClientState.ach & (1 << i)) != 0;
                int x = cx - 208 + (i / 6) * 210, y = top + 10 + (i % 6) * 30;
                g.fill(x, y, x + 204, y + 28, have ? 0xCC3A2A00 : 0xA0101018);
                g.fill(x, y, x + 3, y + 28, have ? 0xFFFFD84D : 0xFF444444);
                g.drawString(font, (have ? "" : "? ") + Achievements.NAME[i], x + 8, y + 4, have ? 0xFFFFE9A0 : 0xFF777777);
                small(g, Achievements.DESC[i], x + 8, y + 17, have ? 0xFFCCCCDD : 0xFF666666, 0.7f);
            }
        } else {
            card(g, 0, "Yuji Itadori", "Fighter", "Divergent Fist, Black Flash,", "Manji Kick, Blood skills", 0xFFE0707A,
                    ClientState.charYuji, JJKPlayerRenderer.YUJI, 256);
            card(g, 1, "Ryomen Sukuna", "King of Curses", "Dismantle, Cleave, Fuga, Domain", "needs 1+ finger - x1.6 damage", 0xFFE02848,
                    ClientState.charSukuna, JJKPlayerRenderer.SUKUNA, 256);
            g.drawCenteredString(font, "Your skin changes to the chosen fighter (press F5 to see it).", cx, top + CARD_H + 12, 0xFF9A9AB0);
        }
        super.render(g, mx, my, pt);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
