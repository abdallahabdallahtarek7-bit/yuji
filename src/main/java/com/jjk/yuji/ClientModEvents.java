package com.jjk.yuji;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = JJKMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientModEvents {
    private static KeyMapping k(String name, int key) {
        return new KeyMapping("key.jjk." + name, InputConstants.Type.KEYSYM, key, "key.categories.jjk");
    }

    // 0..11 abilities (10, 11 = blood skills)
    public static final KeyMapping[] ABILITY = {
            k("rush", GLFW.GLFW_KEY_Z), k("fist", GLFW.GLFW_KEY_X), k("kick", GLFW.GLFW_KEY_C), k("focus", GLFW.GLFW_KEY_V),
            k("dismantle", GLFW.GLFW_KEY_R), k("cleave", GLFW.GLFW_KEY_H), k("fuga", GLFW.GLFW_KEY_J), k("domain", GLFW.GLFW_KEY_B),
            k("soulstrike", GLFW.GLFW_KEY_Y), k("soulsense", GLFW.GLFW_KEY_U),
            k("blood1", GLFW.GLFW_KEY_N), k("blood2", GLFW.GLFW_KEY_M)
    };
    public static final KeyMapping COMBAT = k("combat", GLFW.GLFW_KEY_K);
    public static final KeyMapping RCT = k("rct", GLFW.GLFW_KEY_G);
    public static final KeyMapping SELECT = k("hub", GLFW.GLFW_KEY_I);
    public static final KeyMapping TRAIN = k("train", GLFW.GLFW_KEY_O);
    public static final KeyMapping DASH = k("dash", GLFW.GLFW_KEY_LEFT_ALT);
    public static final KeyMapping BURST = k("burst", GLFW.GLFW_KEY_P);
    public static final KeyMapping BOOGIE = k("boogie", GLFW.GLFW_KEY_LEFT_BRACKET);
    public static final KeyMapping GUARD = k("guard", GLFW.GLFW_KEY_BACKSLASH);
    public static final KeyMapping FORM = k("form", GLFW.GLFW_KEY_COMMA);

    @SubscribeEvent
    public static void onLayerDefs(EntityRenderersEvent.RegisterLayerDefinitions e) {
        for (int i = 0; i < CurseModels.COUNT; i++) {
            final int idx = i;
            e.registerLayerDefinition(CurseClient.LAYERS[i], () -> CurseModels.def(idx));
        }
    }

    @SubscribeEvent
    public static void onAddLayers(EntityRenderersEvent.AddLayers e) {
        JJKPlayerRenderer.reset(e.getContext());
        CurseClient.reset(e.getContext());
        for (String skin : new String[]{"default", "slim"}) {
            net.minecraft.client.renderer.entity.player.PlayerRenderer pr = e.getSkin(skin);
            if (pr != null) pr.addLayer(new AuraLayer(pr));
        }
    }

    @SubscribeEvent
    public static void onParticles(RegisterParticleProvidersEvent e) {
        e.registerSpriteSet(ModParticles.CURSED.get(), s -> new FxParticle.Provider(s, 0));
        e.registerSpriteSet(ModParticles.BLACK.get(), s -> new FxParticle.Provider(s, 1));
        e.registerSpriteSet(ModParticles.RED.get(), s -> new FxParticle.Provider(s, 2));
        e.registerSpriteSet(ModParticles.SLASH.get(), s -> new FxParticle.Provider(s, 3));
    }

    @SubscribeEvent
    public static void onKeys(RegisterKeyMappingsEvent e) {
        for (KeyMapping km : ABILITY) e.register(km);
        e.register(COMBAT);
        e.register(RCT);
        e.register(SELECT);
        e.register(TRAIN);
        e.register(DASH);
        e.register(BURST);
        e.register(BOOGIE);
        e.register(GUARD);
        e.register(FORM);
    }
}
