package com.jjk.yuji;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = JJKMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientModEvents {
    public static final KeyMapping[] KEYS = {
            new KeyMapping("key.jjk.fist", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, "key.categories.jjk"),
            new KeyMapping("key.jjk.blackflash", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, "key.categories.jjk"),
            new KeyMapping("key.jjk.manji", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, "key.categories.jjk"),
            new KeyMapping("key.jjk.focus", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.jjk")
    };

    @SubscribeEvent
    public static void onKeys(RegisterKeyMappingsEvent e) {
        for (KeyMapping k : KEYS) e.register(k);
    }
}
