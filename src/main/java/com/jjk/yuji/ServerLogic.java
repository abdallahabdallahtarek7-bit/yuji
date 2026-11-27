package com.jjk.yuji;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.*;

@Mod.EventBusSubscriber(modid = JJKMod.MODID)
public class ServerLogic {

    // 0 Strike Rush, 1 Divergent Fist / Black Flash, 2 Manji Kick, 3 Focus,
    // 4 Dismantle, 5 Cleave, 6 Fuga, 7 Domain Expansion
    static final float[] COST = {25f, 20f, 25f, 0f, 15f, 30f, 60f, 100f};

    static final Map<UUID, PlayerData> DATA = new HashMap<>();
    record Task(int due, Runnable r) {}
    static final List<Task> TASKS = new ArrayList<>();
    static class Domain { UUID owner; double x, y, z; int ticks; float dmg; }
    static final List<Domain> DOMAINS = new ArrayList<>();

    static final String[] TALK = {
        "Hmph. One finger... I can barely stir, brat.",
        "Two fingers. I can cut again. Don't get cocky.",
        "Three. Your body is starting to feel... useful.",
        "Four. Now we're getting somewhere. Keep feeding me.",
        "Five. Soon you will have nothing left to refuse me with.",
        "Six. Almost whole. Let me out, and I'll spare your friends. Maybe.",
        "Seven. Kekeke... Now do you understand who you're talking to?"
    };

    public static PlayerData get(Player p) { return DATA.computeIfAbsent(p.getUUID(), k -> new PlayerData()); }
    static boolean sukunaOn(PlayerData d, long now) { return d.sukunaUntil > now; }
    static float maxEnergy(PlayerData d) { return 100f + d.level * 5f; }
    static int xpNeed(int level) { return 50 + level * 30; }

    static float mult(PlayerData d, long now) {
        float m = (1f + d.mastery * 0.03f + d.level * 0.04f) * (1f + d.fingers * 0.08f);
        if (sukunaOn(d, now)) m *= 2.5f;
        return m;
    }

    static void send(ServerPlayer p, Object msg) { Net.CH.send(PacketDistributor.PLAYER.with(() -> p), msg); }
    static void bar(ServerPlayer p, String s) { p.displayClientMessage(Component.literal(s), true); }
    static void schedule(ServerLevel l, int delay, Runnable r) { TASKS.add(new Task(l.getServer().getTickCount() + delay, r)); }

    static void save(ServerPlayer p) { p.getPersistentData().put("jjk", get(p).save()); }

    static void sendState(ServerPlayer p, PlayerData d, long now) {
        int[] cd = new int[8];
        for (int i = 0; i < 8; i++) cd[i] = (int) Math.max(0, d.cd[i] - now);
        int fl = (d.active ? 1 : 0) | (d.combat ? 2 : 0) | (sukunaOn(d, now) ? 4 : 0)
                | ((now - d.dfTime >= 5 && now - d.dfTime <= 16) ? 8 : 0);
        send(p, new Net.StateMsg(d.energy, d.level, d.xp, xpNeed(d.level), d.mastery, d.fingers, fl, cd));
    }

