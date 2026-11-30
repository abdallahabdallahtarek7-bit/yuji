package com.jjk.yuji;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Two short cutscenes driven by the server:
 *  - transformation (tf): close-up on Yuji, the markings appear, he becomes Sukuna
 *  - collapse (col): after a near-death hit Yuji drops to the ground, camera pushes in on his face, fade to black.
 */
@Mod.EventBusSubscriber(modid = JJKMod.MODID, value = Dist.CLIENT)
public class CineClient {
    private static CameraType prev = null;
    private static boolean camTaken = false;

    /** nearest entity the server tagged with this NPC variant (13 Megumi, 8 Sukuna): used to cut the camera between the actors */
    static net.minecraft.world.entity.Entity findVar(Minecraft mc, int var) {
        net.minecraft.world.entity.Entity best = null;
        double bd = Double.MAX_VALUE;
        if (mc.level == null || mc.player == null) return null;
        for (java.util.Map.Entry<Integer, int[]> en : ClientState.CURSES.entrySet()) {
            if (en.getValue()[1] != var) continue;
            net.minecraft.world.entity.Entity x = mc.level.getEntity(en.getKey());
            if (x == null || !x.isAlive()) continue;
            double d = x.distanceToSqr(mc.player);
            if (d < bd) { bd = d; best = x; }
        }
        return best;
    }

    /** Megumi scene: Yuji's face -> his laugh -> Megumi's reaction -> Sukuna steps out -> the finger -> back to Yuji. */
    static void mgCamera(Minecraft mc) {
        int el = ClientState.mgMax - ClientState.mgTicks;
        net.minecraft.world.entity.Entity want = mc.player;
        if (el >= 60 && el < 100) want = findVar(mc, 13);
        else if (el >= 100 && el < 130) want = findVar(mc, 8);
        else if (el >= 130 && el < 156) want = findVar(mc, 13);
        if (want == null) want = mc.player;
        if (mc.getCameraEntity() != want) { mc.setCameraEntity(want); camTaken = want != mc.player; }
    }

    static boolean active() { return ClientState.tfTicks > 0 || ClientState.colTicks > 0 || ClientState.mgTicks > 0; }

    /** Skin stage of the possession cutscene: 0 Yuji, 1 Sukuna's markings flash, 2 red eyes, 3 Sukuna.
     *  Yuji -> markings flicker on -> gone -> flicker again -> gone -> the eyes turn red -> Sukuna. */
    public static int tfStage() {
        if (ClientState.tfTicks <= 0) return 3;
        int el = ClientState.tfMax - ClientState.tfTicks;
        if (el < 24) return 0;
        if (el < 30) return 1;
        if (el < 40) return 0;
        if (el < 46) return 1;
        if (el < 56) return 0;
        if (el < 84) return 2;
        return 3;
    }

    static final int[] CUTS = {24, 40, 56, 84};

    /** Megumi scene: 0 Yuji, 1 Sukuna's markings in RED, 2 Sukuna. */
    public static int mgStage() {
        if (ClientState.mgTicks <= 0) return 2;
        int el = ClientState.mgMax - ClientState.mgTicks;
        return el < 24 ? 0 : (el < 50 ? 1 : 2);
    }

    /** hide the vanilla HUD (hotbar, hearts, crosshair...) so only the character is on screen */
    @SubscribeEvent
    public static void onHud(net.minecraftforge.client.event.RenderGuiOverlayEvent.Pre e) {
        if (ClientState.tfTicks > 0 || ClientState.mgTicks > 0) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        boolean was = active();
        if (mc.player == null) { ClientState.tfTicks = 0; ClientState.colTicks = 0; ClientState.mgTicks = 0; camTaken = false; return; }
        if (!was) return;
        if (prev == null && !ClientState.domActive) {
            prev = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        if (ClientState.mgTicks > 0) mgCamera(mc);
        if (ClientState.tfTicks > 0) ClientState.tfTicks--;
        if (ClientState.colTicks > 0) ClientState.colTicks--;
        if (ClientState.mgTicks > 0) ClientState.mgTicks--;
        if (ClientState.mgTicks <= 0 && camTaken) { mc.setCameraEntity(mc.player); camTaken = false; }
        if (!active() && prev != null) { mc.options.setCameraType(prev); prev = null; }
    }

    /** FOV delta: a slow, strong push-in on the face, easing back out for the final reveal. */
    public static float fov() {
        float f = 0f;
        if (ClientState.tfTicks > 0) {
            float el = ClientState.tfMax - ClientState.tfTicks;
            f -= 0.74f * Mth.clamp(el / 36f, 0f, 1f) * (1f - 0.55f * Mth.clamp((el - 84f) / 16f, 0f, 1f));
        }
        if (ClientState.mgTicks > 0) {   // close on the face while the markings spread, then pull back for the wide shot
            float el = ClientState.mgMax - ClientState.mgTicks;
            f -= 0.66f * Mth.clamp(el / 24f, 0f, 1f) * (1f - Mth.clamp((el - 66f) / 24f, 0f, 1f));
        }
        if (ClientState.colTicks > 0) {
            float el = ClientState.colMax - ClientState.colTicks;
            f -= 0.5f * Mth.clamp((el - 14f) / 40f, 0f, 1f);
        }
        return f;
    }

    public static void overlay(GuiGraphics g, int w, int h, float pt) {
        if (ClientState.mgTicks > 0) {
            int el = ClientState.mgMax - ClientState.mgTicks;
            float pulse = 0f;
            for (int cut : new int[]{24, 50}) { float d = Math.abs(el - cut); if (d < 4) pulse = Math.max(pulse, 1f - d / 4f); }
            if (pulse > 0f) g.fill(0, 0, w, h, ((int) (170 * pulse) << 24) | 0x900010);
            int bar = (int) (h * 0.12f * Math.min(1f, el / 8f));
            g.fill(0, 0, w, bar, 0xFF000000); g.fill(0, h - bar, w, h, 0xFF000000);
        }
        if (ClientState.tfTicks > 0) {
            int el = ClientState.tfMax - ClientState.tfTicks;
            // red pulses on each stage change + a heartbeat vignette
            float pulse = 0f;
            for (int cut : CUTS) { float d = Math.abs(el - cut); if (d < 4) pulse = Math.max(pulse, 1f - d / 4f); }
            g.fillGradient(0, 0, w, h, 0x00000000, ((int) (90 * Math.min(1f, el / 20f)) << 24) | 0x300000);
            if (pulse > 0f) g.fill(0, 0, w, h, ((int) (200 * pulse) << 24) | 0x900010);
            int bar = (int) (h * 0.12f * Math.min(1f, el / 8f));
            g.fill(0, 0, w, bar, 0xFF000000); g.fill(0, h - bar, w, h, 0xFF000000);
        }
        if (ClientState.colTicks > 0) {
            int el = ClientState.colMax - ClientState.colTicks;
            int bar = (int) (h * 0.12f * Math.min(1f, el / 10f));
            g.fill(0, 0, w, bar, 0xFF000000); g.fill(0, h - bar, w, h, 0xFF000000);
            g.fillGradient(0, 0, w, h, ((int) (60 * Math.min(1f, el / 12f)) << 24) | 0x400000, ((int) (120 * Math.min(1f, el / 12f)) << 24) | 0x100000);
            float fade = Mth.clamp((el - (ClientState.colMax - 16f)) / 16f, 0f, 1f);
            if (fade > 0f) g.fill(0, 0, w, h, ((int) (255 * fade) << 24));
        }
    }
}
