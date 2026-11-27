package com.jjk.yuji;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = JJKMod.MODID)
public class Curses {

    record V(EntityType<?> type, String name) {}

    // index 0 = Grade 4 (weakest) ... 4 = Special Grade. 6 curse types each.
    static final V[][] GRADES = {
        { new V(EntityType.HUSK, "Wraith"), new V(EntityType.SPIDER, "Crawler"), new V(EntityType.SILVERFISH, "Gnat"),
          new V(EntityType.CAVE_SPIDER, "Rat"), new V(EntityType.ENDERMITE, "Mite"), new V(EntityType.ZOMBIE, "Dust Spirit") },
        { new V(EntityType.SKELETON, "Rattle"), new V(EntityType.VINDICATOR, "Blade"), new V(EntityType.PILLAGER, "Dart"),
          new V(EntityType.DROWNED, "Swamp"), new V(EntityType.CREEPER, "Blast"), new V(EntityType.STRAY, "Frost") },
        { new V(EntityType.WITHER_SKELETON, "Bone Reaper"), new V(EntityType.WITCH, "Hex Weaver"), new V(EntityType.ENDERMAN, "Void Stalker"),
          new V(EntityType.VEX, "Spite"), new V(EntityType.BLAZE, "Ember"), new V(EntityType.EVOKER, "Hex Priest") },
        { new V(EntityType.RAVAGER, "Tusk Terror"), new V(EntityType.ZOGLIN, "Rot Rampager"), new V(EntityType.ENDERMAN, "Rift Walker"),
          new V(EntityType.WITHER_SKELETON, "Grave Knight"), new V(EntityType.VINDICATOR, "Executioner"), new V(EntityType.BLAZE, "Cinder Wraith") },
        { new V(EntityType.RAVAGER, "Mountain Eater"), new V(EntityType.WITHER_SKELETON, "Cinder King"), new V(EntityType.EVOKER, "Hex Lord"),
          new V(EntityType.ENDERMAN, "Void Sovereign"), new V(EntityType.ZOGLIN, "Plague Beast"), new V(EntityType.BLAZE, "Calamity Flame") }
    };
    static final String[] GRADE_NAME = {"Grade 4", "Grade 3", "Grade 2", "Grade 1", "Special Grade"};
    static final ChatFormatting[] COLOR = {ChatFormatting.GRAY, ChatFormatting.GREEN, ChatFormatting.YELLOW, ChatFormatting.GOLD, ChatFormatting.DARK_RED};
    static final float[] HP = {1.5f, 2.5f, 4f, 6f, 10f};
    static final float[] DMG = {1f, 1.4f, 1.8f, 2.5f, 3.5f};
    static final int[] XP = {10, 25, 60, 150, 500};

    static int pickGrade(int level, RandomSource r) {
        float roll = r.nextFloat() * 100f;
        float sp = Math.min(8f, 1f + level * 0.1f);
        float g1 = sp + Math.min(15f, 6f + level * 0.3f);
        float g2 = g1 + 20f;
        float g3 = g2 + 28f;
        if (roll < sp) return 4;
        if (roll < g1) return 3;
        if (roll < g2) return 2;
        if (roll < g3) return 1;
        return 0;
    }

    static void mul(Mob m, Attribute at, double f, double cap) {
        AttributeInstance a = m.getAttribute(at);
        if (a != null) a.setBaseValue(Math.min(cap, a.getBaseValue() * f));
    }

    public static void trySpawn(ServerPlayer p, PlayerData d, ServerLevel lvl) {
        int cap = Math.min(14, 5 + d.level / 3);
        int near = lvl.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(48),
                m -> m.getPersistentData().contains("jjk_grade")).size();
        if (near >= cap) return;
        int n = Math.min(2, cap - near);
        for (int i = 0; i < n; i++) spawnOne(p, d, lvl);
    }

    static void spawnOne(ServerPlayer p, PlayerData d, ServerLevel lvl) {
        RandomSource r = lvl.random;
        double ang = r.nextDouble() * Math.PI * 2, dist = 20 + r.nextDouble() * 12;
        int x = (int) (p.getX() + Math.cos(ang) * dist), z = (int) (p.getZ() + Math.sin(ang) * dist);
        BlockPos pos = new BlockPos(x, 0, z);
        if (!lvl.hasChunkAt(pos)) return;
        BlockPos top = lvl.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos);
        if (!lvl.getFluidState(top.below()).isEmpty()) return;

        int g = pickGrade(d.level, r);
        V v = GRADES[g][r.nextInt(6)];
        Entity ent = v.type().create(lvl);
        if (!(ent instanceof Mob mob)) return;
        mob.moveTo(top.getX() + 0.5, top.getY(), top.getZ() + 0.5, r.nextFloat() * 360f, 0f);
        mob.finalizeSpawn(lvl, lvl.getCurrentDifficultyAt(top), MobSpawnType.EVENT, null, null);

        float lv = 1f + d.level * 0.12f;
        mul(mob, Attributes.MAX_HEALTH, HP[g] * lv, 800);
        mob.setHealth(mob.getMaxHealth());
        mul(mob, Attributes.ATTACK_DAMAGE, DMG[g] * lv, 40);
        mul(mob, Attributes.MOVEMENT_SPEED, 1.0 + g * 0.06, 0.6);
        mul(mob, Attributes.FOLLOW_RANGE, 2.0, 64);
        mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 1_000_000, 0, false, false));
        mob.setCustomName(Component.literal("[" + GRADE_NAME[g] + "] " + v.name()).withStyle(COLOR[g]));
        mob.setCustomNameVisible(true);
        mob.getPersistentData().putInt("jjk_grade", g);
        mob.setTarget(p);
        lvl.addFreshEntity(mob);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent e) {
        LivingEntity le = e.getEntity();
        if (!le.getPersistentData().contains("jjk_grade")) return;
        if (!(e.getSource().getEntity() instanceof ServerPlayer sp)) return;
        int g = le.getPersistentData().getInt("jjk_grade");
        PlayerData d = ServerLogic.get(sp);
        if (!d.active) return;
        ServerLogic.addXp(sp, d, XP[g]);
        d.mastery++;
        if (d.fingers < 7 && (g == 4 || (g == 3 && sp.getRandom().nextFloat() < 0.12f))) {
            le.spawnAtLocation(new ItemStack(ModItems.FINGER.get()));
            sp.sendSystemMessage(Component.literal("The curse dropped a Sukuna Finger!").withStyle(ChatFormatting.DARK_PURPLE));
        }
    }
}
