package com.jjk.yuji;

import net.minecraft.ChatFormatting;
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
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.*;

@Mod.EventBusSubscriber(modid = JJKMod.MODID)
public class ServerLogic {

    // 0 Strike Rush, 1 Divergent Fist / Black Flash, 2 Manji Kick, 3 Focus, 4 Dismantle,
    // 5 Cleave, 6 Fuga, 7 Domain Expansion, 8 Soul Strike, 9 Soul Sense
    static final float[] COST = {25f, 20f, 25f, 0f, 15f, 30f, 60f, 100f, 30f, 25f};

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
    static float maxEnergy(PlayerData d) { return 100f + d.level * 5f + d.ranks[1] * 15f + d.fingers * 12f; }
    static int xpNeed(int level) { return 50 + level * 30; }

    static float mult(PlayerData d, long now) {
        float m = (1f + d.mastery * 0.03f + d.level * 0.04f) * (1f + d.fingers * 0.08f) * (1f + d.ranks[0] * 0.06f);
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
        int[] cd = new int[10];
        for (int i = 0; i < 10; i++) cd[i] = (int) Math.max(0, d.cd[i] - now);
        int window = 16 + 2 * d.ranks[3];
        int fl = (d.active ? 1 : 0) | (d.combat ? 2 : 0) | (sukunaOn(d, now) ? 4 : 0)
                | ((now - d.dfTime >= 5 && now - d.dfTime <= window) ? 8 : 0)
                | (d.soul ? 16 : 0) | (p.level().dimension() == InnerWorld.KEY ? 32 : 0)
                | (d.character == 1 ? 64 : 0) | (d.character == 2 ? 128 : 0);
        send(p, new Net.StateMsg(d.energy, maxEnergy(d), d.level, d.xp, xpNeed(d.level), d.mastery, d.fingers, fl, cd));
    }

    public static void sendHub(ServerPlayer p, PlayerData d) {
        d.ranks[5] = d.soul ? 1 : 0;
        int[] prog = {d.kills, d.kills2, d.bf, d.bearer, d.fingers, d.ruinsFound, d.mastery, d.level};
        send(p, new Net.HubMsg(d.cp, d.sp, d.ranks.clone(), prog, d.claimed));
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
        say(p, "[JJK] Press G for the Jujutsu Hub (fighters, skill tree, missions, shop, Inner World). K = combat mode.", ChatFormatting.LIGHT_PURPLE);
        sendHub(p, d);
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
    public static void onHurt(LivingHurtEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            PlayerData d = get(p);
            if (d.active && d.ranks[2] > 0) e.setAmount(e.getAmount() * (1f - 0.04f * d.ranks[2]));
        }
    }

