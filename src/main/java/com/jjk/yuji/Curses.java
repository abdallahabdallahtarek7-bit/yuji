package com.jjk.yuji;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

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

    static int pickGrade(int level, RandomSource r) { return pickGrade(level, r, false); }

    static int pickGrade(int level, RandomSource r, boolean night) {
        float roll = Math.max(0f, r.nextFloat() * 100f - (night ? 10f : 0f));   // night: stronger curses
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

    static void setAbs(Mob m, Attribute at, double v) {
        AttributeInstance a = m.getAttribute(at);
        if (a != null) a.setBaseValue(v);
    }

    static Mob create(ServerLevel lvl, BlockPos pos, EntityType<?> type) {
        Entity ent = type.create(lvl);
        if (!(ent instanceof Mob mob)) return null;
        mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, lvl.random.nextFloat() * 360f, 0f);
        mob.finalizeSpawn(lvl, lvl.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null, null);
        return mob;
    }

    public static Mob spawnAt(ServerLevel lvl, BlockPos pos, int g, int variant, int level, ServerPlayer target, boolean persist) {
        int vi = variant < 0 ? lvl.random.nextInt(6) : variant;
        V v = GRADES[g][vi];
        Mob mob = create(lvl, pos, v.type());
        if (mob == null) return null;
        float lv = 1f + level * 0.12f;
        mul(mob, Attributes.MAX_HEALTH, HP[g] * lv, 800);
        mob.setHealth(mob.getMaxHealth());
        mul(mob, Attributes.ATTACK_DAMAGE, DMG[g] * lv, 40);
        mul(mob, Attributes.MOVEMENT_SPEED, 1.0 + g * 0.06, 0.6);
        mul(mob, Attributes.FOLLOW_RANGE, 2.0, 64);
        mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 1_000_000, 0, false, false));
        mob.setCustomName(Component.literal("[" + GRADE_NAME[g] + "] " + v.name() + "  Lv." + (1 + level)).withStyle(COLOR[g]));
        mob.setCustomNameVisible(true);
        mob.getPersistentData().putInt("jjk_grade", g);
        mob.getPersistentData().putInt("jjk_var", vi);
        if (target != null) mob.setTarget(target);
        if (persist) mob.setPersistenceRequired();
        lvl.addFreshEntity(mob);
        return mob;
    }

    public static Mob spawnBearer(ServerLevel lvl, BlockPos pos, int level, ServerPlayer target) {
        Mob mob = create(lvl, pos, EntityType.WITHER_SKELETON);
        if (mob == null) return null;
        setAbs(mob, Attributes.MAX_HEALTH, Math.min(900, 300 + level * 25));
        mob.setHealth(mob.getMaxHealth());
        setAbs(mob, Attributes.ATTACK_DAMAGE, 12 + level * 0.5);
        setAbs(mob, Attributes.KNOCKBACK_RESISTANCE, 0.6);
        mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 1_000_000, 0, false, false));
        mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, 1_000_000, 0, false, false));
        mob.setCustomName(Component.literal("[Special Grade] Finger Bearer").withStyle(ChatFormatting.DARK_PURPLE));
        mob.setCustomNameVisible(true);
        mob.getPersistentData().putInt("jjk_grade", 4);
        mob.getPersistentData().putBoolean("jjk_bearer", true);
        mob.getPersistentData().putInt("jjk_var", 6);
        if (target != null) mob.setTarget(target);
        mob.setPersistenceRequired();
        lvl.addFreshEntity(mob);
        return mob;
    }

    public static Mob spawnSukuna(ServerLevel lvl, BlockPos pos, int level, boolean heian, ServerPlayer target) {
        Mob mob = create(lvl, pos, EntityType.WITHER_SKELETON);
        if (mob == null) return null;
        double k = heian ? 1.5 : 1.0;
        setAbs(mob, Attributes.MAX_HEALTH, Math.min(4000, (1500 + level * 40) * k));
        mob.setHealth(mob.getMaxHealth());
        setAbs(mob, Attributes.ATTACK_DAMAGE, 16 * k);
        setAbs(mob, Attributes.KNOCKBACK_RESISTANCE, 0.8);
        mul(mob, Attributes.MOVEMENT_SPEED, 1.2, 0.5);
        mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 1_000_000, 0, false, false));
        mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, 1_000_000, 0, false, false));
        mob.setCustomName(Component.literal("[Special Grade] Ryomen Sukuna" + (heian ? " (Heian Era)" : "")).withStyle(ChatFormatting.DARK_RED));
        mob.setCustomNameVisible(true);
        mob.getPersistentData().putInt("jjk_grade", 4);
        mob.getPersistentData().putBoolean("jjk_boss", true);
        mob.getPersistentData().putInt("jjk_var", 7);
        mob.getPersistentData().putBoolean("jjk_heian", heian);
        if (target != null) mob.setTarget(target);
        mob.setPersistenceRequired();
        lvl.addFreshEntity(mob);
        return mob;
    }

    public static void trySpawn(ServerPlayer p, PlayerData d, ServerLevel lvl) {
        if (lvl.dimension() == InnerWorld.KEY) return;
        int cap = Math.min(14, 5 + d.level / 3);
        if (lvl.isNight()) cap = (int) Math.min(22, cap * 1.6);   // many more curses after dark
        int near = lvl.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(48),
                m -> m.getPersistentData().contains("jjk_grade") && !m.isPersistenceRequired()).size();
        RandomSource r = lvl.random;

        // Sukuna himself can show up in the world once enough fingers were eaten
        if (d.fingers >= 10 && !d.heianPending && r.nextFloat() < 0.004f) {
            List<Mob> bosses = lvl.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(128),
                    m -> m.getPersistentData().getBoolean("jjk_boss"));
            if (bosses.isEmpty()) {
                BlockPos bp = pos(lvl, p, 24);
                if (bp != null) {
                    spawnSukuna(lvl, bp, d.level, false, p);
                    ServerLogic.send(p, new Net.CutsceneMsg(70, "RYOMEN SUKUNA APPEARS"));
                    p.sendSystemMessage(Component.literal("Sukuna: Kekeke... I felt your fingers calling me.").withStyle(ChatFormatting.DARK_RED));
                }
            }
        }

        if (near >= cap) return;
        // natural pacing: rarer by day, commoner at night, mostly in the dark and never popping in front of you
        float chance = lvl.isNight() ? 0.92f : 0.30f;
        if (r.nextFloat() > chance) return;
        int n = Math.min(cap - near, lvl.isNight() ? 1 + r.nextInt(3) : (r.nextFloat() < 0.25f ? 2 : 1));
        Vec3 look = p.getLookAngle();
        Vec3 lookFlat = new Vec3(look.x, 0, look.z);
        if (lookFlat.lengthSqr() > 1e-4) lookFlat = lookFlat.normalize();
        for (int i = 0; i < n; i++) {
            BlockPos bp = pos(lvl, p, 22 + r.nextInt(18));
            if (bp == null) continue;
            Vec3 to = new Vec3(bp.getX() + 0.5 - p.getX(), 0, bp.getZ() + 0.5 - p.getZ());
            if (to.lengthSqr() > 1e-4) to = to.normalize();
            if (to.dot(lookFlat) > 0.5) continue;                                   // not in your view cone
            if (lvl.getMaxLocalRawBrightness(bp) > 9 && r.nextFloat() < (lvl.isNight() ? 0.2f : 0.6f)) continue; // prefers darkness
            int g = pickGrade(d.level, r, lvl.isNight());
            if (g == 4 && r.nextFloat() < 0.15f) spawnBearer(lvl, bp, d.level, null);
            else {
                Mob sm = spawnAt(lvl, bp, g, -1, d.level, null, false);
                if (sm != null && lvl.isNight() && g >= 2) lvl.playSound(null, bp, net.minecraft.sounds.SoundEvents.ENDERMAN_STARE, net.minecraft.sounds.SoundSource.HOSTILE, 0.6f, 0.5f);
            }
        }
    }

    /** Tell clients which entities are curses so they draw them with the cursed-energy models. */
    @SubscribeEvent
    public static void onTrack(PlayerEvent.StartTracking e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        CompoundTag t = e.getTarget().getPersistentData();
        if (t.contains("jjk_var"))
            ServerLogic.send(sp, new Net.CurseTagMsg(e.getTarget().getId(), t.getInt("jjk_grade"), t.getInt("jjk_var")));
    }

    static BlockPos pos(ServerLevel lvl, ServerPlayer p, double dist) {
        RandomSource r = lvl.random;
        double ang = r.nextDouble() * Math.PI * 2;
        int x = (int) (p.getX() + Math.cos(ang) * dist), z = (int) (p.getZ() + Math.sin(ang) * dist);
        BlockPos bp = new BlockPos(x, 0, z);
        if (!lvl.hasChunkAt(bp)) return null;
        BlockPos top = lvl.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bp);
        if (!lvl.getFluidState(top.below()).isEmpty()) return null;
        return top;
    }

    /** Boss behaviour for Sukuna (called once per second per nearby player). */
    public static void bossAct(ServerPlayer p, ServerLevel l) {
        List<Mob> bosses = l.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(30),
                m -> m.getPersistentData().getBoolean("jjk_boss") && m.isAlive());
        for (Mob b : bosses) {
            CompoundTag t = b.getPersistentData();
            int n = t.getInt("jjk_t") + 1;
            t.putInt("jjk_t", n);
            float k = t.getBoolean("jjk_heian") ? 1.6f : 1f;
            if (b.getTarget() == null) b.setTarget(p);
            double dist = b.distanceTo(p);
            if (dist < 20) {
                if (n % 2 == 0) { // Dismantle
                    Vec3 from = b.getEyePosition(), to = p.getEyePosition();
                    for (int i = 1; i <= 10; i++) {
                        Vec3 pt = from.add(to.subtract(from).scale(i / 10.0));
                        l.sendParticles(ParticleTypes.SWEEP_ATTACK, pt.x, pt.y, pt.z, 1, 0, 0, 0, 0);
                    }
                    p.hurt(l.damageSources().mobAttack(b), 7f * k);
                }
                if (n % 6 == 0) { // Cleave
                    p.hurt(l.damageSources().mobAttack(b), p.getMaxHealth() * 0.25f * k);
                    l.sendParticles(ParticleTypes.SWEEP_ATTACK, p.getX(), p.getY() + 1, p.getZ(), 6, 0.6, 0.6, 0.6, 0);
                    p.displayClientMessage(Component.literal("Sukuna: CLEAVE!").withStyle(ChatFormatting.DARK_RED), true);
                }
            }
            if (!t.getBoolean("jjk_enraged") && b.getHealth() < b.getMaxHealth() * 0.4f) {
                t.putBoolean("jjk_enraged", true);
                b.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 1_000_000, 2, false, false));
                b.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 1_000_000, 1, false, false));
                p.sendSystemMessage(Component.literal("Sukuna: Hmph. Not bad... now I'm serious.").withStyle(ChatFormatting.DARK_RED));
            }
        }
    }

    /** The Finger Bearer fights back: ground slams, summoned curses, and a furious second phase. Called once per second per nearby player. */
    public static void bearerAct(ServerPlayer p, ServerLevel l) {
        List<Mob> bears = l.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(26),
                m -> m.getPersistentData().getBoolean("jjk_bearer") && m.isAlive());
        for (Mob b : bears) {
            CompoundTag t = b.getPersistentData();
            int n = t.getInt("jjk_t") + 1;
            t.putInt("jjk_t", n);
            if (b.getTarget() == null) b.setTarget(p);
            double dist = b.distanceTo(p);
            boolean rage = b.getHealth() < b.getMaxHealth() * 0.5f;
            if (rage && !t.getBoolean("jjk_enraged")) {
                t.putBoolean("jjk_enraged", true);
                b.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 1_000_000, 1, false, false));
                b.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 1_000_000, 1, false, false));
                p.sendSystemMessage(Component.literal("Finger Bearer: The finger... gives me POWER!").withStyle(ChatFormatting.DARK_PURPLE));
            }
            if (n % (rage ? 3 : 5) == 0 && dist < 9) { // cursed slam
                l.sendParticles(ParticleTypes.EXPLOSION, b.getX(), b.getY() + 0.2, b.getZ(), 3, 1.5, 0.1, 1.5, 0);
                Fx.ring(l, b.position().add(0, 0.2, 0), ModParticles.RED.get(), 30, 0.7);
                p.hurt(l.damageSources().mobAttack(b), rage ? 9f : 6f);
                Vec3 away = new Vec3(p.getX() - b.getX(), 0, p.getZ() - b.getZ());
                if (away.lengthSqr() > 1e-4) { away = away.normalize(); p.setDeltaMovement(away.x * 1.2, 0.5, away.z * 1.2); p.hurtMarked = true; }
                p.displayClientMessage(Component.literal("Finger Bearer: CURSED SLAM!").withStyle(ChatFormatting.DARK_PURPLE), true);
            }
            if (n % 9 == 0) { // summons two grade-1 curses
                int guards = l.getEntitiesOfClass(Mob.class, b.getBoundingBox().inflate(16),
                        m -> m.getPersistentData().contains("jjk_grade") && !m.getPersistentData().getBoolean("jjk_bearer")).size();
                if (guards < 6) {
                    for (int i = 0; i < 2; i++) {
                        BlockPos sp = new BlockPos((int) (b.getX() + (l.random.nextInt(9) - 4)), (int) b.getY(), (int) (b.getZ() + (l.random.nextInt(9) - 4)));
                        spawnAt(l, sp, 1, -1, ServerLogic.get(p).level, null, false);
                    }
                    p.sendSystemMessage(Component.literal("Finger Bearer: Come, my children!").withStyle(ChatFormatting.DARK_PURPLE));
                }
            }
        }
    }

    static final float[][] GRADE_COL = {Fx.WHITE, Fx.GREEN, Fx.GOLD, Fx.ORANGE, Fx.CRIMSON};

    /** growls around the player (called every few seconds) */
    public static void ambient(ServerPlayer p, ServerLevel l) {
        List<Mob> near = l.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(28), m -> m.getPersistentData().contains("jjk_grade") && !m.getPersistentData().getBoolean("jjk_npc"));
        if (near.isEmpty()) return;
        Mob m = near.get(l.random.nextInt(near.size()));
        int g = m.getPersistentData().getInt("jjk_grade");
        net.minecraft.sounds.SoundEvent s = g <= 1 ? net.minecraft.sounds.SoundEvents.ZOMBIE_VILLAGER_AMBIENT : (g == 2 ? net.minecraft.sounds.SoundEvents.GHAST_AMBIENT
                : (g == 3 ? net.minecraft.sounds.SoundEvents.WITHER_AMBIENT : net.minecraft.sounds.SoundEvents.ENDERMAN_SCREAM));
        l.playSound(null, m.getX(), m.getY(), m.getZ(), s, net.minecraft.sounds.SoundSource.HOSTILE, 0.8f + 0.1f * g, Math.max(0.4f, 0.8f - 0.08f * g));
    }

    @SubscribeEvent
    public static void onHurtSound(net.minecraftforge.event.entity.living.LivingHurtEvent e) {
        LivingEntity le = e.getEntity();
        if (le.level().isClientSide() || !le.getPersistentData().contains("jjk_grade") || !(le.level() instanceof ServerLevel l)) return;
        int g = le.getPersistentData().getInt("jjk_grade");
        l.playSound(null, le.getX(), le.getY(), le.getZ(), net.minecraft.sounds.SoundEvents.ZOMBIE_VILLAGER_HURT, net.minecraft.sounds.SoundSource.HOSTILE, 0.9f, 0.5f + 0.05f * (4 - g));
    }

    /** a curse is exorcised: it comes apart in coloured smoke and its soul rises */
    static void deathFx(ServerLevel l, LivingEntity le, int g) {
        Vec3 c = le.position().add(0, le.getBbHeight() * 0.5, 0);
        float[] col = GRADE_COL[Math.min(4, g)];
        Fx.dust(l, c, col, 1.8f + 0.2f * g, 30 + 10 * g, le.getBbWidth() * 0.6, 0.18);
        Fx.dust(l, c, Fx.BLACK, 1.6f, 20, le.getBbWidth() * 0.5, 0.12);
        Fx.column(l, le.position(), col, 2.5 + 0.5 * g, 16);
        Fx.shockwave(l, le.position().add(0, 0.2, 0), col, 1.5 + 0.4 * g);
        l.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL, c.x, c.y, c.z, 10 + 4 * g, 0.3, 0.5, 0.3, 0.08);
        l.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, c.x, c.y, c.z, 12, 0.4, 0.5, 0.4, 0.05);
        l.playSound(null, c.x, c.y, c.z, net.minecraft.sounds.SoundEvents.SOUL_ESCAPE, net.minecraft.sounds.SoundSource.HOSTILE, 1.2f, 0.8f);
        l.playSound(null, c.x, c.y, c.z, g >= 3 ? net.minecraft.sounds.SoundEvents.GHAST_DEATH : net.minecraft.sounds.SoundEvents.ZOMBIE_VILLAGER_DEATH,
                net.minecraft.sounds.SoundSource.HOSTILE, 1.0f, 0.5f);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent e) {
        LivingEntity le = e.getEntity();
        if (!le.getPersistentData().contains("jjk_grade")) return;
        if (!le.level().isClientSide() && le.level() instanceof ServerLevel dl && !le.getPersistentData().getBoolean("jjk_npc"))
            deathFx(dl, le, le.getPersistentData().getInt("jjk_grade"));
        if (!(e.getSource().getEntity() instanceof ServerPlayer sp)) return;
        int g = le.getPersistentData().getInt("jjk_grade");
        PlayerData d = ServerLogic.get(sp);
        if (!d.active) return;
        boolean bearer = le.getPersistentData().getBoolean("jjk_bearer");
        boolean boss = le.getPersistentData().getBoolean("jjk_boss");

        d.kills++;
        if (d.kills >= 50) ServerLogic.award(sp, d, "exorcist");
        if (g >= 2) d.kills2++;
        d.mastery++;
        d.cp += XP[g] / 2;
        ServerLogic.addXp(sp, d, XP[g]);
        ServerLogic.bar(sp, "EXORCISED  " + GRADE_NAME[g] + "   +" + XP[g] + " XP");

        if (bearer) {
            d.bearer++;
            ServerLogic.award(sp, d, "finger_bearer");
            if (d.gojoMission == 1) {
                d.gojoMission = 2;
                d.sp += 2; d.cp += 300;
                sp.sendSystemMessage(Component.literal("Mission complete (Gojo): Finger Bearer defeated!  +2 Skill Points, +300 CP").withStyle(ChatFormatting.GOLD));
            }
            if (le.level() instanceof ServerLevel sl) Ruins.markCleared(sl, le.blockPosition());
            if (d.fingers < 20) {
                le.spawnAtLocation(new ItemStack(ModItems.FINGER.get(), 1 + (sp.getRandom().nextFloat() < 0.3f ? 1 : 0)));
                sp.sendSystemMessage(Component.literal("The Finger Bearer dropped Sukuna's Finger!").withStyle(ChatFormatting.DARK_PURPLE));
            }
        } else if (boss) {
            ServerLogic.addXp(sp, d, 5000);
            d.sp += 5;
            d.cp += 1000;
            d.mastery += 25;
            sp.sendSystemMessage(Component.literal("You defeated Ryomen Sukuna!  +5 Skill Points, +1000 CP, +25 Mastery").withStyle(ChatFormatting.GOLD));
        } else if (d.fingers < 20 && (g == 4 || (g == 3 && sp.getRandom().nextFloat() < 0.12f))) {
            le.spawnAtLocation(new ItemStack(ModItems.FINGER.get()));
            sp.sendSystemMessage(Component.literal("The curse dropped a Sukuna Finger!").withStyle(ChatFormatting.DARK_PURPLE));
        }
        ServerLogic.sendHub(sp, d);
    }
}
