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
 * Jujutsu High (a giant, anime-sized school) with Shoko's small infirmary room in its basement.
 * After a Binding Vow, Yuji wakes up in that basement room with Shoko beside him.
 */
public class Hospital {
    public static final ResourceKey<Level> KEY =
            ResourceKey.create(Registries.DIMENSION, new ResourceLocation(JJKMod.MODID, "hospital"));
    static final int FH = 60; // floor level (stone top is y=59)

    /** Where the healing bed is. */
    static final int CX = 0, CZ = 150;                 // courtyard centre of the school
    static final int BED_X = CX, BED_Z = CZ - 33, BED_Y = FH - 12;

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
        float yaw = -90f;   // Shoko stands to the east of the bed
        p.teleportTo(target, BED_X + 0.5, BED_Y + 0.2, BED_Z + 0.5, yaw, 10f);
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

    static void ring(ServerLevel l, int x0, int x1, int y0, int y1, int z0, int z1, BlockState s) {
        for (int x = x0; x <= x1; x++)
            for (int y = y0; y <= y1; y++)
                for (int z = z0; z <= z1; z++)
                    if (x == x0 || x == x1 || z == z0 || z == z1) set(l, x, y, z, s);
    }

    /** stepped, overhanging tiled roof: layers shrink by 2 each step */
    static void roof(ServerLevel l, int x0, int x1, int z0, int z1, int y, int layers, BlockState tile, BlockState slab) {
        for (int k = 0; k < layers; k++) {
            box(l, x0 + k * 2, x1 - k * 2, y + k, y + k, z0 + k * 2, z1 - k * 2, tile);
        }
        box(l, x0 - 1, x1 + 1, y - 1, y - 1, z0 - 1, z1 + 1, slab);            // eaves
    }

