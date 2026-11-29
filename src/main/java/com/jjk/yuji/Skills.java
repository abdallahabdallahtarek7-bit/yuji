package com.jjk.yuji;

public class Skills {
    // 0 Cursed Fists, 1 Energy Reserve, 2 Iron Body, 3 Black Flash Affinity, 4 Rapid Flow, 5 Soul Perception
    public static final String[] NAME = {"Cursed Fists", "Energy Reserve", "Iron Body", "Black Flash Affinity", "Rapid Flow", "Soul Perception"};
    public static final String[] DESC = {"+6% damage / rank", "+15 max energy / rank", "-4% damage taken / rank",
            "longer BF window, +10% BF dmg", "-4% cooldowns / rank", "Binding Vow with Sukuna (Lv.40)"};
    public static final int[] MAX = {5, 5, 5, 3, 5, 1};
    public static final int[] PARENT = {-1, -1, -1, 0, 1, 2};
}
