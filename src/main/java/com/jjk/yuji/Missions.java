package com.jjk.yuji;

public class Missions {
    public static final String[] NAME = {
        "Exorcise 10 curses", "Exorcise 3 Grade 2+ curses", "Land 5 Black Flashes", "Defeat a Finger Bearer",
        "Eat 3 Sukuna Fingers", "Discover a cursed Jujutsu High", "Reach Mastery 100", "Reach Level 20",
        "Binding Vow with Sukuna (Lv.40)", "Cut down Choso with 3 Dismantles", "Win 3 spars with your friends", "Train with Yuki Tsukumo (3 wins): the soul"
    };
    public static final int[] TARGET = {10, 3, 5, 1, 3, 1, 100, 20, 1, 1, 3, 3};
    public static final int[] SP = {1, 1, 1, 2, 2, 1, 3, 3, 3, 4, 2, 3};
    public static final int[] CP = {100, 150, 150, 300, 300, 150, 800, 800, 1000, 1500, 400, 600};
    /** Where to find the objective, shown under each mission in the hub. */
    public static final String[] HINT = {
        "Hunt curses anywhere", "Grade 2 or stronger", "Divergent Fist, then X again", "Gojo's mission: the cursed school",
        "Sukuna Fingers drop from Bearers", "Explore the overworld", "Black Flashes raise Mastery", "Fight, spar, level up",
        "Talk to Sukuna in the Inner World. Opens Choso's mission", "Yaga's list (after the vow). Unlocks Blood skills", "Talk to Gojo, Nanami, Megumi, Nobara or Maki", "Find Yuki near Gojo, ask her to fight you. Unlocks Soul"
    };

    public static final String[] SHOP_NAME = {
        "Golden Apple x2", "Cooked Beef x16", "Iron Sword", "Diamond Sword",
        "Diamond Chestplate", "Energy Refill", "Skill Point", "School Locator"
    };
    public static final int[] SHOP_PRICE = {60, 40, 80, 250, 300, 40, 200, 100};
}
