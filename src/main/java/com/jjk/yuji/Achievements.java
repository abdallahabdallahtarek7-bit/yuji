package com.jjk.yuji;

/** Game-wide achievements. Each one also exists as a vanilla advancement (data/jjk/advancements/<id>.json), so it shows a toast
 *  and appears in the Advancements screen (L). The bitmask in PlayerData.ach feeds the "Awards" tab of the hub. */
public class Achievements {
    public static final String[] ID = {"vessel", "first_finger", "black_flash", "rct", "finger_bearer", "binding_vow",
            "soul_strikes", "first_spar", "blood_heir", "domain", "king_of_curses", "exorcist"};
    public static final String[] NAME = {"Vessel", "A Taste of Sukuna", "Black Flash", "Reverse Cursed Technique", "Bearer Down", "Binding Vow",
            "Soul Strikes", "Sparring Partner", "Blood Heir", "Domain Expansion", "King of Curses", "Exorcist"};
    public static final String[] DESC = {"Sukuna took control of your body for the first time", "Eat your first Sukuna Finger",
            "Land a Black Flash", "Learn RCT from Gojo", "Defeat a Finger Bearer", "Make a Binding Vow with Sukuna",
            "Awaken Soul Strikes (Binding Vow, Lv.40)", "Win a spar against a friend", "Cut down Choso with 3 Dismantles",
            "Use Domain Expansion", "Eat all 20 Sukuna Fingers", "Exorcise 50 curses"};
    public static final int COUNT = ID.length;

    public static int index(String id) {
        for (int i = 0; i < COUNT; i++) if (ID[i].equals(id)) return i;
        return -1;
    }
}
