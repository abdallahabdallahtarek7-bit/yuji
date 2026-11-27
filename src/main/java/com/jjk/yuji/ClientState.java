package com.jjk.yuji;

/** Plain client-side state (no client-only imports). */
public class ClientState {
    public static boolean active, combat, sukuna, dfWindow, soul, inner;
    public static float energy = 100f, maxEn = 100f;
    public static int level, xp, xpNeed = 50, mastery, fingers;
    public static int[] cd = new int[10];
    public static int cutTicks = 0, cutMax = 1;
    public static String cutText = "";
    public static int punch = 0;
    public static int animKind = 0, animTicks = 0, animMax = 1;
    public static String sukunaLine = "...";
    public static final int[] CD_MAX = {100, 30, 40, 160, 25, 60, 200, 2400, 120, 300};
    // hub data
    public static int cp, sp, claimed;
    public static int[] ranks = new int[6];
    public static int[] prog = new int[8];
    public static Runnable hubRefresh = null;

    public static void setAnim(int kind) {
        int[] dur = {0, 6, 12, 20, 16, 10, 30, 12, 6};
        animKind = kind;
        animMax = kind >= 0 && kind < dur.length ? Math.max(1, dur[kind]) : 8;
        animTicks = animMax;
        punch = (kind == 2 || kind == 4 || kind == 6) ? 8 : 4;
    }
}
