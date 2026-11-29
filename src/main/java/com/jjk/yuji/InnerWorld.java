package com.jjk.yuji;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.ChatFormatting;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Sukuna's Malevolent Shrine: a private dimension with the 20 finger altars. */
public class InnerWorld {
    public static final ResourceKey<Level> KEY =
            ResourceKey.create(Registries.DIMENSION, new ResourceLocation(JJKMod.MODID, "inner_world"));
    static final int FY = 62; // floor level

    public static void enter(ServerPlayer p, PlayerData d) { enter(p, d, false); }

    /** closeUp: arrive right in front of the throne (used for Sukuna's deal when Yuji is dying). */
    public static void enter(ServerPlayer p, PlayerData d, boolean closeUp) {
        MinecraftServer s = p.getServer();
        if (s == null) return;
        ServerLevel target = s.getLevel(KEY);
        if (target == null) {
            p.displayClientMessage(Component.literal("The Inner World is unavailable (dimension failed to load)."), true);
            return;
        }
        if (p.level().dimension() == KEY) return;
        d.retDim = p.level().dimension().location().toString();
        d.retX = p.getX(); d.retY = p.getY(); d.retZ = p.getZ();
        build(target, d.fingers);
        if (closeUp) p.teleportTo(target, 0.5, FY + 1, -2.5, 180f, 0f);
        else p.teleportTo(target, 0.5, FY + 1, 12.5, 180f, 0f);
        p.sendSystemMessage(Component.literal("You step into Sukuna's Malevolent Shrine...").withStyle(ChatFormatting.DARK_RED));
    }

    public static void leave(ServerPlayer p, PlayerData d) {
        MinecraftServer s = p.getServer();
        if (s == null || p.level().dimension() != KEY) return;
        ServerLevel back = s.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(d.retDim)));
        if (back == null) back = s.overworld();
        p.teleportTo(back, d.retX, d.retY, d.retZ, p.getYRot(), p.getXRot());
    }

    static void set(ServerLevel l, int x, int y, int z, BlockState s) {
        l.setBlock(new BlockPos(x, y, z), s, 2);
    }

    public static void build(ServerLevel l, int fingers) {
        for (int cx = -1; cx <= 1; cx++)
            for (int cz = -1; cz <= 1; cz++) l.getChunk(cx, cz);

        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState brick = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState red = Blocks.RED_NETHER_BRICKS.defaultBlockState();
        BlockState bone = Blocks.BONE_BLOCK.defaultBlockState();

        for (int dx = -16; dx <= 16; dx++) {
            for (int dz = -16; dz <= 16; dz++) {
                int r2 = dx * dx + dz * dz;
                if (r2 > 256) continue;
                boolean core = r2 <= 36;
                set(l, dx, FY, dz, core && ((dx + dz) & 1) == 0 ? red : brick);
                for (int y = 1; y <= 12; y++) set(l, dx, FY + y, dz, air);
            }
        }

        // 20 finger altars (glow when eaten)
        for (int k = 0; k < 20; k++) {
            double a = k * Math.PI * 2 / 20.0;
            int x = (int) Math.round(11 * Math.cos(a)), z = (int) Math.round(11 * Math.sin(a));
            for (int y = 1; y <= 3; y++) set(l, x, FY + y, z, bone);
            set(l, x, FY + 4, z, k < fingers ? Blocks.SHROOMLIGHT.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState());
        }

        // throne
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -9; dz <= -7; dz++) set(l, dx, FY + 1, dz, Blocks.NETHER_BRICKS.defaultBlockState());
            for (int y = 1; y <= 5; y++) set(l, dx, FY + y, -10, red);
            if ((dx & 1) == 0) set(l, dx, FY + 6, -10, Blocks.SKELETON_SKULL.defaultBlockState());
        }
        for (int dx = -2; dx <= 2; dx++) set(l, dx, FY + 1, -6, Blocks.BLACKSTONE_STAIRS.defaultBlockState());
        for (int y = 1; y <= 7; y++) { set(l, -4, FY + y, -10, bone); set(l, 4, FY + y, -10, bone); }

        // soul fire braziers
        int[][] br = {{-7, -4}, {7, -4}, {-7, 4}, {7, 4}};
        for (int[] b : br) {
            set(l, b[0], FY + 1, b[1], Blocks.SOUL_SOIL.defaultBlockState());
            set(l, b[0], FY + 2, b[1], Blocks.SOUL_FIRE.defaultBlockState());
        }

        // Sukuna on the throne
        AABB box = new AABB(-20, FY, -20, 20, FY + 20, 20);
        if (l.getEntitiesOfClass(Mob.class, box, m -> m.getPersistentData().getBoolean("jjk_npc")).isEmpty()) {
            Entity e = EntityType.WITHER_SKELETON.create(l);
            if (e instanceof Mob m) {
                m.moveTo(0.5, FY + 2, -8.5, 0f, 0f);
                m.setNoAi(true);
                m.setInvulnerable(true);
                m.setPersistenceRequired();
                m.setCustomName(Component.literal("Ryomen Sukuna").withStyle(ChatFormatting.DARK_RED));
                m.setCustomNameVisible(true);
                m.getPersistentData().putBoolean("jjk_npc", true);
                m.getPersistentData().putInt("jjk_var", 8);
                l.addFreshEntity(m);
            }
        }
    }
}
