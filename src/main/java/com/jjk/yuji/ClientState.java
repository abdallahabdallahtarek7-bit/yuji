package com.jjk.yuji;

/** Plain client-side state (no client-only imports). */
public class ClientState {
    /** other players' JJK skin: uuid -> 1 Yuji, 2 Sukuna (multiplayer) */
    public static final java.util.Map<java.util.UUID, Integer> SKINS = new java.util.concurrent.ConcurrentHashMap<>();
    /** number of abilities: Z X C V R H J B Y U + N M (blood skills) */
    public static final int NA = 12;
    public static boolean active, combat, sukuna, dfWindow, soul, inner, charYuji, charSukuna, rct, blood, trapped;
    /** dialog with an NPC: -1 none requested, 0 Sukuna, 1 Gojo, 2 Shoko; dialogEntity = the NPC entity id */
    public static int openDialog = -1, dialogEntity = -1;
    /** entityId -> {grade, variant} for curses that get the cursed-energy model. */
    public static final java.util.Map<Integer, int[]> CURSES = new java.util.concurrent.ConcurrentHashMap<>();
    public static int bfTicks = 0, bfMax = 1;
    public static int tfTicks = 0, tfMax = 1;   // possession transformation cutscene
    public static int colTicks = 0, colMax = 1;
    public static int mgTicks = 0, mgMax = 1;   // Megumi scene (red markings, Sukuna eats a finger) // near-death collapse cutscene
    public static boolean openDeal = false;
    public static boolean domActive;
    public static double domX, domY, domZ;
    public static float domDx, domDz;
    public static int domAge, domMax = 1;
    public static float energy = 100f, maxEn = 100f;
    public static int level, xp, xpNeed = 50, mastery, fingers;
    public static int[] cd = new int[NA];
    public static int cutTicks = 0, cutMax = 1;
    public static String cutText = "";
    public static int punch = 0;
    public static int animKind = 0, animTicks = 0, animMax = 1;
    public static String sukunaLine = "...";
    public static final int[] CD_MAX = {100, 30, 40, 160, 25, 60, 200, 2400, 120, 300, 70, 200};
    // hub data
    public static int cp, sp, claimed, ach;
    public static int[] ranks = new int[6];
    public static int[] prog = new int[Missions.NAME.length];
    public static Runnable hubRefresh = null;

    public static float animProg(float pt) {
        if (animTicks <= 0) return 0f;
        return Math.max(0f, Math.min(1f, 1f - (animTicks - pt) / animMax));
    }

    public static void setAnim(int kind) {
        int[] dur = {0, 8, 12, 20, 18, 12, 30, 12, 8, 80, 36, 12, 16, 100, 70, 9, 9, 10, 14, 16, 16, 60};
        animKind = kind;
        animMax = kind >= 0 && kind < dur.length ? Math.max(1, dur[kind]) : 8;
        animTicks = animMax;
        punch = (kind == 2 || kind == 4 || kind == 11 || kind == 12 || kind == 17 || kind == 18 || kind == 19) ? 8 : 4;
    }
}
