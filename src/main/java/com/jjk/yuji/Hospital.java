package com.jjk.yuji;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Jujutsu Tech Hospital: a big private map (61 x 41, twelve patient rooms, an operating theatre and Shoko's office).
 * After a Binding Vow, Yuji wakes up here with Shoko beside him.
 */
public class Hospital {
    public static final ResourceKey<Level> KEY =
            ResourceKey.create(Registries.DIMENSION, new ResourceLocation(JJKMod.MODID, "hospital"));
    static final int FH = 60; // floor level (stone top is y=59)

    /** Where the healing bed is. */
    static final int BED_X = 14, BED_Z = 15;

    public static boolean enter(ServerPlayer p, PlayerData d) {
        MinecraftServer s = p.getServer();
        if (s == null) return false;
        ServerLevel target = s.getLevel(KEY);
        if (target == null) return false;
        if (p.level().dimension() != KEY) {
            d.retDim = p.level().dimension().location().toString();
            d.retX = p.getX(); d.retY = p.getY(); d.retZ = p.getZ();
        }
        build(target);
        double dx = 17.5 - (BED_X + 0.5), dz = 12.5 - (BED_Z + 0.5);
        float yaw = (float) (Math.atan2(dz, dx) * 180.0 / Math.PI) - 90f;
        p.teleportTo(target, BED_X + 0.5, FH + 2, BED_Z + 0.5, yaw, 10f);
        return true;
    }

    public static void leave(ServerPlayer p, PlayerData d) {
        MinecraftServer s = p.getServer();
        if (s == null || p.level().dimension() != KEY) return;
        ServerLevel back = null;
        try { back = s.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(d.retDim))); } catch (Exception ignored) { }
        if (back == null || back.dimension() == KEY) back = s.overworld();
        if (back == s.overworld() && (d.retDim == null || d.retDim.isEmpty()))
            p.teleportTo(back, back.getSharedSpawnPos().getX() + 0.5, back.getSharedSpawnPos().getY() + 1, back.getSharedSpawnPos().getZ() + 0.5, p.getYRot(), 0f);
        else p.teleportTo(back, d.retX, d.retY, d.retZ, p.getYRot(), p.getXRot());
    }

    static void set(ServerLevel l, int x, int y, int z, BlockState s) {
        l.setBlock(new BlockPos(x, y, z), s, 2);
    }

    static void box(ServerLevel l, int x0, int x1, int y0, int y1, int z0, int z1, BlockState s) {
        for (int x = x0; x <= x1; x++)
            for (int y = y0; y <= y1; y++)
                for (int z = z0; z <= z1; z++) set(l, x, y, z, s);
    }

    public static void build(ServerLevel l) {
        for (int cx = -2; cx <= 2; cx++)
            for (int cz = -2; cz <= 2; cz++) l.getChunk(cx, cz);
        if (l.getBlockState(new BlockPos(0, FH + 7, 0)).is(Blocks.SMOOTH_QUARTZ)) { ensureShoko(l); return; } // already built

        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState wall = Blocks.WHITE_CONCRETE.defaultBlockState();
        BlockState glass = Blocks.GLASS.defaultBlockState();
        BlockState lamp = Blocks.SEA_LANTERN.defaultBlockState();
        BlockState floorA = Blocks.WHITE_CONCRETE.defaultBlockState();
        BlockState floorB = Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState();

        // floor + roof + clear interior
        for (int x = -30; x <= 30; x++) {
            for (int z = -20; z <= 20; z++) {
                set(l, x, FH, z, ((x + z) & 1) == 0 ? floorA : floorB);
                for (int y = 1; y <= 6; y++) set(l, x, FH + y, z, air);
                set(l, x, FH + 7, z, Blocks.SMOOTH_QUARTZ.defaultBlockState());
            }
        }
        // outer walls with a window band
        for (int x = -30; x <= 30; x++) {
            for (int y = 1; y <= 6; y++) {
                BlockState st = (y == 3 || y == 4) && (x % 4 != 0) ? glass : wall;
                set(l, x, FH + y, -20, st);
                set(l, x, FH + y, 20, st);
            }
        }
        for (int z = -19; z <= 19; z++) {
            for (int y = 1; y <= 6; y++) {
                BlockState st = (y == 3 || y == 4) && (z % 4 != 0) ? glass : wall;
                set(l, -30, FH + y, z, st);
                set(l, 30, FH + y, z, st);
            }
        }
        box(l, -30, -30, FH + 1, FH + 3, -1, 1, air); // main entrance (west)

        // corridor walls z=-3 and z=3
        for (int x = -29; x <= 29; x++) {
            box(l, x, x, FH + 1, FH + 6, -3, -3, wall);
            box(l, x, x, FH + 1, FH + 6, 3, 3, wall);
        }
        // room partitions (north: all; south: the theatre and the office are merged rooms)
        int[] rxs = {-29, -19, -9, 1, 11, 21};
        for (int i = 0; i < rxs.length; i++) {
            int px = rxs[i] + 9;
            if (px < 30) box(l, px, px, FH + 1, FH + 6, -19, -4, wall);
        }
        for (int px : new int[]{-20, -10, 10}) box(l, px, px, FH + 1, FH + 6, 4, 19, wall);
        // doorways from the corridor
        for (int rx : rxs) box(l, rx + 4, rx + 5, FH + 1, FH + 3, -3, -3, air);
        box(l, -29 + 4, -29 + 5, FH + 1, FH + 3, 3, 3, air);
        box(l, -19 + 4, -19 + 5, FH + 1, FH + 3, 3, 3, air);
        box(l, -1, 1, FH + 1, FH + 3, 3, 3, air);   // theatre
        box(l, 19, 21, FH + 1, FH + 3, 3, 3, air);  // office

        // ceiling lights: corridor + every room
        for (int x = -27; x <= 27; x += 6) { set(l, x, FH + 6, 0, lamp); }
        for (int rx : rxs) { set(l, rx + 4, FH + 6, -12, lamp); }
        for (int rx : new int[]{-29, -19}) set(l, rx + 4, FH + 6, 12, lamp);
        set(l, 0, FH + 6, 12, lamp); set(l, -4, FH + 6, 12, lamp); set(l, 4, FH + 6, 12, lamp);
        set(l, 15, FH + 6, 12, lamp); set(l, 25, FH + 6, 12, lamp);

        // patient rooms (north + two on the south side): two beds, carpet, a chest in some
        java.util.List<int[]> rooms = new java.util.ArrayList<>();
        for (int rx : rxs) rooms.add(new int[]{rx, -1});
        rooms.add(new int[]{-29, 1}); rooms.add(new int[]{-19, 1});
        int idx = 0;
        for (int[] rm : rooms) {
            int rx = rm[0], sgn = rm[1];
            for (int k = 0; k < 2; k++) {
                int z = sgn * (k == 0 ? 18 : 15);
                set(l, rx + 1, FH + 1, z, Blocks.WHITE_WOOL.defaultBlockState());
                set(l, rx + 2, FH + 1, z, Blocks.RED_WOOL.defaultBlockState());
            }
            box(l, rx + 5, rx + 7, FH + 1, FH + 1, sgn * 14, sgn * 18, Blocks.WHITE_CARPET.defaultBlockState());
            if ((idx++ & 1) == 0) {
                BlockPos cp = new BlockPos(rx + 7, FH + 1, sgn * 19);
                l.setBlock(cp, Blocks.CHEST.defaultBlockState(), 2);
                Ruins.fill(l, cp, 1, l.random);
            }
        }

        // operating theatre (south, x -9..9)
        box(l, -2, 2, FH + 1, FH + 1, 10, 12, Blocks.QUARTZ_BLOCK.defaultBlockState());
        box(l, -8, 8, FH + 1, FH + 1, 16, 18, Blocks.LIGHT_GRAY_CARPET.defaultBlockState());
        for (int sx : new int[]{-3, 3}) { box(l, sx, sx, FH + 1, FH + 2, 8, 8, Blocks.IRON_BARS.defaultBlockState()); }

        // Shoko's office (south, x 11..29): healing bed, desk, shelves
        set(l, BED_X, FH + 1, BED_Z, Blocks.WHITE_WOOL.defaultBlockState());
        set(l, BED_X + 1, FH + 1, BED_Z, Blocks.RED_WOOL.defaultBlockState());
        box(l, 28, 28, FH + 1, FH + 1, 6, 9, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        box(l, 29, 29, FH + 1, FH + 3, 5, 18, Blocks.BOOKSHELF.defaultBlockState());
        box(l, 12, 14, FH + 1, FH + 1, 5, 5, Blocks.CRAFTING_TABLE.defaultBlockState());

        ensureShoko(l);
    }

    static void ensureShoko(ServerLevel l) {
        AABB box = new AABB(-30, FH, -20, 30, FH + 8, 20);
        if (l.getEntitiesOfClass(Mob.class, box, m -> m.getPersistentData().getBoolean("jjk_npc")).isEmpty())
            School.spawnNpc(l, new BlockPos(17, FH + 1, 12), 10, "Shoko Ieiri", ChatFormatting.WHITE, 30f);
    }
}
