package com.jjk.yuji;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * Cursed Jujutsu High: a traditional school building with a courtyard (the Finger Bearer boss arena),
 * an infirmary (Shoko), a classroom with loot, and a gate where Gojo waits.
 * Coordinates are relative to the structure centre c (the middle of the courtyard).
 */
public class School {
    /** courtyard centre, relative to c, where the boss fight takes place */
    public static final int COURT_Z = 3;

    static void set(ServerLevel l, BlockPos c, int dx, int y, int dz, BlockState s) {
        l.setBlock(new BlockPos(c.getX() + dx, y, c.getZ() + dz), s, 2);
    }

    static void box(ServerLevel l, BlockPos c, int x0, int x1, int y0, int y1, int z0, int z1, BlockState s) {
        for (int x = x0; x <= x1; x++)
            for (int y = y0; y <= y1; y++)
                for (int z = z0; z <= z1; z++) set(l, c, x, y, z, s);
    }

    public static void build(ServerLevel l, BlockPos c, int tier, RandomSource r) {
        int fy = c.getY() - 1;
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState stone = Blocks.STONE_BRICKS.defaultBlockState();
        BlockState cracked = Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
        BlockState mossy = Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
        BlockState plaster = Blocks.WHITE_TERRACOTTA.defaultBlockState();
        BlockState wood = Blocks.DARK_OAK_LOG.defaultBlockState();
        BlockState roof = Blocks.DEEPSLATE_TILES.defaultBlockState();
        BlockState red = Blocks.RED_NETHER_BRICKS.defaultBlockState();
        BlockState glass = Blocks.GLASS.defaultBlockState();

        // 1) ground: flatten, fill underneath, clear above
        for (int dx = -12; dx <= 12; dx++) {
            for (int dz = -13; dz <= 11; dz++) {
                int x = c.getX() + dx, z = c.getZ() + dz;
                for (int y = fy - 1; y >= fy - 10; y--) {
                    BlockPos b = new BlockPos(x, y, z);
                    if (l.getBlockState(b).canOcclude()) break;
                    l.setBlock(b, Blocks.COBBLESTONE.defaultBlockState(), 2);
                }
                int roll = r.nextInt(6);
                set(l, c, dx, fy, dz, roll == 0 ? cracked : (roll == 1 ? mossy : stone));
                for (int y = 1; y <= 13; y++) set(l, c, dx, fy + y, dz, air);
            }
        }

        // 2) courtyard wall (south + sides) with a gate gap
        for (int dx = -11; dx <= 11; dx++) {
            if (dx >= -1 && dx <= 1) continue;
            box(l, c, dx, dx, fy + 1, fy + 2, 10, 10, stone);
        }
        for (int dz = -2; dz <= 10; dz++) {
            box(l, c, -11, -11, fy + 1, fy + 2, dz, dz, stone);
            box(l, c, 11, 11, fy + 1, fy + 2, dz, dz, stone);
        }
        // torii gate
        box(l, c, -2, -2, fy + 1, fy + 5, 10, 10, red);
        box(l, c, 2, 2, fy + 1, fy + 5, 10, 10, red);
        box(l, c, -4, 4, fy + 5, fy + 5, 10, 10, red);
        box(l, c, -5, 5, fy + 6, fy + 6, 10, 10, Blocks.BLACKSTONE.defaultBlockState());
        // courtyard lanterns on stone posts
        int[][] posts = {{-8, 0}, {8, 0}, {-8, 8}, {8, 8}};
        for (int[] pst : posts) {
            box(l, c, pst[0], pst[0], fy + 1, fy + 3, pst[1], pst[1], stone);
            set(l, c, pst[0], fy + 4, pst[1], Blocks.SEA_LANTERN.defaultBlockState());
        }
        // boss circle in the courtyard
        for (int dx = -5; dx <= 5; dx++)
            for (int dz = -5; dz <= 5; dz++) {
                int d2 = dx * dx + dz * dz;
                if (d2 >= 20 && d2 <= 25) set(l, c, dx, fy, COURT_Z + dz, ((dx + dz) & 1) == 0 ? Blocks.CRYING_OBSIDIAN.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState());
            }
        set(l, c, 0, fy, COURT_Z, Blocks.GILDED_BLACKSTONE.defaultBlockState());

        // 3) main building x[-10,10] z[-11,-3]
        box(l, c, -10, 10, fy, fy, -11, -3, Blocks.POLISHED_ANDESITE.defaultBlockState());
        for (int dx = -10; dx <= 10; dx++) {
            box(l, c, dx, dx, fy + 1, fy + 5, -11, -11, plaster);
            box(l, c, dx, dx, fy + 1, fy + 5, -3, -3, plaster);
        }
        for (int dz = -11; dz <= -3; dz++) {
            box(l, c, -10, -10, fy + 1, fy + 5, dz, dz, plaster);
            box(l, c, 10, 10, fy + 1, fy + 5, dz, dz, plaster);
        }
        // wooden pillars
        for (int px : new int[]{-10, -6, 6, 10}) {
            box(l, c, px, px, fy + 1, fy + 5, -3, -3, wood);
            box(l, c, px, px, fy + 1, fy + 5, -11, -11, wood);
        }
        for (int pz : new int[]{-11, -7, -3}) {
            box(l, c, -10, -10, fy + 1, fy + 5, pz, pz, wood);
            box(l, c, 10, 10, fy + 1, fy + 5, pz, pz, wood);
        }
        // windows on the south wall
        for (int wx : new int[]{-8, -7, -4, -3, 3, 4, 7, 8}) box(l, c, wx, wx, fy + 2, fy + 3, -3, -3, glass);
        // front door (3 wide)
        box(l, c, -1, 1, fy + 1, fy + 3, -3, -3, air);
        // interior partitions with doorways: infirmary (west) | hall | classroom (east)
        for (int px : new int[]{-5, 5}) {
            for (int dz = -10; dz <= -4; dz++) box(l, c, px, px, fy + 1, fy + 5, dz, dz, plaster);
            box(l, c, px, px, fy + 1, fy + 3, -7, -6, air);
        }
        // stepped tiled roof (also the ceiling)
        box(l, c, -12, 12, fy + 6, fy + 6, -13, -1, roof);
        box(l, c, -10, 10, fy + 7, fy + 7, -12, -2, roof);
        box(l, c, -8, 8, fy + 8, fy + 8, -11, -3, roof);
        box(l, c, -4, 4, fy + 9, fy + 9, -10, -4, roof);
        // ceiling lights
        for (int lx : new int[]{-8, 0, 8}) set(l, c, lx, fy + 5, -8, Blocks.SEA_LANTERN.defaultBlockState());
        set(l, c, 0, fy + 5, -5, Blocks.SEA_LANTERN.defaultBlockState());

        // 4) hall: red carpet runner
        box(l, c, -1, 1, fy + 1, fy + 1, -10, -4, Blocks.RED_CARPET.defaultBlockState());

        // 5) infirmary (west): two beds + shelf
        set(l, c, -9, fy + 1, -10, Blocks.WHITE_WOOL.defaultBlockState());
        set(l, c, -8, fy + 1, -10, Blocks.RED_WOOL.defaultBlockState());
        set(l, c, -9, fy + 1, -8, Blocks.WHITE_WOOL.defaultBlockState());
        set(l, c, -8, fy + 1, -8, Blocks.RED_WOOL.defaultBlockState());
        box(l, c, -6, -6, fy + 1, fy + 2, -10, -9, Blocks.BOOKSHELF.defaultBlockState());
        box(l, c, -9, -6, fy, fy, -5, -4, Blocks.WHITE_CONCRETE.defaultBlockState());

        // 6) classroom (east): desks, shelves and the loot chests
        box(l, c, 9, 9, fy + 1, fy + 2, -10, -4, Blocks.BOOKSHELF.defaultBlockState());
        for (int dz : new int[]{-8, -6, -4})
            for (int dx : new int[]{6, 8}) set(l, c, dx, fy + 1, dz, Blocks.SPRUCE_PLANKS.defaultBlockState());
        List<BlockPos> chests = new ArrayList<>();
        chests.add(new BlockPos(c.getX() + 7, fy + 1, c.getZ() - 10));
        if (tier >= 1) chests.add(new BlockPos(c.getX() + 8, fy + 1, c.getZ() - 10));
        if (tier >= 2) chests.add(new BlockPos(c.getX() + 6, fy + 1, c.getZ() - 10));
        for (BlockPos cp : chests) {
            l.setBlock(cp, Blocks.CHEST.defaultBlockState(), 2);
            Ruins.fill(l, cp, tier, r);
        }
    }

