package com.jjk.yuji;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Named sorcerer / curse-user fights (Yaga's missions): Todo, Hanami, Jogo, Mahito. Each has its own technique and colour. */
@Mod.EventBusSubscriber(modid = JJKMod.MODID)
public class Bosses {
    public static final String[] NAME = {"Aoi Todo", "Hanami", "Jogo", "Mahito", "Choso", "Eso", "Kechizu"};
    public static final int[] LEVEL = {3, 8, 14, 20, 40, 30, 30};
    static final double[] HP = {260, 360, 480, 640, 760, 700, 900};
    static final ChatFormatting[] COL = {ChatFormatting.GOLD, ChatFormatting.GREEN, ChatFormatting.RED, ChatFormatting.DARK_PURPLE, ChatFormatting.DARK_RED, ChatFormatting.DARK_GREEN, ChatFormatting.RED};
    static final String[] INTRO = {
        "Todo: Hey you! Tell me... what type of woman is your type?!",
        "Hanami: Humans are the ones who pollute the earth. I will take it back.",
        "Jogo: You think you can fight me? I am the volcano itself!",
        "Mahito: Hehe... let's see what shape your soul has.",
        "Choso: Little brother... let me see if you are worth the blood we share.",
        "Eso: Brother Kechizu, look. A human child came to play with us.",
        "Kechizu: Hehehe... Eso, I want to smash him first."};

    static void attr(Mob m, Attribute a, double v) {
        AttributeInstance i = m.getAttribute(a);
        if (i != null) i.setBaseValue(v);
    }

    public static boolean fighterNear(ServerPlayer p) {
        return !p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(150),
                m -> m.getPersistentData().getInt("jjk_fighter") > 0 && m.isAlive()).isEmpty();
    }

    public static Mob spawn(ServerPlayer p, ServerLevel l, int which) {
        Vec3 h = ServerLogic.flat(p.getLookAngle());
        h = h.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : h.normalize();
        int x = (int) (p.getX() + h.x * 12), z = (int) (p.getZ() + h.z * 12);
        BlockPos pos = l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
        Entity e = EntityType.VINDICATOR.create(l);
        if (!(e instanceof Mob m)) return null;
        m.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, p.getYRot() + 180f, 0f);
        double lv = 1.0 + ServerLogic.get(p).level * 0.06;
        attr(m, Attributes.MAX_HEALTH, HP[which] * lv);
        m.setHealth(m.getMaxHealth());
        attr(m, Attributes.ATTACK_DAMAGE, 9 + which * 3);   // Choso: 21
        attr(m, Attributes.MOVEMENT_SPEED, 0.34 + which * 0.02);
        attr(m, Attributes.FOLLOW_RANGE, 64);
        attr(m, Attributes.KNOCKBACK_RESISTANCE, 0.6);
        m.setCustomName(Component.literal("[Special Grade] " + NAME[which]).withStyle(COL[which]));
        m.setCustomNameVisible(true);
        m.setPersistenceRequired();
        m.getPersistentData().putInt("jjk_fighter", which + 1);
        m.getPersistentData().putInt("jjk_var", which < 5 ? 16 + which : 18 + which);
        m.setTarget(p);
        l.addFreshEntity(m);
        Fx.dustRing(l, m.position().add(0, 0.2, 0), colorOf(which), 1.6f, 30, 1.5);
        p.sendSystemMessage(Component.literal(INTRO[which]).withStyle(COL[which]));
        return m;
    }

    static float[] colorOf(int which) {
        return switch (which) { case 0 -> Fx.GOLD; case 1 -> Fx.GREEN; case 2 -> Fx.ORANGE; case 4 -> Fx.CRIMSON; case 5 -> Fx.GREEN; case 6 -> Fx.RED; default -> Fx.PURPLE; };
    }

    /** Called once per second per player near a fighter. */
    public static void act(ServerPlayer p, ServerLevel l) {
        for (Mob m : l.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(40),
                x -> x.getPersistentData().getInt("jjk_fighter") > 0 && x.isAlive())) {
            CompoundTag t = m.getPersistentData();
            int w = t.getInt("jjk_fighter") - 1;
            int n = t.getInt("jjk_t") + 1;
            t.putInt("jjk_t", n);
            if (m.getTarget() == null) m.setTarget(p);
            double dist = m.distanceTo(p);
            boolean rage = m.getHealth() < m.getMaxHealth() * 0.4f;
            if (rage && !t.getBoolean("jjk_rage")) {
                t.putBoolean("jjk_rage", true);
                m.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 1_000_000, 1, false, false));
                m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 1_000_000, 1, false, false));
                p.sendSystemMessage(Component.literal(NAME[w] + ": Now I'm serious!").withStyle(COL[w]));
            }
            float k = rage ? 1.4f : 1f;
            float[] c = colorOf(w);
            switch (w) {
                case 5 -> { // Eso: corrosive blood, and a blood wave around him
                    if (n % 3 == 0 && dist < 18) {
                        Fx.line(l, m.position().add(0, 1.5, 0), p.position().add(0, 1, 0), c, 1.2f, 0.4);
                        Fx.dust(l, p.position().add(0, 1, 0), c, 1.6f, 16, 0.4, 0.1);
                        p.hurt(l.damageSources().mobAttack(m), 5f * k);
                        p.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 1));
                        p.displayClientMessage(Component.literal("Eso: CORROSIVE BLOOD").withStyle(COL[w]), true);
                    }
                    if (n % 7 == 4 && dist < 9) {
                        Fx.dustRing(l, m.position().add(0, 0.2, 0), c, 1.8f, 36, 3.5);
                        Fx.shockwave(l, m.position().add(0, 0.2, 0), c, 4.0);
                        if (dist < 5) {
                            p.hurt(l.damageSources().mobAttack(m), 8f * k);
                            Vec3 away = ServerLogic.flat(p.position().subtract(m.position()));
                            if (away.lengthSqr() > 1e-4) { away = away.normalize(); p.setDeltaMovement(away.x * 1.0, 0.4, away.z * 1.0); p.hurtMarked = true; }
                        }
                    }
                }
                case 6 -> { // Kechizu: brute force: a charge, then a ground smash
                    if (n % 4 == 0 && dist < 6) {
                        p.hurt(l.damageSources().mobAttack(m), 11f * k);
                        Vec3 away = ServerLogic.flat(p.position().subtract(m.position()));
                        if (away.lengthSqr() > 1e-4) { away = away.normalize(); p.setDeltaMovement(away.x * 1.5, 0.5, away.z * 1.5); p.hurtMarked = true; }
                        Fx.shockwave(l, m.position().add(0, 0.2, 0), c, 3.5);
                        Fx.dust(l, p.position().add(0, 1, 0), c, 1.8f, 24, 0.5, 0.2);
                        p.displayClientMessage(Component.literal("Kechizu: SMASH!").withStyle(COL[w]), true);
                    }
                    if (n % 9 == 5 && dist > 5 && dist < 20) {
                        Vec3 to = ServerLogic.flat(p.position().subtract(m.position()));
                        if (to.lengthSqr() > 1e-4) { to = to.normalize(); m.setDeltaMovement(to.x * 1.5, 0.3, to.z * 1.5); m.hurtMarked = true; }
                    }
                }
                case 0 -> { // Todo: Boogie Woogie + heavy punches (gold)
                    if (n % 4 == 0 && dist > 3 && dist < 24) {
                        Vec3 a = m.position(), b = p.position();
                        Fx.dustRing(l, a.add(0, 0.2, 0), c, 1.5f, 20, 1.0);
                        Fx.dustRing(l, b.add(0, 0.2, 0), c, 1.5f, 20, 1.0);
                        m.moveTo(b.x, b.y, b.z, m.getYRot(), 0f);
                        p.teleportTo(l, a.x, a.y, a.z, p.getYRot(), p.getXRot());
                        l.playSound(null, b.x, b.y, b.z, SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.6f, 1.6f);
                        p.displayClientMessage(Component.literal("Todo: BOOGIE WOOGIE!").withStyle(ChatFormatting.GOLD), true);
                    }
                    if (n % 3 == 0 && dist < 5) {
                        p.hurt(l.damageSources().mobAttack(m), 9f * k);
                        Vec3 away = ServerLogic.flat(p.position().subtract(m.position()));
                        if (away.lengthSqr() > 1e-4) { away = away.normalize(); p.setDeltaMovement(away.x * 1.4, 0.5, away.z * 1.4); p.hurtMarked = true; }
                        Fx.dust(l, p.position().add(0, 1, 0), c, 1.8f, 30, 0.5, 0.2);
                        l.sendParticles(ParticleTypes.EXPLOSION, p.getX(), p.getY() + 1, p.getZ(), 2, 0.3, 0.3, 0.3, 0);
                    }
                }
                case 1 -> { // Hanami: roots + healing (green)
                    if (n % 3 == 0 && dist < 22) {
                        Vec3 at = p.position();
                        for (int i = 0; i < 6; i++) Fx.dust(l, at.add(0, i * 0.4, 0), c, 1.6f, 8, 0.4, 0.02);
                        Fx.dustRing(l, at.add(0, 0.1, 0), c, 1.4f, 24, 1.3);
                        p.hurt(l.damageSources().mobAttack(m), 6f * k);
                        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 3, false, true, true));
                        p.displayClientMessage(Component.literal("Hanami: ROOTS!").withStyle(ChatFormatting.GREEN), true);
                    }
                    if (n % 8 == 0) {
                        m.heal(m.getMaxHealth() * 0.06f);
                        Fx.dust(l, m.position().add(0, 1, 0), Fx.GREEN, 1.4f, 20, 0.6, 0.05);
                    }
                    if (rage && n % 10 == 0) summon(l, m, p, 2);
                }
                case 2 -> { // Jogo: meteors + flame burst (orange / red)
                    if (n % 3 == 0 && dist < 30) {
                        final Vec3 at = p.position();
                        Fx.dustRing(l, at.add(0, 0.1, 0), Fx.ORANGE, 1.6f, 28, 2.5);
                        Fx.dustRing(l, at.add(0, 0.1, 0), Fx.RED, 1.2f, 18, 1.4);
                        l.sendParticles(ParticleTypes.LAVA, at.x, at.y + 6, at.z, 16, 0.6, 1.5, 0.6, 0.0);
                        ServerLogic.schedule(l, 20, () -> {
                            if (!m.isAlive()) return;
                            Fx.dust(l, at.add(0, 0.6, 0), Fx.ORANGE, 2.2f, 50, 1.2, 0.3);
                            Fx.dust(l, at.add(0, 0.6, 0), Fx.RED, 1.8f, 30, 1.0, 0.25);
                            l.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y + 0.5, at.z, 1, 0, 0, 0, 0);
                            if (p.position().distanceToSqr(at) < 12) {
                                p.hurt(l.damageSources().mobAttack(m), 10f * k);
                                p.setSecondsOnFire(4);
                            }
                        });
                        p.displayClientMessage(Component.literal("Jogo: METEOR!").withStyle(ChatFormatting.RED), true);
                    }
                    if (n % 6 == 0 && dist < 7) {
                        Fx.dustRing(l, m.position().add(0, 0.3, 0), Fx.ORANGE, 2f, 40, 3.5);
                        p.hurt(l.damageSources().mobAttack(m), 7f * k);
                        p.setSecondsOnFire(3);
                    }
                }
                case 4 -> { // Choso: Piercing Blood, Supernova, Flowing Red Scale (crimson)
                    if (n % 3 == 0 && dist > 3 && dist < 26) {   // Piercing Blood: a fast red beam
                        Vec3 a = m.position().add(0, 1.4, 0), b = p.position().add(0, 1.0, 0);
                        Fx.line(l, a, b, c, 1.3f, 0.4);
                        Fx.line(l, a, b, Fx.RED, 0.8f, 0.7);
                        p.hurt(l.damageSources().mobAttack(m), 8f * k);
                        Fx.burst(l, b, c, 10);
                        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WITHER_SHOOT, SoundSource.HOSTILE, 0.7f, 1.8f);
                        p.displayClientMessage(Component.literal("Choso: PIERCING BLOOD!").withStyle(ChatFormatting.DARK_RED), true);
                    }
                    if (n % 8 == 0 && dist < 30) {   // Supernova: a blood sphere lands on you a second later
                        final Vec3 at = p.position();
                        Fx.dustRing(l, at.add(0, 0.1, 0), c, 1.5f, 28, 3.0);
                        Fx.dust(l, at.add(0, 4, 0), c, 2.4f, 30, 0.6, 0.02);
                        ServerLogic.schedule(l, 20, () -> {
                            if (!m.isAlive()) return;
                            Fx.dust(l, at.add(0, 0.8, 0), c, 2.2f, 60, 1.4, 0.3);
                            Fx.shockwave(l, at.add(0, 0.2, 0), c, 3.6);
                            l.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.8, at.z, 2, 0.4, 0.3, 0.4, 0);
                            if (p.position().distanceToSqr(at) < 16) p.hurt(l.damageSources().mobAttack(m), 12f * k);
                        });
                        p.displayClientMessage(Component.literal("Choso: SUPERNOVA!").withStyle(ChatFormatting.DARK_RED), true);
                    }
                    if (n % 4 == 0 && dist < 4) {    // close range: bloody strikes
                        p.hurt(l.damageSources().mobAttack(m), 7f * k);
                        Vec3 away = ServerLogic.flat(p.position().subtract(m.position()));
                        if (away.lengthSqr() > 1e-4) { away = away.normalize(); p.setDeltaMovement(away.x * 1.1, 0.35, away.z * 1.1); p.hurtMarked = true; }
                        Fx.burst(l, p.position().add(0, 1, 0), c, 8);
                    }
                    if (rage && n % 2 == 0) Fx.dust(l, m.position().add(0, 1, 0), c, 1.4f, 6, 0.5, 0.08);   // Flowing Red Scale
                }
                default -> { // Mahito: Idle Transfiguration + soul tricks (purple / teal)
                    if (n % 4 == 0 && dist < 9) {
                        p.hurt(l.damageSources().mobAttack(m), 5f * k);
                        p.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1, false, true, true));
                        p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 1, false, true, true));
                        Fx.dust(l, p.position().add(0, 1, 0), Fx.PURPLE, 1.6f, 30, 0.5, 0.1);
                        Fx.dust(l, p.position().add(0, 1, 0), Fx.TEAL, 1.2f, 20, 0.4, 0.1);
                        p.displayClientMessage(Component.literal("Mahito: IDLE TRANSFIGURATION!").withStyle(ChatFormatting.DARK_PURPLE), true);
                    }
                    if (n % 7 == 0 && dist > 4) {
                        Vec3 back = ServerLogic.flat(p.getLookAngle());
                        back = back.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : back.normalize();
                        Fx.dustRing(l, m.position().add(0, 0.2, 0), Fx.PURPLE, 1.4f, 16, 0.8);
                        m.moveTo(p.getX() - back.x * 2, p.getY(), p.getZ() - back.z * 2, m.getYRot(), 0f);
                        Fx.dustRing(l, m.position().add(0, 0.2, 0), Fx.TEAL, 1.4f, 16, 0.8);
                    }
                    if (n % 12 == 0) summon(l, m, p, 1);
                }
            }
        }
    }

    static void summon(ServerLevel l, Mob boss, ServerPlayer p, int grade) {
        int around = l.getEntitiesOfClass(Mob.class, boss.getBoundingBox().inflate(16),
                x -> x.getPersistentData().contains("jjk_grade")).size();
        if (around >= 5) return;
        for (int i = 0; i < 2; i++) {
            BlockPos sp = new BlockPos((int) (boss.getX() + l.random.nextInt(9) - 4), (int) boss.getY(), (int) (boss.getZ() + l.random.nextInt(9) - 4));
            Curses.spawnAt(l, sp, grade, -1, ServerLogic.get(p).level, null, false);
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent e) {
        LivingEntity le = e.getEntity();
        if (le.level().isClientSide()) return;
        int w = le.getPersistentData().getInt("jjk_fighter") - 1;
        if (w < 0) return;
        ServerLevel l = (ServerLevel) le.level();
        ServerPlayer sp = null;
        if (e.getSource().getEntity() instanceof ServerPlayer k) sp = k;
        else if (l.getNearestPlayer(le, 64) instanceof ServerPlayer n) sp = n;
        float[] c = colorOf(w);
        Fx.dust(l, le.position().add(0, 1, 0), c, 2.2f, 60, 0.8, 0.3);
        Fx.dustRing(l, le.position().add(0, 0.3, 0), c, 1.8f, 36, 2.0);
        if (sp == null) return;
        PlayerData d = ServerLogic.get(sp);
        boolean first = (d.bossDone & (1 << w)) == 0;
        d.bossDone |= 1 << w;
        int cp = first ? 300 + 150 * w : 80, spg = first ? 2 : 0;
        d.cp += cp; d.sp += spg;
        ServerLogic.say(sp, NAME[w] + " defeated!  +" + cp + " CP" + (spg > 0 ? ", +" + spg + " Skill Points" : ""), ChatFormatting.GOLD);
        if (w == 4) {   // Sukuna's condition: three Dismantles on Choso
            int dism = le.getPersistentData().getInt("jjk_dism");
            if (dism >= 3) {
                d.chosoDone = 1;
                if (!d.blood) {
                    d.blood = true;
                    ServerLogic.say(sp, "Choso falls to three Dismantles. Your blood answers you!  N = Piercing Blood, M = Blood Hold", ChatFormatting.DARK_RED);
                    ServerLogic.say(sp, "Sukuna: Kekeke... so the blood of a Cursed Womb flows in you too. Use it well, brat.", ChatFormatting.DARK_RED);
                }
                ServerLogic.award(sp, d, "blood_heir");
            } else {
                ServerLogic.say(sp, "Choso fell, but only " + dism + "/3 Dismantles landed. Sukuna's vow is not fulfilled: fight him again with three Dismantles (R).", ChatFormatting.GRAY);
            }
        }
        le.spawnAtLocation(new ItemStack(Items.GOLDEN_APPLE, 2));
        ServerLogic.sendHub(sp, d);
    }
}
