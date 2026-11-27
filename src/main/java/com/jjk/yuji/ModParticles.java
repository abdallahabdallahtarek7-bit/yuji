package com.jjk.yuji;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, JJKMod.MODID);
    /** purple cursed-energy wisp */
    public static final RegistryObject<SimpleParticleType> CURSED = PARTICLES.register("cursed_energy", () -> new SimpleParticleType(true));
    /** black shard with red rim (Black Flash) */
    public static final RegistryObject<SimpleParticleType> BLACK = PARTICLES.register("black_spark", () -> new SimpleParticleType(true));
    /** red glowing spark (impacts) */
    public static final RegistryObject<SimpleParticleType> RED = PARTICLES.register("red_spark", () -> new SimpleParticleType(true));
    /** white/red slash streak */
    public static final RegistryObject<SimpleParticleType> SLASH = PARTICLES.register("slash_flash", () -> new SimpleParticleType(true));
}
