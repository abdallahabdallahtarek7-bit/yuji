package com.jjk.yuji;

import net.minecraft.nbt.CompoundTag;

public class PlayerData {
    public boolean active, combat;
    public float energy = 100f;
    public int mastery, level, xp, fingers, comboStep;
    public long[] cd = new long[8];
    public long dfTime = -1000, lastClick = -1000, sukunaUntil = 0, sukunaCd = 0;

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putBoolean("active", active);
        t.putFloat("energy", energy);
        t.putInt("mastery", mastery);
        t.putInt("level", level);
        t.putInt("xp", xp);
        t.putInt("fingers", fingers);
        return t;
    }

    public void load(CompoundTag t) {
        if (t == null || t.isEmpty()) return;
        active = t.getBoolean("active");
        if (t.contains("energy")) energy = t.getFloat("energy");
        mastery = t.getInt("mastery");
        level = t.getInt("level");
        xp = t.getInt("xp");
        fingers = t.getInt("fingers");
    }
}