    static void pagoda(ServerLevel l, int cx, int cz, int fy) {
        BlockState red = Blocks.RED_NETHER_BRICKS.defaultBlockState(), wood = Blocks.DARK_OAK_LOG.defaultBlockState();
        BlockState tile = Blocks.DEEPSLATE_TILES.defaultBlockState(), plaster = Blocks.WHITE_TERRACOTTA.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int t = 0; t < 5; t++) {
            int h = 3 + t * 0, r = 6 - t, y0 = fy + 1 + t * 5;
            box(l, cx - r, cx + r, y0, y0 + 3, cz - r, cz + r, plaster);
            box(l, cx - r + 1, cx + r - 1, y0, y0 + 3, cz - r + 1, cz + r - 1, air);
            for (int sx : new int[]{-r, r}) for (int sz : new int[]{-r, r}) box(l, cx + sx, cx + sx, y0, y0 + 3, cz + sz, cz + sz, wood);
            box(l, cx - r - 1, cx + r + 1, y0 + 4, y0 + 4, cz - r - 1, cz + r + 1, tile);
            box(l, cx - r, cx + r, y0 + 5, y0 + 5, cz - r, cz + r, red);
            set(l, cx, y0 + 1, cz - r, Blocks.GLASS.defaultBlockState());
        }
        box(l, cx, cx, fy + 26, fy + 31, cz, cz, Blocks.GOLD_BLOCK.defaultBlockState());
    }

    static void tree(ServerLevel l, int x, int fy, int z) {
        box(l, x, x, fy + 1, fy + 5, z, z, Blocks.CHERRY_LOG.defaultBlockState());
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int dy = 4; dy <= 8; dy++) {
            double d = dx * dx + dz * dz + (dy - 6) * (dy - 6) * 1.4;
            if (d <= 9.5 && !(dx == 0 && dz == 0 && dy <= 5)) set(l, x + dx, fy + dy, z + dz, Blocks.CHERRY_LEAVES.defaultBlockState());
        }
    }

    /** Tokyo Jujutsu High at anime scale: a walled 81 x 81 compound, a three-storey main hall with stepped roofs, two dorm wings,
     *  a five-tier pagoda, a torii gate, a stone courtyard with a fighting circle, and a staircase down to Shoko's infirmary. */
    public static void build(ServerLevel l) {
        for (int cx = -4; cx <= 4; cx++)
            for (int cz = 5; cz <= 14; cz++) l.getChunk(cx, cz);
        if (l.getBlockState(new BlockPos(CX, FH, CZ + 9)).is(Blocks.GILDED_BLACKSTONE)) { ensureShoko(l); return; }   // already built

        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState stone = Blocks.STONE_BRICKS.defaultBlockState(), cracked = Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
        BlockState plaster = Blocks.WHITE_TERRACOTTA.defaultBlockState(), wood = Blocks.DARK_OAK_LOG.defaultBlockState();
        BlockState planks = Blocks.DARK_OAK_PLANKS.defaultBlockState(), tile = Blocks.DEEPSLATE_TILES.defaultBlockState();
        BlockState slab = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), red = Blocks.RED_NETHER_BRICKS.defaultBlockState();
        BlockState glass = Blocks.GLASS.defaultBlockState(), lamp = Blocks.SEA_LANTERN.defaultBlockState();
        BlockState concrete = Blocks.WHITE_CONCRETE.defaultBlockState();
        int fy = FH, x0 = CX, z0 = CZ;

        // 1) the plaza: 81 x 81 stone brick, a wide path from the gate to the hall
        for (int dx = -40; dx <= 40; dx++)
            for (int dz = -40; dz <= 40; dz++) {
                int r = (dx * 31 + dz * 17) & 7;
                set(l, x0 + dx, fy, z0 + dz, r == 0 ? cracked : stone);
            }
        box(l, x0 - 3, x0 + 3, fy, fy, z0 - 12, z0 + 40, Blocks.POLISHED_ANDESITE.defaultBlockState());
        box(l, x0 - 1, x0 + 1, fy, fy, z0 - 12, z0 + 40, Blocks.SMOOTH_STONE.defaultBlockState());

        // 2) perimeter wall (4 high) with a great torii gate on the south side
        for (int d = -40; d <= 40; d++) {
            if (d < -5 || d > 5) box(l, x0 + d, x0 + d, fy + 1, fy + 4, z0 + 40, z0 + 40, plaster);
            box(l, x0 + d, x0 + d, fy + 1, fy + 4, z0 - 40, z0 - 40, plaster);
            box(l, x0 - 40, x0 - 40, fy + 1, fy + 4, z0 + d, z0 + d, plaster);
            box(l, x0 + 40, x0 + 40, fy + 1, fy + 4, z0 + d, z0 + d, plaster);
            box(l, x0 + d, x0 + d, fy + 5, fy + 5, z0 + 40, z0 + 40, (d < -5 || d > 5) ? tile : air);
        }
        for (int sx : new int[]{-5, 5}) box(l, x0 + sx, x0 + sx, fy + 1, fy + 11, z0 + 40, z0 + 40, red);
        box(l, x0 - 7, x0 + 7, fy + 10, fy + 10, z0 + 40, z0 + 40, red);
        box(l, x0 - 9, x0 + 9, fy + 12, fy + 12, z0 + 40, z0 + 40, Blocks.BLACKSTONE.defaultBlockState());
        box(l, x0 - 5, x0 + 5, fy + 8, fy + 8, z0 + 40, z0 + 40, red);

        // 3) the main hall: x -24..24, z -34..-12, three storeys (6 high each)
        int hx0 = x0 - 24, hx1 = x0 + 24, hz0 = z0 - 34, hz1 = z0 - 12;
        box(l, hx0, hx1, fy, fy, hz0, hz1, Blocks.POLISHED_ANDESITE.defaultBlockState());
        ring(l, hx0, hx1, fy + 1, fy + 18, hz0, hz1, plaster);
        for (int dx = hx0 + 1; dx < hx1; dx++)                                   // windows on every storey
            for (int st = 0; st < 3; st++)
                if (dx % 3 != 0) { box(l, dx, dx, fy + 3 + st * 6, fy + 4 + st * 6, hz1, hz1, glass); box(l, dx, dx, fy + 3 + st * 6, fy + 4 + st * 6, hz0, hz0, glass); }
        for (int px = hx0; px <= hx1; px += 6) { box(l, px, px, fy + 1, fy + 18, hz1, hz1, wood); box(l, px, px, fy + 1, fy + 18, hz0, hz0, wood); }
        for (int pz = hz0; pz <= hz1; pz += 6) { box(l, hx0, hx0, fy + 1, fy + 18, pz, pz, wood); box(l, hx1, hx1, fy + 1, fy + 18, pz, pz, wood); }
        for (int st = 1; st < 3; st++) box(l, hx0 + 1, hx1 - 1, fy + st * 6, fy + st * 6, hz0 + 1, hz1 - 1, planks);   // upper floors
        box(l, x0 - 3, x0 + 3, fy + 1, fy + 5, hz1, hz1, air);                   // the great doors
        box(l, x0 - 2, x0 + 2, fy + 1, fy + 1, hz0 + 1, hz1 - 1, Blocks.RED_CARPET.defaultBlockState());
        for (int lx = hx0 + 6; lx < hx1; lx += 8) for (int st = 0; st < 3; st++) set(l, lx, fy + 5 + st * 6, z0 - 23, lamp);
        // a stair up the west side, so all three floors can be visited
        for (int k = 0; k < 12; k++) {
            set(l, hx0 + 2, fy + 1 + k, hz0 + 2 + k, planks);
            set(l, hx0 + 3, fy + 1 + k, hz0 + 2 + k, planks);
        }
        // stepped roof: three tiers
        roof(l, hx0 - 2, hx1 + 2, hz0 - 2, hz1 + 2, fy + 19, 6, tile, slab);
        roof(l, hx0 + 8, hx1 - 8, hz0 + 3, hz1 - 3, fy + 25, 3, tile, slab);
        box(l, x0 - 1, x0 + 1, fy + 28, fy + 28, z0 - 25, z0 - 21, Blocks.GILDED_BLACKSTONE.defaultBlockState());

        // 4) two dorm wings: 2 storeys, with their own roofs
        for (int side : new int[]{-1, 1}) {
            int wx0 = side < 0 ? x0 - 38 : x0 + 27, wx1 = side < 0 ? x0 - 27 : x0 + 38;
            int wz0 = z0 - 32, wz1 = z0 - 10;
            box(l, wx0, wx1, fy, fy, wz0, wz1, Blocks.POLISHED_ANDESITE.defaultBlockState());
            ring(l, wx0, wx1, fy + 1, fy + 12, wz0, wz1, plaster);
            box(l, wx0 + 1, wx1 - 1, fy + 6, fy + 6, wz0 + 1, wz1 - 1, planks);
            for (int z = wz0 + 2; z < wz1; z += 3) for (int st = 0; st < 2; st++) {
                set(l, side < 0 ? wx1 : wx0, fy + 3 + st * 6, z, glass); set(l, side < 0 ? wx1 : wx0, fy + 4 + st * 6, z, glass);
            }
            box(l, side < 0 ? wx1 : wx0, side < 0 ? wx1 : wx0, fy + 1, fy + 3, z0 - 22, z0 - 20, air);   // door onto the courtyard side
            roof(l, wx0 - 1, wx1 + 1, wz0 - 1, wz1 + 1, fy + 13, 4, tile, slab);
        }

        // 5) pagoda and cherry trees
        pagoda(l, x0 + 30, z0 + 16, fy);
        for (int[] t : new int[][]{{-30, 12}, {-30, 28}, {-18, 30}, {18, 30}, {30, 30}, {-34, 0}, {34, 0}, {-12, 8}, {12, 8}})
            tree(l, x0 + t[0], fy, z0 + t[1]);

        // 6) courtyard: lanterns along the path, and the fighting circle
        for (int z = z0 - 8; z <= z0 + 38; z += 6) for (int sx : new int[]{-5, 5}) {
            box(l, x0 + sx, x0 + sx, fy + 1, fy + 3, z, z, stone);
            set(l, x0 + sx, fy + 4, z, lamp);
        }
        for (int dx = -9; dx <= 9; dx++) for (int dz = -9; dz <= 9; dz++) {
            int d2 = dx * dx + dz * dz;
            if (d2 >= 64 && d2 <= 81) set(l, x0 + dx, fy, z0 + 9 + dz, ((dx + dz) & 1) == 0 ? Blocks.CRYING_OBSIDIAN.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState());
        }
        set(l, x0, fy, z0 + 9, Blocks.GILDED_BLACKSTONE.defaultBlockState());     // marker: the compound is built

        // 7) the stairs down to the infirmary (under the hall, "a small room like the anime")
        for (int k = 0; k <= 12; k++) {
            int z = z0 - 16 - k, y = fy - k;
            box(l, x0 - 2, x0 + 2, y, y, z, z, stone);
            box(l, x0 - 2, x0 + 2, y + 1, y + 4, z, z, air);
            set(l, x0 - 2, y + 1, z, Blocks.SEA_LANTERN.defaultBlockState());
        }
        int ry = fy - 13;                                                        // infirmary floor y
        box(l, x0 - 6, x0 + 6, ry - 1, ry + 5, z0 - 38, z0 - 28, concrete);      // shell
        box(l, x0 - 5, x0 + 5, ry, ry + 3, z0 - 37, z0 - 29, air);               // the room: 11 x 9 x 4
        box(l, x0 - 5, x0 + 5, ry, ry, z0 - 37, z0 - 29, Blocks.WHITE_CARPET.defaultBlockState());
        box(l, x0 - 1, x0 + 1, ry, ry + 3, z0 - 29, z0 - 28, air);               // doorway from the stairs
        box(l, x0 - 1, x0 + 1, ry + 1, ry + 3, z0 - 28, z0 - 28, air);
        set(l, x0 - 4, ry + 3, z0 - 33, lamp); set(l, x0 + 4, ry + 3, z0 - 33, lamp); set(l, x0, ry + 3, z0 - 35, lamp);
        for (int bz : new int[]{-35, -31}) {                                     // beds
            set(l, x0 - 4, ry + 1, z0 + bz, Blocks.WHITE_WOOL.defaultBlockState()); set(l, x0 - 3, ry + 1, z0 + bz, Blocks.RED_WOOL.defaultBlockState());
        }
        set(l, BED_X, BED_Y - 1 + 0, BED_Z, Blocks.WHITE_WOOL.defaultBlockState());      // the healing bed (you wake on it)
        set(l, BED_X, BED_Y, BED_Z, air);
        box(l, x0 + 5, x0 + 5, ry + 1, ry + 2, z0 - 37, z0 - 30, Blocks.BOOKSHELF.defaultBlockState());
        box(l, x0 + 2, x0 + 3, ry + 1, ry + 1, z0 - 37, z0 - 37, Blocks.CRAFTING_TABLE.defaultBlockState());

        ensureShoko(l);
        // 8) everyone lives here
        School.spawnNpc(l, new BlockPos(x0 + 3, fy + 1, z0 + 34), 9, "Satoru Gojo", ChatFormatting.AQUA, 180f);
        School.spawnNpc(l, new BlockPos(x0 + 7, fy + 1, z0 + 34), 21, "Yuki Tsukumo", ChatFormatting.LIGHT_PURPLE, 180f);
        School.spawnNpc(l, new BlockPos(x0, fy + 1, z0 - 18), 11, "Masamichi Yaga", ChatFormatting.GRAY, 0f);
        School.spawnNpc(l, new BlockPos(x0 + 10, fy + 1, z0 - 16), 12, "Kento Nanami", ChatFormatting.YELLOW, 90f);
        School.spawnNpc(l, new BlockPos(x0 - 8, fy + 1, z0 + 20), 13, "Megumi Fushiguro", ChatFormatting.BLUE, 200f);
        School.spawnNpc(l, new BlockPos(x0 + 8, fy + 1, z0 + 20), 14, "Nobara Kugisaki", ChatFormatting.GOLD, 160f);
        School.spawnNpc(l, new BlockPos(x0 - 3, fy + 1, z0 + 34), 15, "Maki Zenin", ChatFormatting.GREEN, 180f);
    }

    static void ensureShoko(ServerLevel l) {
        AABB box = new AABB(CX - 8, FH - 14, CZ - 40, CX + 8, FH - 8, CZ - 26);
        if (l.getEntitiesOfClass(Mob.class, box, m -> m.getPersistentData().getBoolean("jjk_npc")).isEmpty())
            School.spawnNpc(l, new BlockPos(CX + 3, FH - 12, CZ - 33), 10, "Shoko Ieiri", ChatFormatting.WHITE, 90f);
    }
}
