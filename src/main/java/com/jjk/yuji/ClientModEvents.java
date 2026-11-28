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

    // 0..9 abilities
    public static final KeyMapping[] ABILITY = {
            k("rush", GLFW.GLFW_KEY_Z), k("fist", GLFW.GLFW_KEY_X), k("kick", GLFW.GLFW_KEY_C), k("focus", GLFW.GLFW_KEY_V),
            k("dismantle", GLFW.GLFW_KEY_R), k("cleave", GLFW.GLFW_KEY_H), k("fuga", GLFW.GLFW_KEY_J), k("domain", GLFW.GLFW_KEY_B),
            k("soulstrike", GLFW.GLFW_KEY_Y), k("soulsense", GLFW.GLFW_KEY_U)
    };
    public static final KeyMapping COMBAT = k("combat", GLFW.GLFW_KEY_K);
    public static final KeyMapping SUKUNA = k("sukuna", GLFW.GLFW_KEY_M);
    public static final KeyMapping SELECT = k("select", GLFW.GLFW_KEY_G);

    @SubscribeEvent
    public static void onLayerDefs(EntityRenderersEvent.RegisterLayerDefinitions e) {
        e.registerLayerDefinition(CurseClient.HUMAN, CurseClient::humanDef);
        e.registerLayerDefinition(CurseClient.BEAST, CurseClient::beastDef);
    }

    @SubscribeEvent
    public static void onAddLayers(EntityRenderersEvent.AddLayers e) {
        JJKPlayerRenderer.reset(e.getContext());
        CurseClient.reset(e.getContext());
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
        e.register(SUKUNA);
        e.register(SELECT);
    }
}