    public static Mob spawnNpc(ServerLevel l, BlockPos pos, int var, String name, ChatFormatting color, float yaw) {
        Entity e = EntityType.WITHER_SKELETON.create(l);
        if (!(e instanceof Mob m)) return null;
        m.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0f);
        m.setNoAi(true);
        m.setInvulnerable(true);
        m.setPersistenceRequired();
        m.setCustomName(Component.literal(name).withStyle(color));
        m.setCustomNameVisible(true);
        m.getPersistentData().putBoolean("jjk_npc", true);
        m.getPersistentData().putInt("jjk_var", var);
        l.addFreshEntity(m);
        return m;
    }

    /** Yuki Tsukumo stands near Gojo (also in schools that were generated before she existed). */
    public static void ensureYuki(net.minecraft.server.level.ServerPlayer p, ServerLevel l) {
        List<Mob> gojo = l.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(32),
                m -> m.getPersistentData().getBoolean("jjk_npc") && m.getPersistentData().getInt("jjk_var") == 9);
        if (gojo.isEmpty()) return;
        boolean has = !l.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(48),
                m -> m.getPersistentData().getBoolean("jjk_npc") && m.getPersistentData().getInt("jjk_var") == 21).isEmpty();
        if (has) return;
        Mob g = gojo.get(0);
        BlockPos at = BlockPos.containing(g.getX() + 2, g.getY(), g.getZ());
        if (!(l.getBlockState(at).isAir() && l.getBlockState(at.above()).isAir())) at = g.blockPosition();
        spawnNpc(l, at, 21, "Yuki Tsukumo", ChatFormatting.LIGHT_PURPLE, g.getYRot());
    }

    /** Gojo waits at the gate, Shoko is in the infirmary. */
    public static void spawnPeople(ServerLevel l, BlockPos c) {
        int fy = c.getY() - 1;
        spawnNpc(l, new BlockPos(c.getX() + 3, fy + 1, c.getZ() + 8), 9, "Satoru Gojo", ChatFormatting.AQUA, 180f);
        spawnNpc(l, new BlockPos(c.getX() - 7, fy + 1, c.getZ() - 6), 10, "Shoko Ieiri", ChatFormatting.WHITE, 0f);
        spawnNpc(l, new BlockPos(c.getX(), fy + 1, c.getZ() - 8), 11, "Masamichi Yaga", ChatFormatting.GRAY, 0f);
        spawnNpc(l, new BlockPos(c.getX() + 7, fy + 1, c.getZ() - 5), 12, "Kento Nanami", ChatFormatting.YELLOW, 90f);
        spawnNpc(l, new BlockPos(c.getX() - 6, fy + 1, c.getZ() + 7), 13, "Megumi Fushiguro", ChatFormatting.BLUE, 200f);
        spawnNpc(l, new BlockPos(c.getX() + 6, fy + 1, c.getZ() + 7), 14, "Nobara Kugisaki", ChatFormatting.GOLD, 160f);
        spawnNpc(l, new BlockPos(c.getX() - 3, fy + 1, c.getZ() + 8), 15, "Maki Zenin", ChatFormatting.GREEN, 180f);
    }
}
