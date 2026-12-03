package com.jjk.yuji;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;

/**
 * One item, many creative-tab spawn eggs (tag "egg"):
 *  0..29 curses (grade*6 + type), 30 Finger Bearer, 31 Ryomen Sukuna (boss), 32..40 friends (32 + NPC id: Megumi = 37),
 *  50..54 named fighters (Todo, Hanami, Jogo, Mahito, Choso).
 */
public class CurseEggItem extends Item {
    public static final int[] CODES;
    static {
        java.util.List<Integer> l = new java.util.ArrayList<>();
        for (int i = 0; i <= 40; i++) l.add(i);
        for (int i = 50; i <= 54; i++) l.add(i);
        CODES = l.stream().mapToInt(Integer::intValue).toArray();
    }

    public CurseEggItem(Properties p) { super(p); }

    public static ItemStack stack(int code) {
        ItemStack s = new ItemStack(ModItems.EGG.get());
        s.getOrCreateTag().putInt("egg", code);
        return s;
    }

    static int codeOf(ItemStack s) { return s.hasTag() ? s.getTag().getInt("egg") : 0; }

    static String label(int code) {
        if (code < 30) return "[" + Curses.GRADE_NAME[code / 6] + "] " + Curses.GRADES[code / 6][code % 6].name();
        if (code == 30) return "[Special Grade] Finger Bearer";
        if (code == 31) return "Ryomen Sukuna (boss)";
        if (code >= 32 && code <= 40) return ServerLogic.NPC_NAME[code - 32] + " (friend)";
        if (code >= 50 && code <= 54) return Bosses.NAME[code - 50] + " (fighter)";
        return "?";
    }

    @Override
    public Component getName(ItemStack s) { return Component.literal("Spawn: " + label(codeOf(s))); }

    @Override
    public InteractionResult useOn(UseOnContext c) {
        if (!(c.getLevel() instanceof ServerLevel l)) return InteractionResult.SUCCESS;
        ItemStack st = c.getItemInHand();
        int code = codeOf(st);
        BlockPos pos = c.getClickedPos().relative(c.getClickedFace());
        Player pl = c.getPlayer();
        ServerPlayer sp = pl instanceof ServerPlayer x ? x : null;
        int lvl = sp == null ? 0 : ServerLogic.get(sp).level;
        boolean ok = true;
        if (code < 30) Curses.spawnAt(l, pos, code / 6, code % 6, lvl, null, true);
        else if (code == 30) Curses.spawnBearer(l, pos, lvl, null);
        else if (code == 31) Curses.spawnSukuna(l, pos, lvl, false, null);
        else if (code >= 32 && code <= 40) {
            int npc = code - 32;
            School.spawnNpc(l, pos, npc == 8 ? 21 : ServerLogic.npcVar(npc), ServerLogic.NPC_NAME[npc], ServerLogic.NPC_COL[npc], pl == null ? 0f : pl.getYRot() + 180f);
        } else if (code >= 50 && code <= 54 && sp != null) Bosses.spawn(sp, l, code - 50);
        else ok = false;
        if (ok && pl != null && !pl.getAbilities().instabuild) st.shrink(1);
        return InteractionResult.CONSUME;
    }
}
