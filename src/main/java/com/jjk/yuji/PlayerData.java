package com.jjk.yuji;

import net.minecraft.nbt.CompoundTag;

public class PlayerData {
    public boolean active, combat, soul, heianPending, rct;
    public boolean training;                       // transient: push-up / cursed-energy control training is running
    public int ctrl, reps;                         // cursed-energy control (0..100, raised by training) and total push-ups
    public int bfStreak;                           // transient: consecutive Black Flashes
    public long bfLast = -10000, trainLast = -100, zoneUntil = 0, dashAt = 0, burstAt = 0, rbEnd = 0, bwAt = 0, bwBuff = 0, guardUntil = 0, perfectUntil = 0, guardAt = 0, formAt = 0;
    public int blend;                              // 0..100: how deeply Yuji and Sukuna are blended (raised by Black Flash, perfect blocks, forms)
    public long whisperAt, voiceAt, lowAt;
    public int pblocks, nukes, surges;
    public int shibuya;                            // 0 not offered, 1 Gojo offered it, 2 running, 3 survived
    public int deathPaint, dpWave;                  // Death Painting arc: 0 none, 1 offered, 2 running, 3 survived
    public int shWave;                             // transient: current wave of the incident             // mission counters
    public int form;                               // 0 base, 1 Sukuna's Mark, 2 Overdrive, 3 Black Zone Form // transient timers
    public int skinSent = 0;
    public int stage = -1; // transient: last announced fighting-style stage
    public int bossDone; // bit per defeated named fighter (Todo, Hanami, Jogo, Mahito)
    public int gojoMission; // 0 none, 1 accepted, 2 done
    public long rctUntil = 0, vowEnd = 0; // RCT cooldown, pending Binding Vow price
    public float energy = 100f;
    public boolean dealPending; // transient: waiting for the player's answer in Sukuna's world
    public int character; // 0 none, 1 Yuji, 2 Sukuna
    public int mastery, level, xp, fingers, comboStep, cp, sp, kills, kills2, bf, bearer, ruinsFound, claimed;
    public int vows, chosoDone, spars, ach;      // Binding Vows made, Choso quest done, spars won, achievement bitmask
    public int yukiWins;                         // spar wins against Yuki Tsukumo (3 = she teaches you the soul)
    public boolean trapped, megumiPending, returnVow;   // died -> stuck in Sukuna's world until a Binding Vow; Megumi scene pending
    public boolean blood;                        // Yuji's blood manipulation (unlocked by the Choso mission)
    public int[] ranks = new int[6];
    public long[] cd = new long[ClientState.NA];
    public long dfTime = -1000, lastClick = -1000, sukunaUntil = 0, sukunaCd = 0, lastRescue = -100000;
    public String retDim = "minecraft:overworld";
    public double retX, retY, retZ;

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putBoolean("active", active);
        t.putBoolean("soul", soul);
        t.putBoolean("heian", heianPending);
        t.putBoolean("rct", rct); t.putInt("bossD", bossDone); t.putInt("gojoM", gojoMission);
        t.putFloat("energy", energy);
        t.putInt("char", character); t.putInt("mastery", mastery); t.putInt("level", level); t.putInt("xp", xp);
        t.putInt("fingers", fingers); t.putInt("cp", cp); t.putInt("sp", sp);
        t.putInt("kills", kills); t.putInt("kills2", kills2); t.putInt("bf", bf);
        t.putInt("bearer", bearer); t.putInt("ruins", ruinsFound); t.putInt("claimed", claimed);
        t.putInt("vows", vows); t.putInt("choso", chosoDone); t.putInt("spars", spars); t.putInt("ach", ach); t.putBoolean("blood", blood);
        t.putInt("yuki", yukiWins); t.putBoolean("trapped", trapped); t.putBoolean("mgp", megumiPending); t.putBoolean("rvow", returnVow);
        t.putIntArray("ranks", ranks);
        t.putInt("ctrl", ctrl); t.putInt("reps", reps); t.putInt("form", form); t.putInt("blend", blend); t.putInt("pblocks", pblocks); t.putInt("nukes", nukes); t.putInt("surges", surges); t.putInt("shibuya", shibuya); t.putInt("deathPaint", deathPaint);
        t.putString("retDim", retDim);
        t.putDouble("rx", retX); t.putDouble("ry", retY); t.putDouble("rz", retZ);
        return t;
    }

    public void load(CompoundTag t) {
        if (t == null || t.isEmpty()) return;
        active = t.getBoolean("active");
        soul = t.getBoolean("soul");
        heianPending = t.getBoolean("heian");
        rct = t.getBoolean("rct"); bossDone = t.getInt("bossD"); gojoMission = t.getInt("gojoM");
        if (t.contains("energy")) energy = t.getFloat("energy");
        character = t.getInt("char"); mastery = t.getInt("mastery"); level = t.getInt("level"); xp = t.getInt("xp");
        fingers = t.getInt("fingers"); cp = t.getInt("cp"); sp = t.getInt("sp");
        kills = t.getInt("kills"); kills2 = t.getInt("kills2"); bf = t.getInt("bf");
        bearer = t.getInt("bearer"); ruinsFound = t.getInt("ruins"); claimed = t.getInt("claimed");
        vows = t.getInt("vows"); chosoDone = t.getInt("choso"); spars = t.getInt("spars"); ach = t.getInt("ach"); blood = t.getBoolean("blood");
        yukiWins = t.getInt("yuki"); trapped = t.getBoolean("trapped"); megumiPending = t.getBoolean("mgp"); returnVow = t.getBoolean("rvow");
        ctrl = t.getInt("ctrl"); reps = t.getInt("reps"); form = 0; blend = t.getInt("blend"); pblocks = t.getInt("pblocks"); nukes = t.getInt("nukes"); surges = t.getInt("surges"); shibuya = t.getInt("shibuya") == 2 ? 1 : t.getInt("shibuya"); shWave = 0; deathPaint = t.getInt("deathPaint") == 2 ? 1 : t.getInt("deathPaint"); dpWave = 0;
        int[] r = t.getIntArray("ranks");
        for (int i = 0; i < ranks.length && i < r.length; i++) ranks[i] = r[i];
        if (t.contains("retDim")) retDim = t.getString("retDim");
        retX = t.getDouble("rx"); retY = t.getDouble("ry"); retZ = t.getDouble("rz");
    }
}
