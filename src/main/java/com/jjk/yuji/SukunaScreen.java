package com.jjk.yuji;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

import java.util.Map;

/**
 * Dialog with an NPC (0 Sukuna, 1 Gojo, 2 Shoko). The world stays visible: the camera locks onto the NPC
 * and the player cannot move while talking. Sukuna's "deal" version has Yes / No answers only.
 */
public class SukunaScreen extends Screen {
    private static final String[] NAME = {"Ryomen Sukuna", "Satoru Gojo", "Shoko Ieiri"};
    private static final int[] NAME_COLOR = {0xFFE02848, 0xFF7FD4FF, 0xFFFFFFFF};

    private final int npc;
    private final boolean deal;

    public SukunaScreen(int npc, boolean deal) {
        super(Component.literal(NAME[Mth.clamp(npc, 0, 2)]));
        this.npc = Mth.clamp(npc, 0, 2);
        this.deal = deal;
        if (deal) ClientState.sukunaLine = "You are dying, brat. Let me blend with you, and I will keep this body alive.";
    }

    @Override public boolean shouldCloseOnEsc() { return !deal; }

    @Override public boolean isPauseScreen() { return false; }

    private void talk(int kind, boolean close) {
        Net.CH.sendToServer(new Net.TalkMsg(kind));
        if (close) onClose();
    }

    private void add(String label, int x, int y, int w, Runnable r) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> r.run()).bounds(x, y, w, 20).build());
    }

    @Override
    protected void init() {
        int cx = width / 2, y = height - 32;
        if (deal) {
            add("Yes, I want to blend", cx - 160, y, 150, () -> talk(2, true));
            add("No. I'll do it myself", cx + 10, y, 150, () -> talk(3, true));
            return;
        }
        String[] labels;
        Runnable[] acts;
        if (npc == 0) {
            labels = new String[]{"Talk", "Take my body?", "Binding Vow", "Close"};
            acts = new Runnable[]{() -> talk(0, false), () -> talk(1, true), () -> talk(4, true), this::onClose};
        } else if (npc == 1) {
            labels = new String[]{"Chat", "Teach me RCT", "Give me a mission", "Close"};
            acts = new Runnable[]{() -> talk(8, false), () -> talk(5, false), () -> talk(6, false), this::onClose};
        } else {
            labels = new String[]{"Chat", "Heal me", "Close"};
            acts = new Runnable[]{() -> talk(9, false), () -> talk(7, false), this::onClose};
        }
        int bw = 118, gap = 6, total = labels.length * bw + (labels.length - 1) * gap;
        int x = cx - total / 2;
        for (int i = 0; i < labels.length; i++) add(labels[i], x + i * (bw + gap), y, bw, acts[i]);
    }

    /** The NPC we are looking at (the entity the server told us about, or Sukuna's throne figure for the deal). */
    private Entity target() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        if (ClientState.dialogEntity >= 0) {
            Entity e = mc.level.getEntity(ClientState.dialogEntity);
            if (e != null) return e;
        }
        if (npc == 0) {
            for (Map.Entry<Integer, int[]> en : ClientState.CURSES.entrySet()) {
                if (en.getValue()[1] == 8) {
                    Entity e = mc.level.getEntity(en.getKey());
                    if (e != null) return e;
                }
            }
        }
        return null;
    }

    @Override
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Entity e = target();
        if (e == null) return;
        double dx = e.getX() - mc.player.getX(), dz = e.getZ() - mc.player.getZ();
        double dy = (e.getY() + e.getBbHeight() * 0.85) - mc.player.getEyeY();
        float yaw = (float) (Math.atan2(dz, dx) * 180.0 / Math.PI) - 90f;
        float pitch = (float) (-(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * 180.0 / Math.PI));
        float ny = Mth.rotLerp(0.4f, mc.player.getYRot(), yaw);
        float np = Mth.lerp(0.4f, mc.player.getXRot(), pitch);
        mc.player.setYRot(ny); mc.player.setXRot(np);
        mc.player.yRotO = ny; mc.player.xRotO = np;
        mc.player.setYHeadRot(ny);
        mc.player.setDeltaMovement(0, mc.player.getDeltaMovement().y, 0);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        // letterbox bars + a dark panel at the bottom: the NPC stays visible in the middle of the screen
        int bar = height / 9;
        g.fill(0, 0, width, bar, 0xFF000000);
        g.fill(0, height - bar - 70, width, height, 0xB0000000);
        g.fillGradient(0, height - bar - 120, width, height - bar - 70, 0x00000000, 0xB0000000);
        int cx = width / 2;
        g.drawCenteredString(font, NAME[npc], cx, height - bar - 62 + 0, NAME_COLOR[npc]);
        if (npc == 0 && !deal)
            g.drawCenteredString(font, "Fingers " + ClientState.fingers + "/20", cx, height - bar - 50, 0xFFFFAAAA);
        if (deal) g.drawCenteredString(font, "- A DEAL WITH THE KING OF CURSES -", cx, height - bar - 50, 0xFFFFAAAA);
        g.drawWordWrap(font, Component.literal("\"" + ClientState.sukunaLine + "\""), 40, height - bar - 36, width - 80, 0xFFFFFFFF);
        super.render(g, mx, my, pt);
    }
}