    /** ~20% chance Sukuna takes over when a strong enemy would kill you. */
    @SubscribeEvent
    public static void onDamage(LivingDamageEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        PlayerData d = get(p);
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
            InnerWorld.enter(p, d);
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
        if (d.active) {
            boolean inner = lvl.dimension() == InnerWorld.KEY;
            float regen = 0.25f + d.level * 0.01f + d.mastery * 0.005f + d.fingers * 0.03f;
            if (p.isShiftKeyDown() && p.onGround() && !sukunaOn(d, now)) { // hold Shift: charge cursed energy
                regen *= 5f;
                Fx.charge(lvl, p.position(), p.tickCount, d.character == 2);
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
                sendHub(p, d);
            }
            if (p.tickCount % 10 == 0) {
                if (d.combat) p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, 1, false, false, false));
                if (sk) {
                    p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 30, 1, false, false, false));
                    p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 30, 1, false, false, false));
                }
            }
            if (!inner) {
                if (p.tickCount % 80 == 0) Curses.trySpawn(p, d, lvl);
                if (p.tickCount % 400 == 0) Ruins.tick(p, d, lvl);
                if (p.tickCount % 40 == 0) Ruins.checkFound(p, d, lvl);
            }
            if (p.tickCount % 20 == 0) Curses.bossAct(p, lvl);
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

    // ---------------- hub / Sukuna ----------------

    public static void select(ServerPlayer p, int ch) {
        PlayerData d = get(p);
        if (ch == 0) {
            d.active = true;
            d.character = 1;
            say(p, "Yuji Itadori selected. Hunt curses, level up, find Sukuna's fingers!", ChatFormatting.LIGHT_PURPLE);
        } else if (ch == 1) {
            d.active = true;
            if (d.fingers > 0) d.character = 2;
            talk(p, 1);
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
        send(p, new Net.ScreenFxMsg(2, 60));   // transformation: Yuji -> markings appear -> Sukuna
        send(p, new Net.AnimMsg(13));
        if (cinematic) {
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(l);
            if (bolt != null) {
                bolt.moveTo(p.getX(), p.getY(), p.getZ());
                bolt.setVisualOnly(true);
                l.addFreshEntity(bolt);
            }
            send(p, new Net.CutsceneMsg(45, "SOMETHING IS WRONG..."));
            schedule(l, 45, () -> send(p, new Net.CutsceneMsg(70, title)));
            schedule(l, 45, () -> say(p, "Sukuna: Kekeke... Move aside, brat.", ChatFormatting.DARK_RED));
        } else {
            send(p, new Net.CutsceneMsg(70, title));
        }
        if (!d.soul) {
            d.soul = true;
            schedule(l, 120, () -> {
                say(p, "Yuji has mastered SOUL PERCEPTION!  Y = Soul Strike, U = Soul Sense", ChatFormatting.AQUA);
                sendHub(p, d);
            });
        }
    }

    public static void eatFinger(ServerPlayer p) {
        PlayerData d = get(p);
        d.active = true;
        if (d.fingers >= 20) { bar(p, "All 20 fingers already consumed."); return; }
        d.fingers++;
        ServerLevel l = (ServerLevel) p.level();
        if (d.fingers == 20) {
            d.heianPending = true;
            possess(p, d, l, 180, "HEIAN ERA: RYOMEN SUKUNA", true);
            say(p, "All 20 fingers... the King of Curses is whole again.", ChatFormatting.DARK_RED);
        } else if (d.fingers == 1) {
            send(p, new Net.CutsceneMsg(70, "SUKUNA AWAKENS"));
            say(p, "Something stirs inside you... press M (or the hub) to talk to Sukuna.", ChatFormatting.DARK_RED);
        } else {
            say(p, "Finger " + d.fingers + "/20 consumed. Your power (and Sukuna's favor) grows.", ChatFormatting.DARK_RED);
        }
        if (d.fingers % 5 == 0 && d.fingers < 20) say(p, "Your strikes evolved! (combo tier " + (d.fingers / 5) + ")", ChatFormatting.GOLD);
        if (d.fingers == 2) say(p, "Unlocked: Dismantle (R)", ChatFormatting.RED);
        if (d.fingers == 5) say(p, "Unlocked: Cleave (H)", ChatFormatting.RED);
        if (d.fingers == 8) say(p, "Unlocked: Fuga (J)", ChatFormatting.RED);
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
        PlayerData d = get(p);
        long now = p.level().getGameTime();
        String line;
        if (d.fingers <= 0) {
            line = "...(Only silence. You have not eaten a finger yet.)";
        } else if (kind == 0) {
            line = TALK[Math.min(6, (d.fingers - 1) / 3)];
        } else if (sukunaOn(d, now)) {
            line = "I'm already here, brat.";
        } else if (now < d.sukunaCd) {
            line = "Not yet. Even I need to rest.";
        } else if (p.getRandom().nextFloat() < d.fingers / 20f) {
            line = "Kekeke... Fine. Let me show you how it's done.";
            possess(p, d, (ServerLevel) p.level(), 25 + Math.min(60, d.fingers * 3), "SUKUNA", false);
        } else {
            line = "Not enough fingers. Bring me more, and I'll consider it.";
        }
        send(p, new Net.TalkReplyMsg(line));
        say(p, "Sukuna: " + line, ChatFormatting.DARK_RED);
        sendHub(p, d);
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
            if (arg >= 0 && arg < 8 && (d.claimed & (1 << arg)) == 0) {
                int[] prog = {d.kills, d.kills2, d.bf, d.bearer, d.fingers, d.ruinsFound, d.mastery, d.level};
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
                            if (r == null) { bar(p, "No Cursed Ruin known yet - explore the overworld"); ok = false; }
                            else say(p, "Nearest Cursed Ruin: x=" + r.pos.getX() + " z=" + r.pos.getZ()
                                    + "  (" + (int) Math.sqrt(r.pos.distSqr(p.blockPosition())) + " blocks away)", ChatFormatting.DARK_PURPLE);
                        }
                    }
                    if (ok) { d.cp -= price; bar(p, "Bought " + Missions.SHOP_NAME[arg]); }
                }
            }
        } else if (action == 4) {
            if (d.fingers < 1) bar(p, "Eat a Sukuna Finger first");
            else InnerWorld.enter(p, d);
        } else if (action == 5) {
            InnerWorld.leave(p, d);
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
        if (id < 0 || id > 9) return;

        boolean sk = sukunaOn(d, now) || d.character == 2;
        if (id == 4 && d.fingers < 2 && !sk) { bar(p, "Dismantle: eat 2 Sukuna Fingers"); return; }
        if (id == 5 && d.fingers < 5 && !sk) { bar(p, "Cleave: eat 5 Sukuna Fingers"); return; }
        if (id == 6 && d.fingers < 8 && !sk) { bar(p, "Fuga: eat 8 Sukuna Fingers"); return; }
        if (id == 7 && d.mastery < 100 && !sk) { bar(p, "Domain Expansion: reach Mastery 100 (now " + d.mastery + ")"); return; }
        if ((id == 8 || id == 9) && !d.soul) { bar(p, "Soul skills unlock after Sukuna takes over your body once"); return; }

        float m = mult(d, now);
        int window = 16 + 2 * d.ranks[3];
        boolean follow = id == 1 && now - d.dfTime >= 5 && now - d.dfTime <= window;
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
            case 7 -> domain(p, lvl, m);
            case 8 -> soulStrike(p, lvl, m);
            default -> soulSense(p, lvl);
        };
        if (!ok) return;
        d.energy -= cost;
        int cdv = (int) (ClientState.CD_MAX[id] * Math.max(0.4f, 1f - d.level * 0.01f - d.ranks[4] * 0.04f));
        d.cd[id] = now + (follow ? 60 : cdv);
        sendState(p, d, now);
    }

    static boolean strikeRush(ServerPlayer p, ServerLevel l, float m) {
        LivingEntity t = findTarget(p, 5);
        if (t == null) { bar(p, "No target in range"); return false; }
        send(p, new Net.AnimMsg(3));
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1f, 1.5f);
        for (int i = 0; i < 8; i++) schedule(l, i * 2, () -> rushHit(p, t, l, 2.5f * m));
        schedule(l, 18, () -> rushKick(p, t, l, 9f * m));
        bar(p, "STRIKE RUSH!");
        return true;
    }

    static void rushHit(ServerPlayer p, LivingEntity t, ServerLevel l, float d) {
        if (!t.isAlive() || !p.isAlive()) return;
        Vec3 diff = t.position().subtract(p.position());
        Vec3 h = flat(diff);
        double dist = Math.sqrt(diff.x * diff.x + diff.z * diff.z);
        if (dist > 2.0) { p.setDeltaMovement(h.x * 0.8, 0.05, h.z * 0.8); p.hurtMarked = true; }
        l.sendParticles(ModParticles.CURSED.get(), p.getX(), p.getY() + 0.5, p.getZ(), 5, 0.25, 0.3, 0.25, 0.04);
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
        t.setDeltaMovement(dir.x * 3.5, 0.7, dir.z * 3.5);
        t.hurtMarked = true;
        p.setDeltaMovement(dir.x * 0.8, 0.25, dir.z * 0.8);
        p.hurtMarked = true;
        Fx.hit(l, mid(t), true);
        l.sendParticles(ParticleTypes.EXPLOSION, t.getX(), t.getY() + 1, t.getZ(), 2, 0.2, 0.2, 0.2, 0);
        l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.3f, 0.7f);
        send(p, new Net.AnimMsg(2));
        bar(p, "FLYING KICK!");
    }

    static boolean divergentFist(ServerPlayer p, PlayerData d, ServerLevel l, long now, float m) {
        LivingEntity t = findTarget(p, 4.5);
        if (t == null) { bar(p, "No target in range"); return false; }
        float dm = 7f * m;
        Vec3 dir = flat(t.position().subtract(p.position()));
        p.setDeltaMovement(dir.x * 0.6, 0.05, dir.z * 0.6); p.hurtMarked = true;
        dmg(l, p, t, dm);
        d.dfTime = now;
        schedule(l, 8, () -> {
            if (t.isAlive()) {
                dmg(l, p, t, dm * 1.3f);
                Fx.hit(l, mid(t), true);
                l.sendParticles(ParticleTypes.ELECTRIC_SPARK, t.getX(), t.getY() + 1, t.getZ(), 25, 0.4, 0.5, 0.4, 0.3);
                l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1f, 0.6f);
            }
        });
        Fx.hit(l, mid(t), false);
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1f, 0.9f);
        send(p, new Net.AnimMsg(1));
        bar(p, "DIVERGENT FIST! (press X again right after for BLACK FLASH)");
        return true;
    }

    static boolean blackFlash(ServerPlayer p, PlayerData d, ServerLevel l, float m) {
        LivingEntity t = findTarget(p, 7);
        if (t == null) { bar(p, "No target in range"); return false; }
        Vec3 look = p.getLookAngle();
        Vec3 dir = flat(look);
        p.setDeltaMovement(dir.x * 1.4, 0.2, dir.z * 1.4);
        p.hurtMarked = true;
        dmg(l, p, t, 22f * m * (1f + 0.1f * d.ranks[3]));
        // anime "hit-stop": the target freezes for a beat, then is launched
        t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 7, 9, false, false, false));
        schedule(l, 7, () -> {
            if (!t.isAlive()) return;
            t.setDeltaMovement(dir.x * 2.4, 0.5, dir.z * 2.4);
            t.hurtMarked = true;
        });
        d.mastery++;
        d.bf++;
        d.dfTime = -1000;
        Fx.blackFlash(l, mid(t));
        l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 1.5f, 0.8f);
        l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.6f, 1.6f);
        send(p, new Net.ScreenFxMsg(1, 16));
        send(p, new Net.AnimMsg(4));
        bar(p, "Black Flash!  Mastery: " + d.mastery);
        sendHub(p, d);
        return true;
    }

    static boolean manjiKick(ServerPlayer p, ServerLevel l, float m) {
        LivingEntity t = findTarget(p, 4.5);
        if (t == null) { bar(p, "No target in range"); return false; }
        dmg(l, p, t, 8f * m);
        Vec3 dir = flat(t.position().subtract(p.position()));
        t.setDeltaMovement(dir.x * 2.2, 0.5, dir.z * 2.2);
        t.hurtMarked = true;
        Fx.hit(l, mid(t), true);
        l.sendParticles(ParticleTypes.EXPLOSION, t.getX(), t.getY() + 1, t.getZ(), 1, 0, 0, 0, 0);
        l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1f, 0.8f);
        send(p, new Net.AnimMsg(12));
        bar(p, "MANJI KICK!");
        return true;
    }

    static boolean focus(ServerPlayer p, PlayerData d, ServerLevel l) {
        d.energy = Math.min(maxEnergy(d), d.energy + 35f);
        Fx.aura(l, p.position(), 18);
        Fx.ring(l, p.position().add(0, 0.2, 0), ModParticles.CURSED.get(), 20, 0.3);
        send(p, new Net.AnimMsg(6));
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
            dmg(l, p, (LivingEntity) e, 8f * m);
            Fx.hit(l, mid(e), false);
        }
        Fx.slashLine(l, eye.add(0, -0.3, 0), look, 10);
        l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.2f, 0.6f);
        send(p, new Net.AnimMsg(5));
        bar(p, "DISMANTLE!");
        return true;
    }

    static boolean cleave(ServerPlayer p, ServerLevel l, float m) {
        LivingEntity t = findTarget(p, 7);
        if (t == null) { bar(p, "No target in range"); return false; }
        dmg(l, p, t, 6f * m + t.getMaxHealth() * 0.3f);
        Fx.slashX(l, mid(t));
        Fx.hit(l, mid(t), true);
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
        HitResult hr = p.pick(40, 1f, false);
        Vec3 pos = hr.getLocation();
        Vec3 from = p.getEyePosition().add(0, -0.2, 0);
        Vec3 dir = pos.subtract(from);
        double len = dir.length();
        for (double s = 0; s < len; s += 0.5) {
            Vec3 pt = from.add(dir.scale(s / Math.max(0.01, len)));
            l.sendParticles(ParticleTypes.FLAME, pt.x, pt.y, pt.z, 2, 0.1, 0.1, 0.1, 0.02);
            l.sendParticles(ModParticles.RED.get(), pt.x, pt.y, pt.z, 1, 0.05, 0.05, 0.05, 0.02);
        }
        l.explode(p, pos.x, pos.y, pos.z, 2.5f, Level.ExplosionInteraction.NONE);
        AABB box = new AABB(pos.x - 6, pos.y - 4, pos.z - 6, pos.x + 6, pos.y + 4, pos.z + 6);
        for (LivingEntity le : l.getEntitiesOfClass(LivingEntity.class, box, x -> x != p && x.isAlive() && !(x instanceof Player))) {
            dmg(l, p, le, 14f * m);
            le.setSecondsOnFire(6);
        }
        l.sendParticles(ParticleTypes.FLAME, pos.x, pos.y + 1, pos.z, 120, 1.5, 1.2, 1.5, 0.15);
        Fx.ring(l, pos, ModParticles.RED.get(), 32, 0.6);
        Fx.ring(l, pos.add(0, 0.5, 0), ParticleTypes.FLAME, 24, 0.5);
        l.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.6f, 0.7f);
        bar(p, "FUGA!");
    }

    /** Malevolent Shrine: the shrine itself, the platform and the camera cuts are drawn client-side (DomainClient). */
    static boolean domain(ServerPlayer p, ServerLevel l, float m) {
        Vec3 face = flat(p.getLookAngle());
        if (face.lengthSqr() < 0.01) face = new Vec3(0, 0, 1);
        Domain dm = new Domain();
        dm.owner = p.getUUID(); dm.x = p.getX(); dm.y = p.getY(); dm.z = p.getZ();
        dm.dx = (float) face.x; dm.dz = (float) face.z;
        dm.ticks = 100; dm.dmg = 3.5f * m;
        DOMAINS.add(dm);
        Net.DomainMsg msg = new Net.DomainMsg(dm.x, dm.y, dm.z, dm.dx, dm.dz, 100);
        Net.CH.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(dm.x, dm.y, dm.z, 96, l.dimension())), msg);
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

    /**
     * 4-hit combo: right jab -> left jab -> uppercut -> spin-kick finisher, each with a dash.
     * It evolves with every 5 Sukuna fingers eaten (tier 0-4): cursed-energy trails, Dismantle slashes,
     * launch + slam follow-up, and finally slashes on every hit.
     */
    static void combo(ServerPlayer p, PlayerData d, ServerLevel l, long now) {
        if (now - d.lastClick < 4) return;
        if (now - d.lastClick > 14) d.comboStep = 0;
        d.lastClick = now;
        int step = d.comboStep % 4;
        d.comboStep++;
        int tier = Math.min(4, d.fingers / 5);
        boolean sk = sukunaOn(d, now);
        if (sk) tier = Math.max(tier, 3);
        int[] kinds = {1, 8, 11, 12};
        int kind = kinds[step];
        Vec3 look = p.getLookAngle();
        Vec3 h = flat(look);
        double dash = step == 3 ? 0.95 : (step == 2 ? 0.55 : 0.65);
        p.setDeltaMovement(h.x * dash, step == 2 ? 0.32 : 0.05, h.z * dash);
        p.hurtMarked = true;
        send(p, new Net.AnimMsg(kind));
        LivingEntity t = findTarget(p, 3.8 + tier * 0.4);
        if (t == null) {
            l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8f, 1.1f + 0.1f * step);
            if (tier >= 1) Fx.slashLine(l, p.getEyePosition().add(0, -0.4, 0), look, 2.5 + tier * 0.6);
            return;
        }
        float m = mult(d, now) * (1f + 0.12f * tier);
        float[] base = {3.5f, 3.5f, 4.5f, 7f};
        dmg(l, p, t, base[step] * m);
        Vec3 c = mid(t);
        Fx.hit(l, c, step == 3);
        if (tier >= 1) l.sendParticles(ModParticles.CURSED.get(), c.x, c.y, c.z, 8 + tier * 4, 0.35, 0.4, 0.35, 0.1);
        if (tier >= 4 || (tier >= 2 && step == 3)) {      // Dismantle slashes
            Fx.slashLine(l, p.getEyePosition().add(0, -0.3, 0), look, 6 + tier);
            Fx.slashX(l, c);
            AABB box = t.getBoundingBox().inflate(2.0);
            for (LivingEntity le : l.getEntitiesOfClass(LivingEntity.class, box, x -> x != p && x != t && x.isAlive() && !(x instanceof Player)))
                dmg(l, p, le, base[step] * m * 0.5f);
        }
        switch (step) {
            case 2 -> { // uppercut: launch the target
                t.setDeltaMovement(h.x * 0.3, 0.75 + tier * 0.1, h.z * 0.3);
                t.hurtMarked = true;
                if (tier >= 3) schedule(l, 10, () -> { // slam them back down
                    if (!t.isAlive()) return;
                    t.setDeltaMovement(h.x * 0.2, -1.6, h.z * 0.2);
                    t.hurtMarked = true;
                    schedule(l, 4, () -> {
                        if (!t.isAlive()) return;
                        dmg(l, p, t, 6f * m);
                        Fx.ring(l, t.position().add(0, 0.2, 0), ModParticles.RED.get(), 24, 0.5);
                        Fx.hit(l, mid(t), true);
                        l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.8f, 1.3f);
                    });
                });
            }
            case 3 -> { // spin-kick finisher
                t.setDeltaMovement(look.x * 1.6, 0.45, look.z * 1.6);
                t.hurtMarked = true;
                l.sendParticles(ParticleTypes.EXPLOSION, t.getX(), t.getY() + 1, t.getZ(), 1, 0, 0, 0, 0);
            }
            default -> {
                if (tier >= 3 && step == 1) schedule(l, 3, () -> { // extra follow-up jab
                    if (t.isAlive()) { dmg(l, p, t, 2.5f * m); Fx.hit(l, mid(t), false); }
                });
            }
        }
        d.energy = Math.min(maxEnergy(d), d.energy + 2f);
        l.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1f, 1f + 0.1f * step);
    }
}
