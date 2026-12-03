package com.jjk.yuji;

import net.minecraft.ChatFormatting;
import net.minecraft.advancements.Advancement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.*;

@Mod.EventBusSubscriber(modid = JJKMod.MODID)
public class ServerLogic {

    // 0 Strike Rush, 1 Divergent Fist / Black Flash, 2 Manji Kick, 3 Focus, 4 Dismantle,
    // 5 Cleave, 6 Fuga, 7 Domain Expansion, 8 Soul Strike, 9 Soul Sense, 10 Piercing Blood, 11 Blood Hold
    static final float[] COST = {25f, 20f, 25f, 0f, 15f, 30f, 60f, 100f, 30f, 25f, 28f, 40f};

    static final Map<UUID, PlayerData> DATA = new HashMap<>();
    record Task(int due, Runnable r) {}
    static final List<Task> TASKS = new ArrayList<>();
    static class Domain { UUID owner; double x, y, z; float dx, dz; int ticks; float dmg; }
    static final List<Domain> DOMAINS = new ArrayList<>();

    static final String[] TALK = {
        "Hmph. One finger... I can barely stir, brat.",
        "Your body is starting to feel... useful.",
        "Keep feeding me. I can cut again.",
        "Half the way there. Don't get cocky.",
        "Soon you'll have nothing left to refuse me with.",
        "Almost whole. Let me out, and I might spare your friends.",
        "Kekeke... Now do you understand who you're talking to?"
    };

    public static PlayerData get(Player p) { return DATA.computeIfAbsent(p.getUUID(), k -> new PlayerData()); }
    static boolean sukunaOn(PlayerData d, long now) { return d.sukunaUntil > now; }
    static float maxEnergy(PlayerData d) { return 100f + d.level * 5f + d.ranks[1] * 15f + d.fingers * 12f + d.ctrl * 1.5f; }
    static int xpNeed(int level) { return 50 + level * 30; }

    /** level you need before Sukuna agrees to a Binding Vow (which awakens Soul Strikes). Change here to 50 for a longer road. */
    static final int VOW_LEVEL = 40;
    static final int TF_TICKS = 100;   // length of the possession cutscene (CineClient)

    static int[] prog(PlayerData d) {
        return new int[]{d.kills, d.kills2, d.bf, d.bearer, d.fingers, d.ruinsFound, d.mastery, d.level, d.vows, d.chosoDone, d.spars, d.yukiWins,
                d.bf, d.pblocks, d.nukes, d.surges, d.shibuya == 3 ? 1 : 0, d.deathPaint == 3 ? 1 : 0};
    }

    /** Game-wide achievement: vanilla advancement toast + chat line, remembered in the hub's Awards tab. */
    static void award(ServerPlayer p, PlayerData d, String id) {
        int idx = Achievements.index(id);
        if (idx < 0 || (d.ach & (1 << idx)) != 0) return;
        d.ach |= 1 << idx;
        MinecraftServer srv = p.getServer();
        Advancement adv = srv == null ? null : srv.getAdvancements().getAdvancement(new ResourceLocation(JJKMod.MODID, id));
        if (adv != null) p.getAdvancements().award(adv, "done");
        else say(p, "ACHIEVEMENT: " + Achievements.NAME[idx] + " - " + Achievements.DESC[idx], ChatFormatting.GOLD);
        sendHub(p, d);
    }

