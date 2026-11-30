package com.jjk.yuji;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Random;

/**
 * Training minigame (key O). Two things at once:
 *  - PUSH-UPS: a marker slides up and down a bar; press SPACE when it is on the line (the character goes down and up with it).
 *  - CURSED ENERGY CONTROL: a W / A / S / D prompt appears; press that key before the timer runs out.
 * Successes are sent to the server (AbilityMsg 24 / 25), which rate-limits them and pays out XP and control.
 */
@Mod.EventBusSubscriber(modid = JJKMod.MODID, value = Dist.CLIENT)
public class TrainingClient {
    static float phase = 0f;           // marker position along its path, in "cycles"
    static int wasd = -1;              // -1 none, 0 W, 1 A, 2 S, 3 D
    static int wasdTicks = 0, nextPrompt = 40, flash = 0, flashGood = 0, lineFlash = 0;
    static boolean prevSpace, prevW, prevA, prevS, prevD;
    static final Random R = new Random();
    static final String[] KEY = {"W", "A", "S", "D"};

    /** marker height 0 (top) .. 1 (bottom) as a triangle wave. */
    static float marker() {
        float f = phase - (float) Math.floor(phase);
        return f < 0.5f ? f * 2f : 2f - f * 2f;
    }

    /** body bob for the push-up pose: 0 = arms straight (up), 1 = chest down. */
    public static float bob(float pt) {
        float f = (phase + pt * speed()) - (float) Math.floor(phase + pt * speed());
        float t = f < 0.5f ? f * 2f : 2f - f * 2f;
        return Mth.clamp(t, 0f, 1f);
    }

    /** the marker gets faster as you do more push-ups (but never absurd) */
    static float speed() { return 0.018f + Math.min(0.022f, ClientState.reps * 0.00012f); }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !ClientState.training || mc.screen != null) {
            if (!ClientState.training) { wasd = -1; wasdTicks = 0; nextPrompt = 40; }
            prevSpace = mc.options != null && mc.options.keyJump.isDown();
            return;
        }
        phase += speed();
        if (flash > 0) flash--;
        if (lineFlash > 0) lineFlash--;

        boolean space = mc.options.keyJump.isDown();
        boolean w = mc.options.keyUp.isDown(), a = mc.options.keyLeft.isDown(), s = mc.options.keyDown.isDown(), d = mc.options.keyRight.isDown();

        if (space && !prevSpace) {                          // push-up: the marker must be on the line (centre of the bar)
            if (Math.abs(marker() - 0.5f) <= 0.14f) {
                Net.CH.sendToServer(new Net.AbilityMsg(24));
                lineFlash = 8; flashGood = 1;
            } else { lineFlash = 8; flashGood = 0; }
        }
        if (wasd >= 0) {
            wasdTicks--;
            boolean[] now = {w && !prevW, a && !prevA, s && !prevS, d && !prevD};
            int pressed = -1;
            for (int i = 0; i < 4; i++) if (now[i]) pressed = i;
            if (pressed >= 0) {
                if (pressed == wasd) { Net.CH.sendToServer(new Net.AbilityMsg(25)); flash = 8; flashGood = 1; }
                else { flash = 8; flashGood = 0; }
                wasd = -1; nextPrompt = 20 + R.nextInt(30);
            } else if (wasdTicks <= 0) { flash = 8; flashGood = 0; wasd = -1; nextPrompt = 20 + R.nextInt(30); }
        } else if (--nextPrompt <= 0) {
            wasd = R.nextInt(4);
            wasdTicks = 36;
        }
        prevSpace = space; prevW = w; prevA = a; prevS = s; prevD = d;
    }

    public static void overlay(GuiGraphics g, Minecraft mc, int w, int h, float pt) {
        int cx = w / 2, top = h / 2 - 70;
        // push-up bar (left of centre)
        int bx = cx - 90, bw = 18, bh = 120;
        g.fill(bx - 2, top - 2, bx + bw + 2, top + bh + 2, 0xFF000000);
        g.fill(bx, top, bx + bw, top + bh, 0xFF141024);
        int zy = top + bh / 2, zh = (int) (bh * 0.14f);
        g.fill(bx, zy - zh, bx + bw, zy + zh, lineFlash > 0 ? (flashGood == 1 ? 0xFF55FF88 : 0xFFFF4444) : 0xFF1F7A3A);
        g.fill(bx - 4, zy - 1, bx + bw + 4, zy + 1, 0xFFFFFFFF);
        float m = marker();
        float mm = Mth.lerp(pt, Math.max(0f, m - speed() * 2f), m);
        int my = top + (int) (bh * m);
        g.fill(bx - 5, my - 2, bx + bw + 5, my + 2, 0xFFFFD84D);
        g.drawCenteredString(mc.font, "SPACE", bx + bw / 2, top + bh + 6, 0xFFFFE9A0);
        g.drawCenteredString(mc.font, "PUSH-UP", bx + bw / 2, top - 14, 0xFFFFFFFF);

        // WASD prompt (right of centre)
        int kx = cx + 40, ky = top + 20, ks = 44;
        int border = flash > 0 ? (flashGood == 1 ? 0xFF55FF88 : 0xFFFF4444) : 0xFF3A9BFF;
        g.fill(kx - 2, ky - 2, kx + ks + 2, ky + ks + 2, border);
        g.fill(kx, ky, kx + ks, ky + ks, 0xFF101020);
        g.drawCenteredString(mc.font, "CURSED ENERGY", kx + ks / 2, top - 14, 0xFFFFFFFF);
        if (wasd >= 0) {
            g.pose().pushPose();
            g.pose().translate(kx + ks / 2f, ky + ks / 2f - 8, 0);
            g.pose().scale(3f, 3f, 1f);
            g.drawCenteredString(mc.font, KEY[wasd], 0, 0, 0xFFFFFF55);
            g.pose().popPose();
            int tw = (int) (ks * (wasdTicks / 36f));
            g.fill(kx, ky + ks + 4, kx + tw, ky + ks + 8, 0xFF3A9BFF);
        } else {
            g.drawCenteredString(mc.font, "...", kx + ks / 2, ky + ks / 2 - 4, 0xFF777788);
        }

        // control + reps
        int cw = 200, cy = top + bh + 26;
        g.fill(cx - cw / 2 - 1, cy - 1, cx + cw / 2 + 1, cy + 9, 0xFF000000);
        g.fill(cx - cw / 2, cy, cx + cw / 2, cy + 8, 0xFF150A26);
        g.fillGradient(cx - cw / 2, cy, cx - cw / 2 + (int) (cw * ClientState.ctrl / 100f), cy + 8, 0xFF6FD0FF, 0xFF1F4FD8);
        g.drawCenteredString(mc.font, "CURSED ENERGY CONTROL  " + ClientState.ctrl + "/100      PUSH-UPS " + ClientState.reps, cx, cy + 12, 0xFFFFFFFF);
        g.drawCenteredString(mc.font, "Space = push-up on the line   W A S D = the prompt   (O to stop)", cx, cy + 24, 0xFF9A9AB0);
    }
}
