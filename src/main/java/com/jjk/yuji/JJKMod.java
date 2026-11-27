package com.jjk.yuji;

import net.minecraftforge.fml.common.Mod;

@Mod(JJKMod.MODID)
public class JJKMod {
    public static final String MODID = "jjk";

    public JJKMod() {
        Net.init();
    }
}