    /** Death: the body collapses and you wake in Sukuna's Malevolent Shrine. Only a Binding Vow with him sends you back. */
    static void sendToSukuna(ServerPlayer p, PlayerData d, ServerLevel l) {
        d.trapped = true;
        d.sukunaUntil = 0;
        d.vowEnd = 0;
        p.setHealth(Math.max(6f, p.getMaxHealth() * 0.5f));
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 160, 4, false, false, false));
        cleanse(p);
        send(p, new Net.ScreenFxMsg(3, 70));
        send(p, new Net.AnimMsg(14));
        schedule(l, 70, () -> {
            if (!p.isAlive()) return;
            d.retDim = p.level().dimension().location().toString();
            InnerWorld.enter(p, d, true);
            say(p, "You died. You wake up in Sukuna's world.", ChatFormatting.DARK_RED);
            say(p, "Sukuna: Kekeke... dead already, brat? Talk to me. A Binding Vow is the only door out.", ChatFormatting.DARK_RED);
            sendState(p, d, p.level().getGameTime());
        });
    }

    /** the root of our advancement tab (no toast) */
    static void grantRoot(ServerPlayer p) {
        MinecraftServer srv = p.getServer();
        if (srv == null) return;
        Advancement root = srv.getAdvancements().getAdvancement(new ResourceLocation(JJKMod.MODID, "root"));
        if (root != null) p.getAdvancements().award(root, "done");
    }

    static float mult(PlayerData d, long now) {
        float m = (1f + d.mastery * 0.03f + d.level * 0.04f) * (1f + d.fingers * 0.08f) * (1f + d.ranks[0] * 0.06f) * (1f + d.ctrl * 0.004f) * (d.zoneUntil > now && d.character != 2 ? 1.35f : 1f) * (d.bwBuff > now ? 1.5f : 1f) * FORM_MUL[Math.max(0, Math.min(3, d.form))] * (d.blend >= 75 && d.character != 2 ? 1.15f : 1f);
        if (sukunaOn(d, now)) m *= (d.fingers >= 20 ? 4f : 2.5f);
        else if (d.character == 2) m *= 1.6f;   // playing as Sukuna himself
        return m;
    }

    static void send(ServerPlayer p, Object msg) { Net.CH.send(PacketDistributor.PLAYER.with(() -> p), msg); }
    static void bar(ServerPlayer p, String s) { p.displayClientMessage(Component.literal(s), true); }
    static void schedule(ServerLevel l, int delay, Runnable r) { TASKS.add(new Task(l.getServer().getTickCount() + delay, r)); }
    static void save(ServerPlayer p) { p.getPersistentData().put("jjk", get(p).save()); }
    static void say(ServerPlayer p, String s, ChatFormatting c) { p.sendSystemMessage(Component.literal(s).withStyle(c)); }

    static void sendState(ServerPlayer p, PlayerData d, long now) {
        int[] cd = new int[ClientState.NA];
        for (int i = 0; i < ClientState.NA; i++) cd[i] = (int) Math.max(0, d.cd[i] - now);
        int window = 16 + 2 * d.ranks[3];
        int fl = (d.active ? 1 : 0) | (d.combat ? 2 : 0) | (sukunaOn(d, now) ? 4 : 0)
                | ((now - d.dfTime >= 5 && now - d.dfTime <= window) ? 8 : 0)
                | (d.soul ? 16 : 0) | (p.level().dimension() == InnerWorld.KEY ? 32 : 0)
                | (d.character == 1 ? 64 : 0) | (d.character == 2 ? 128 : 0) | (d.rct ? 256 : 0) | (d.blood ? 512 : 0) | (d.trapped ? 1024 : 0)
                | (d.training ? 2048 : 0) | (zoneOn(d, now) ? 4096 : 0) | ((d.form & 3) << 13);
        send(p, new Net.StateMsg(d.energy, maxEnergy(d), d.level, d.xp, xpNeed(d.level), d.mastery, d.fingers, fl, cd));
    }

    public static void sendHub(ServerPlayer p, PlayerData d) {
        d.ranks[5] = d.soul ? 1 : 0;
        send(p, new Net.HubMsg(d.cp, d.sp, d.ranks.clone(), prog(d), d.claimed, d.ach));
        send(p, new Net.TrainStateMsg(d.ctrl, d.reps, d.blend));
    }

    public static void addXp(ServerPlayer p, PlayerData d, int amt) {
        d.xp += amt;
        while (d.xp >= xpNeed(d.level)) {
            d.xp -= xpNeed(d.level);
            d.level++;
            d.sp++;
            d.energy = maxEnergy(d);
            say(p, "LEVEL UP! Lv." + d.level + "  +1 Skill Point (curses grow stronger too)", ChatFormatting.LIGHT_PURPLE);
        }
    }

    // ---------------- events ----------------

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        PlayerData d = new PlayerData();
        d.load(p.getPersistentData().getCompound("jjk"));
        DATA.put(p.getUUID(), d);
        grantRoot(p);
        say(p, "[JJK] Press I for the Jujutsu Hub (fighters, skill tree, missions, shop, Inner World). K = combat mode. G = Reverse Cursed Technique (after Gojo teaches you).", ChatFormatting.LIGHT_PURPLE);
        sendHub(p, d);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            if (p.level() instanceof ServerLevel sl) Spar.end(p, sl);
            get(p).training = false;
            save(p);
        }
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
    public static void onHurt(LivingHurtEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            PlayerData d = get(p);
            if (d.active && d.guardUntil > p.level().getGameTime() && e.getSource().getEntity() != null && !e.isCanceled()) {
                if (blockHit(p, d, e)) return;
            }
            if (d.active && p.level() instanceof ServerLevel hl && p.getHealth() - e.getAmount() < p.getMaxHealth() * 0.3f && hl.getGameTime() > d.lowAt) {
                d.lowAt = hl.getGameTime() + 600;
                yuji(p, d, hl, "I'm... not done yet!", true);
            }
            if (d.training) { d.training = false; bar(p, "Training interrupted"); }
            if (d.active && d.ranks[2] > 0) e.setAmount(e.getAmount() * (1f - 0.04f * d.ranks[2]));
        }
    }

    /** ~20% chance Sukuna takes over when a strong enemy would kill you. */
    @SubscribeEvent
    public static void onDamage(LivingDamageEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        PlayerData d = get(p);
        Entity sparSrc = e.getSource().getEntity();
        if (sparSrc != null && sparSrc.getPersistentData().getInt("jjk_spar") > 0 && p.getHealth() - e.getAmount() <= 2f) {
            e.setCanceled(true);          // a spar is never lethal: you simply lose it
            Spar.lose(p, d, (ServerLevel) p.level());
            return;
        }
        if (d.active && !d.dealPending && p.getHealth() - e.getAmount() <= 0
                && p.level().dimension() != InnerWorld.KEY && p.level().dimension() != Hospital.KEY) {
            ServerLevel dl = (ServerLevel) p.level();
            Entity ks = e.getSource().getEntity();
            boolean strongKiller = ks instanceof LivingEntity kle && (kle.getPersistentData().getInt("jjk_grade") >= 2
                    || kle.getPersistentData().getBoolean("jjk_boss") || kle.getMaxHealth() >= 60);
            boolean bySukuna = ks != null && (ks.getPersistentData().getInt("jjk_var") == 8 || ks.getName().getString().contains("Sukuna"));
            boolean rescue = d.fingers >= 1 && !bySukuna && !sukunaOn(d, dl.getGameTime()) && dl.getGameTime() >= d.lastRescue + 2400 && strongKiller;
            if (!rescue) {
                // You only wake up in Sukuna's world if you carry at least one of his fingers, and never when Sukuna himself killed you.
                if (d.fingers >= 1 && !bySukuna) {
                    e.setCanceled(true);
                    sendToSukuna(p, d, dl);
                }
                return;
            }
        }
        if (!d.active || d.fingers < 1) return;
        ServerLevel l = (ServerLevel) p.level();
        long now = l.getGameTime();
        if (sukunaOn(d, now) || now < d.lastRescue + 2400) return;
        if (p.getHealth() - e.getAmount() > 0) return;
        Entity src = e.getSource().getEntity();
        boolean strong = src instanceof LivingEntity le && (le.getPersistentData().getInt("jjk_grade") >= 2
                || le.getPersistentData().getBoolean("jjk_boss") || le.getMaxHealth() >= 60);
        if (!strong) return;
        if (p.getRandom().nextFloat() >= 0.20f) return;

        // Near-death: Yuji collapses, the camera closes in on his face, and he wakes in Sukuna's world to a deal.
        e.setCanceled(true);
        d.lastRescue = now;
        d.dealPending = true;
        p.setHealth(Math.max(2f, p.getMaxHealth() * 0.3f));
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 220, 4, false, false, false));
        send(p, new Net.ScreenFxMsg(3, 70));
        send(p, new Net.AnimMsg(14));
        schedule(l, 70, () -> {
            if (!p.isAlive() || !d.dealPending) return;
            InnerWorld.enter(p, d, true);
            send(p, new Net.DealMsg());
            say(p, "Sukuna: Kekeke... on your knees already, brat? Want to live? Then let me blend with you.", ChatFormatting.DARK_RED);
        });
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        PlayerData d = get(p);
        ServerLevel lvl = (ServerLevel) p.level();
        long now = lvl.getGameTime();
        if (d.active && d.form > 0) formTick(p, d, lvl, now);
        if (d.active) blendTick(p, d, lvl, now);
        if (d.active && d.shibuya == 2 && p.tickCount % 20 == 0) shibuyaTick(p, d, lvl);
        if (d.active && d.deathPaint == 2 && p.tickCount % 20 == 0) deathPaintTick(p, d, lvl);
        if (d.active && p.tickCount % 10 == 0) {      // Black Flash chain + Zone timer for the HUD
            if (d.bfStreak > 0 && now - d.bfLast > 400) { d.bfStreak = 0; send(p, new Net.FxStateMsg(0, (int) Math.max(0, d.zoneUntil - now))); }
            else if (d.bfStreak > 0 || d.zoneUntil > now || d.zoneUntil > now - 20) send(p, new Net.FxStateMsg(d.bfStreak, (int) Math.max(0, d.zoneUntil - now)));
        }
        if (d.active) {
            boolean inner = lvl.dimension() == InnerWorld.KEY;
            float regen = 0.25f + d.level * 0.01f + d.mastery * 0.005f + d.fingers * 0.03f + d.ctrl * 0.004f;
            if (p.isShiftKeyDown() && p.onGround() && !sukunaOn(d, now)) { // hold Shift: charge cursed energy
                regen *= 5f;   // the translucent aura (AuraLayer, client side) is the visual: no particle core any more
                if (p.tickCount % 20 == 0) bar(p, "Charging cursed energy...  " + (int) d.energy + "/" + (int) maxEnergy(d));
            }
            d.energy = Math.min(maxEnergy(d), d.energy + regen);
            boolean sk = sukunaOn(d, now);
            if (d.sukunaUntil != 0 && !sk) {
                d.sukunaUntil = 0;
                say(p, "Sukuna: Tch. Fine. Take your body back, brat.", ChatFormatting.DARK_RED);
                if (d.heianPending && !inner) {
                    d.heianPending = false;
                    BlockPos bp = lvl.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p.blockPosition().offset(10, 0, 0));
                    Curses.spawnSukuna(lvl, bp, d.level, true, p);
                    send(p, new Net.CutsceneMsg(70, "SUKUNA: HEIAN ERA"));
                    say(p, "Sukuna (Heian Era) has been set loose in the world. Defeat him!", ChatFormatting.DARK_RED);
                }
                if (d.vowEnd != 0) { d.vowEnd = 0; payVowPrice(p, d, lvl); }
                sendHub(p, d);
            }
            if (p.tickCount % 10 == 0) {
                if (!d.training) p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, d.combat ? (d.soul && !sk ? 3 : 2) : 1, false, false, false));
                else {   // training: hold still, push-ups are done with Space / WASD prompts (TrainingClient)
                    p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 10, false, false, false));
                    p.addEffect(new MobEffectInstance(MobEffects.JUMP, 30, 128, false, false, false));
                }
                if (sk) {
                    p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 30, 1, false, false, false));
                    p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 30, 1, false, false, false));
                }
            }
            if (!inner && lvl.dimension() == Level.OVERWORLD && !Spar.inArena(p)) {
                if (p.tickCount % 80 == 0) Curses.trySpawn(p, d, lvl);
                if (p.tickCount % 400 == 0) Ruins.tick(p, d, lvl);
                if (p.tickCount % 40 == 0) Ruins.checkFound(p, d, lvl);
            }
            if (p.tickCount % 20 == 0) { Curses.bossAct(p, lvl); Curses.bearerAct(p, lvl); Bosses.act(p, lvl); }
        }
        if (p.tickCount % 20 == 0) Spar.act(p, d, lvl);
        if (p.tickCount % 100 == 0) School.ensureYuki(p, lvl);
        if (d.active && p.tickCount % 160 == 80) Curses.ambient(p, lvl);
        if (d.megumiPending && p.tickCount % 20 == 5 && !sukunaOn(d, now) && d.vowEnd == 0 && lvl.dimension() == Level.OVERWORLD) {
            List<net.minecraft.world.entity.Mob> mg = lvl.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(10),
                    m -> m.getPersistentData().getBoolean("jjk_npc") && m.getPersistentData().getInt("jjk_var") == 13 && !m.getPersistentData().getBoolean("jjk_spar_hidden"));
            if (!mg.isEmpty()) { d.megumiPending = false; megumiScene(p, d, lvl, mg.get(0)); }
        }
        if (p.tickCount % 10 == 0) {   // multiplayer: everyone sees the Yuji / Sukuna skin
            int mode = (sukunaOn(d, now) || d.character == 2) ? 2 : (d.character == 1 ? 1 : 0);
            if (mode != d.skinSent || (mode != 0 && p.tickCount % 100 == 0)) {
                d.skinSent = mode;
                Net.CH.send(PacketDistributor.ALL.noArg(), new Net.SkinMsg(p.getUUID(), mode));
            }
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
            for (int i = 0; i < 5; i++) {
                double px = dm.x + (rnd.nextDouble() - 0.5) * 22, py = dm.y + 0.5 + rnd.nextDouble() * 5, pz = dm.z + (rnd.nextDouble() - 0.5) * 22;
                l.sendParticles(ModParticles.SLASH.get(), px, py, pz, 1, 0, 0, 0, 0);
            }
            l.sendParticles(ModParticles.RED.get(), dm.x, dm.y + 1, dm.z, 4, 9, 2.5, 9, 0.02);
            l.sendParticles(ModParticles.BLACK.get(), dm.x, dm.y + 2, dm.z, 3, 9, 3, 9, 0.01);
            if (dm.ticks % 10 == 0)
                l.playSound(null, dm.x, dm.y, dm.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.5f, 0.5f + rnd.nextFloat() * 0.3f);
            if (dm.ticks % 8 == 0) {
                AABB box = new AABB(dm.x - 12, dm.y - 6, dm.z - 12, dm.x + 12, dm.y + 8, dm.z + 12);
                for (LivingEntity le : l.getEntitiesOfClass(LivingEntity.class, box,
                        x -> x != owner && x.isAlive() && (x instanceof Enemy || x.getPersistentData().contains("jjk_grade")))) {
                    le.invulnerableTime = 0;
                    le.hurt(l.damageSources().playerAttack(owner), dm.dmg);
                }
            }
        }
    }

    // ---------------- hub / Sukuna ----------------

    public static void select(ServerPlayer p, int ch) {
        PlayerData d = get(p);
        if (ch == 0) {
            d.active = true;
            d.character = 1;
            say(p, "Yuji Itadori selected. Hunt curses, level up, find Sukuna's fingers!", ChatFormatting.LIGHT_PURPLE);
        } else if (ch == 1) {
            say(p, "Sukuna is not a character you can pick. He waits in his own world, and takes over only when HE wants to.", ChatFormatting.DARK_RED);
        }
        sendHub(p, d);
        sendState(p, d, p.level().getGameTime());
    }

    static boolean consumeInventoryFinger(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(ModItems.FINGER.get())) { s.shrink(1); eatFinger(p); return true; }
        }
        return false;
    }

    static void possess(ServerPlayer p, PlayerData d, ServerLevel l, int seconds, String title, boolean cinematic) {
        long now = l.getGameTime();
        d.sukunaUntil = now + 20L * seconds;
        d.sukunaCd = d.sukunaUntil + 3000;
        // Cutscene: the camera pushes in on Yuji's face, Sukuna's markings flicker on and off, the eyes turn red, then Sukuna (CineClient)
        send(p, new Net.ScreenFxMsg(2, TF_TICKS));
        send(p, new Net.AnimMsg(13));
        if (cinematic) {
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(l);
            if (bolt != null) {
                bolt.moveTo(p.getX(), p.getY(), p.getZ());
                bolt.setVisualOnly(true);
                l.addFreshEntity(bolt);
            }
            schedule(l, 56, () -> say(p, "Sukuna: Kekeke... Move aside, brat.", ChatFormatting.DARK_RED));
        }
        schedule(l, TF_TICKS, () -> send(p, new Net.CutsceneMsg(70, title)));
        schedule(l, TF_TICKS + 30, () -> award(p, d, "vessel"));
    }

    public static void eatFinger(ServerPlayer p) {
        PlayerData d = get(p);
        d.active = true;
        if (d.fingers >= 20) { bar(p, "All 20 fingers already consumed."); return; }
        d.fingers++;
        ServerLevel l = (ServerLevel) p.level();
        award(p, d, "first_finger");
        if (d.fingers == 20) award(p, d, "king_of_curses");
        if (d.fingers == 20) {
            d.heianPending = true;
            possess(p, d, l, 180, "HEIAN ERA: RYOMEN SUKUNA", true);
            say(p, "All 20 fingers... the King of Curses is whole again.", ChatFormatting.DARK_RED);
        } else if (d.fingers == 1) {
            send(p, new Net.CutsceneMsg(70, "SUKUNA AWAKENS"));
            say(p, "Something stirs inside you... open the Hub (I), go to the Inner World and right-click Sukuna to talk to him.", ChatFormatting.DARK_RED);
        } else {
            say(p, "Finger " + d.fingers + "/20 consumed. Your power (and Sukuna's favor) grows.", ChatFormatting.DARK_RED);
        }
        if (d.fingers % 5 == 0 && d.fingers < 20) say(p, "Your strikes evolved! (combo tier " + (d.fingers / 5) + ")", ChatFormatting.GOLD);
        if (d.fingers == 2 || d.fingers == 5 || d.fingers == 8) say(p, "Sukuna stirs... his cuts grow sharper (they are his alone).", ChatFormatting.RED);
        if (d.fingers == 10) say(p, "Sukuna can now appear in the world on his own...", ChatFormatting.RED);
        if (p.level().dimension() == InnerWorld.KEY) InnerWorld.build(l, d.fingers);
        save(p);
        sendHub(p, d);
    }

    /** Answer to Sukuna's offer (kind 2 = "Yes, I want to blend", 3 = refuse). */
    static void deal(ServerPlayer p, boolean accept) {
        PlayerData d = get(p);
        if (!d.dealPending) return;
        d.dealPending = false;
        InnerWorld.leave(p, d);
        if (accept) {
            say(p, "You: Yes. I want to blend.", ChatFormatting.LIGHT_PURPLE);
            schedule((ServerLevel) p.level(), 12, () -> {
                ServerLevel lv = (ServerLevel) p.level();
                consumeInventoryFinger(p);
                possess(p, d, lv, 45 + d.fingers * 3, "RYOMEN SUKUNA", true);
                say(p, "Sukuna: Hahaha! Now THIS is a body worth having.", ChatFormatting.DARK_RED);
                sendHub(p, d);
            });
        } else {
            say(p, "You: No. I'll finish this myself.", ChatFormatting.LIGHT_PURPLE);
            say(p, "Sukuna: Tch. Then bleed, brat.", ChatFormatting.DARK_RED);
        }
        sendHub(p, d);
    }

    public static void talk(ServerPlayer p, int kind) {
        if (kind == 2 || kind == 3) { deal(p, kind == 2); return; }
        if (kind >= 5) { npcTalk(p, kind); return; }
        PlayerData d = get(p);
        long now = p.level().getGameTime();
        String line;
        if (d.fingers <= 0 && !d.trapped) {
            line = "...(Only silence. You have not eaten a finger yet.)";
        } else if (kind == 0) {
            line = d.trapped ? "Dead already, brat? The only way out is a Binding Vow with me." : TALK[Math.max(0, Math.min(6, (d.fingers - 1) / 3))];
        } else if (kind == 4 && d.level < VOW_LEVEL && !d.trapped) {
            line = "Kekeke... a Binding Vow with a weakling? Come back at level " + VOW_LEVEL + ", brat. (You are level " + d.level + ".)";
        } else if (sukunaOn(d, now)) {
            line = "I'm already here, brat.";
        } else if (now < d.sukunaCd && !d.trapped) {
            line = "Not yet. Even I need to rest.";
        } else if (kind == 4 && d.trapped) {
            line = "Kekeke... You died, brat. Fine. A Binding Vow: my hands on your body, and I send you back. You pay for it.";
            d.trapped = false; d.returnVow = true; d.megumiPending = true; d.vowEnd = 1;
            bodyHandover(p, d, 45, "BINDING VOW");
        } else if (kind == 4) {
            line = "Kekeke... A binding vow. My hands on your body for a while. When I leave, you pay the price, brat.";
            d.vowEnd = 1;
            bodyHandover(p, d, 45 + Math.min(60, d.fingers * 3), "BINDING VOW");
        } else if (p.getRandom().nextFloat() < d.fingers / 20f) {
            line = "Kekeke... Fine. Let me show you how it's done.";
            bodyHandover(p, d, 25 + Math.min(60, d.fingers * 3), "SUKUNA");
        } else {
            line = "Not enough fingers. Bring me more, and I'll consider it.";
        }
        send(p, new Net.TalkReplyMsg(line));
        say(p, "Sukuna: " + line, ChatFormatting.DARK_RED);
        sendHub(p, d);
    }

    /** Leaves the Inner World first (if we are in it), then Sukuna takes the body. */
    static void bodyHandover(ServerPlayer p, PlayerData d, int seconds, String title) {
        if (p.level().dimension() == InnerWorld.KEY) {
            InnerWorld.leave(p, d);
            schedule((ServerLevel) p.level(), 10, () -> possess(p, d, (ServerLevel) p.level(), seconds, title, false));
        } else {
            possess(p, d, (ServerLevel) p.level(), seconds, title, false);
        }
    }

    static void cleanse(ServerPlayer p) {
        p.removeEffect(MobEffects.WEAKNESS); p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN); p.removeEffect(MobEffects.POISON);
        p.removeEffect(MobEffects.WITHER); p.removeEffect(MobEffects.CONFUSION); p.removeEffect(MobEffects.BLINDNESS);
        p.removeEffect(MobEffects.HUNGER); p.removeEffect(MobEffects.DIG_SLOWDOWN);
    }

    static boolean npcNear(ServerPlayer p, int var, double r) {
        return !p.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(r),
                m -> m.getPersistentData().getBoolean("jjk_npc") && m.getPersistentData().getInt("jjk_var") == var).isEmpty();
    }

    /** The price of a Binding Vow: Yuji wakes up in the big Jujutsu Tech Hospital, with Shoko beside him. */
    /** Sukuna has left: the vow is sealed. It awakens Soul Strikes and points to the Choso mission. */
    static void completeVow(ServerPlayer p, PlayerData d) {
        if (d.returnVow) {            // the vow that sends you back from Sukuna's world: it does not count for the mission
            d.returnVow = false;
            say(p, "Sukuna: Kekeke... go on, brat. Don't die again.", ChatFormatting.DARK_RED);
            sendHub(p, d);
            return;
        }
        d.vows++;
        award(p, d, "binding_vow");
        if (d.chosoDone == 0)
            say(p, "Sukuna: Kekeke... Yaga keeps a list. Cut down that Choso with three Dismantles, and your blood will answer you.", ChatFormatting.DARK_RED);
        sendHub(p, d);
    }

    static void payVowPrice(ServerPlayer p, PlayerData d, ServerLevel lvl) {
        completeVow(p, d);
        d.energy = 0f;
        say(p, "Binding Vow price paid: your body gives out...", ChatFormatting.DARK_RED);
        p.setHealth(Math.max(2f, p.getMaxHealth() * 0.15f));
        p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 600, 1, false, true, true));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 400, 1, false, true, true));
        send(p, new Net.ScreenFxMsg(3, 50));
        schedule(lvl, 50, () -> {
            if (!p.isAlive()) return;
            if (!Hospital.enter(p, d)) { say(p, "Find Shoko (or learn the Reverse Cursed Technique from Gojo) to heal this.", ChatFormatting.GRAY); return; }
            ServerLevel h = (ServerLevel) p.level();
            send(p, new Net.CutsceneMsg(60, "JUJUTSU TECH HOSPITAL"));
            say(p, "You wake up in a hospital bed. Shoko is standing beside you.", ChatFormatting.GRAY);
            schedule(h, 90, () -> {
                if (!p.isAlive()) return;
                p.setHealth(p.getMaxHealth());
                cleanse(p);
                Fx.dustRing(h, p.position().add(0, 0.2, 0), Fx.GREEN, 1.4f, 24, 0.8);
                Fx.dust(h, p.position().add(0, 1, 0), Fx.GREEN, 1.2f, 20, 0.5, 0.05);
                say(p, "Shoko: You made a deal with him again, didn't you? Hold still, I'll fix you up.", ChatFormatting.WHITE);
            });
            schedule(h, 260, () -> {
                if (!p.isAlive() || p.level().dimension() != Hospital.KEY) return;
                Hospital.leave(p, d);
                say(p, "Shoko: Go on. And try not to come back here so soon.", ChatFormatting.WHITE);
            });
        });
    }

    static final String[] NPC_NAME = {"Ryomen Sukuna", "Satoru Gojo", "Shoko Ieiri", "Masamichi Yaga", "Kento Nanami",
            "Megumi Fushiguro", "Nobara Kugisaki", "Maki Zenin", "Yuki Tsukumo"};
    static final ChatFormatting[] NPC_COL = {ChatFormatting.DARK_RED, ChatFormatting.AQUA, ChatFormatting.WHITE, ChatFormatting.GRAY,
            ChatFormatting.YELLOW, ChatFormatting.BLUE, ChatFormatting.GOLD, ChatFormatting.GREEN, ChatFormatting.LIGHT_PURPLE};

    /** entity variant of a dialog NPC (Yuki has variant 21, the school NPCs 8 + id) */
    static int npcVar(int npc) { return npc == 8 ? 21 : 8 + npc; }

    /** which NPC (dialog id 1..7) a dialog button belongs to */
    static int kindNpc(int kind) {
        return switch (kind) {
            case 5, 6, 8, 30 -> 1;
            case 7, 9 -> 2;
            case 10, 20, 21, 22, 23, 24 -> 3;
            case 11, 12, 31 -> 4;
            case 13, 14, 32 -> 5;
            case 15, 16, 17, 33 -> 6;
            case 35, 36 -> 8;
            default -> 7; // 18, 19, 34
        };
    }

    static void npcTalk(ServerPlayer p, int kind) {
        PlayerData d = get(p);
        ServerLevel l = (ServerLevel) p.level();
        int npc = kindNpc(kind);
        if (!npcNear(p, npcVar(npc), 14)) return;
        String line;
        switch (kind) {
            case 8 -> {
                if (d.level >= 20 && d.shibuya == 0 && l.dimension() == Level.OVERWORLD) {
                    d.shibuya = 1;
                    line = "Itadori... something is off. Curses are gathering in Shibuya, and I do not like how it smells. Talk to me again if you want to come.";
                } else if (d.shibuya == 1 && l.dimension() == Level.OVERWORLD) {
                    d.shibuya = 2; d.shWave = 0;
                    send(p, new Net.CutsceneMsg(100, "SHIBUYA INCIDENT"));
                    say(p, "OCTOBER 31ST, SHIBUYA. A veil has dropped over the district. Gojo: \"I will see you on the other side, Itadori.\"", ChatFormatting.DARK_PURPLE);
                    line = "Stay alive. That is an order.";
                } else line = d.rct ? "Yo, Itadori! You're getting strong. Keep it up!" : "Yo, Itadori! Hunt some curses and come back, I have a trick to show you.";
            }
            case 5 -> {
                if (d.rct) line = "You already know the Reverse Cursed Technique. Press G to heal.";
                else if (d.level < 5) line = "Hmm, not yet. Reach level 5 first. Bring me some exorcised curses.";
                else {
                    d.rct = true;
                    award(p, d, "rct");
                    line = "Alright! Take your cursed energy, flip it positive... like that! That's RCT. Press G anytime.";
                    send(p, new Net.CutsceneMsg(70, "REVERSE CURSED TECHNIQUE"));
                    say(p, "You learned the Reverse Cursed Technique!  G = heal", ChatFormatting.AQUA);
                }
            }
            case 6 -> {
                if (d.gojoMission == 2) line = "You already cleared that nest. Good job, Itadori!";
                else {
                    RuinData.Ruin r = Ruins.nearest(l, p.blockPosition());
                    if (r == null) r = Ruins.generate(p, d, l, true);
                    if (d.gojoMission == 0) d.gojoMission = 1;
                    if (r == null) line = "I can't sense the nest right now... explore a little and ask me again.";
                    else line = "A Special Grade Finger Bearer is holed up in a cursed Jujutsu High building at x=" + r.pos.getX() + " z=" + r.pos.getZ()
                            + ". Defeat him and bring back the finger!";
                }
            }
            case 9 -> line = "Don't push yourself, kid. If you make another deal with him, I'll be the one stitching you up.";
            case 7 -> {
                p.setHealth(p.getMaxHealth());
                cleanse(p);
                p.getFoodData().setFoodLevel(20);
                Fx.dustRing(l, p.position().add(0, 0.2, 0), Fx.GREEN, 1.4f, 24, 0.8);
                Fx.dust(l, p.position().add(0, 1, 0), Fx.GREEN, 1.2f, 16, 0.5, 0.05);
                line = "Sit down. ...There. All patched up. Try not to make deals with Sukuna.";
            }
            case 10 -> {
                if (d.chosoDone >= 1 && d.level >= 30 && d.deathPaint == 0 && l.dimension() == Level.OVERWORLD) {
                    d.deathPaint = 1;
                    send(p, new Net.CutsceneMsg(60, "THE DEATH PAINTINGS"));
                    sendHub(p, d);
                    line = "Itadori... three of the Cursed Womb brothers survived. Eso and Kechizu are coming for you, and Choso stands with them. Talk to me again when you are ready.";
                } else if (d.deathPaint == 1 && l.dimension() == Level.OVERWORLD) {
                    d.deathPaint = 2; d.dpWave = 0;
                    send(p, new Net.CutsceneMsg(100, "DEATH PAINTING ARC"));
                    say(p, "The sky darkens. The brothers of the Cursed Womb have found you.", ChatFormatting.DARK_GREEN);
                    line = "Do not die. I mean it.";
                } else {
                int done = Integer.bitCount(d.bossDone);
                line = "I handle the missions. Five dangerous sorcerers and curse users are on my list (Choso only after a Binding Vow with Sukuna). You have beaten " + Integer.bitCount(d.bossDone & 31) + " of 5.";
                }
            }
            case 20, 21, 22, 23, 24 -> {
                int w = kind - 20;
                if (p.level().dimension() != Level.OVERWORLD) line = "Take this outside, not here.";
                else if (w == 4 && d.vows < 1) line = "Choso? That curse user is not for you yet. Make a Binding Vow with Sukuna first (Lv." + VOW_LEVEL + ").";
                else if (d.level < Bosses.LEVEL[w]) line = Bosses.NAME[w] + " is too strong for you. Come back at level " + Bosses.LEVEL[w] + ".";
                else if (Bosses.fighterNear(p)) line = "Finish the fight you already started first.";
                else {
                    Bosses.spawn(p, l, w);
                    line = w == 4 ? "Mission accepted: cut down Choso with THREE Dismantles (R). Sukuna's vow demands it. He is right ahead of you!"
                            : "Mission accepted: defeat " + Bosses.NAME[w] + ". He is right ahead of you. Be careful!";
                }
            }
            case 11 -> line = "I work to a schedule. Overtime is a disgrace to the profession.";
            case 12 -> {
                if (d.cp >= 200) { d.cp -= 200; d.sp++; line = "Overtime pay approved. One Skill Point. Don't make it a habit."; }
                else line = "Overtime costs 200 CP. You don't have it.";
            }
            case 13 -> line = "Don't underestimate curses just because they look weak. Keep your guard up.";
            case 14 -> {
                if (d.cp >= 40) {
                    d.cp -= 40;
                    p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 2400, 1, false, true, true));
                    Fx.dustRing(l, p.position().add(0, 0.2, 0), Fx.BLUE, 1.4f, 20, 0.9);
                    line = "My shikigami will guard you. (Resistance for 2 minutes, 40 CP)";
                } else line = "A shikigami costs 40 CP.";
            }
            case 15 -> line = "Hey, Itadori. Fight smart, don't just run in. ...And don't get killed before I beat you in a spar!";
            case 16, 17 -> {
                int arg = kind == 16 ? 2 : 0;
                int before = d.cp;
                menu(p, 3, arg);
                line = d.cp < before ? "Here you go. Don't break it." : "You can't afford that.";
            }
            case 30, 31, 32, 33, 34, 35 -> line = Spar.start(p, d, l, npc);
            case 36 -> line = d.soul ? "You already feel it, kid: the soul. Use it. Hit what is inside, not what is outside."
                    : "The soul? I don't explain it, I beat it into you. Fight me. Win " + Math.max(0, 3 - d.yukiWins) + " more time(s) and you'll feel it.";
            case 18 -> line = "Strength comes from training, not from curses. Want me to train you?";
            default -> { // 19: training
                if (d.cp >= 60) {
                    d.cp -= 60;
                    p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 3600, 1, false, true, true));
                    Fx.dustRing(l, p.position().add(0, 0.2, 0), Fx.GREEN, 1.4f, 20, 0.9);
                    line = "Again! Again! ...Good. (Strength for 3 minutes, 60 CP)";
                } else line = "Training costs 60 CP.";
            }
        }
        send(p, new Net.TalkReplyMsg(line));
        say(p, NPC_NAME[npc] + ": " + line, NPC_COL[npc]);
        sendHub(p, d);
    }

    /** Right-click on an NPC: camera locks on them and the dialog opens. */
    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract e) {
        if (e.getLevel().isClientSide() || e.getHand() != InteractionHand.MAIN_HAND) return;
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        Entity t = e.getTarget();
        CompoundTag tag = t.getPersistentData();
        if (!tag.getBoolean("jjk_npc")) return;
        e.setCanceled(true);
        if (tag.getBoolean("jjk_spar_hidden")) return;
        int var = tag.getInt("jjk_var");
        int npc = var >= 8 && var <= 15 ? var - 8 : (var == 21 ? 8 : -1);
        if (npc < 0) return;
        PlayerData d = get(p);
        // step back so the NPC fills the frame, and face them
        Vec3 away = flat(p.position().subtract(t.position()));
        if (away.lengthSqr() < 1e-4) away = new Vec3(0, 0, 1);
        Vec3 spot = t.position().add(away.scale(3.4));
        float yaw = (float) (Math.atan2(t.getZ() - spot.z, t.getX() - spot.x) * 180.0 / Math.PI) - 90f;
        BlockPos at = new BlockPos((int) Math.floor(spot.x), (int) Math.floor(p.getY() + 0.5), (int) Math.floor(spot.z));
        if (p.level().getBlockState(at).isAir() && p.level().getBlockState(at.above()).isAir())
            p.teleportTo((ServerLevel) p.level(), spot.x, p.getY(), spot.z, yaw, 0f);
        String line;
        if (npc == 0) line = d.fingers <= 0 ? "...Hm? You haven't even swallowed a finger, brat. What do you want?" : "Kekeke... Back again, brat? Speak.";
        else if (npc == 1) line = "Yo, Itadori! What's up?";
        else if (npc == 2) line = "Oh, it's you. You look terrible. What do you need?";
        else if (npc == 3) line = "Itadori. The missions board is me. Who do you want to fight?";
        else if (npc == 4) line = "Itadori. State your business. I clock out at five.";
        else if (npc == 5) line = "...Itadori. What is it?";
        else if (npc == 6) line = "Hey! Need weapons, or just here to stare?";
        else if (npc == 8) line = "Hm. You again, kid? Want to know about the soul? Then fight me.";
        else line = "Itadori. Ready to train?";
        send(p, new Net.DialogMsg(npc, t.getId(), line));
    }

    static void give(ServerPlayer p, ItemStack s) {
        if (!p.getInventory().add(s)) p.drop(s, false);
    }

    public static void menu(ServerPlayer p, int action, int arg) {
        PlayerData d = get(p);
        ServerLevel l = (ServerLevel) p.level();
        if (action == 1) { // skill upgrade
            if (arg >= 0 && arg < 5 && d.ranks[arg] < Skills.MAX[arg]) {
                int par = Skills.PARENT[arg];
                if (par >= 0 && d.ranks[par] < 1) bar(p, "Unlock " + Skills.NAME[par] + " first");
                else if (d.sp < 1) bar(p, "No skill points");
                else { d.sp--; d.ranks[arg]++; bar(p, Skills.NAME[arg] + " -> rank " + d.ranks[arg]); }
            }
        } else if (action == 2) { // claim mission
            if (arg >= 0 && arg < Missions.NAME.length && (d.claimed & (1 << arg)) == 0) {
                int[] prog = prog(d);
                if (prog[arg] >= Missions.TARGET[arg]) {
                    d.claimed |= (1 << arg);
                    d.sp += Missions.SP[arg];
                    d.cp += Missions.CP[arg];
                    say(p, "Mission complete: " + Missions.NAME[arg] + "  (+" + Missions.SP[arg] + " SP, +" + Missions.CP[arg] + " CP)", ChatFormatting.GOLD);
                }
            }
        } else if (action == 3) { // shop
            if (arg >= 0 && arg < 8) {
                int price = Missions.SHOP_PRICE[arg];
                if (d.cp < price) { bar(p, "Not enough Cursed Points"); }
                else {
                    boolean ok = true;
                    switch (arg) {
                        case 0 -> give(p, new ItemStack(Items.GOLDEN_APPLE, 2));
                        case 1 -> give(p, new ItemStack(Items.COOKED_BEEF, 16));
                        case 2 -> give(p, new ItemStack(Items.IRON_SWORD));
                        case 3 -> give(p, new ItemStack(Items.DIAMOND_SWORD));
                        case 4 -> give(p, new ItemStack(Items.DIAMOND_CHESTPLATE));
                        case 5 -> d.energy = maxEnergy(d);
                        case 6 -> d.sp++;
                        default -> {
                            RuinData.Ruin r = Ruins.nearest(l, p.blockPosition());
                            if (r == null) { bar(p, "No cursed Jujutsu High known yet - explore the overworld"); ok = false; }
                            else say(p, "Nearest cursed Jujutsu High: x=" + r.pos.getX() + " z=" + r.pos.getZ()
                                    + "  (" + (int) Math.sqrt(r.pos.distSqr(p.blockPosition())) + " blocks away)", ChatFormatting.DARK_PURPLE);
                        }
                    }
                    if (ok) { d.cp -= price; bar(p, "Bought " + Missions.SHOP_NAME[arg]); }
                }
            }
        } else if (action == 4) {
            if (d.fingers < 1) bar(p, "Eat a Sukuna Finger first");
            else if (d.trapped) bar(p, "You are already in Sukuna's world.");
            else InnerWorld.enter(p, d);
        } else if (action == 5) {
            if (d.trapped) bar(p, "You cannot leave. Talk to Sukuna and make a Binding Vow.");
            else InnerWorld.leave(p, d);
        }
        sendHub(p, d);
        sendState(p, d, l.getGameTime());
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

    static void dmg(ServerLevel l, ServerPlayer p, LivingEntity t, float d) {
        t.invulnerableTime = 0;
        t.hurt(l.damageSources().playerAttack(p), d);
    }

    static Vec3 flat(Vec3 v) {
        Vec3 h = new Vec3(v.x, 0, v.z);
        return h.lengthSqr() > 1e-4 ? h.normalize() : new Vec3(0, 0, 0);
    }

    static Vec3 mid(Entity e) { return e.position().add(0, e.getBbHeight() * 0.55, 0); }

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
        if (id == 22) { rct(p, d, lvl, now); return; }
        if (id >= 23 && id <= 25) { Training.handle(p, d, lvl, now, id); return; }
        if (id == 26) { flickerDash(p, d, lvl, now); return; }
        if (id == 27) { cursedBurst(p, d, lvl, now); return; }
        if (id == 28) { cursedNuke(p, d, lvl, now); return; }
        if (id == 29) { guard(p, d, lvl, now); return; }
        if (id == 30) { transform(p, d, lvl, now); return; }
        if (id < 0 || id >= ClientState.NA) return;

        boolean sk = sukunaOn(d, now) || d.character == 2;
        if (id >= 4 && id <= 7 && !sk) return;   // Dismantle / Cleave / Fuga / Domain belong to Sukuna only: Yuji cannot use or even see them
        if ((id == 8 || id == 9) && !d.soul) { bar(p, "Soul skills: train with Yuki Tsukumo (win 3 spars against her)"); return; }
        if ((id == 10 || id == 11) && !d.blood) { bar(p, "Blood skills: cut down Choso with 3 Dismantles (Yaga's list, after a Binding Vow)"); return; }

        float m = mult(d, now);
        int window = 10 + 2 * d.ranks[3] + (d.zoneUntil > now ? 6 : 0);   // the Black Flash timing window after the grab
        boolean follow = id == 1 && now - d.dfTime >= 5 && now - d.dfTime <= window;
        boolean rushFollow = id == 0 && !sk && d.rbEnd > now;      // Z again right after Road Breaker = the launch-and-slam RUSH
        if (!follow && !rushFollow && now < d.cd[id]) return;
        boolean zoneNow = zoneOn(d, now) && !sk;
        float cost = zoneNow && id == 1 ? 0f : (follow ? 30f : (rushFollow ? 20f : COST[id]));
        if (d.energy < cost) { bar(p, "Not enough cursed energy!"); return; }

        boolean ok = switch (id) {
            case 0 -> sk ? sukunaFlurry(p, lvl, m) : (rushFollow ? ((d.rbEnd = 0) == 0 && rushCombo(p, lvl, m, false)) : roadBreaker(p, d, lvl, now, m));
            case 1 -> sk ? (follow ? crossCleave(p, lvl, m) : palmStrike(p, d, lvl, now, m))
                         : (follow ? blackFlash(p, d, lvl, m) : divergentFist(p, d, lvl, now, m));
            case 2 -> sk ? sweepKick(p, lvl, m) : manjiKick(p, lvl, m);
            case 3 -> focus(p, d, lvl);
            case 4 -> dismantle(p, lvl, m);
            case 5 -> cleave(p, lvl, m);
            case 6 -> fuga(p, lvl, m);
            case 7 -> domain(p, lvl, m);
            case 8 -> soulStrike(p, lvl, m);
            case 9 -> soulSense(p, lvl);
            case 10 -> piercingBlood(p, lvl, m);
            default -> bloodHold(p, lvl, m);
        };
        if (!ok) return;
        d.energy -= cost;
        int cdv = (int) (ClientState.CD_MAX[id] * Math.max(0.4f, 1f - d.level * 0.01f - d.ranks[4] * 0.04f));
        d.cd[id] = now + (zoneNow && id == 1 ? 6 : (follow ? 60 : cdv));
        sendState(p, d, now);
    }

    /** Z for Yuji: ROAD BREAKER. He charges straight at the target and drives it backwards down the road with a string of hits, every hit a
     *  hard shove; the ground cracks along the path. No Black Flash in it. Press Z again within 4 seconds for RUSH (launch and slam). */
    static boolean roadBreaker(ServerPlayer p, PlayerData d, ServerLevel l, long now, float m) {
        final LivingEntity t = findTarget(p, 9);
        if (t == null) { bar(p, "No target in range"); return false; }
        d.rbEnd = now + 100;
        send(p, new Net.CutsceneMsg(14, "ROAD BREAKER"));
        bar(p, "ROAD BREAKER!   (Z again: RUSH)");
        yuji(p, d, l, "Get out of my way!", true);
        send(p, new Net.AnimMsg(3));
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1f, 1.3f);
        for (int i = 0; i < 5; i++) schedule(l, i, () -> {          // the charge
            if (!p.isAlive() || !t.isAlive()) return;
            Vec3 to = t.position().subtract(p.position());
            Vec3 h = flat(to);
            if (Math.sqrt(to.x * to.x + to.z * to.z) > 1.7) {
                p.setDeltaMovement(h.x * 1.6, 0.05, h.z * 1.6); p.hurtMarked = true;
                Fx.trail(l, p.position().add(0, 1, 0), h, 2.5, Fx.CYAN);
                Fx.dust(l, p.position().add(0, 1, 0), Fx.BLUE, 1.4f, 6, 0.3, 0.02);
            }
        });
        for (int k = 0; k < 5; k++) {                                // five hits, each one shoving him back further
            final int kk = k;
            schedule(l, 5 + 3 * k, () -> {
                if (!p.isAlive() || !t.isAlive()) return;
                boolean last = kk == 4;
                Vec3 h = flat(t.position().subtract(p.position()));
                dmg(l, p, t, (last ? 6.5f : 3.0f) * m);
                double push = last ? 1.9 : 0.85;
                t.setDeltaMovement(h.x * push, last ? 0.3 : 0.1, h.z * push); t.hurtMarked = true;
                if (!last) { p.setDeltaMovement(h.x * 0.9, 0.05, h.z * 0.9); p.hurtMarked = true; }   // he keeps pace, pushing him down the road
                send(p, new Net.AnimMsg(3));
                Fx.fist(l, p, kk % 2 == 0, false, last ? 4 : 3); Fx.fist(l, p, kk % 2 != 0, false, 2);
                Fx.hit(l, mid(t), last, false);
                Fx.shockwave(l, mid(t), last ? Fx.WHITE : Fx.CYAN, last ? 3.5 : 1.6);
                crack(l, p.position(), h, last ? 9 : 4);
                l.playSound(null, t.getX(), t.getY(), t.getZ(), last ? SoundEvents.GENERIC_EXPLODE : SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, last ? 0.9f : 1f, last ? 1.3f : 0.9f + 0.08f * kk);
            });
        }
        return true;
    }

    /** the road breaks: cracked-ground particles along a line */
    static void crack(ServerLevel l, Vec3 from, Vec3 dir, double len) {
        net.minecraft.world.level.block.state.BlockState bs = l.getBlockState(BlockPos.containing(from).below());
        if (bs.isAir()) bs = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        for (double s = 0.5; s <= len; s += 0.8) {
            Vec3 pt = from.add(dir.scale(s));
            l.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, bs), pt.x, pt.y + 0.15, pt.z, 6, 0.35, 0.05, 0.35, 0.12);
        }
    }

    /** Z, second press (Yuji): RUSH. Blink in, hit, uppercut, appear above with both hands raised and slam down. */
    static boolean strikeRush(ServerPlayer p, ServerLevel l, float m) { return rushCombo(p, l, m, false); }

    static boolean rushCombo(ServerPlayer p, ServerLevel l, float m, boolean mono) {
        final LivingEntity t = findTarget(p, 8);
        if (t == null) { bar(p, "No target in range"); return false; }
        send(p, new Net.CutsceneMsg(12, mono ? "FLURRY" : "RUSH"));
        final float[] c1 = mono ? Fx.WHITE : Fx.CYAN, c2 = mono ? Fx.BLACK : Fx.BLUE;
        bar(p, mono ? "FLURRY OF CUTS..." : "RUSH!");
        if (!mono) yuji(p, get(p), l, "ORAORAORAORA!", true);
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1f, 1.5f);
        send(p, new Net.AnimMsg(mono ? 15 : 3));
        // 1) the dash: six ticks of closing in with after-images
        for (int i = 0; i < 6; i++) schedule(l, i, () -> {
            if (!p.isAlive() || !t.isAlive()) return;
            Vec3 to = t.position().subtract(p.position());
            Vec3 h = flat(to);
            if (Math.sqrt(to.x * to.x + to.z * to.z) > 1.9) {
                p.setDeltaMovement(h.x * 1.5, 0.05, h.z * 1.5); p.hurtMarked = true;
                Fx.trail(l, p.position().add(0, 1, 0), h, 2.5, c1);
                Fx.dust(l, p.position().add(0, 1, 0), c2, 1.4f, 6, 0.3, 0.02);
            }
        });
        // 2) hold him and hit: four quick hits, each with a small shove back
        for (int k = 0; k < 4; k++) {
            final int kk = k;
            schedule(l, 6 + 3 * k, () -> {
                if (!p.isAlive() || !t.isAlive()) return;
                Vec3 h = flat(t.position().subtract(p.position()));
                t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 6, 9, false, false, false));
                dmg(l, p, t, 2.6f * m);
                t.setDeltaMovement(h.x * 0.18, 0.02, h.z * 0.18); t.hurtMarked = true;
                send(p, new Net.AnimMsg(mono ? (kk % 2 == 0 ? 15 : 16) : 3));
                Fx.fist(l, p, kk % 2 == 0, mono, 3); Fx.fist(l, p, kk % 2 != 0, mono, 2);
                Fx.hit(l, mid(t), false, mono);
                if (mono) Fx.slashLine(l, p.getEyePosition().add(0, -0.3, 0), mid(t).subtract(p.getEyePosition()).normalize(), 3, true);
                l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 0.9f, 1.0f + 0.12f * kk);
            });
        }
        // 3) the launch
        schedule(l, 18, () -> {
            if (!p.isAlive() || !t.isAlive()) return;
            send(p, new Net.AnimMsg(mono ? 17 : 11));
            dmg(l, p, t, 5f * m);
            t.setDeltaMovement(0, 1.0, 0); t.hurtMarked = true;
            p.setDeltaMovement(0, 0.9, 0); p.hurtMarked = true;
            Fx.column(l, t.position(), c1, 4.0, 18);
            Fx.shockwave(l, t.position().add(0, 0.2, 0), c1, 2.5);
            Fx.hit(l, mid(t), true, mono);
            l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.2f, 0.8f);
        });
        // 4) he is suddenly ABOVE the target, both hands raised
        schedule(l, 25, () -> {
            if (!p.isAlive() || !t.isAlive()) return;
            Vec3 above = t.position().add(0, 2.2, 0);
            if (!l.getBlockState(BlockPos.containing(above)).isAir() || !l.getBlockState(BlockPos.containing(above).above()).isAir()) above = p.position();
            Fx.dust(l, p.position().add(0, 1, 0), c2, 1.8f, 14, 0.4, 0.05);              // he vanishes...
            p.teleportTo(l, above.x, above.y, above.z, p.getYRot(), 28f);
            p.setDeltaMovement(0, 0, 0); p.hurtMarked = true;
            p.setNoGravity(true); t.setNoGravity(true);
            t.setDeltaMovement(0, 0, 0); t.hurtMarked = true;
            Fx.dust(l, above.add(0, 1, 0), c2, 1.8f, 14, 0.4, 0.05);                      // ...and appears
            Fx.dustRing(l, above, c1, 1.6f, 24, 1.2);
            Fx.column(l, above.add(0, -1, 0), c1, 3.0, 12);
            send(p, new Net.AnimMsg(25));
            l.playSound(null, above.x, above.y, above.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.2f, 1.6f);
        });
        // 5) the slam
        schedule(l, 33, () -> {
            p.setNoGravity(false); t.setNoGravity(false);
            if (!p.isAlive() || !t.isAlive()) return;
            dmg(l, p, t, 10f * m);
            if (!mono) yuji(p, get(p), l, "DOWN!!", true);
            t.setDeltaMovement(0, -2.2, 0); t.hurtMarked = true;
            p.setDeltaMovement(0, -1.6, 0); p.hurtMarked = true;
            Fx.slashX(l, mid(t), mono);
            Fx.hit(l, mid(t), true, mono);
            l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.5f, 0.6f);
        });
        schedule(l, 37, () -> {
            p.setNoGravity(false); t.setNoGravity(false);
            Vec3 g = t.position();
            Fx.shockwave(l, g.add(0, 0.2, 0), c1, 5.0);
            Fx.shockwave(l, g.add(0, 0.2, 0), c2, 3.2);
            Fx.dustRing(l, g.add(0, 0.2, 0), c1, 1.8f, 40, 3.0);
            l.sendParticles(ParticleTypes.EXPLOSION, g.x, g.y + 0.5, g.z, 3, 0.5, 0.2, 0.5, 0);
            net.minecraft.world.level.block.state.BlockState bs = l.getBlockState(BlockPos.containing(g).below());
            if (bs.isAir()) bs = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
            l.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, bs), g.x, g.y + 0.3, g.z, 70, 1.4, 0.2, 1.4, 0.25);
            if (p.isAlive()) aoe(l, p, g, 4.0, 4f * m, t);
            l.playSound(null, g.x, g.y, g.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.3f, 0.8f);
            p.fallDistance = 0; t.fallDistance = 0;
        });
        schedule(l, 42, () -> { p.setNoGravity(false); t.setNoGravity(false); p.fallDistance = 0; });   // safety: never leave anyone floating
        return true;
    }

    static void rushHit(ServerPlayer p, LivingEntity t, ServerLevel l, float d) {
        if (!t.isAlive() || !p.isAlive()) return;
        Fx.fist(l, p, true, false, 3); Fx.fist(l, p, false, false, 3);
        Vec3 diff = t.position().subtract(p.position());
        Vec3 h = flat(diff);
        double dist = Math.sqrt(diff.x * diff.x + diff.z * diff.z);
        if (dist > 2.0) { p.setDeltaMovement(h.x * 0.8, 0.05, h.z * 0.8); p.hurtMarked = true; }
                if (dist <= 4.5) {
            dmg(l, p, t, d);
            t.setDeltaMovement(0, Math.max(0, t.getDeltaMovement().y), 0);
            t.hurtMarked = true;
            Fx.hit(l, mid(t), false);
            l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 0.8f, 1.2f);
        }
    }

    static void rushKick(ServerPlayer p, LivingEntity t, ServerLevel l, float d) {
        if (!t.isAlive() || !p.isAlive()) return;
        Vec3 dir = flat(t.position().subtract(p.position()));
        dmg(l, p, t, d);
        t.setDeltaMovement(dir.x * 1.2, 0.35, dir.z * 1.2);
        t.hurtMarked = true;
        p.setDeltaMovement(dir.x * 0.5, 0.15, dir.z * 0.5);
        p.hurtMarked = true;
        Fx.hit(l, mid(t), true);
        l.sendParticles(ParticleTypes.EXPLOSION, t.getX(), t.getY() + 1, t.getZ(), 2, 0.2, 0.2, 0.2, 0);
        l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.3f, 0.7f);
        send(p, new Net.AnimMsg(2));
        bar(p, "FLYING KICK!");
    }

    static boolean zoneOn(PlayerData d, long now) { return d.zoneUntil > now; }

    /** the anime wind-up: cursed energy gathers on the hand for `ticks` ticks (the arm is drawn back with the other hand on it) */
    static void charge(ServerLevel l, ServerPlayer p, int ticks, boolean right, boolean mono, int power) {
        for (int i = 0; i < ticks; i++) {
            final int k = i;
            schedule(l, i, () -> {
                if (!p.isAlive()) return;
                Fx.fist(l, p, right, mono, Math.min(4, power + k * 2 / Math.max(1, ticks)));
                Fx.fist(l, p, !right, mono, 1);
                if (k == ticks - 1) l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.8f, mono ? 0.7f : 1.7f);
            });
        }
    }

    /** X, first press: GRAB & TEAR. Yuji blinks in, seizes the target, tears it apart with a flurry of cuts (black core, white edge)... and a
     *  flash of red marks the exact instant to press X again: hit it right on time and the tear turns into a BLACK FLASH. */
    static boolean divergentFist(ServerPlayer p, PlayerData d, ServerLevel l, long now, float m) {
        LivingEntity t = findTarget(p, 7.0);
        if (t == null) { bar(p, "No target in range"); return false; }
        d.dfTime = now + 2;
        send(p, new Net.AnimMsg(3));
        send(p, new Net.CutsceneMsg(10, "GRAB & TEAR"));
        yuji(p, d, l, "Gotcha!", true);
        bar(p, "GRAB & TEAR...  press X again at the red flash for BLACK FLASH");
        for (int i = 0; i < 3; i++) schedule(l, i, () -> {          // blink in
            if (!p.isAlive() || !t.isAlive()) return;
            Vec3 to = t.position().subtract(p.position());
            Vec3 h = flat(to);
            if (Math.sqrt(to.x * to.x + to.z * to.z) > 1.8) {
                p.setDeltaMovement(h.x * 1.7, 0.05, h.z * 1.7); p.hurtMarked = true;
                Fx.trail(l, p.position().add(0, 1, 0), h, 2.5, Fx.CYAN);
            }
        });
        schedule(l, 3, () -> {                                      // the grab: it cannot move
            if (!p.isAlive() || !t.isAlive()) return;
            t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 22, 9, false, false, false));
            Fx.fist(l, p, true, false, 4); Fx.fist(l, p, false, false, 4);
            Fx.dustRing(l, mid(t), Fx.CYAN, 1.4f, 20, 0.7);
            l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.6f, 1.7f);
        });
        for (int k = 0; k < 3; k++) {                               // the tear: three ripping cuts, each tearing a line through the body
            final int kk = k;
            schedule(l, 4 + 2 * k, () -> {
                if (!p.isAlive() || !t.isAlive()) return;
                dmg(l, p, t, 2.6f * m);
                Vec3 c = mid(t);
                Fx.slashX(l, c, true);
                Fx.slashLine(l, c.add(-1.4, 0.8 - kk * 0.8, 0), new Vec3(1, -0.2 + kk * 0.2, 0.3 * (kk - 1)), 3.0, true);
                Fx.fist(l, p, kk % 2 == 0, false, 4);
                Fx.hit(l, c, false);
                send(p, new Net.AnimMsg(kk % 2 == 0 ? 1 : 8));
            });
        }
        schedule(l, 8, () -> {                                      // THE MOMENT: a red flash on the target
            if (!p.isAlive() || !t.isAlive()) return;
            Vec3 c = mid(t);
            Fx.dustRing(l, c, Fx.RED, 2.0f, 24, 0.9);
            Fx.dust(l, c, Fx.RED, 2.4f, 12, 0.2, 0.01);
            l.sendParticles(ParticleTypes.FLASH, c.x, c.y, c.z, 1, 0, 0, 0, 0);
            l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1.2f, 1.9f);
            bar(p, "NOW!  X");
        });
        return true;
    }

    /** X, second press: BLACK FLASH. Hit-stop, a 0.01s distortion of space, black-red lightning. Chain them and you enter THE ZONE. */
    static boolean blackFlash(ServerPlayer p, PlayerData d, ServerLevel l, float m) {
        LivingEntity t = findTarget(p, 7);
        if (t == null) { bar(p, "No target in range"); return false; }
        final int W = zoneOn(d, l.getGameTime()) ? 6 : 10;
        d.dfTime = -1000;
        charge(l, p, W, true, false, 3);                 // the arm goes back, the other hand on it, the energy gathers and crackles
        send(p, new Net.AnimMsg(4));
        bar(p, "BLACK FLASH...");
        yuji(p, d, l, "BLACK FLASH!!", true);
        send(p, new Net.CutsceneMsg(10, "BLACK FLASH"));
        schedule(l, W, () -> blackFlashHit(p, d, l, m, t));
        return true;
    }

    static void blackFlashHit(ServerPlayer p, PlayerData d, ServerLevel l, float m, LivingEntity t) {
        if (!p.isAlive() || !t.isAlive()) return;
        Fx.fist(l, p, true, false, 4);
        Vec3 look = p.getLookAngle();
        Vec3 dir = flat(look);
        long gt = l.getGameTime();
        p.setDeltaMovement(dir.x * 1.3, 0.15, dir.z * 1.3);
        p.hurtMarked = true;
        d.bfStreak = (gt - d.bfLast <= 400) ? Math.min(8, d.bfStreak + 1) : 1;      // consecutive Black Flashes feed the next one
        d.bfLast = gt;
        boolean zone = zoneOn(d, gt);
        float streakMul = 1f + 0.22f * (d.bfStreak - 1) + (zone ? 0.6f : 0f);
        float dm = 30f * m * (1f + 0.1f * d.ranks[3]) * streakMul;                  // 2.5 x a normal cursed strike
        dmg(l, p, t, dm);
        if (d.bfStreak >= 3 && !zone) {                                            // ENTER THE ZONE: 20 s of everything better
            d.zoneUntil = gt + 400;
            d.energy = maxEnergy(d);
            send(p, new Net.CutsceneMsg(60, "THE ZONE"));
            say(p, "You are IN THE ZONE: faster, stronger, Black Flash costs nothing and recovers instantly.", ChatFormatting.AQUA);
            Fx.column(l, p.position(), Fx.CYAN, 5.0, 28);
            Fx.dustRing(l, p.position().add(0, 0.2, 0), Fx.CYAN, 1.6f, 36, 2.2);
            l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.4f, 1.6f);
            sendState(p, d, gt);
        } else if (zone) d.zoneUntil = Math.min(gt + 600, d.zoneUntil + 120);       // every Black Flash in the zone extends it
        if (zoneOn(d, gt)) {
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 80, 4, false, false, true));
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 80, 3, false, false, true));
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 80, 1, false, false, true));
            p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 1, false, false, true));
        }
        // anime hit-stop: the target freezes for a beat while the shock builds, then is launched
        t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 9, 9, false, false, false));
        final Vec3 at = mid(t);
        for (int k = 1; k <= 8; k += 1) {                                           // gathering sparks during the freeze
            final int kk = k;
            schedule(l, k, () -> {
                if (!t.isAlive()) return;
                Fx.dust(l, mid(t), Fx.RED, 1.2f, 4, 0.5 - 0.05 * kk, 0.0);
                Fx.dust(l, mid(t), Fx.BLACK, 1.5f, 4, 0.6 - 0.06 * kk, 0.0);
            });
        }
        schedule(l, 9, () -> {
            if (!t.isAlive()) return;
            t.setDeltaMovement(dir.x * 1.5, 0.35, dir.z * 1.5);
            t.hurtMarked = true;
            Fx.shockwave(l, mid(t), Fx.WHITE, 4.0);
        });
        d.mastery++;
        d.bf++;
        addBlend(p, d, l, 3);
        if (d.bfStreak == 3) whisper(p, d, l, "Hm. So you do have some talent, brat.");
        else if (d.bfStreak == 5) whisper(p, d, l, "Keep going. Let me see how far this body can go.");
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 4, 6, false, false, false));   // hit-stop: you feel the impact too
        d.dfTime = -1000;
        Fx.blackFlash(l, at);
        Fx.bolts(l, at, 14, 4.2);
        Fx.column(l, t.position(), Fx.PURPLE, 5.5, 26);
        Fx.column(l, t.position(), Fx.RED, 4.0, 18);
        Fx.shockwave(l, at, Fx.RED, 4.2);
        Fx.shockwave(l, at, Fx.BLACK, 3.0);
        Fx.ring(l, at, ModParticles.RED.get(), 36, 0.8);
        Fx.trail(l, p.position().add(0, 1, 0), dir, 4.0, Fx.RED);
        award(p, d, "black_flash");
        l.playSound(null, at.x, at.y, at.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 2.0f, 0.7f);
        l.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.8f, 1.5f);
        l.playSound(null, at.x, at.y, at.z, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.5f, 0.5f);
        send(p, new Net.ScreenFxMsg(1, 22));
        send(p, new Net.FxStateMsg(d.bfStreak, (int) Math.max(0, d.zoneUntil - l.getGameTime())));
        bar(p, "BLACK FLASH x" + d.bfStreak + (zoneOn(d, gt) ? "  [ZONE]" : "") + "   Mastery: " + d.mastery);
        sendHub(p, d);
    }

    static boolean manjiKick(ServerPlayer p, ServerLevel l, float m) {
        LivingEntity t = findTarget(p, 4.5);
        if (t == null) { bar(p, "No target in range"); return false; }
        dmg(l, p, t, 8f * m);
        Vec3 dir = flat(t.position().subtract(p.position()));
        t.setDeltaMovement(dir.x * 0.9, 0.3, dir.z * 0.9);
        t.hurtMarked = true;
        Fx.hit(l, mid(t), true);
        Fx.arc(l, p.position().add(0, 0.9, 0), p.getLookAngle(), 2.6, -100, 100, Fx.BLUE);
        Fx.shockwave(l, mid(t), Fx.BLUE, 2.2);
        l.sendParticles(ParticleTypes.EXPLOSION, t.getX(), t.getY() + 1, t.getZ(), 1, 0, 0, 0, 0);
        l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1f, 0.8f);
        send(p, new Net.AnimMsg(12));
        bar(p, "MANJI KICK!");
        return true;
    }

    static boolean focus(ServerPlayer p, PlayerData d, ServerLevel l) {
        d.energy = Math.min(maxEnergy(d), d.energy + 35f);
        Fx.column(l, p.position(), Fx.CYAN, 2.6, 14);
        send(p, new Net.AnimMsg(6));
        bar(p, "Cursed energy focused");
        return true;
    }

    static boolean isSk(ServerPlayer p) {
        PlayerData d = get(p);
        return sukunaOn(d, p.level().getGameTime()) || d.character == 2;
    }

    static boolean dismantle(ServerPlayer p, ServerLevel l, float m) {
        final boolean mono = isSk(p);
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle().normalize();
        AABB box = new AABB(eye, eye.add(look.scale(10))).inflate(1.6);
        for (Entity e : l.getEntities(p, box, x -> x instanceof LivingEntity && x.isAlive() && !(x instanceof Player))) {
            Vec3 to = e.position().add(0, e.getBbHeight() / 2, 0).subtract(eye);
            double proj = to.dot(look);
            if (proj < 0 || proj > 10) continue;
            if (to.subtract(look.scale(proj)).length() > 1.6) continue;
            dmg(l, p, (LivingEntity) e, 8f * m);
            Fx.hit(l, mid(e), false, mono);
            Fx.burst(l, mid(e), mono ? Fx.BLACK : Fx.CRIMSON, 8);
            CompoundTag et = e.getPersistentData();
            if (et.getInt("jjk_fighter") == 5) {       // Sukuna's condition: cut Choso down with three Dismantles
                int n = et.getInt("jjk_dism") + 1;
                et.putInt("jjk_dism", n);
                say(p, "Dismantle lands on Choso: " + Math.min(n, 3) + "/3", ChatFormatting.DARK_RED);
            }
        }
        Fx.slashLine(l, eye.add(0, -0.3, 0), look, 10, mono);
        Fx.slashLine(l, eye.add(0, -0.1, 0), rotY(look, 6), 9, mono);
        Fx.slashLine(l, eye.add(0, -0.5, 0), rotY(look, -6), 9, mono);
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.2f, 0.6f);
        send(p, new Net.AnimMsg(5));
        bar(p, "DISMANTLE!");
        return true;
    }

    static boolean cleave(ServerPlayer p, ServerLevel l, float m) {
        LivingEntity t = findTarget(p, 7);
        if (t == null) { bar(p, "No target in range"); return false; }
        dmg(l, p, t, 6f * m + t.getMaxHealth() * 0.3f);
        final boolean mono = isSk(p);
        Fx.slashX(l, mid(t), mono);
        Fx.hit(l, mid(t), true, mono);
        Fx.burst(l, mid(t), mono ? Fx.BLACK : Fx.CRIMSON, 16);
        Fx.shockwave(l, mid(t), mono ? Fx.WHITE : Fx.GOLD, 2.6);
        l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.2f, 0.5f);
        send(p, new Net.AnimMsg(5));
        bar(p, "CLEAVE!");
        return true;
    }

    /** Fuga: flame bow forms in front of the caster, string is drawn, then the arrow is released. */
    static boolean fuga(ServerPlayer p, ServerLevel l, float m) {
        send(p, new Net.AnimMsg(10));
        bar(p, "FUGA...");
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.6f, 0.6f);
        for (int i = 0; i < 24; i += 2) {
            final int k = i;
            schedule(l, i, () -> {
                if (!p.isAlive()) return;
                Vec3 look = p.getLookAngle();
                Fx.fugaCharge(l, p.getEyePosition().add(look.scale(1.4)).add(0, -0.2, 0), look, k / 24f);
            });
        }
        schedule(l, 24, () -> fugaRelease(p, l, m));
        return true;
    }

    static void fugaRelease(ServerPlayer p, ServerLevel l, float m) {
        if (!p.isAlive()) return;
        HitResult hr = p.pick(60, 1f, false);
        final Vec3 target = hr.getLocation();
        final Vec3 from = p.getEyePosition().add(0, -0.2, 0);
        final Vec3 dir = target.subtract(from);
        final double len = Math.max(1.0, dir.length());
        final Vec3 u = dir.scale(1.0 / len);
        final int flight = (int) Math.max(2, Math.min(10, len / 5.0));   // the arrow crosses ~5 blocks per tick
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.8f, 0.5f);
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.4f, 0.4f);
        for (int k = 1; k <= flight; k++) {
            final int step = k;
            schedule(l, k, () -> {
                double d1 = len * step / flight, d0 = len * (step - 1) / flight;
                for (double s2 = d0; s2 < d1; s2 += 0.6) {          // flame trail behind the head
                    Vec3 pt = from.add(u.scale(s2));
                    l.sendParticles(ParticleTypes.FLAME, pt.x, pt.y, pt.z, 3, 0.12, 0.12, 0.12, 0.01);
                    l.sendParticles(ParticleTypes.LAVA, pt.x, pt.y, pt.z, 1, 0.1, 0.1, 0.1, 0);
                    Fx.dust(l, pt, Fx.ORANGE, 1.4f, 2, 0.1, 0);
                }
                Vec3 head = from.add(u.scale(d1));                   // the arrow: shaft + fletching + glowing head
                for (double s3 = 0; s3 < 3.0; s3 += 0.35) {
                    Vec3 pt = head.subtract(u.scale(s3));
                    l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pt.x, pt.y, pt.z, 1, 0.01, 0.01, 0.01, 0);
                    Fx.dust(l, pt, Fx.WHITE, 0.9f, 1, 0.01, 0);
                }
                Fx.dust(l, head, Fx.GOLD, 2.0f, 5, 0.12, 0.02);
                l.sendParticles(ParticleTypes.END_ROD, head.x, head.y, head.z, 2, 0.05, 0.05, 0.05, 0.02);
            });
        }
        schedule(l, flight + 1, () -> fugaImpact(p, l, m, target));
    }

    static void fugaImpact(ServerPlayer p, ServerLevel l, float m, Vec3 pos) {
        if (!p.isAlive()) return;
        l.explode(p, pos.x, pos.y, pos.z, 3.0f, Level.ExplosionInteraction.NONE);
        AABB box = new AABB(pos.x - 7, pos.y - 4, pos.z - 7, pos.x + 7, pos.y + 5, pos.z + 7);
        for (LivingEntity le : l.getEntitiesOfClass(LivingEntity.class, box,
                x -> x != p && x.isAlive() && !(x instanceof Player) && !x.getPersistentData().getBoolean("jjk_npc"))) {
            dmg(l, p, le, 16f * m);
            le.setSecondsOnFire(8);
            Vec3 away = flat(le.position().subtract(pos));
            le.setDeltaMovement(away.x * 0.6, 0.45, away.z * 0.6);
            le.hurtMarked = true;
        }
        l.sendParticles(ParticleTypes.EXPLOSION_EMITTER, pos.x, pos.y + 0.5, pos.z, 1, 0, 0, 0, 0);
        l.sendParticles(ParticleTypes.FLAME, pos.x, pos.y + 1, pos.z, 260, 2.2, 1.8, 2.2, 0.22);
        l.sendParticles(ParticleTypes.LAVA, pos.x, pos.y + 1, pos.z, 40, 1.5, 1.0, 1.5, 0);
        l.sendParticles(ParticleTypes.LARGE_SMOKE, pos.x, pos.y + 1, pos.z, 50, 1.8, 1.4, 1.8, 0.05);
        for (int i = 0; i < 14; i++)                                  // pillar of fire
            l.sendParticles(ParticleTypes.FLAME, pos.x, pos.y + i * 0.7, pos.z, 8, 0.3, 0.2, 0.3, 0.06);
        Fx.ring(l, pos.add(0, 0.2, 0), ParticleTypes.FLAME, 40, 0.8);
        Fx.ring(l, pos.add(0, 0.6, 0), ParticleTypes.SOUL_FIRE_FLAME, 30, 0.6);
        Fx.shockwave(l, pos.add(0, 0.2, 0), Fx.ORANGE, 6.0);
        l.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 2.0f, 0.6f);
        l.playSound(null, pos.x, pos.y, pos.z, SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.6f, 0.5f);
        bar(p, "FUGA!");
    }

    /** The Malevolent Shrine itself: a towering shrine of blood-red pillars and a tiered roof drawn in light, a skull-shaped heap of bones in front, and
     *  five seconds of cuts raining through the whole domain (black core, white edge). */
    static void domainShow(ServerLevel l, Vec3 c) {
        schedule(l, 22, () -> {
            double s = 7;
            for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1}) {
                Fx.line(l, c.add(sx * s, 0, sz * s), c.add(sx * s, 10, sz * s), Fx.CRIMSON, 1.5f, 0.45);
                Fx.line(l, c.add(sx * (s + 4), 0, sz * (s + 4)), c.add(sx * (s + 4), 6, sz * (s + 4)), Fx.CRIMSON, 1.3f, 0.5);
            }
            for (int tier = 0; tier < 3; tier++) {                                 // three stacked roofs, each smaller than the last
                double ry = 10 + tier * 2.2, rr = s + 4 - tier * 3.2;
                Fx.line(l, c.add(-rr, ry, -rr), c.add(rr, ry, -rr), Fx.WHITE, 1.2f, 0.5);
                Fx.line(l, c.add(rr, ry, -rr), c.add(rr, ry, rr), Fx.WHITE, 1.2f, 0.5);
                Fx.line(l, c.add(rr, ry, rr), c.add(-rr, ry, rr), Fx.WHITE, 1.2f, 0.5);
                Fx.line(l, c.add(-rr, ry, rr), c.add(-rr, ry, -rr), Fx.WHITE, 1.2f, 0.5);
            }
            Fx.line(l, c.add(0, 16.5, 0), c.add(0, 20, 0), Fx.GOLD, 1.6f, 0.45);
            Fx.shockwave(l, c.add(0, 0.3, 0), Fx.CRIMSON, 12.0);
            Fx.dustRing(l, c.add(0, 0.3, 0), Fx.CRIMSON, 2.0f, 60, 7.0);
            Fx.dustRing(l, c.add(0, 0.3, 0), Fx.WHITE, 1.4f, 60, 11.0);
            for (int i = 0; i < 12; i++) {                                         // rib-like arcs of bone along the floor
                double a = i * Math.PI / 6;
                Fx.line(l, c.add(Math.cos(a) * 5, 0.2, Math.sin(a) * 5), c.add(Math.cos(a) * 9, 2.2, Math.sin(a) * 9), Fx.WHITE, 1.0f, 0.5);
            }
        });
        for (int t = 4; t < 100; t += 3) {                                         // endless cuts through the whole domain
            schedule(l, t, () -> {
                java.util.Random r = new java.util.Random();
                for (int k = 0; k < 2; k++) {
                    double ang = r.nextDouble() * Math.PI * 2, hy = 0.4 + r.nextDouble() * 4.5;
                    Vec3 dirv = new Vec3(Math.cos(ang), (r.nextDouble() - 0.5) * 0.4, Math.sin(ang));
                    Vec3 start = c.add(r.nextGaussian() * 5, hy, r.nextGaussian() * 5).subtract(dirv.scale(10));
                    Fx.slashLine(l, start, dirv, 20, true);
                }
                l.sendParticles(ParticleTypes.CRIMSON_SPORE, c.x, c.y + 3, c.z, 12, 8, 3, 8, 0.0);
            });
        }
    }

    /** Malevolent Shrine: the shrine itself, the platform and the camera cuts are drawn client-side (DomainClient). */
    static boolean domain(ServerPlayer p, ServerLevel l, float m) {
        Vec3 face = flat(p.getLookAngle());
        if (face.lengthSqr() < 0.01) face = new Vec3(0, 0, 1);
        Domain dm = new Domain();
        dm.owner = p.getUUID(); dm.x = p.getX(); dm.y = p.getY(); dm.z = p.getZ();
        dm.dx = (float) face.x; dm.dz = (float) face.z;
        dm.ticks = 100; dm.dmg = 1.0f * m;   // 5 seconds, light damage, you can move freely inside
        DOMAINS.add(dm);
        Net.DomainMsg msg = new Net.DomainMsg(dm.x, dm.y, dm.z, dm.dx, dm.dz, 100);
        Net.CH.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(dm.x, dm.y, dm.z, 96, l.dimension())), msg);
        award(p, get(p), "domain");
        domainShow(l, new Vec3(dm.x, dm.y, dm.z));
        send(p, new Net.CutsceneMsg(90, "DOMAIN EXPANSION"));
        send(p, new Net.AnimMsg(9));
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 2f, 0.5f);
        schedule(l, 22, () -> {
            l.playSound(null, dm.x, dm.y, dm.z, SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 1.2f, 0.7f);
            send(p, new Net.CutsceneMsg(60, "MALEVOLENT SHRINE"));
        });
        return true;
    }

    static boolean soulStrike(ServerPlayer p, ServerLevel l, float m) {
        LivingEntity t = findTarget(p, 6);
        if (t == null) { bar(p, "No target in range"); return false; }
        t.invulnerableTime = 0;
        t.hurt(l.damageSources().indirectMagic(p, p), 16f * m + t.getMaxHealth() * 0.06f);
        l.sendParticles(ParticleTypes.SOUL, t.getX(), t.getY() + 1, t.getZ(), 40, 0.4, 0.7, 0.4, 0.08);
        l.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, t.getX(), t.getY() + 1, t.getZ(), 25, 0.4, 0.6, 0.4, 0.05);
        Fx.hit(l, mid(t), true);
        l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.WITHER_SHOOT, SoundSource.PLAYERS, 1f, 1.6f);
        send(p, new Net.AnimMsg(7));
        bar(p, "SOUL STRIKE! (ignores armor)");
        return true;
    }

    static boolean soulSense(ServerPlayer p, ServerLevel l) {
        int n = 0;
        for (LivingEntity le : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(32),
                x -> x != p && x.getPersistentData().contains("jjk_grade"))) {
            le.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0, false, false));
            n++;
        }
        Fx.ring(l, p.position().add(0, 0.3, 0), ParticleTypes.SOUL, 36, 0.8);
        send(p, new Net.AnimMsg(6));
        bar(p, "Soul Sense: " + n + " curses detected");
        return true;
    }

    // ======================================================================================
    //  Story stage of Yuji's fighting style (grows with the story: level, kills, mastery, soul, Black Flash)
    // ======================================================================================
    static int yujiStage(PlayerData d) {
        int st = 0;
        if (d.level >= 4 || d.kills >= 8) st = 1;                 // learns to wrap his fists in cursed energy
        if (d.mastery >= 20 || d.fingers >= 3) st = 2;            // Divergent Fist: every hit has a delayed second impact
        if (d.soul || d.mastery >= 50) st = 3;                    // soul-aware strikes: uppercut launches into a slam
        if (d.mastery >= 100 || (d.bearer >= 1 && d.level >= 15)) st = 4; // Black Flash rhythm: finisher can spark BF
        return st;
    }

    static final String[] YUJI_STAGE_TEXT = {
        "Street brawler", "Cursed-energy fists", "Divergent Fist rhythm", "Soul-aware strikes", "Black Flash rhythm"};

    static int sukunaStage(PlayerData d) {
        int f = d.fingers;
        return f >= 20 ? 4 : (f >= 15 ? 3 : (f >= 10 ? 2 : (f >= 5 ? 1 : 0)));
    }

    static Vec3 rotY(Vec3 v, double deg) {
        double r = Math.toRadians(deg), c = Math.cos(r), s = Math.sin(r);
        return new Vec3(v.x * c - v.z * s, v.y, v.x * s + v.z * c);
    }

    static void aoe(ServerLevel l, ServerPlayer p, Vec3 c, double r, float dmg, LivingEntity except) {
        AABB box = new AABB(c.x - r, c.y - 1, c.z - r, c.x + r, c.y + 2.5, c.z + r);
        for (LivingEntity le : l.getEntitiesOfClass(LivingEntity.class, box,
                x -> x != p && x != except && x.isAlive() && !(x instanceof Player) && !x.getPersistentData().getBoolean("jjk_npc")))
            dmg(l, p, le, dmg);
    }

    /** One call per left click in combat mode. Yuji brawls with fists, Sukuna cuts with his hands: two completely different styles. */
    static void combo(ServerPlayer p, PlayerData d, ServerLevel l, long now) {
        if (now - d.lastClick < (d.soul && !(sukunaOn(d, now) || d.character == 2) ? 8 : 9)) return;   // slower, heavier strikes
        if (now - d.lastClick > 24) d.comboStep = 0;
        d.lastClick = now;
        int step = d.comboStep % 4;
        d.comboStep++;
        if (sukunaOn(d, now) || d.character == 2) comboSukuna(p, d, l, now, step);
        else if (d.soul) comboSoul(p, d, l, now, step);
        else comboYuji(p, d, l, now, step);
    }

    // ---------------------------------------------------------------- Yuji: street-fighter punches and kicks
    static void comboYuji(ServerPlayer p, PlayerData d, ServerLevel l, long now, int step) {
        int st = yujiStage(d);
        if (d.stage != st) {
            if (d.stage >= 0 && st > d.stage) say(p, "Your fighting style evolved: " + YUJI_STAGE_TEXT[st], ChatFormatting.GOLD);
            d.stage = st;
        }
        if (routeYuji(p, d, l, now)) { yuji(p, d, l, null, false); return; }     // movement-based combo routes: air, sprint, sneak, strafe
        yuji(p, d, l, COMBO_CRY[step & 3], step == 3);
        int[] kinds = {1, 8, 11, 12};
        Vec3 look = p.getLookAngle();
        Vec3 h = flat(look);
        double dash = step == 3 ? 0.6 : (step == 2 ? 0.35 : 0.4);
        p.setDeltaMovement(h.x * dash, step == 2 ? 0.32 : 0.05, h.z * dash);
        p.hurtMarked = true;
        send(p, new Net.AnimMsg(kinds[step]));
        Fx.fist(l, p, step != 1, false, 3);                 // cursed energy on the striking hand (not well controlled)
        Fx.fist(l, p, step == 1, false, 1);
        Fx.trail(l, p.position().add(0, 1, 0), h, step == 3 ? 3.2 : 2.0, step == 3 ? Fx.WHITE : Fx.BLUE);   // dash after-image
        LivingEntity t = findTarget(p, 3.6 + st * 0.3);
        if (t == null) {
            l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8f, 1.1f + 0.1f * step);
            return;
        }
        float m = mult(d, now) * (1f + 0.1f * st);
        float[] base = {3.5f, 3.5f, 4.5f, 7f};
        float dm = base[step] * m;
        dmg(l, p, t, dm);
        Vec3 c = mid(t);
        Fx.hit(l, c, step == 3);
        switch (step) {   // every strike has its own impact shape
            case 0, 1 -> Fx.burst(l, c, step == 0 ? Fx.BLUE : Fx.CYAN, 7 + st * 2);
            case 2 -> { Fx.column(l, t.position(), Fx.CYAN, 3.0, 14); Fx.shockwave(l, t.position().add(0, 0.2, 0), Fx.CYAN, 1.8); }
            default -> {
                Fx.arc(l, p.position().add(0, 1.0, 0), look, 2.4, -130, 130, Fx.BLUE);
                Fx.shockwave(l, c, Fx.BLUE, 2.4);
                Fx.burst(l, c, Fx.WHITE, 12);
            }
        }
        if (st >= 1) l.sendParticles(ModParticles.CURSED.get(), c.x, c.y, c.z, 6 + st * 3, 0.35, 0.4, 0.35, 0.1);
        if (st >= 2) { // Divergent Fist: the impact lands a second time a moment later
            final float echo = dm * 0.6f;
            schedule(l, 6, () -> {
                if (!t.isAlive()) return;
                dmg(l, p, t, echo);
                Fx.hit(l, mid(t), false);
                l.sendParticles(ParticleTypes.ELECTRIC_SPARK, t.getX(), t.getY() + 1, t.getZ(), 12, 0.3, 0.4, 0.3, 0.2);
                Fx.dust(l, mid(t), Fx.CYAN, 1.3f, 14, 0.3, 0.15);
                l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.7f, 0.8f);
            });
        }
        switch (step) {
            case 2 -> { // uppercut: launch the target
                t.setDeltaMovement(h.x * 0.15, 0.45 + st * 0.05, h.z * 0.15);
                t.hurtMarked = true;
                if (st >= 3) schedule(l, 10, () -> { // slam them back down
                    if (!t.isAlive()) return;
                    t.setDeltaMovement(h.x * 0.2, -1.6, h.z * 0.2);
                    t.hurtMarked = true;
                    schedule(l, 4, () -> {
                        if (!t.isAlive()) return;
                        dmg(l, p, t, 6f * m);
                        Fx.ring(l, t.position().add(0, 0.2, 0), ModParticles.CURSED.get(), 24, 0.5);
                        Fx.hit(l, mid(t), true);
                        l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.8f, 1.3f);
                    });
                });
            }
            case 3 -> { // spin-kick finisher
                t.setDeltaMovement(look.x * 0.7, 0.3, look.z * 0.7);
                t.hurtMarked = true;
                l.sendParticles(ParticleTypes.EXPLOSION, t.getX(), t.getY() + 1, t.getZ(), 1, 0, 0, 0, 0);
                if (st >= 4 && p.getRandom().nextFloat() < Math.min(0.5f, 0.15f + d.mastery * 0.002f + d.ranks[3] * 0.04f)) miniBlackFlash(p, d, l, t, m);
            }
            default -> {
                if (st >= 1 && step == 1) schedule(l, 3, () -> { // extra quick jab
                    if (t.isAlive()) { dmg(l, p, t, 2.5f * m); Fx.hit(l, mid(t), false); }
                });
            }
        }
        d.energy = Math.min(maxEnergy(d), d.energy + 2f);
        l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1f, 1f + 0.1f * step);
    }

    /** A Black Flash that sparks by itself on a perfectly timed finisher (stage 4 only). */
    static void miniBlackFlash(ServerPlayer p, PlayerData d, ServerLevel l, LivingEntity t, float m) {
        dmg(l, p, t, 14f * m);
        d.mastery++; d.bf++;
        Fx.blackFlash(l, mid(t));
        Fx.shockwave(l, mid(t), Fx.RED, 2.6);
        award(p, d, "black_flash");
        l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 1.3f, 0.9f);
        send(p, new Net.ScreenFxMsg(1, 14));
        bar(p, "BLACK FLASH!  Mastery: " + d.mastery);
        sendHub(p, d);
    }

    // ---------------------------------------------------------------- Sukuna: effortless open-hand cuts (Dismantle)
    static void comboSukuna(ServerPlayer p, PlayerData d, ServerLevel l, long now, int step) {
        int st = sukunaStage(d);
        if (d.stage != 10 + st) {
            if (d.stage >= 10 && st > d.stage - 10) say(p, "Sukuna's technique grows sharper... (cutting tier " + st + ")", ChatFormatting.DARK_RED);
            d.stage = 10 + st;
        }
        int[] kinds = {15, 16, 17, 19};
        Vec3 look = p.getLookAngle();
        Vec3 h = flat(look);
        double glide = step == 3 ? 0.5 : 0.3;                // Sukuna barely moves: the cuts reach for him
        p.setDeltaMovement(h.x * glide, 0.03, h.z * glide);
        p.hurtMarked = true;
        send(p, new Net.AnimMsg(kinds[step]));
        Fx.fist(l, p, step != 1, true, 2);                  // Sukuna's energy is thin and perfectly still
        double reach = 5.0 + st * 0.7;
        Vec3 eye = p.getEyePosition().add(0, -0.35, 0);
        // every cut draws its slash line even when nothing is in front of him
        Vec3 dir = step == 0 ? rotY(look, -18) : (step == 1 ? rotY(look, 18) : look);
        Fx.slashLine(l, eye, dir, reach, true);
        schedule(l, 3, () -> { if (p.isAlive()) Fx.slashLine(l, eye.add(0, 0.05, 0), rotY(dir, step == 0 ? -4 : 4), reach); });   // the cut lingers a beat
        if (step < 2) Fx.arc(l, eye, look, Math.min(reach, 4.2), step == 0 ? 85 : -85, step == 0 ? -85 : 85, Fx.WHITE);   // crescent of the hand cut
        if (st >= 4) { Fx.slashLine(l, eye, rotY(look, 30), reach); Fx.slashLine(l, eye, rotY(look, -30), reach, true); }
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.1f, 0.6f + 0.1f * step);
        LivingEntity t = findTarget(p, reach);
        if (t == null) return;
        float m = mult(d, now) * (1f + 0.1f * st);
        float[] base = {5f, 5f, 6.5f, 9f};
        float dm = base[step] * m;
        dmg(l, p, t, dm);
        Vec3 c = mid(t);
        Fx.hit(l, c, false, true);
        Fx.burst(l, c, Fx.BLACK, 8 + st * 2);
        l.sendParticles(ModParticles.BLACK.get(), c.x, c.y, c.z, 6 + st * 2, 0.3, 0.4, 0.3, 0.08);
        if (st >= 2) { // spiderweb cut: a second, delayed Dismantle follows every cut
            final float echo = dm * 0.5f;
            schedule(l, 5, () -> {
                if (!t.isAlive()) return;
                Fx.slashX(l, mid(t), true);
                dmg(l, p, t, echo);
            });
        }
        switch (step) {
            case 2 -> { // open palm: pushes the target away
                t.setDeltaMovement(h.x * 0.7, 0.2, h.z * 0.7);
                t.hurtMarked = true;
                Fx.ring(l, c, ModParticles.BLACK.get(), 18, 0.5);
            }
            case 3 -> { // cross cleave: an X of cuts, hits everything around the target
                Fx.slashX(l, c, true);
                Fx.shockwave(l, c, Fx.BLACK, 3.2);
                aoe(l, p, c, 3.0, dm * 0.5f, t);
                if (st >= 3) dmg(l, p, t, t.getMaxHealth() * 0.08f);
                t.setDeltaMovement(look.x * 0.6, 0.25, look.z * 0.6);
                t.hurtMarked = true;
            }
            default -> { }
        }
        d.energy = Math.min(maxEnergy(d), d.energy + 1.5f);
    }

    // ---------------------------------------------------------------- Sukuna's skills on Z / X / C
    /** Z: the same dash / flurry / launch / overhead slam, with Dismantle cuts instead of fists. */
    static boolean sukunaFlurry(ServerPlayer p, ServerLevel l, float m) { return rushCombo(p, l, m, true); }

    /** X: dismantle palm. Press X again right after for the Cross Cleave. */
    static boolean palmStrike(ServerPlayer p, PlayerData d, ServerLevel l, long now, float m) {
        LivingEntity t = findTarget(p, 5);
        if (t == null) { bar(p, "No target in range"); return false; }
        Vec3 dir = flat(t.position().subtract(p.position()));
        dmg(l, p, t, 8f * m);
        t.setDeltaMovement(dir.x * 0.8, 0.25, dir.z * 0.8);
        t.hurtMarked = true;
        d.dfTime = now;
        Fx.hit(l, mid(t), true, true);
        Fx.ring(l, mid(t), ModParticles.BLACK.get(), 20, 0.5);
        Fx.dust(l, mid(t), Fx.WHITE, 1.6f, 24, 0.4, 0.15);
        l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.2f, 0.6f);
        send(p, new Net.AnimMsg(17));
        bar(p, "DISMANTLE PALM!  (press X again for CROSS CLEAVE)");
        return true;
    }

    static boolean crossCleave(ServerPlayer p, ServerLevel l, float m) {
        LivingEntity t = findTarget(p, 8);
        if (t == null) { bar(p, "No target in range"); return false; }
        Vec3 c = mid(t);
        dmg(l, p, t, 20f * m);
        aoe(l, p, c, 3.5, 8f * m, t);
        Fx.slashX(l, c, true);
        Fx.slashX(l, c.add(0, 0.4, 0), true);
        Fx.hit(l, c, true, true);
        Fx.burst(l, c, Fx.WHITE, 18);
        Fx.shockwave(l, c, Fx.WHITE, 3.6);
        Fx.dust(l, c, Fx.WHITE, 1.8f, 30, 0.6, 0.2);
        l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.5f, 0.5f);
        send(p, new Net.AnimMsg(19));
        bar(p, "CROSS CLEAVE!");
        return true;
    }

    /** C: a low sweeping kick that knocks down everything around him. */
    static boolean sweepKick(ServerPlayer p, ServerLevel l, float m) {
        Vec3 c = p.position().add(0, 0.5, 0);
        AABB box = new AABB(c.x - 4, c.y - 1, c.z - 4, c.x + 4, c.y + 2.5, c.z + 4);
        for (LivingEntity le : l.getEntitiesOfClass(LivingEntity.class, box,
                x -> x != p && x.isAlive() && !(x instanceof Player) && !x.getPersistentData().getBoolean("jjk_npc"))) {
            Vec3 away = flat(le.position().subtract(p.position()));
            dmg(l, p, le, 7f * m);
            le.setDeltaMovement(away.x * 0.8, 0.3, away.z * 0.8);
            le.hurtMarked = true;
            Fx.hit(l, mid(le), false, true);
        }
        Fx.ring(l, p.position().add(0, 0.2, 0), ModParticles.BLACK.get(), 36, 0.8);
        Fx.dustRing(l, p.position().add(0, 0.2, 0), Fx.BLACK, 1.6f, 40, 2.5);
        Fx.arc(l, p.position().add(0, 0.5, 0), p.getLookAngle(), 3.4, 0, 340, Fx.BLACK);
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.3f, 0.6f);
        send(p, new Net.AnimMsg(18));
        bar(p, "SWEEPING KICK!");
        return true;
    }

    // ---------------------------------------------------------------- Soul: all of Yuji's strikes change (taught by Yuki)
    /** 0 grab and cut by hand, 1 hand on the ground: cuts, dotted line, a chunk is torn out and thrown at a marked target,
     *  2 fast flurry of scissor cuts, 3 soul sever. Everything is black and white. */
    static void comboSoul(ServerPlayer p, PlayerData d, ServerLevel l, long now, int step) {
        Vec3 look = p.getLookAngle();
        Vec3 h = flat(look);
        float m = mult(d, now) * 1.25f;
        int[] kinds = {17, 20, 3, 19};
        send(p, new Net.AnimMsg(kinds[step]));
        Fx.fist(l, p, true, true, 3);
        p.setDeltaMovement(h.x * (step == 2 ? 1.1 : 0.8), 0.04, h.z * (step == 2 ? 1.1 : 0.8));
        p.hurtMarked = true;
        Fx.trail(l, p.position().add(0, 1, 0), h, 2.6, Fx.WHITE);
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.9f, 1.4f + 0.1f * step);
        LivingEntity t = findTarget(p, step == 1 ? 14 : 5);
        if (t == null) return;
        Vec3 c = mid(t);
        switch (step) {
            case 0 -> {   // grab the target and cut it with the hand
                t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 12, 9, false, false, false));
                Vec3 pull = flat(p.position().subtract(t.position()));
                t.setDeltaMovement(pull.x * 0.5, 0.1, pull.z * 0.5); t.hurtMarked = true;
                Fx.scissor(l, c, look);
                Fx.hit(l, c, false, true);
                dmg(l, p, t, 5f * m);
                t.hurt(l.damageSources().indirectMagic(p, p), 1.5f + t.getMaxHealth() * 0.02f);
            }
            case 1 -> {   // hand on the ground, cuts, a chunk torn out and thrown at the marked target
                final Vec3 from = p.position(), to = t.position();
                Fx.groundCuts(l, from, to);
                Fx.mark(l, t);
                net.minecraft.world.level.block.state.BlockState bs = l.getBlockState(p.blockPosition().below());
                if (bs.isAir()) bs = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
                final net.minecraft.world.level.block.state.BlockState chunk = bs;
                schedule(l, 5, () -> {
                    if (!t.isAlive() || !p.isAlive()) return;
                    Vec3 s0 = p.position().add(0, 0.4, 0);
                    for (int i = 1; i <= 6; i++) {   // the chunk flies: 6 ticks
                        final int k = i;
                        schedule(l, i, () -> {
                            Vec3 pos = s0.add(mid(t).subtract(s0).scale(k / 6.0));
                            l.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, chunk), pos.x, pos.y, pos.z, 8, 0.15, 0.15, 0.15, 0.05);
                            Fx.dust(l, pos, Fx.BLACK, 1.5f, 3, 0.1, 0);
                            Fx.dust(l, pos, Fx.WHITE, 1.0f, 2, 0.1, 0);
                        });
                    }
                    schedule(l, 7, () -> {
                        if (!t.isAlive()) return;
                        dmg(l, p, t, 10f * m);
                        Vec3 pd = flat(t.position().subtract(p.position()));
                        t.setDeltaMovement(pd.x * 0.7, 0.3, pd.z * 0.7); t.hurtMarked = true;
                        Fx.hit(l, mid(t), true, true);
                        Fx.burst(l, mid(t), Fx.WHITE, 14);
                        Fx.shockwave(l, mid(t), Fx.BLACK, 2.6);
                        l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.8f, 1.5f);
                    });
                });
                l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 1.2f, 0.7f);
            }
            case 2 -> {   // rapid flurry of scissor cuts
                for (int i = 0; i < 4; i++) {
                    final int k = i;
                    schedule(l, i * 2, () -> {
                        if (!t.isAlive() || !p.isAlive()) return;
                        Fx.scissor(l, mid(t).add((k % 2 - 0.5) * 0.4, (k % 3 - 1) * 0.2, 0), p.getLookAngle());
                        dmg(l, p, t, 2.4f * m);
                        Fx.hit(l, mid(t), false, true);
                        l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8f, 1.6f + 0.1f * k);
                    });
                }
            }
            default -> {  // soul sever
                Fx.scissor(l, c, look);
                Fx.scissor(l, c.add(0, 0.3, 0), rotY(look, 40));
                Fx.shockwave(l, c, Fx.WHITE, 3.2);
                Fx.shockwave(l, c, Fx.BLACK, 2.0);
                Fx.hit(l, c, true, true);
                dmg(l, p, t, 9f * m);
                t.hurt(l.damageSources().indirectMagic(p, p), 6f * m + t.getMaxHealth() * 0.1f);
                t.setDeltaMovement(look.x * 0.7, 0.3, look.z * 0.7); t.hurtMarked = true;
                l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 1.4f, 0.6f);
            }
        }
        d.energy = Math.min(maxEnergy(d), d.energy + 2f);
    }

    // ---------------------------------------------------------------- the Megumi scene (after a Binding Vow, when you meet Megumi)
    static void megumiScene(ServerPlayer p, PlayerData d, ServerLevel l, net.minecraft.world.entity.Mob megumi) {
        final int T = 170;
        send(p, new Net.ScreenFxMsg(4, T));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, T + 10, 10, false, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, T + 10, 4, false, false, false));
        say(p, "Megumi: ...Itadori? Your face...", ChatFormatting.BLUE);
        schedule(l, 40, () -> {   // red markings spread
            Fx.dust(l, p.position().add(0, 1.6, 0), Fx.RED, 1.4f, 20, 0.3, 0.05);
            l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.5f, 1.8f);
        });
        schedule(l, 60, () -> { send(p, new Net.AnimMsg(21)); send(p, new Net.CutsceneMsg(50, "KEKEKEKE..."));
            l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WITCH_CELEBRATE, SoundSource.PLAYERS, 1.6f, 0.5f);
            l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WITCH_CELEBRATE, SoundSource.PLAYERS, 1.2f, 0.7f); });
        final net.minecraft.world.entity.Mob[] suk = new net.minecraft.world.entity.Mob[1];
        schedule(l, 100, () -> {  // Sukuna steps out next to Megumi
            if (!megumi.isAlive()) return;
            BlockPos at = BlockPos.containing(megumi.getX() + 1.2, megumi.getY(), megumi.getZ());
            suk[0] = School.spawnNpc(l, at, 8, "Ryomen Sukuna", ChatFormatting.DARK_RED, megumi.getYRot() + 90f);
            if (suk[0] != null) { suk[0].getPersistentData().putBoolean("jjk_cine", true); Fx.dust(l, suk[0].position().add(0, 1, 0), Fx.BLACK, 2f, 30, 0.5, 0.1); }
            say(p, "Megumi: ...? What was I doing just now?", ChatFormatting.BLUE);   // he forgets
        });
        schedule(l, 130, () -> {  // Sukuna grabs Megumi's head and eats the finger
            if (suk[0] != null) {
                suk[0].moveTo(megumi.getX() + 0.6, megumi.getY(), megumi.getZ(), megumi.getYRot() + 90f, 0f);
                Fx.dust(l, megumi.position().add(0, 1.8, 0), Fx.RED, 1.6f, 24, 0.3, 0.05);
            }
            l.playSound(null, megumi.getX(), megumi.getY(), megumi.getZ(), SoundEvents.GENERIC_EAT, SoundSource.HOSTILE, 1.4f, 0.5f);
            say(p, "Sukuna: Mm. Delicious.", ChatFormatting.DARK_RED);
        });
        schedule(l, 140, () -> {  // Megumi disappears for good: Sukuna has taken him. In the world stands MEGUNA.
            if (!megumi.isAlive()) return;
            BlockPos at = megumi.blockPosition();
            float yaw = megumi.getYRot();
            Fx.dust(l, megumi.position().add(0, 1, 0), Fx.BLACK, 2.2f, 40, 0.5, 0.2);
            Fx.dust(l, megumi.position().add(0, 1, 0), Fx.RED, 1.6f, 24, 0.4, 0.1);
            megumi.discard();
            School.spawnNpc(l, at, 22, "Meguna", ChatFormatting.DARK_RED, yaw);
            say(p, "Megumi is gone. Something else wears his face now: MEGUNA.", ChatFormatting.DARK_RED);
        });
        schedule(l, T - 10, () -> {  // Sukuna is gone from you; the soul is still not yours
            for (net.minecraft.world.entity.Mob cm : l.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(40),
                    x -> x.getPersistentData().getBoolean("jjk_cine"))) {
                Fx.dust(l, cm.position().add(0, 1, 0), Fx.BLACK, 2.2f, 40, 0.6, 0.2);
                cm.discard();
            }
            d.sukunaUntil = 0;
            say(p, "The markings fade. Sukuna has left you. You do not have the soul yet... find Yuki Tsukumo.", ChatFormatting.GRAY);
            sendState(p, d, l.getGameTime());
        });
    }

    // ---------------------------------------------------------------- Yuji's blood manipulation (unlocked by the Choso mission)
    /** N: Piercing Blood - a spiral of compressed blood that pierces everything in a line. */
    static boolean piercingBlood(ServerPlayer p, ServerLevel l, float m) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle().normalize();
        double len = Math.min(18.0, p.pick(18, 1f, false).getLocation().distanceTo(eye));
        Vec3 from = eye.add(0, -0.3, 0);
        Vec3 side = look.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(look).normalize();
        for (double sp = 0.6; sp <= len; sp += 0.35) {   // the beam: a core line and a spiral around it
            Vec3 c = from.add(look.scale(sp));
            double a = sp * 2.4;
            Vec3 o = c.add(side.scale(Math.cos(a) * 0.3)).add(up.scale(Math.sin(a) * 0.3));
            Fx.dust(l, c, Fx.CRIMSON, 1.3f, 1, 0.03, 0);
            Fx.dust(l, o, Fx.RED, 0.9f, 1, 0.02, 0);
            if (((int) (sp / 0.35)) % 3 == 0) l.sendParticles(ModParticles.RED.get(), c.x, c.y, c.z, 1, 0.05, 0.05, 0.05, 0.02);
        }
        AABB box = new AABB(eye, eye.add(look.scale(len))).inflate(1.5);
        for (Entity e : l.getEntities(p, box, x -> x instanceof LivingEntity && x.isAlive() && !(x instanceof Player)
                && !x.getPersistentData().getBoolean("jjk_npc"))) {
            Vec3 to = mid(e).subtract(eye);
            double proj = to.dot(look);
            if (proj < 0 || proj > len + 0.5 || to.subtract(look.scale(proj)).length() > 1.3) continue;
            dmg(l, p, (LivingEntity) e, 11f * m);
            Fx.hit(l, mid(e), true);
            Fx.burst(l, mid(e), Fx.CRIMSON, 12);
            l.sendParticles(ParticleTypes.DAMAGE_INDICATOR, e.getX(), e.getY() + 1, e.getZ(), 6, 0.3, 0.4, 0.3, 0.1);
        }
        Vec3 end = from.add(look.scale(len));
        Fx.shockwave(l, end, Fx.CRIMSON, 2.0);
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WITHER_SHOOT, SoundSource.PLAYERS, 0.9f, 1.7f);
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.1f, 0.7f);
        send(p, new Net.AnimMsg(7));
        bar(p, "PIERCING BLOOD!");
        return true;
    }

    /** M: Blood Hold - chains of blood bind every enemy close to you and bleed them. */
    static boolean bloodHold(ServerPlayer p, ServerLevel l, float m) {
        List<LivingEntity> found = l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(8, 3, 8),
                x -> x != p && x.isAlive() && !(x instanceof Player) && !x.getPersistentData().getBoolean("jjk_npc"));
        if (found.isEmpty()) { bar(p, "No target in range"); return false; }
        final List<LivingEntity> held = new ArrayList<>(found.subList(0, Math.min(8, found.size())));
        for (LivingEntity t : held) {
            t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 90, 8, false, false, false));
            t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 90, 1, false, false, false));
        }
        for (int i = 0; i < 5; i++) {
            schedule(l, i * 16, () -> {
                if (!p.isAlive()) return;
                for (LivingEntity t : held) {
                    if (!t.isAlive()) continue;
                    dmg(l, p, t, 3f * m);
                    Fx.line(l, p.position().add(0, 1.0, 0), mid(t), Fx.CRIMSON, 1.1f, 0.4);
                    Fx.dust(l, mid(t), Fx.RED, 1.4f, 10, 0.35, 0.05);
                    Fx.dustRing(l, t.position().add(0, 0.15, 0), Fx.CRIMSON, 1.2f, 14, 0.8);
                }
                l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1.2f, 0.6f);
            });
        }
        Fx.shockwave(l, p.position().add(0, 0.2, 0), Fx.CRIMSON, 5.0);
        send(p, new Net.AnimMsg(6));
        bar(p, "BLOOD HOLD!  (" + held.size() + " bound)");
        return true;
    }

    // ---------------------------------------------------------------- Flicker Dash (Left Alt) and Cursed Burst (P)
    /** a blink-fast step along your look direction, leaving a trail of after-images. Also a dodge: you cannot be hurt for the first ticks. */
    static void flickerDash(ServerPlayer p, PlayerData d, ServerLevel l, long now) {
        if (now < d.dashAt) return;
        boolean sk = isSk(p);
        if (d.energy < 8f) { bar(p, "Not enough cursed energy!"); return; }
        d.energy -= 8f;
        d.dashAt = now + (zoneOn(d, now) ? 12 : 30);
        Vec3 dir = flat(p.getLookAngle());
        if (dir.lengthSqr() < 1e-4) dir = new Vec3(0, 0, 1);
        if (p.xxa != 0 || p.zza < 0) {   // dash sideways / backwards when a movement key is held
            Vec3 f = dir, r = new Vec3(-f.z, 0, f.x);
            dir = p.zza < 0 ? f.scale(-1) : (p.xxa > 0 ? r : r.scale(-1));
        }
        Vec3 from = p.position().add(0, 1, 0);
        float[] col = sk ? Fx.BLACK : Fx.CYAN;
        for (int i = 0; i < 5; i++) Fx.dust(l, from.add(dir.scale(-0.5 * i)), col, 1.6f - 0.2f * i, 8, 0.25, 0.01);
        Fx.trail(l, from, dir, 4.5, sk ? Fx.WHITE : Fx.BLUE);
        p.setDeltaMovement(dir.x * 2.0, 0.12, dir.z * 2.0);
        p.hurtMarked = true;
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 8, 4, false, false, false));
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 0.8f, 1.8f);
        send(p, new Net.AnimMsg(23));
        yuji(p, d, l, "Too slow!", false);
        schedule(l, 4, () -> { if (p.isAlive()) { Fx.dust(l, p.position().add(0, 1, 0), col, 1.4f, 10, 0.3, 0.02); Fx.dustRing(l, p.position().add(0, 0.2, 0), col, 1.2f, 16, 0.8); } });
    }

    // ================================================================ Yuji's voice
    static final String[] COMBO_CRY = {"Hah!", "Oraa!", "Take this!", "ORAAA!"};

    /** Yuji shouts: a caption in chat and a gruff voice-like sound (small grunt for combo hits, big shout for named techniques) */
    static void yuji(ServerPlayer p, PlayerData d, ServerLevel l, String line, boolean big) {
        long now = l.getGameTime();
        if (d.character == 2 || sukunaOn(d, now) || !d.active) return;
        if (line != null && now >= d.voiceAt) { d.voiceAt = now + (big ? 15 : 45); say(p, "Yuji: " + line, ChatFormatting.GOLD); }
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_HURT, SoundSource.PLAYERS, big ? 0.9f : 0.45f, big ? 0.7f : 1.1f + l.random.nextFloat() * 0.15f);
        if (big) l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.7f, 0.6f);
    }

    // ================================================================ SHIBUYA INCIDENT (story event)
    static final String[] SH_TITLE = {"", "A SEA OF CURSES", "JOGO: THE VOLCANO", "HANAMI: THE FOREST", "MAHITO: THE SOUL", "DAWN"};

    /** Five waves in a row: a swarm of curses, then Jogo, Hanami and Mahito, one after the other. Each wave starts when the last one is gone. */
    static void shibuyaTick(ServerPlayer p, PlayerData d, ServerLevel l) {
        if (l.dimension() != Level.OVERWORLD) return;
        boolean alive = !l.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(110, 80, 110),
                m -> m.getPersistentData().getBoolean("jjk_shibuya") && m.isAlive()).isEmpty();
        if (alive) return;
        d.shWave++;
        if (d.shWave >= 5) {                                        // survived
            d.shibuya = 3;
            d.cp += 3000; d.sp += 5;
            send(p, new Net.CutsceneMsg(100, "THE VEIL LIFTS"));
            say(p, "You survived the Shibuya Incident.  +3000 CP, +5 SP", ChatFormatting.GOLD);
            award(p, d, "domain");
            sendHub(p, d);
            return;
        }
        send(p, new Net.CutsceneMsg(50, SH_TITLE[d.shWave]));
        if (d.shWave == 1) {
            for (int i = 0; i < 10; i++) {
                double ang = i * Math.PI / 5;
                BlockPos at = l.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        BlockPos.containing(p.getX() + Math.cos(ang) * 14, 0, p.getZ() + Math.sin(ang) * 14));
                net.minecraft.world.entity.Mob m = Curses.spawnAt(l, at, 2, i % 6, d.level, p, true);
                if (m != null) m.getPersistentData().putBoolean("jjk_shibuya", true);
            }
            say(p, "Curses pour out of the station. Hold the line!", ChatFormatting.DARK_PURPLE);
        } else {
            int which = d.shWave == 2 ? 2 : (d.shWave == 3 ? 1 : 3);   // Jogo, Hanami, Mahito
            net.minecraft.world.entity.Mob b = Bosses.spawn(p, l, which);
            if (b != null) b.getPersistentData().putBoolean("jjk_shibuya", true);
        }
    }

    // ================================================================ DEATH PAINTING ARC (story event)
    static final String[] DP_TITLE = {"", "ESO: THE BLOOD", "KECHIZU: THE BRUTE", "CHOSO: THE ELDEST", "THE BROTHERS FALL"};

    /** Eso, then Kechizu, then Choso fights beside the survivors of the Womb: three waves, each starts when the last one is gone. */
    static void deathPaintTick(ServerPlayer p, PlayerData d, ServerLevel l) {
        if (l.dimension() != Level.OVERWORLD) return;
        boolean alive = !l.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(110, 80, 110),
                m -> m.getPersistentData().getBoolean("jjk_dp") && m.isAlive()).isEmpty();
        if (alive) return;
        d.dpWave++;
        if (d.dpWave >= 4) {
            d.deathPaint = 3;
            d.cp += 3500; d.sp += 5;
            send(p, new Net.CutsceneMsg(100, DP_TITLE[4]));
            say(p, "The Death Painting brothers are defeated.  +3500 CP, +5 SP", ChatFormatting.GOLD);
            sendHub(p, d);
            return;
        }
        send(p, new Net.CutsceneMsg(50, DP_TITLE[d.dpWave]));
        int which = d.dpWave == 1 ? 5 : (d.dpWave == 2 ? 6 : 4);
        net.minecraft.world.entity.Mob b = Bosses.spawn(p, l, which);
        if (b != null) b.getPersistentData().putBoolean("jjk_dp", true);
    }

    // ================================================================ The Yuji / Sukuna BLEND
    /** the more you fight with Sukuna's power, the deeper the blend: 50 = Sukuna's reverse-technique trickle heals you, 75 = +15% power,
     *  100 = SUKUNA'S SURGE (15 seconds of speed and strength, then the blend settles back to 60). It slowly fades when you stay in your base form. */
    static void addBlend(ServerPlayer p, PlayerData d, ServerLevel l, int amt) {
        if (d.character == 2 || sukunaOn(d, l.getGameTime())) return;
        int before = d.blend;
        d.blend = Math.min(100, d.blend + amt);
        if (before < 25 && d.blend >= 25) whisper(p, d, l, "I can feel you borrowing me. Do not get used to it.");
        if (before < 50 && d.blend >= 50) { say(p, "BLEND 50: Sukuna's reverse technique trickles into you (slow healing).", ChatFormatting.DARK_RED); whisper(p, d, l, "Consider that a free gift."); }
        if (before < 75 && d.blend >= 75) { say(p, "BLEND 75: your power rises by 15%.", ChatFormatting.DARK_RED); whisper(p, d, l, "Closer... closer. You are almost worth something."); }
        if (d.blend >= 100) {
            d.blend = 60;
            d.surges++;
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 300, 4, false, false, true));
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 300, 3, false, false, true));
            d.energy = maxEnergy(d);
            send(p, new Net.CutsceneMsg(40, "SUKUNA'S SURGE"));
            Fx.column(l, p.position(), Fx.RED, 6.0, 30);
            Fx.shockwave(l, p.position().add(0, 0.2, 0), Fx.CRIMSON, 7.0);
            Fx.bolts(l, p.position().add(0, 1, 0), 10, 4.0);
            l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.8f, 1.6f);
            yuji(p, d, l, "I won't let anyone die!", true);
            whisper(p, d, l, "Take it. Take ALL of it. Show them what we are.");
        }
        sendHub(p, d);
    }

    /** Sukuna comments from inside Yuji, at most once every 15 seconds */
    static void whisper(ServerPlayer p, PlayerData d, ServerLevel l, String line) {
        long now = l.getGameTime();
        if (now < d.whisperAt) return;
        d.whisperAt = now + 300;
        say(p, "Sukuna (inside you): " + line, ChatFormatting.DARK_RED);
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SOUL_ESCAPE, SoundSource.PLAYERS, 0.7f, 0.6f);
    }

    static void blendTick(ServerPlayer p, PlayerData d, ServerLevel l, long now) {
        if (d.blend >= 50 && p.tickCount % 40 == 0 && p.getHealth() < p.getMaxHealth()) {
            p.heal(1f + (d.blend >= 75 ? 1f : 0f));
            Fx.dust(l, p.position().add(0, 1.4, 0), Fx.CRIMSON, 1.0f, 4, 0.3, 0.02);
        }
        if (d.blend > 0 && d.form == 0 && p.tickCount % 600 == 0) { d.blend--; sendHub(p, d); }
    }

    // ================================================================ Perfect Block
    static final float[] FORM_MUL = {1f, 1.25f, 1.6f, 2.0f};
    static final String[] FORM_NAME = {"Base", "SUKUNA'S MARK", "CURSED OVERDRIVE", "BLACK ZONE FORM"};

    /** tap the key a hair before a hit lands: the first 6 ticks are a PERFECT block (no damage, the attacker is staggered, you counter harder);
     *  the next 8 are a normal guard (70% less damage). */
    static void guard(ServerPlayer p, PlayerData d, ServerLevel l, long now) {
        if (now < d.guardAt) return;
        if (d.energy < 5f) { bar(p, "Not enough cursed energy!"); return; }
        d.energy -= 5f;
        d.guardAt = now + 30;
        d.perfectUntil = now + 6;
        d.guardUntil = now + 14;
        send(p, new Net.AnimMsg(27));
        Fx.dustRing(l, p.position().add(0, 1.0, 0), isSk(p) ? Fx.WHITE : Fx.CYAN, 1.2f, 16, 0.8);
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.6f, 1.6f);
    }

    /** returns true when the hit was fully blocked */
    static boolean blockHit(ServerPlayer p, PlayerData d, net.minecraftforge.event.entity.living.LivingHurtEvent e) {
        ServerLevel l = (ServerLevel) p.level();
        long now = l.getGameTime();
        Entity src = e.getSource().getEntity();
        Vec3 c = p.position().add(0, 1.1, 0);
        if (now <= d.perfectUntil) {
            e.setCanceled(true);
            d.guardUntil = 0;
            d.energy = Math.min(maxEnergy(d), d.energy + 20f);
            addBlend(p, d, l, 2);
            d.pblocks++;
            if (p.getRandom().nextInt(3) == 0) whisper(p, d, l, "Tch. Lucky.");
            d.bwBuff = now + 60;                                         // counter window: your next hits are 50% stronger
            Fx.shockwave(l, c, Fx.WHITE, 4.0);
            Fx.shockwave(l, c, Fx.CYAN, 2.5);
            l.sendParticles(ParticleTypes.FLASH, c.x, c.y, c.z, 1, 0, 0, 0, 0);
            l.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 30, 0.4, 0.5, 0.4, 0.4);
            l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.8f, 1.8f);
            l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.4f, 0.8f);
            if (src instanceof LivingEntity le) {
                Vec3 away = flat(le.position().subtract(p.position()));
                le.setDeltaMovement(away.x * 0.9, 0.2, away.z * 0.9); le.hurtMarked = true;
                le.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 5, false, false, false));   // staggered
                Fx.hit(l, mid(le), true);
            }
            send(p, new Net.CutsceneMsg(8, "PERFECT BLOCK"));
            yuji(p, d, l, "Not today!", true);
            bar(p, "PERFECT BLOCK!  counter now (+50%)");
            return true;
        }
        e.setAmount(e.getAmount() * 0.3f);                               // a late guard still helps
        Fx.dustRing(l, c, Fx.BLUE, 1.2f, 12, 0.7);
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.0f, 1.0f);
        return false;
    }

    // ================================================================ Transformations (Yuji's forms)
    static int maxForm(PlayerData d) {
        if (d.level >= 30 && d.fingers >= 10) return 3;
        if (d.level >= 15 || d.fingers >= 6) return 2;
        if (d.level >= 5 || d.fingers >= 2) return 1;
        return 0;
    }

    /** cycles Base -> Sukuna's Mark -> Overdrive -> Black Zone Form -> Base (as far as you have unlocked). Forms drain cursed energy. */
    static void transform(ServerPlayer p, PlayerData d, ServerLevel l, long now) {
        if (now < d.formAt) return;
        if (sukunaOn(d, now) || d.character == 2) { bar(p, "Only Yuji has forms"); return; }
        int mx = maxForm(d);
        if (mx == 0) { bar(p, "Forms unlock at level 5 (or 2 fingers)"); return; }
        int next = d.form >= mx ? 0 : d.form + 1;
        if (next > 0 && d.energy < 50f) { bar(p, "Not enough cursed energy!"); return; }
        if (next > 0) d.energy -= 50f;
        d.form = next;
        d.formAt = now + 100;
        yuji(p, d, l, next == 0 ? "Okay... calm down." : (next == 3 ? "I'll use everything I've got!" : "Let's go!"), true);
        if (next >= 2) whisper(p, d, l, next == 3 ? "Your body is mine to use... let me lend you a little more." : "Kekeke... your cursed energy is roaring.");
        send(p, new Net.AnimMsg(28));
        send(p, new Net.CutsceneMsg(30, next == 0 ? "BASE FORM" : FORM_NAME[next]));
        float[] col = next == 3 ? Fx.RED : (next == 2 ? Fx.ORANGE : Fx.CYAN);
        Fx.column(l, p.position(), col, 6.0, 30);
        Fx.shockwave(l, p.position().add(0, 0.2, 0), col, 6.0);
        Fx.dustRing(l, p.position().add(0, 0.3, 0), col, 1.8f, 40, 3.0);
        Fx.bolts(l, p.position().add(0, 1, 0), 8, 3.5);
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.4f, next == 0 ? 0.8f : 0.6f + 0.3f * next);
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.8f, 1.2f);
        say(p, next == 0 ? "You return to your base form." : "FORM: " + FORM_NAME[next] + "  (x" + FORM_MUL[next] + " power, drains cursed energy)", ChatFormatting.GOLD);
        sendState(p, d, now);
    }

    static void formTick(ServerPlayer p, PlayerData d, ServerLevel l, long now) {
        if (sukunaOn(d, now) || d.character == 2 || l.dimension() == InnerWorld.KEY) { d.form = 0; return; }
        float drain = d.form == 1 ? 0.04f : (d.form == 2 ? 0.12f : 0.2f);
        d.energy -= drain;
        if (d.energy <= 0f) { d.energy = 0f; d.form = 0; bar(p, "Out of cursed energy: back to base form"); sendState(p, d, now); return; }
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, d.form, false, false, false));
        if (d.form >= 2) p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 30, d.form - 2, false, false, false));
        if (p.tickCount % 200 == 0) addBlend(p, d, l, 1);
        if (p.tickCount % 4 == 0) {
            float[] col = d.form == 3 ? Fx.RED : (d.form == 2 ? Fx.ORANGE : Fx.CYAN);
            Fx.dust(l, p.position().add(0, 0.9, 0), col, 1.2f, 3, 0.35, 0.02);
            if (d.form == 3 && p.tickCount % 12 == 0) l.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.getX(), p.getY() + 1, p.getZ(), 4, 0.3, 0.5, 0.3, 0.3);
        }
    }

    // ================================================================ combo routes: what you do while you click changes the attack
    /** in the air: dive kick; sprinting: charging hook; sneaking: low sweep; strafing: side-step counter. returns true if a route was used. */
    static boolean routeYuji(ServerPlayer p, PlayerData d, ServerLevel l, long now) {
        boolean air = !p.onGround() && p.getDeltaMovement().y != 0 && !p.isInWater();
        boolean sprint = p.isSprinting();
        boolean sneak = p.isShiftKeyDown();
        boolean strafe = p.xxa != 0 && !sneak;
        if (!air && !sprint && !sneak && !strafe) return false;
        float m = mult(d, now);
        Vec3 look = p.getLookAngle();
        Vec3 h = flat(look);
        if (air) {                                                       // DIVE KICK
            send(p, new Net.AnimMsg(2));
            p.setDeltaMovement(h.x * 0.9, -1.1, h.z * 0.9); p.hurtMarked = true;
            Fx.trail(l, p.position().add(0, 1, 0), look, 3.0, Fx.CYAN);
            schedule(l, 4, () -> {
                if (!p.isAlive()) return;
                Vec3 g = p.position();
                aoe(l, p, g, 3.2, 6f * m, null);
                Fx.shockwave(l, g.add(0, 0.2, 0), Fx.CYAN, 3.5);
                Fx.dustRing(l, g.add(0, 0.2, 0), Fx.BLUE, 1.5f, 24, 2.2);
                crack(l, g, h, 4);
                l.playSound(null, g.x, g.y, g.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.8f, 1.4f);
                p.fallDistance = 0;
            });
            return true;
        }
        if (sneak) {                                                     // LOW SWEEP
            send(p, new Net.AnimMsg(12));
            Vec3 g = p.position();
            for (LivingEntity le : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(3.2, 0.6, 3.2),
                    x -> x != p && x.isAlive() && !(x instanceof Player) && !x.getPersistentData().getBoolean("jjk_npc"))) {
                dmg(l, p, le, 4.5f * m);
                le.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 3, false, false, false));   // tripped
                le.setDeltaMovement(0, 0.35, 0); le.hurtMarked = true;
                Fx.hit(l, mid(le), false);
            }
            Fx.dustRing(l, g.add(0, 0.2, 0), Fx.CYAN, 1.4f, 30, 2.8);
            Fx.arc(l, g.add(0, 0.3, 0), look, 3.0, -180, 180, Fx.WHITE);
            l.playSound(null, g.x, g.y, g.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.2f, 0.7f);
            return true;
        }
        if (sprint) {                                                    // CHARGING HOOK
            send(p, new Net.AnimMsg(8));
            p.setDeltaMovement(h.x * 1.3, 0.05, h.z * 1.3); p.hurtMarked = true;
            Fx.trail(l, p.position().add(0, 1, 0), h, 3.5, Fx.BLUE);
            Fx.fist(l, p, false, false, 4);
            LivingEntity t = findTarget(p, 4.5);
            if (t != null) {
                dmg(l, p, t, 6f * m);
                Vec3 side = new Vec3(-h.z, 0, h.x);
                t.setDeltaMovement(side.x * 0.6 + h.x * 0.5, 0.15, side.z * 0.6 + h.z * 0.5); t.hurtMarked = true;
                Fx.hit(l, mid(t), true);
                Fx.shockwave(l, mid(t), Fx.CYAN, 2.4);
            }
            l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.0f, 0.8f);
            return true;
        }
        // strafe: SIDE-STEP COUNTER (you slip to the side and hit the target from its flank)
        Vec3 side = new Vec3(-h.z, 0, h.x).scale(p.xxa > 0 ? 1 : -1);
        send(p, new Net.AnimMsg(1));
        p.setDeltaMovement(side.x * 0.9, 0.05, side.z * 0.9); p.hurtMarked = true;
        Fx.trail(l, p.position().add(0, 1, 0), side, 2.5, Fx.WHITE);
        Fx.fist(l, p, true, false, 3);
        LivingEntity t = findTarget(p, 4.5);
        if (t != null) {
            dmg(l, p, t, 5f * m);
            Fx.hit(l, mid(t), false);
            Fx.burst(l, mid(t), Fx.WHITE, 10);
        }
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 1.5f);
        return true;
    }

    // ================================================================ Sukuna: SPIDERWEB (the Burst key while Sukuna is in control)
    static void spiderweb(ServerPlayer p, PlayerData d, ServerLevel l, long now) {
        float m = mult(d, now);
        Vec3 c = p.position().add(0, 1.0, 0);
        send(p, new Net.AnimMsg(19));
        send(p, new Net.CutsceneMsg(14, "SPIDERWEB"));
        // a lattice of cuts through the whole area: lines in many directions at several heights, black core with white edges
        java.util.Random r = new java.util.Random();
        for (int i = 0; i < 14; i++) {
            final double ang = i * Math.PI / 7.0 + r.nextDouble() * 0.2;
            final double hgt = (r.nextDouble() - 0.3) * 2.2;
            final int delay = i / 2;
            schedule(l, delay, () -> {
                Vec3 dirv = new Vec3(Math.cos(ang), (r.nextDouble() - 0.5) * 0.3, Math.sin(ang));
                Fx.slashLine(l, c.add(dirv.scale(-8)).add(0, hgt, 0), dirv, 16, true);
            });
        }
        for (int hit = 0; hit < 2; hit++) {
            schedule(l, hit * 6, () -> {
                for (LivingEntity le : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(8, 3, 8),
                        x -> x != p && x.isAlive() && !(x instanceof Player) && !x.getPersistentData().getBoolean("jjk_npc"))) {
                    dmg(l, p, le, 7f * m);
                    le.setDeltaMovement(0, 0.15, 0); le.hurtMarked = true;
                    Fx.slashX(l, mid(le), true);
                }
            });
        }
        Fx.shockwave(l, c, Fx.WHITE, 8.0);
        Fx.shockwave(l, c, Fx.BLACK, 5.0);
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.6f, 0.5f);
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.8f, 0.7f);
        bar(p, "SPIDERWEB");
    }

    /** CURSED NUKE: you plant your feet, push both palms out and a sphere of cursed energy gathers for 1.3 s (you can still be hit: guard it!),
     *  then it is released as a huge purple-white beam that tears through everything on its line and detonates where it lands. */
    static void cursedNuke(ServerPlayer p, PlayerData d, ServerLevel l, long now) {
        if (now < d.bwAt) { bar(p, "Cursed Nuke recovering..."); return; }
        if (d.energy < 70f) { bar(p, "The Cursed Nuke needs 70 cursed energy"); return; }
        d.energy -= 70f;
        d.bwAt = now + 400;
        d.nukes++;
        final boolean sk = isSk(p);
        final float m = mult(d, now);
        final float[] col = sk ? Fx.CRIMSON : Fx.PURPLE;
        send(p, new Net.AnimMsg(26));
        send(p, new Net.CutsceneMsg(32, "CURSED NUKE"));
        yuji(p, d, l, "MAXIMUM... OUTPUT!", true);
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.6f, 0.5f);
        for (int i = 0; i < 26; i++) {                                    // the sphere gathers: sparks are sucked into it, it grows
            final int k = i;
            schedule(l, i, () -> {
                if (!p.isAlive()) return;
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 3, 9, false, false, false));   // planted
                Vec3 o = p.getEyePosition().add(p.getLookAngle().scale(1.7)).add(0, -0.25, 0);
                Fx.dust(l, o, col, 1.0f + k * 0.1f, 6 + k / 3, 0.12 + 0.012 * k, 0.01);
                Fx.dust(l, o, Fx.WHITE, 0.8f + k * 0.05f, 4, 0.1, 0.01);
                if (k % 4 == 0) Fx.dustRing(l, o, col, 1.2f, 14, 1.6 - 0.05 * k);
                if (k % 6 == 0) l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.5f, 0.6f + 0.04f * k);
            });
        }
        schedule(l, 26, () -> {
            if (!p.isAlive()) return;
            Vec3 from = p.getEyePosition().add(0, -0.25, 0);
            Vec3 dir = p.getLookAngle().normalize();
            HitResult hr = p.pick(46, 1f, false);
            Vec3 end = hr.getLocation();
            double len = Math.max(4.0, from.distanceTo(end));
            Fx.line(l, from, from.add(dir.scale(len)), col, 2.6f, 0.4);
            Fx.line(l, from, from.add(dir.scale(len)), Fx.WHITE, 1.4f, 0.45);
            Fx.line(l, from, from.add(dir.scale(len)), sk ? Fx.BLACK : Fx.CYAN, 3.4f, 0.9);
            for (LivingEntity le : l.getEntitiesOfClass(LivingEntity.class, new AABB(from, from.add(dir.scale(len))).inflate(3.5),
                    x -> x != p && x.isAlive() && !(x instanceof Player) && !x.getPersistentData().getBoolean("jjk_npc"))) {
                Vec3 rel = mid(le).subtract(from);
                double along = rel.dot(dir);
                if (along < -1 || along > len + 1) continue;
                double off = rel.subtract(dir.scale(along)).length();
                if (off > 3.0) continue;
                dmg(l, p, le, 26f * m);
                le.setDeltaMovement(dir.x * 0.9, 0.25, dir.z * 0.9); le.hurtMarked = true;
                Fx.hit(l, mid(le), true);
            }
            Vec3 imp = from.add(dir.scale(len));
            l.explode(p, imp.x, imp.y, imp.z, 3.2f, Level.ExplosionInteraction.NONE);
            Fx.shockwave(l, imp, col, 7.0);
            Fx.shockwave(l, imp, Fx.WHITE, 4.0);
            Fx.column(l, imp.add(0, -1, 0), col, 7.0, 30);
            l.sendParticles(ParticleTypes.EXPLOSION_EMITTER, imp.x, imp.y, imp.z, 1, 0, 0, 0, 0);
            l.sendParticles(ParticleTypes.FLASH, imp.x, imp.y, imp.z, 1, 0, 0, 0, 0);
            p.setDeltaMovement(-dir.x * 0.7, 0.1, -dir.z * 0.7); p.hurtMarked = true;      // recoil
            l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.8f, 0.55f);
            l.playSound(null, imp.x, imp.y, imp.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 1.6f, 0.7f);
            send(p, new Net.CutsceneMsg(24, "ERASED"));
            bar(p, "CURSED NUKE!");
        });
    }

    /** an outward blast of cursed energy: light damage, a short shove and a ring of force; keeps crowds off you. */
    static void cursedBurst(ServerPlayer p, PlayerData d, ServerLevel l, long now) {
        if (now < d.burstAt) { bar(p, "Cursed Burst recovering..."); return; }
        if (d.energy < 40f) { bar(p, "Not enough cursed energy!"); return; }
        d.energy -= 40f;
        d.burstAt = now + 200;
        boolean sk = isSk(p);
        if (sk) { spiderweb(p, d, l, now); return; }
        float m = mult(d, now);
        Vec3 c = p.position().add(0, 0.9, 0);
        for (LivingEntity le : l.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(7, 3, 7),
                x -> x != p && x.isAlive() && !(x instanceof Player) && !x.getPersistentData().getBoolean("jjk_npc"))) {
            Vec3 away = flat(le.position().subtract(p.position()));
            dmg(l, p, le, 5f * m);
            le.setDeltaMovement(away.x * 0.7, 0.3, away.z * 0.7);
            le.hurtMarked = true;
            Fx.hit(l, mid(le), false, sk);
        }
        float[] col = sk ? Fx.BLACK : Fx.CYAN;
        Fx.shockwave(l, c, col, 7.0);
        Fx.shockwave(l, c, sk ? Fx.WHITE : Fx.BLUE, 4.5);
        Fx.dustRing(l, p.position().add(0, 0.2, 0), col, 1.8f, 48, 3.5);
        Fx.column(l, p.position(), col, 5.0, 24);
        Fx.bolts(l, c, 8, 3.5);
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.0f, 1.4f);
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.2f, 0.6f);
        send(p, new Net.AnimMsg(24));
        yuji(p, d, l, "Back off!", true);
        bar(p, "CURSED BURST!");
    }

    // ---------------------------------------------------------------- Reverse Cursed Technique (G)
    static void rct(ServerPlayer p, PlayerData d, ServerLevel l, long now) {
        if (!d.rct) { bar(p, "Learn the Reverse Cursed Technique from Gojo first"); return; }
        if (now < d.rctUntil) { bar(p, "Reverse Cursed Technique recovering..."); return; }
        float cost = 35f;
        if (d.energy < cost) { bar(p, "Not enough cursed energy!"); return; }
        d.energy -= cost;
        d.rctUntil = now + 160;
        p.heal(6f + d.mastery * 0.08f + d.level * 0.2f);
        cleanse(p);
        p.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 80, 2, false, true, true));
        Fx.ring(l, p.position().add(0, 0.2, 0), ParticleTypes.HAPPY_VILLAGER, 24, 0.6);
        l.sendParticles(ParticleTypes.HEART, p.getX(), p.getY() + 1.6, p.getZ(), 4, 0.3, 0.2, 0.3, 0.02);
        send(p, new Net.AnimMsg(6));
        bar(p, "REVERSE CURSED TECHNIQUE");
        sendState(p, d, now);
    }
}
