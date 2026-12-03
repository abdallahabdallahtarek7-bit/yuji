package com.jjk.yuji;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Cursed Jujutsu High buildings (see School): loot + a Finger Bearer boss, generated near the player as they explore. */
public class Ruins {

    public static void tick(ServerPlayer p, PlayerData d, ServerLevel lvl) {
        if (lvl.dimension() != Level.OVERWORLD) return;
        RuinData rd = RuinData.get(lvl);
        int near = 0;
        for (RuinData.Ruin r : rd.ruins)
            if (!r.cleared && r.pos.distSqr(p.blockPosition()) < 200.0 * 200.0) near++;
        if (near >= 2) return;
        generate(p, d, lvl, false);
    }

    /** Builds a cursed Jujutsu High near the player. force = try several spots (used by Gojo's mission). */
    public static RuinData.Ruin generate(ServerPlayer p, PlayerData d, ServerLevel lvl, boolean force) {
        if (lvl.dimension() != Level.OVERWORLD) return null;
        RuinData rd = RuinData.get(lvl);
        RandomSource rnd = lvl.random;
        for (int attempt = 0; attempt < (force ? 14 : 1); attempt++) {
            double ang = rnd.nextDouble() * Math.PI * 2, dist = 55 + rnd.nextDouble() * 35;
            int x = (int) (p.getX() + Math.cos(ang) * dist), z = (int) (p.getZ() + Math.sin(ang) * dist);
            if (!lvl.hasChunksAt(new BlockPos(x - 14, 0, z - 14), new BlockPos(x + 14, 0, z + 14))) continue;

            BlockPos c = lvl.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
            if (!lvl.getFluidState(c.below()).isEmpty()) continue;
            int min = c.getY(), max = c.getY();
            boolean wet = false;
            int[][] off = {{-11, -11}, {11, -11}, {-11, 10}, {11, 10}, {0, -11}, {0, 10}, {-11, 0}, {11, 0}};
            for (int[] o : off) {
                BlockPos h = lvl.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x + o[0], 0, z + o[1]));
                min = Math.min(min, h.getY());
                max = Math.max(max, h.getY());
                if (!lvl.getFluidState(h.below()).isEmpty()) wet = true;
            }
            if (wet || max - min > 6) continue;

            int tier = d.level >= 15 ? 2 : (d.level >= 6 ? 1 : 0);
            build(lvl, c, tier, rnd);

            RuinData.Ruin ru = new RuinData.Ruin();
            ru.pos = c; ru.tier = tier;
            rd.ruins.add(ru);
            rd.setDirty();

