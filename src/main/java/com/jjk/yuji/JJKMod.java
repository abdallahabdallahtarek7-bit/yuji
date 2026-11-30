package com.jjk.yuji;

import net.minecraft.world.item.CreativeModeTabs;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(JJKMod.MODID)
public class JJKMod {
    public static final String MODID = "jjk";

    public JJKMod() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ModItems.ITEMS.register(bus);
        ModParticles.PARTICLES.register(bus);
        bus.addListener(this::tab);
        Net.init();
    }

    private void tab(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == CreativeModeTabs.INGREDIENTS) e.accept(ModItems.FINGER.get());
        if (e.getTabKey() == CreativeModeTabs.SPAWN_EGGS) for (int code : CurseEggItem.CODES) e.accept(CurseEggItem.stack(code));
    }
}
