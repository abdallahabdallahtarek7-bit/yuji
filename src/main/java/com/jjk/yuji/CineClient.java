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

    static boolean active() { return ClientState.tfTicks > 0 || ClientState.colTicks > 0; }

    /** Which skin stage the transformation is at: 0 Yuji, 1 marked, 2 Sukuna. */
    public static int tfStage() {
        if (ClientState.tfTicks <= 0) return 2;
        int el = ClientState.tfMax - ClientState.tfTicks;
        return el < 18 ? 0 : (el < 38 ? 1 : 2);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        boolean was = active();
        if (mc.player == null) { ClientState.tfTicks = 0; ClientState.colTicks = 0; return; }
        if (!was) return;
        if (prev == null && !ClientState.domActive) {
            prev = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        if (ClientState.tfTicks > 0) ClientState.tfTicks--;
        if (ClientState.colTicks > 0) ClientState.colTicks--;
        if (!active() && prev != null) { mc.options.setCameraType(prev); prev = null; }
    }

    /** FOV delta: slow push-in towards the face. */
    public static float fov() {
        float f = 0f;
        if (ClientState.tfTicks > 0) {
            float el = ClientState.tfMax - ClientState.tfTicks;
            f -= 0.42f * Mth.clamp(el / 30f, 0f, 1f) * (1f - Mth.clamp((el - 50f) / 10f, 0f, 1f));
        }
        if (ClientState.colTicks > 0) {
            float el = ClientState.colMax - ClientState.colTicks;
            f -= 0.5f * Mth.clamp((el - 14f) / 40f, 0f, 1f);
        }
        return f;
    }

    public static void overlay(GuiGraphics g, int w, int h, float pt) {
        if (ClientState.tfTicks > 0) {
            int el = ClientState.tfMax - ClientState.tfTicks;
            // red pulses on each stage change + a heartbeat vignette
            float pulse = 0f;
            for (int cut : new int[]{18, 38}) { float d = Math.abs(el - cut); if (d < 4) pulse = Math.max(pulse, 1f - d / 4f); }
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
