package com.jjk.yuji;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;

public class RuinData extends SavedData {
    public static class Ruin {
        public BlockPos pos;
        public int tier;
        public boolean found, cleared;
    }

    public final List<Ruin> ruins = new ArrayList<>();

    public static RuinData load(CompoundTag t) {
        RuinData d = new RuinData();
        ListTag l = t.getList("r", 10);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag c = l.getCompound(i);
            Ruin r = new Ruin();
            r.pos = new BlockPos(c.getInt("x"), c.getInt("y"), c.getInt("z"));
            r.tier = c.getInt("t");
            r.found = c.getBoolean("f");
            r.cleared = c.getBoolean("c");
            d.ruins.add(r);
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        ListTag l = new ListTag();
        for (Ruin r : ruins) {
            CompoundTag c = new CompoundTag();
            c.putInt("x", r.pos.getX()); c.putInt("y", r.pos.getY()); c.putInt("z", r.pos.getZ());
            c.putInt("t", r.tier); c.putBoolean("f", r.found); c.putBoolean("c", r.cleared);
            l.add(c);
        }
        t.put("r", l);
        return t;
    }

    public static RuinData get(ServerLevel l) {
        return l.getDataStorage().computeIfAbsent(RuinData::load, RuinData::new, "jjk_ruins");
    }
}
