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
import net.minecraft.world.level.levelgen.Heightmap;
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
        remember(p, d);
        build(target, d.fingers);
        if (closeUp) p.teleportTo(target, 0.5, FY + 1, -2.5, 180f, 0f);
        else p.teleportTo(target, 0.5, FY + 1, 12.5, 180f, 0f);
        p.sendSystemMessage(Component.literal("You step into Sukuna's Malevolent Shrine...").withStyle(ChatFormatting.DARK_RED));
    }

    public static void leave(ServerPlayer p, PlayerData d) {
        MinecraftServer s = p.getServer();
        if (s == null || p.level().dimension() != KEY) return;
        back(p, d);
    }

    /** Remember where the player came from. Sukuna's world and the infirmary are never remembered as "the way back"
     *  (that is what used to drop people into the hospital over and over). */
    static void remember(ServerPlayer p, PlayerData d) {
        ResourceKey<Level> cur = p.level().dimension();
        if (cur == KEY || cur == Hospital.KEY) return;
        d.retDim = cur.location().toString();
        d.retX = p.getX(); d.retY = p.getY(); d.retZ = p.getZ();
    }

    /** Teleport to the remembered spot; falls back to the overworld spawn, and stands on solid ground if the spot got built over. */
    static void back(ServerPlayer p, PlayerData d) {
        MinecraftServer s = p.getServer();
        if (s == null) return;
        ServerLevel dest = null;
        try { dest = s.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(d.retDim))); } catch (Exception ignored) { }
        boolean bad = dest == null || dest.dimension() == KEY || dest.dimension() == Hospital.KEY
                || (d.retX == 0 && d.retY == 0 && d.retZ == 0)
                || d.retY < dest.getMinBuildHeight() || d.retY > dest.getMaxBuildHeight() - 2;
        double x, y, z;
        if (bad) {
            dest = s.overworld();
            BlockPos sp = dest.getSharedSpawnPos();
            x = sp.getX() + 0.5; z = sp.getZ() + 0.5;
            dest.getChunkAt(sp);
            y = dest.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sp.getX(), sp.getZ()) + 1;
        } else {
            x = d.retX; y = d.retY; z = d.retZ;
            BlockPos bp = BlockPos.containing(x, y, z);
            dest.getChunkAt(bp);
            boolean feet = dest.getBlockState(bp).getCollisionShape(dest, bp).isEmpty();
            boolean head = dest.getBlockState(bp.above()).getCollisionShape(dest, bp.above()).isEmpty();
            if ((!feet || !head) && dest.dimension() == Level.OVERWORLD)
                y = dest.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bp.getX(), bp.getZ()) + 1;
        }
        p.teleportTo(dest, x, y, z, p.getYRot(), 0f);
        p.fallDistance = 0f;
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