    public static void addXp(ServerPlayer p, PlayerData d, int amt) {
        d.xp += amt;
        while (d.xp >= xpNeed(d.level)) {
            d.xp -= xpNeed(d.level);
            d.level++;
            d.energy = maxEnergy(d);
            p.sendSystemMessage(Component.literal("LEVEL UP! Lv." + d.level + "  (curses grow stronger too)")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
    }

    // ---------------- events ----------------

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        PlayerData d = new PlayerData();
        d.load(p.getPersistentData().getCompound("jjk"));
        DATA.put(p.getUUID(), d);
        p.sendSystemMessage(Component.literal("[JJK] Press G to choose your fighter. K = combat mode, M = talk to Sukuna.")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) save(p);
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("yuji").executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            PlayerData d = get(p);
            d.active = !d.active;
            p.sendSystemMessage(Component.literal(d.active ? "JJK mode: ON" : "JJK mode: OFF"));
            return 1;
        }));
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        PlayerData d = get(p);
        ServerLevel lvl = (ServerLevel) p.level();
        long now = lvl.getGameTime();
        if (d.active) {
            d.energy = Math.min(maxEnergy(d), d.energy + 0.25f + d.level * 0.01f + d.mastery * 0.005f);
            boolean sk = sukunaOn(d, now);
            if (d.sukunaUntil != 0 && !sk) {
                d.sukunaUntil = 0;
                p.sendSystemMessage(Component.literal("Sukuna: Tch. Fine. Take your body back, brat.").withStyle(ChatFormatting.DARK_RED));
            }
            if (p.tickCount % 10 == 0) {
                if (d.combat) p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, 1, false, false, false));
                if (sk) {
                    p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 30, 1, false, false, false));
                    p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 30, 1, false, false, false));
                }
            }
            if (p.tickCount % 80 == 0) Curses.trySpawn(p, d, lvl);
        }
        if (p.tickCount % (d.active ? 2 : 40) == 0) sendState(p, d, now);
        if (p.tickCount % 200 == 0) save(p);
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        MinecraftServer s = ServerLifecycleHooks.getCurrentServer();
        if (s == null) return;
        int tc = s.getTickCount();

        if (!TASKS.isEmpty()) {
            List<Task> due = new ArrayList<>();
            TASKS.removeIf(t -> { if (t.due() <= tc) { due.add(t); return true; } return false; });
            for (Task t : due) t.r().run();
        }

        Iterator<Domain> it = DOMAINS.iterator();
        while (it.hasNext()) {
            Domain dm = it.next();
            ServerPlayer owner = s.getPlayerList().getPlayer(dm.owner);
            if (owner == null || --dm.ticks <= 0) { it.remove(); continue; }
            ServerLevel l = (ServerLevel) owner.level();
            Random rnd = new Random();
            for (int i = 0; i < 6; i++)
                l.sendParticles(ParticleTypes.SWEEP_ATTACK, dm.x + (rnd.nextDouble() - 0.5) * 22, dm.y + 0.5 + rnd.nextDouble() * 4,
                        dm.z + (rnd.nextDouble() - 0.5) * 22, 1, 0, 0, 0, 0);
            if (dm.ticks % 4 == 0) {
                AABB box = new AABB(dm.x - 12, dm.y - 6, dm.z - 12, dm.x + 12, dm.y + 8, dm.z + 12);
                for (LivingEntity le : l.getEntitiesOfClass(LivingEntity.class, box,
                        x -> x != owner && x.isAlive() && (x instanceof Enemy || x.getPersistentData().contains("jjk_grade")))) {
                    le.invulnerableTime = 0;
                    le.hurt(l.damageSources().playerAttack(owner), dm.dmg);
                }
            }
        }
    }

    // ---------------- menu / Sukuna ----------------

    public static void select(ServerPlayer p, int ch) {
        PlayerData d = get(p);
        if (ch == 0) {
            d.active = true;
            p.sendSystemMessage(Component.literal("Yuji Itadori selected. Hunt curses, level up, find Sukuna's fingers!")
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        } else if (ch == 1) {
            d.active = true;
            talk(p, 1);
        }
        sendState(p, d, p.level().getGameTime());
    }

    public static void eatFinger(ServerPlayer p) {
        PlayerData d = get(p);
        d.active = true;
        if (d.fingers >= 7) { bar(p, "Sukuna is already whole."); return; }
        d.fingers++;
        if (d.fingers == 1) {
            send(p, new Net.CutsceneMsg(70, "SUKUNA AWAKENS"));
            p.sendSystemMessage(Component.literal("Something stirs inside you... press M to talk to Sukuna.").withStyle(ChatFormatting.DARK_RED));
        } else {
            p.sendSystemMessage(Component.literal("Finger " + d.fingers + "/7 consumed. Your power (and Sukuna's favor) grows.").withStyle(ChatFormatting.DARK_RED));
        }
        if (d.fingers == 2) p.sendSystemMessage(Component.literal("Unlocked: Dismantle (R)").withStyle(ChatFormatting.RED));
        if (d.fingers == 4) p.sendSystemMessage(Component.literal("Unlocked: Cleave (H)").withStyle(ChatFormatting.RED));
        if (d.fingers == 6) p.sendSystemMessage(Component.literal("Unlocked: Fuga (J)").withStyle(ChatFormatting.RED));
        if (d.fingers == 7) p.sendSystemMessage(Component.literal("Sukuna fully agrees to lend you his body.").withStyle(ChatFormatting.RED));
        save(p);
    }

    public static void talk(ServerPlayer p, int kind) {
        PlayerData d = get(p);
        long now = p.level().getGameTime();
        String line;
        if (d.fingers <= 0) {
            line = "...(There is only silence. You have not eaten a finger yet.)";
        } else if (kind == 0) {
            line = TALK[Math.min(d.fingers, 7) - 1];
        } else if (sukunaOn(d, now)) {
            line = "I'm already here, brat.";
        } else if (now < d.sukunaCd) {
            line = "Not yet. Even I need to rest.";
        } else if (p.getRandom().nextFloat() < d.fingers / 7f) {
            d.sukunaUntil = now + 20L * (25 + d.fingers * 5);
            d.sukunaCd = d.sukunaUntil + 3000;
            line = "Kekeke... Fine. Let me show you how it's done.";
            send(p, new Net.CutsceneMsg(70, "SUKUNA"));
        } else {
            line = "Not enough fingers. Bring me more, and I'll consider it.";
        }
        send(p, new Net.TalkReplyMsg(line));
        p.sendSystemMessage(Component.literal("Sukuna: " + line).withStyle(ChatFormatting.DARK_RED));
    }

    // ---------------- abilities ----------------

    static LivingEntity findTarget(Player p, double range) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        AABB box = p.getBoundingBox().expandTowards(look.scale(range)).inflate(1.5);
        LivingEntity best = null;
        double bestD = range * range;
        for (Entity e : p.level().getEntities(p, box, x -> x instanceof LivingEntity && x.isAlive() && !(x instanceof Player))) {
            Vec3 to = e.getEyePosition().subtract(eye);
            double dist = to.lengthSqr();
            if (dist < bestD && to.normalize().dot(look) > 0.8) { best = (LivingEntity) e; bestD = dist; }
        }
        return best;
    }

    public static void use(ServerPlayer p, int id) {
        PlayerData d = get(p);
        if (!d.active) return;
        ServerLevel lvl = (ServerLevel) p.level();
        long now = lvl.getGameTime();

        if (id == 20) {
            d.combat = !d.combat;
            bar(p, d.combat ? "COMBAT MODE ON - click to attack!" : "Combat mode off");
            sendState(p, d, now);
            return;
        }
        if (id == 21) { if (d.combat) combo(p, d, lvl, now); return; }
        if (id < 0 || id > 7) return;

        boolean sk = sukunaOn(d, now);
        if (id == 4 && d.fingers < 2 && !sk) { bar(p, "Dismantle: eat 2 Sukuna Fingers"); return; }
        if (id == 5 && d.fingers < 4 && !sk) { bar(p, "Cleave: eat 4 Sukuna Fingers"); return; }
        if (id == 6 && d.fingers < 6 && !sk) { bar(p, "Fuga: eat 6 Sukuna Fingers"); return; }
        if (id == 7 && d.mastery < 100 && !sk) { bar(p, "Domain Expansion: reach Mastery 100 (now " + d.mastery + ")"); return; }

        float m = mult(d, now);
        boolean follow = id == 1 && now - d.dfTime >= 5 && now - d.dfTime <= 16;
        if (!follow && now < d.cd[id]) return;
        float cost = follow ? 30f : COST[id];
        if (d.energy < cost) { bar(p, "Not enough cursed energy!"); return; }

        boolean ok = switch (id) {
            case 0 -> strikeRush(p, lvl, m);
            case 1 -> follow ? blackFlash(p, d, lvl, m) : divergentFist(p, d, lvl, now, m);
            case 2 -> manjiKick(p, lvl, m);
            case 3 -> focus(p, d, lvl);
            case 4 -> dismantle(p, lvl, m);
            case 5 -> cleave(p, lvl, m);
            case 6 -> fuga(p, lvl, m);
            default -> domain(p, lvl, m);
        };
        if (!ok) return;
        d.energy -= cost;
        int cdv = (int) (ClientState.CD_MAX[id] * Math.max(0.5f, 1f - d.level * 0.01f));
        d.cd[id] = now + (follow ? 60 : cdv);
        sendState(p, d, now);
    }

    static boolean strikeRush(ServerPlayer p, ServerLevel l, float m) {
        LivingEntity t = findTarget(p, 5);
        if (t == null) { bar(p, "No target in range"); return false; }
        for (int i = 0; i < 8; i++) schedule(l, i * 2, () -> rushHit(p, t, l, 2.5f * m));
        schedule(l, 18, () -> rushKick(p, t, l, 9f * m));
        bar(p, "STRIKE RUSH!");
        return true;
    }

    static void rushHit(ServerPlayer p, LivingEntity t, ServerLevel l, float dmg) {
        if (!t.isAlive() || !p.isAlive()) return;
        Vec3 diff = t.position().subtract(p.position());
        Vec3 h = new Vec3(diff.x, 0, diff.z);
        double dist = h.length();
        if (dist > 0.01) h = h.normalize();
        if (dist > 2.0) { p.setDeltaMovement(h.x * 0.7, 0.05, h.z * 0.7); p.hurtMarked = true; }
        if (dist <= 4.5) {
            t.invulnerableTime = 0;
            t.hurt(l.damageSources().playerAttack(p), dmg);
            t.setDeltaMovement(0, Math.max(0, t.getDeltaMovement().y), 0);
            t.hurtMarked = true;
            l.sendParticles(ParticleTypes.CRIT, t.getX(), t.getY() + 1, t.getZ(), 8, 0.3, 0.4, 0.3, 0.25);
            l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 0.8f, 1.2f);
            send(p, new Net.AnimMsg(1));
        }
    }

    static void rushKick(ServerPlayer p, LivingEntity t, ServerLevel l, float dmg) {
        if (!t.isAlive() || !p.isAlive()) return;
        Vec3 diff = t.position().subtract(p.position());
        Vec3 dir = new Vec3(diff.x, 0, diff.z);
        if (dir.lengthSqr() > 0.0001) dir = dir.normalize();
        t.invulnerableTime = 0;
        t.hurt(l.damageSources().playerAttack(p), dmg);
        t.setDeltaMovement(dir.x * 3.5, 0.7, dir.z * 3.5);
        t.hurtMarked = true;
        p.setDeltaMovement(dir.x * 0.8, 0.25, dir.z * 0.8);
        p.hurtMarked = true;
        l.sendParticles(ParticleTypes.EXPLOSION, t.getX(), t.getY() + 1, t.getZ(), 2, 0.2, 0.2, 0.2, 0);
        l.sendParticles(ParticleTypes.CLOUD, t.getX(), t.getY() + 1, t.getZ(), 25, 0.4, 0.4, 0.4, 0.3);
        l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.3f, 0.7f);
        send(p, new Net.AnimMsg(2));
        bar(p, "FLYING KICK!");
    }

    static boolean divergentFist(ServerPlayer p, PlayerData d, ServerLevel l, long now, float m) {
        LivingEntity t = findTarget(p, 4.5);
        if (t == null) { bar(p, "No target in range"); return false; }
        float dmg = 7f * m;
        t.invulnerableTime = 0;
        t.hurt(l.damageSources().playerAttack(p), dmg);
        d.dfTime = now;
        schedule(l, 8, () -> {
            if (t.isAlive()) {
                t.invulnerableTime = 0;
                t.hurt(l.damageSources().playerAttack(p), dmg * 1.3f);
                l.sendParticles(ParticleTypes.ELECTRIC_SPARK, t.getX(), t.getY() + 1, t.getZ(), 25, 0.4, 0.5, 0.4, 0.3);
                l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1f, 0.6f);
            }
        });
        l.sendParticles(ParticleTypes.CRIT, t.getX(), t.getY() + 1, t.getZ(), 20, 0.3, 0.4, 0.3, 0.2);
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1f, 0.9f);
        send(p, new Net.AnimMsg(1));
        bar(p, "DIVERGENT FIST! (press X again right after for BLACK FLASH)");
        return true;
    }

    static boolean blackFlash(ServerPlayer p, PlayerData d, ServerLevel l, float m) {
        LivingEntity t = findTarget(p, 7);
        if (t == null) { bar(p, "No target in range"); return false; }
        Vec3 look = p.getLookAngle();
        p.setDeltaMovement(look.x * 1.4, 0.2, look.z * 1.4);
        p.hurtMarked = true;
        t.invulnerableTime = 0;
        t.hurt(l.damageSources().playerAttack(p), 22f * m);
        d.mastery++;
        d.dfTime = -1000;
        l.sendParticles(ParticleTypes.ELECTRIC_SPARK, t.getX(), t.getY() + 1, t.getZ(), 90, 0.6, 0.8, 0.6, 0.6);
        l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, t.getX(), t.getY() + 1, t.getZ(), 40, 0.5, 0.7, 0.5, 0.1);
        l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 1.5f, 0.8f);
        send(p, new Net.CutsceneMsg(50, "BLACK FLASH"));
        send(p, new Net.AnimMsg(2));
        bar(p, "Mastery: " + d.mastery);
        return true;
    }

    static boolean manjiKick(ServerPlayer p, ServerLevel l, float m) {
        LivingEntity t = findTarget(p, 4.5);
        if (t == null) { bar(p, "No target in range"); return false; }
        t.invulnerableTime = 0;
        t.hurt(l.damageSources().playerAttack(p), 8f * m);
        Vec3 diff = t.position().subtract(p.position());
        Vec3 dir = new Vec3(diff.x, 0, diff.z);
        if (dir.lengthSqr() > 0.0001) dir = dir.normalize();
        t.setDeltaMovement(dir.x * 2.2, 0.5, dir.z * 2.2);
        t.hurtMarked = true;
        l.sendParticles(ParticleTypes.EXPLOSION, t.getX(), t.getY() + 1, t.getZ(), 1, 0, 0, 0, 0);
        l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1f, 0.8f);
        send(p, new Net.AnimMsg(2));
        bar(p, "MANJI KICK!");
        return true;
    }

    static boolean focus(ServerPlayer p, PlayerData d, ServerLevel l) {
        d.energy = Math.min(maxEnergy(d), d.energy + 35f);
        l.sendParticles(ParticleTypes.SOUL, p.getX(), p.getY() + 1, p.getZ(), 15, 0.4, 0.6, 0.4, 0.05);
        bar(p, "Cursed energy focused");
        return true;
    }

    static boolean dismantle(ServerPlayer p, ServerLevel l, float m) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle().normalize();
        AABB box = new AABB(eye, eye.add(look.scale(10))).inflate(1.6);
        for (Entity e : l.getEntities(p, box, x -> x instanceof LivingEntity && x.isAlive() && !(x instanceof Player))) {
            Vec3 to = e.position().add(0, e.getBbHeight() / 2, 0).subtract(eye);
            double proj = to.dot(look);
            if (proj < 0 || proj > 10) continue;
            if (to.subtract(look.scale(proj)).length() > 1.6) continue;
            e.invulnerableTime = 0;
            e.hurt(l.damageSources().playerAttack(p), 8f * m);
        }
        for (int i = 1; i <= 10; i++) {
            Vec3 pt = eye.add(look.scale(i));
            l.sendParticles(ParticleTypes.SWEEP_ATTACK, pt.x, pt.y - 0.3, pt.z, 1, 0, 0, 0, 0);
        }
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.2f, 0.6f);
        bar(p, "DISMANTLE!");
        return true;
    }

    static boolean cleave(ServerPlayer p, ServerLevel l, float m) {
        LivingEntity t = findTarget(p, 7);
        if (t == null) { bar(p, "No target in range"); return false; }
        t.invulnerableTime = 0;
        t.hurt(l.damageSources().playerAttack(p), 6f * m + t.getMaxHealth() * 0.3f);
        l.sendParticles(ParticleTypes.SWEEP_ATTACK, t.getX(), t.getY() + 1, t.getZ(), 6, 0.6, 0.6, 0.6, 0);
        l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.2f, 0.5f);
        bar(p, "CLEAVE!");
        return true;
    }

    static boolean fuga(ServerPlayer p, ServerLevel l, float m) {
        HitResult hr = p.pick(24, 1f, false);
        Vec3 pos = hr.getLocation();
        l.explode(p, pos.x, pos.y, pos.z, 2.5f, Level.ExplosionInteraction.NONE);
        AABB box = new AABB(pos.x - 6, pos.y - 4, pos.z - 6, pos.x + 6, pos.y + 4, pos.z + 6);
        for (LivingEntity le : l.getEntitiesOfClass(LivingEntity.class, box, x -> x != p && x.isAlive() && !(x instanceof Player))) {
            le.invulnerableTime = 0;
            le.hurt(l.damageSources().playerAttack(p), 14f * m);
            le.setSecondsOnFire(6);
        }
        l.sendParticles(ParticleTypes.FLAME, pos.x, pos.y + 1, pos.z, 120, 1.5, 1.2, 1.5, 0.15);
        bar(p, "FUGA!");
        return true;
    }

    static boolean domain(ServerPlayer p, ServerLevel l, float m) {
        Domain dm = new Domain();
        dm.owner = p.getUUID(); dm.x = p.getX(); dm.y = p.getY(); dm.z = p.getZ();
        dm.ticks = 100; dm.dmg = 3.5f * m;
        DOMAINS.add(dm);
        send(p, new Net.CutsceneMsg(90, "DOMAIN EXPANSION: MALEVOLENT SHRINE"));
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 2f, 0.5f);
        return true;
    }

    static void combo(ServerPlayer p, PlayerData d, ServerLevel l, long now) {
        if (now - d.lastClick < 4) return;
        if (now - d.lastClick > 14) d.comboStep = 0;
        d.lastClick = now;
        int step = d.comboStep % 4;
        d.comboStep++;
        Vec3 look = p.getLookAngle();
        p.setDeltaMovement(look.x * 0.35, 0.05, look.z * 0.35);
        p.hurtMarked = true;
        LivingEntity t = findTarget(p, 3.8);
        if (t == null) {
            l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8f, 1.2f);
            return;
        }
        float m = mult(d, now);
        boolean fin = step == 3;
        t.invulnerableTime = 0;
        t.hurt(l.damageSources().playerAttack(p), (fin ? 7f : 3.5f) * m);
        if (fin) {
            t.setDeltaMovement(look.x * 1.6, 0.45, look.z * 1.6);
            t.hurtMarked = true;
            l.sendParticles(ParticleTypes.EXPLOSION, t.getX(), t.getY() + 1, t.getZ(), 1, 0, 0, 0, 0);
        } else {
            l.sendParticles(ParticleTypes.CRIT, t.getX(), t.getY() + 1, t.getZ(), 10, 0.3, 0.4, 0.3, 0.25);
        }
        d.energy = Math.min(maxEnergy(d), d.energy + 2f);
        l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1f, 1f + 0.1f * step);
        send(p, new Net.AnimMsg(fin ? 2 : 1));
    }
}
