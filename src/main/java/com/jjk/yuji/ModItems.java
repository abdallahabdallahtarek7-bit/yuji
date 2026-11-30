package com.jjk.yuji;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, JJKMod.MODID);
    public static final RegistryObject<Item> EGG = ITEMS.register("curse_egg",
            () -> new CurseEggItem(new Item.Properties().stacksTo(64)));
    public static final RegistryObject<Item> FINGER = ITEMS.register("sukuna_finger",
            () -> new SukunaFingerItem(new Item.Properties().stacksTo(16).rarity(Rarity.EPIC)));
}