            int fy = c.getY() - 1;
            School.spawnPeople(lvl, c);
            int cz = c.getZ() + School.COURT_Z;
            Curses.spawnBearer(lvl, new BlockPos(c.getX(), fy + 1, cz), d.level, null);
            int guards = 3 + tier;
            for (int i = 0; i < guards; i++) {
                double a = i * (Math.PI * 2 / guards);
                BlockPos gp = new BlockPos((int) (c.getX() + Math.cos(a) * 6), fy + 1, (int) (cz + Math.sin(a) * 4));
                int grade = Math.min(3, 1 + rnd.nextInt(2 + tier));
                Curses.spawnAt(lvl, gp, grade, -1, d.level, null, true);
            }
            return ru;
        }
        return null;
    }

    public static void checkFound(ServerPlayer p, PlayerData d, ServerLevel lvl) {
        if (lvl.dimension() != Level.OVERWORLD) return;
        RuinData rd = RuinData.get(lvl);
        for (RuinData.Ruin r : rd.ruins) {
            if (!r.found && r.pos.distSqr(p.blockPosition()) < 30.0 * 30.0) {
                r.found = true;
                rd.setDirty();
                d.ruinsFound++;
                p.sendSystemMessage(Component.literal("You sense an overwhelming cursed presence... a cursed JUJUTSU HIGH building lies ahead!")
                        .withStyle(ChatFormatting.DARK_PURPLE));
                ServerLogic.sendHub(p, d);
            }
        }
    }

    public static void markCleared(ServerLevel lvl, BlockPos at) {
        RuinData rd = RuinData.get(lvl);
        for (RuinData.Ruin r : rd.ruins) {
            if (!r.cleared && r.pos.distSqr(at) < 40.0 * 40.0) {
                r.cleared = true;
                rd.setDirty();
                return;
            }
        }
    }

    /** Nearest school, cleared or not (used for the hospital after a Binding Vow). */
    public static RuinData.Ruin nearestAny(ServerLevel lvl, BlockPos from) {
        RuinData rd = RuinData.get(lvl);
        RuinData.Ruin best = null;
        double bd = Double.MAX_VALUE;
        for (RuinData.Ruin r : rd.ruins) {
            double dd = r.pos.distSqr(from);
            if (dd < bd) { bd = dd; best = r; }
        }
        return best;
    }

    /** Nearest uncleared ruin, or null. */
    public static RuinData.Ruin nearest(ServerLevel lvl, BlockPos from) {
        RuinData rd = RuinData.get(lvl);
        RuinData.Ruin best = null;
        double bd = Double.MAX_VALUE;
        for (RuinData.Ruin r : rd.ruins) {
            if (r.cleared) continue;
            double dd = r.pos.distSqr(from);
            if (dd < bd) { bd = dd; best = r; }
        }
        return best;
    }

    static void set(ServerLevel l, int x, int y, int z, BlockState s) {
        l.setBlock(new BlockPos(x, y, z), s, 2);
    }

    static void build(ServerLevel l, BlockPos c, int tier, RandomSource r) {
        School.build(l, c, tier, r);
    }

    static void fill(ServerLevel l, BlockPos cp, int tier, RandomSource r) {
        BlockEntity be = l.getBlockEntity(cp);
        if (!(be instanceof ChestBlockEntity ch)) return;
        List<ItemStack> loot = new ArrayList<>();
        loot.add(new ItemStack(Items.COOKED_BEEF, 8 + r.nextInt(9)));
        loot.add(new ItemStack(Items.BREAD, 8 + r.nextInt(9)));
        loot.add(new ItemStack(Items.GOLDEN_APPLE, 1 + r.nextInt(2 + tier)));
        if (r.nextBoolean()) loot.add(new ItemStack(Items.GOLDEN_CARROT, 8));
        loot.add(new ItemStack(Items.IRON_INGOT, 6 + r.nextInt(11)));
        loot.add(new ItemStack(Items.GOLD_INGOT, 3 + r.nextInt(6)));
        loot.add(new ItemStack(Items.ENDER_PEARL, 2 + r.nextInt(3)));
        loot.add(new ItemStack(r.nextBoolean() ? Items.IRON_SWORD : Items.IRON_AXE));
        loot.add(new ItemStack(Items.IRON_PICKAXE));
        loot.add(new ItemStack(Items.BOW));
        loot.add(new ItemStack(Items.ARROW, 24));
        loot.add(new ItemStack(Items.IRON_CHESTPLATE));
        loot.add(new ItemStack(Items.OBSIDIAN, 4));
        if (tier >= 1) {
            loot.add(new ItemStack(Items.DIAMOND, 1 + r.nextInt(3)));
            loot.add(new ItemStack(Items.DIAMOND_SWORD));
            loot.add(new ItemStack(Items.DIAMOND_PICKAXE));
            loot.add(new ItemStack(Items.EMERALD, 3 + r.nextInt(4)));
        }
        if (tier >= 2) {
            loot.add(new ItemStack(Items.DIAMOND_CHESTPLATE));
            loot.add(new ItemStack(Items.NETHERITE_SCRAP, 1 + r.nextInt(2)));
            if (r.nextBoolean()) loot.add(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE));
        }
        if (r.nextFloat() < 0.10f + tier * 0.10f) loot.add(new ItemStack(ModItems.FINGER.get()));

        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < 27; i++) slots.add(i);
        Collections.shuffle(slots, new java.util.Random(r.nextLong()));
        for (int i = 0; i < loot.size() && i < slots.size(); i++) ch.setItem(slots.get(i), loot.get(i));
    }
}
