package com.jjk.yuji;

/** Plain client-side state (no client-only imports). */
public class ClientState {
    public static boolean active, combat, sukuna, dfWindow;
    public static float energy = 100f;
    public static int level, xp, xpNeed = 50, mastery, fingers;
    public static int[] cd = new int[8];
    public static int cutTicks = 0, cutMax = 1;
    public static String cutText = "";
    public static int punch = 0;
    public static String sukunaLine = "...";
    public static final int[] CD_MAX = {100, 30, 40, 160, 25, 60, 200, 2400};

    public static float maxEnergy() { return 100f + level * 5f; }
}
