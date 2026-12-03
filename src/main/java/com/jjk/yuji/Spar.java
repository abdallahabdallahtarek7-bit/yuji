package com.jjk.yuji;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Spar system. Talk to Gojo, Nanami, Megumi, Nobara or Maki and say "fight me": the friend's double steps forward with
 * their own techniques, the original hides for the duration. Kill the double to win (XP + CP). A spar is never lethal for
 * you: if a hit would kill you, the spar is simply lost. Dialog ids: 1 Gojo, 4 Nanami, 5 Megumi, 6 Nobara, 7 Maki.
 */
@Mod.EventBusSubscriber(modid = JJKMod.MODID)
public class Spar {
    //                                    0  Gojo  2  3  Nanami Megumi Nobara Maki
    static final double[] HP    = {0, 380, 0, 0, 300, 270, 260, 330, 470};
    static final double[] DMG   = {0, 6, 0, 0, 6, 4, 5, 7, 8};
    static final double[] SPEED = {0, 0.34, 0, 0, 0.30, 0.31, 0.30, 0.38, 0.37};
    static final int[] XP       = {0, 160, 0, 0, 110, 100, 100, 130, 220};
    static final float[][] COLOR = {Fx.WHITE, Fx.BLUE, Fx.WHITE, Fx.WHITE, Fx.GOLD, Fx.TEAL, Fx.ORANGE, Fx.GREEN, Fx.WHITE};
    static final int MAX_SECONDS = 180;

    static final String[] INTRO = {null,
        "Oh? You want to fight me? Cute. I'll go easy on you... a little.", null, null,
        "...Very well. One round. Don't make me work overtime.",
        "Tch. Fine. Don't complain when my shikigami bite.",
        "Ha! Finally! Come here, I'll hammer you flat!",
        "Heh. Show me you can swing something harder than words.",
        "Hm. Come, kid. Don't hold back: hit what is inside, not what is outside."};
    static final String[] WIN = {null,
        "Not bad at all, Itadori! You're getting scary.", null, null,
        "Acceptable. Your guard has improved.",
        "...You win. Don't let it go to your head.",
        "Ow! Okay, okay, you win this one!",
        "Good. That was a real fight.",
        "Not bad. Again. The soul is not learned in one fight."};
    static final String[] LOSE = {null,
        "Haha! Too slow, Itadori. Try again!", null, null,
        "Premature. Come back when you are ready.",
        "Is that all? Come back when you can actually hit me.",
        "Hah! Too easy! Again?",
        "Not yet. Train more.",
        "Too soft. Again."};

    // ---------------------------------------------------------------- arena: every spar is fought on a closed stone platform high above the world
    static final int ARENA_Y = 262, ARENA_R = 14, WALL_H = 9;
    static final Map<UUID, BlockPos> ARENA = new HashMap<>();
    static final Map<UUID, UUID> ORIG = new HashMap<>();           // owner -> the original NPC that stepped aside
    static final Map<UUID, double[]> RETURN = new HashMap<>();   // x, y, z, yaw, pitch

    public static boolean inArena(ServerPlayer p) { return ARENA.containsKey(p.getUUID()); }

    static void setB(ServerLevel l, int x, int y, int z, net.minecraft.world.level.block.state.BlockState s) {
        l.setBlock(new BlockPos(x, y, z), s, 2);
    }

    static void buildArena(ServerLevel l, BlockPos c) {
        net.minecraft.world.level.block.state.BlockState air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        net.minecraft.world.level.block.state.BlockState a = net.minecraft.world.level.block.Blocks.DEEPSLATE_TILES.defaultBlockState();
        net.minecraft.world.level.block.state.BlockState b = net.minecraft.world.level.block.Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        net.minecraft.world.level.block.state.BlockState wall = net.minecraft.world.level.block.Blocks.BLACKSTONE.defaultBlockState();
        net.minecraft.world.level.block.state.BlockState red = net.minecraft.world.level.block.Blocks.RED_NETHER_BRICKS.defaultBlockState();
        for (int dx = -ARENA_R - 1; dx <= ARENA_R + 1; dx++)
            for (int dz = -ARENA_R - 1; dz <= ARENA_R + 1; dz++) {
                boolean edge = Math.abs(dx) > ARENA_R || Math.abs(dz) > ARENA_R;
                int x = c.getX() + dx, z = c.getZ() + dz;
                setB(l, x, ARENA_Y, z, edge ? wall : (((dx + dz) & 1) == 0 ? a : b));
                for (int y = 1; y <= WALL_H; y++) setB(l, x, ARENA_Y + y, z, edge ? wall : air);
                setB(l, x, ARENA_Y + WALL_H + 1, z, air);
            }
        for (int d = -6; d <= 6; d++) {            // red fighting ring on the floor
            setB(l, c.getX() + d, ARENA_Y, c.getZ() + 8, red);
            setB(l, c.getX() + d, ARENA_Y, c.getZ() - 8, red);
        }
        for (int sx : new int[]{-ARENA_R, ARENA_R})
            for (int sz : new int[]{-ARENA_R, ARENA_R}) {
                for (int y = 1; y <= 5; y++) setB(l, c.getX() + sx, ARENA_Y + y, c.getZ() + sz, net.minecraft.world.level.block.Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
                setB(l, c.getX() + sx, ARENA_Y + 6, c.getZ() + sz, net.minecraft.world.level.block.Blocks.SEA_LANTERN.defaultBlockState());
            }
    }

    static void clearArena(ServerLevel l, BlockPos c) {
        net.minecraft.world.level.block.state.BlockState air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        for (int dx = -ARENA_R - 1; dx <= ARENA_R + 1; dx++)
            for (int dz = -ARENA_R - 1; dz <= ARENA_R + 1; dz++)
                for (int y = 0; y <= WALL_H + 1; y++) setB(l, c.getX() + dx, ARENA_Y + y, c.getZ() + dz, air);
    }

    // ---------------------------------------------------------------- helpers
    static List<Mob> partners(ServerLevel l, ServerPlayer p) {
        String id = p.getUUID().toString();
        return l.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(96),
                m -> m.getPersistentData().getInt("jjk_spar") > 0 && id.equals(m.getPersistentData().getString("jjk_spar_owner")));
    }

    static Mob main(ServerLevel l, ServerPlayer p) {
        for (Mob m : partners(l, p))
            if (m.getPersistentData().getBoolean("jjk_spar_main") && m.isAlive()) return m;
        return null;
    }

    static Mob findNpc(ServerPlayer p, int npc) {
        List<Mob> list = p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(14),
                m -> m.getPersistentData().getBoolean("jjk_npc") && m.getPersistentData().getInt("jjk_var") == ServerLogic.npcVar(npc)
                        && !m.getPersistentData().getBoolean("jjk_spar_hidden"));
        return list.isEmpty() ? null : list.get(0);
    }

    static boolean ownerHasMain(ServerLevel l, Mob npc, String owner) {
        return !l.getEntitiesOfClass(Mob.class, npc.getBoundingBox().inflate(128),
                m -> m.getPersistentData().getBoolean("jjk_spar_main") && m.isAlive()
                        && owner.equals(m.getPersistentData().getString("jjk_spar_owner"))).isEmpty();
    }

    static void restore(Mob npc) {
        npc.setInvisible(false);
        npc.setCustomNameVisible(true);
        npc.getPersistentData().remove("jjk_spar_hidden");
        npc.getPersistentData().remove("jjk_spar_owner");
    }

    /** NPCs that are hidden but whose double no longer fights (spar over, owner logged out...) come back. */
    static void restoreOrphans(ServerPlayer p, ServerLevel l) {
        for (Mob npc : l.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(64),
                m -> m.getPersistentData().getBoolean("jjk_spar_hidden")))
            if (!ownerHasMain(l, npc, npc.getPersistentData().getString("jjk_spar_owner"))) restore(npc);
    }

    static void end(ServerPlayer p, ServerLevel l) {
        String id = p.getUUID().toString();
        for (Mob m : partners(l, p))
            if (!m.getPersistentData().getBoolean("jjk_spar_main") || m.isAlive()) m.discard();
        for (Mob npc : l.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(128),
                m -> m.getPersistentData().getBoolean("jjk_spar_hidden") && id.equals(m.getPersistentData().getString("jjk_spar_owner"))))
            restore(npc);
        // the original NPC is far below now (we fought in the sky arena): look it up by id and bring it back
        UUID on = ORIG.remove(p.getUUID());
        if (on != null && l.getEntity(on) instanceof Mob origNpc) restore(origNpc);
        BlockPos ar = ARENA.remove(p.getUUID());
        double[] ret = RETURN.remove(p.getUUID());
        if (ar != null) {
            for (Mob m : l.getEntitiesOfClass(Mob.class, new net.minecraft.world.phys.AABB(ar.getX() - 20, ARENA_Y - 2, ar.getZ() - 20, ar.getX() + 20, ARENA_Y + 14, ar.getZ() + 20),
                    m -> m.getPersistentData().getInt("jjk_spar") > 0)) m.discard();
            if (ret != null) p.teleportTo(l, ret[0], ret[1], ret[2], (float) ret[3], (float) ret[4]);
            p.fallDistance = 0;
            clearArena(l, ar);
        }
    }

    static ServerPlayer owner(ServerLevel l, String id) {
        try { return l.getServer().getPlayerList().getPlayer(UUID.fromString(id)); }
        catch (IllegalArgumentException ex) { return null; }
    }

    static void hurt(ServerLevel l, ServerPlayer p, Mob m, float amount) {
        p.hurt(l.damageSources().mobAttack(m), amount);
    }

    static void msg(ServerPlayer p, int npc, String s) {
        p.displayClientMessage(Component.literal(ServerLogic.NPC_NAME[npc].split(" ")[0] + ": " + s).withStyle(ServerLogic.NPC_COL[npc]), true);
    }

    static double distToLine(Vec3 a, Vec3 dir, Vec3 pt) {
        Vec3 ap = pt.subtract(a);
        return ap.subtract(dir.scale(ap.dot(dir))).length();
    }

    // ---------------------------------------------------------------- start / end
    /** Called from the dialog ("fight me!"). Returns the friend's reply. */
    public static String start(ServerPlayer p, PlayerData d, ServerLevel l, int npc) {
        if (npc < 1 || npc > 8 || HP[npc] <= 0) return "...";
        if (l.dimension() != Level.OVERWORLD) return "Not here. Take this outside.";
        if (main(l, p) != null) return "We're already fighting, idiot!";
        Mob orig = findNpc(p, npc);
        if (orig == null) return "...";
        Entity e = EntityType.VINDICATOR.create(l);
        if (!(e instanceof Mob m)) return "...";

        // the sky arena sits above the player's own column, so it is always inside loaded chunks
        BlockPos center = new BlockPos(p.getBlockX(), ARENA_Y, p.getBlockZ());
        buildArena(l, center);
        ARENA.put(p.getUUID(), center);
        RETURN.put(p.getUUID(), new double[]{p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot()});
        p.teleportTo(l, center.getX() + 0.5, ARENA_Y + 1, center.getZ() - 8.5, 0f, 0f);
        p.fallDistance = 0;
        Vec3 spot = new Vec3(center.getX() + 0.5, ARENA_Y + 1, center.getZ() + 8.5);
        m.moveTo(spot.x, spot.y, spot.z, 180f, 0f);

        double lv = 1.0 + d.level * 0.04;
        Bosses.attr(m, Attributes.MAX_HEALTH, HP[npc] * lv);
        m.setHealth(m.getMaxHealth());
        Bosses.attr(m, Attributes.ATTACK_DAMAGE, DMG[npc] * (1.0 + d.level * 0.02));
        Bosses.attr(m, Attributes.MOVEMENT_SPEED, SPEED[npc]);
        Bosses.attr(m, Attributes.FOLLOW_RANGE, 48);
        Bosses.attr(m, Attributes.KNOCKBACK_RESISTANCE, 0.35);
        m.setCustomName(Component.literal("[Spar] " + ServerLogic.NPC_NAME[npc]).withStyle(ServerLogic.NPC_COL[npc]));
        m.setCustomNameVisible(true);
        m.setPersistenceRequired();
        CompoundTag t = m.getPersistentData();
        t.putInt("jjk_var", ServerLogic.npcVar(npc));          // drawn with the friend's skin
        t.putInt("jjk_spar", npc);
        t.putString("jjk_spar_owner", p.getUUID().toString());
        t.putBoolean("jjk_spar_main", true);
        m.setTarget(p);
        l.addFreshEntity(m);

        ORIG.put(p.getUUID(), orig.getUUID());
        orig.setInvisible(true);                // the original steps aside while the double fights
        orig.setCustomNameVisible(false);
        orig.getPersistentData().putBoolean("jjk_spar_hidden", true);
        orig.getPersistentData().putString("jjk_spar_owner", p.getUUID().toString());

        Fx.dustRing(l, m.position().add(0, 0.2, 0), COLOR[npc], 1.6f, 28, 1.3);
        l.playSound(null, m.getX(), m.getY(), m.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.2f, 0.7f);
        ServerLogic.say(p, "SPAR! Defeat " + ServerLogic.NPC_NAME[npc] + " for XP. It is never lethal for you: a deadly hit just ends the spar.", ChatFormatting.YELLOW);
        return INTRO[npc];
    }

    /** The player would have died: the spar is lost, nobody gets hurt. */
    public static void lose(ServerPlayer p, PlayerData d, ServerLevel l) {
        Mob m = main(l, p);
        int npc = m == null ? 0 : m.getPersistentData().getInt("jjk_spar");
        if (npc > 0) ServerLogic.say(p, ServerLogic.NPC_NAME[npc] + ": " + LOSE[npc], ServerLogic.NPC_COL[npc]);
        ServerLogic.say(p, "You lost the spar. Train and try again!", ChatFormatting.GRAY);
        p.setHealth(Math.max(4f, p.getHealth()));
        end(p, l);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent e) {
        LivingEntity le = e.getEntity();
        if (le.level().isClientSide() || !(le.level() instanceof ServerLevel l)) return;
        CompoundTag t = le.getPersistentData();
        if (!t.getBoolean("jjk_spar_main")) return;
        ServerPlayer sp = owner(l, t.getString("jjk_spar_owner"));
        if (sp == null) return;
        int npc = t.getInt("jjk_spar");
        PlayerData d = ServerLogic.get(sp);
        int xp = XP[npc] + d.level * 4, cp = 60 + npc * 10;
        ServerLogic.addXp(sp, d, xp);
        d.cp += cp;
        d.spars++;
        ServerLogic.say(sp, ServerLogic.NPC_NAME[npc] + ": " + WIN[npc], ServerLogic.NPC_COL[npc]);
        ServerLogic.say(sp, "Spar won!  +" + xp + " XP, +" + cp + " CP", ChatFormatting.GOLD);
        Fx.dust(l, le.position().add(0, 1, 0), COLOR[npc], 1.8f, 40, 0.6, 0.25);
        ServerLogic.award(sp, d, "first_spar");
        if (npc == 8) {
            d.yukiWins++;
            if (d.yukiWins >= 3 && !d.soul) {
                d.soul = true;
                ServerLogic.say(sp, "Yuki: ...There. You felt it. That is the soul. Your strikes are different now.", ChatFormatting.LIGHT_PURPLE);
                ServerLogic.say(sp, "SOUL awakened! Your strikes changed: grab-and-cut, ground cuts thrown at a marked target, scissor flurry, soul sever.  Y = Soul Strike, U = Soul Sense", ChatFormatting.AQUA);
                ServerLogic.award(sp, d, "soul_strikes");
            } else if (!d.soul) ServerLogic.say(sp, "Soul training: " + d.yukiWins + "/3 wins against Yuki.", ChatFormatting.LIGHT_PURPLE);
        }
        end(sp, l);
        ServerLogic.sendHub(sp, d);
    }

    @SubscribeEvent
    public static void onDrops(LivingDropsEvent e) {
        if (e.getEntity().getPersistentData().getInt("jjk_spar") > 0) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onXp(LivingExperienceDropEvent e) {
        if (e.getEntity().getPersistentData().getInt("jjk_spar") > 0) e.setCanceled(true);
    }

    // ---------------------------------------------------------------- the friend's techniques (once per second)
    public static void act(ServerPlayer p, PlayerData d, ServerLevel l) {
        restoreOrphans(p, l);
        Mob m = main(l, p);
        if (m == null) {
            for (Mob left : partners(l, p)) left.discard();    // stray minions of a finished spar
            return;
        }
        CompoundTag t = m.getPersistentData();
        int n = t.getInt("jjk_t") + 1;
        t.putInt("jjk_t", n);
        if (l.dimension() != Level.OVERWORLD || m.distanceTo(p) > 70 || n > MAX_SECONDS) {
            ServerLogic.say(p, "The spar ended in a draw.", ChatFormatting.GRAY);
            end(p, l);
            return;
        }
        if (m.getTarget() == null) m.setTarget(p);
        for (Mob w : partners(l, p)) {                          // minions: lifetime + target
            CompoundTag wt = w.getPersistentData();
            if (!wt.getBoolean("jjk_spar_minion")) continue;
            int life = wt.getInt("jjk_life") - 1;
            if (life <= 0) { w.discard(); continue; }
            wt.putInt("jjk_life", life);
            if (w.getTarget() == null) w.setTarget(p);
        }

        int npc = t.getInt("jjk_spar");
        double dist = m.distanceTo(p);
        boolean low = m.getHealth() < m.getMaxHealth() * 0.5f;
        float[] c = COLOR[npc];
        Vec3 pc = p.position().add(0, 1.0, 0), mc = m.position().add(0, 1.4, 0);
        switch (npc) {
            case 1 -> { // Gojo: Blue, Red, Hollow Purple
                if (n % 4 == 0 && dist > 3 && dist < 22) {   // BLUE: an orb forms in his hand, then it pulls you in (perfect-block or dash out of it)
                    msg(p, npc, "CURSED TECHNIQUE LAPSE: BLUE");
                    ServerLogic.send(p, new Net.CutsceneMsg(10, "BLUE"));
                    Fx.dust(l, mc.add(ServerLogic.flat(pc.subtract(mc)).scale(1.0)), Fx.BLUE, 2.4f, 26, 0.25, 0.01);
                    Fx.dustRing(l, mc, Fx.BLUE, 1.4f, 20, 0.7);
                    ServerLogic.schedule(l, 8, () -> {
                        if (!m.isAlive() || !p.isAlive()) return;
                        Vec3 to = ServerLogic.flat(m.position().subtract(p.position()));
                        p.setDeltaMovement(to.x * 1.1, 0.25, to.z * 1.1); p.hurtMarked = true;
                        Fx.dustRing(l, p.position().add(0, 0.2, 0), Fx.BLUE, 1.6f, 24, 1.2);
                        Fx.dust(l, p.position().add(0, 1, 0), Fx.BLUE, 1.8f, 24, 0.5, 0.2);
                        hurt(l, p, m, 4f);
                    });
                }
                if (n % 6 == 3 && dist < 12) {               // RED: a red orb, then it blasts you away
                    msg(p, npc, "CURSED TECHNIQUE REVERSAL: RED");
                    ServerLogic.send(p, new Net.CutsceneMsg(10, "RED"));
                    Fx.dust(l, mc.add(ServerLogic.flat(pc.subtract(mc)).scale(1.0)), Fx.RED, 2.4f, 26, 0.25, 0.01);
                    ServerLogic.schedule(l, 8, () -> {
                        if (!m.isAlive() || !p.isAlive()) return;
                        Vec3 away = ServerLogic.flat(p.position().subtract(m.position()));
                        p.setDeltaMovement(away.x * 1.8, 0.45, away.z * 1.8); p.hurtMarked = true;
                        Fx.burst(l, p.position().add(0, 1, 0), Fx.RED, 14);
                        Fx.shockwave(l, p.position().add(0, 0.2, 0), Fx.RED, 2.8);
                        hurt(l, p, m, 6f);
                    });
                }
                if (low && n % 10 == 5 && dist < 30) {       // HOLLOW PURPLE: telegraph, then a beam
                    final Vec3 from = mc;
                    final Vec3 dir = pc.subtract(mc).normalize();
                    Fx.dust(l, from.add(dir.scale(1.2)), Fx.PURPLE, 2.6f, 30, 0.4, 0.02);
                    Fx.line(l, from, from.add(dir.scale(8)), Fx.PURPLE, 0.8f, 1.2);
                    msg(p, npc, "HOLLOW... PURPLE!");
                    ServerLogic.send(p, new Net.CutsceneMsg(30, "HOLLOW PURPLE"));
                    Fx.dustRing(l, from.add(dir.scale(1.2)), Fx.BLUE, 1.4f, 16, 0.9);      // blue and red orbs merging into purple
                    Fx.dustRing(l, from.add(dir.scale(1.2)), Fx.RED, 1.4f, 16, 0.9);
                    ServerLogic.schedule(l, 24, () -> {
                        if (!m.isAlive() || !p.isAlive()) return;
                        Fx.line(l, from, from.add(dir.scale(26)), Fx.PURPLE, 1.8f, 0.45);
                        Fx.line(l, from, from.add(dir.scale(26)), Fx.WHITE, 0.9f, 0.9);
                        l.playSound(null, m.getX(), m.getY(), m.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 1.3f, 0.6f);
                        if (distToLine(from, dir, p.position().add(0, 1, 0)) < 2.2) {
                            hurt(l, p, m, 14f);
                            Fx.burst(l, p.position().add(0, 1, 0), Fx.PURPLE, 16);
                        }
                    });
                }
            }
            case 4 -> { // Nanami: Ratio Technique 7:3, Collapse, Overtime
                if (n % 3 == 0 && dist < 5) {               // a golden line marks the 7:3 weak point; the strike lands a beat later (block it!)
                    Fx.line(l, m.position().add(0, 1.2, 0), pc, Fx.GOLD, 1.0f, 0.3);
                    Fx.dust(l, pc, Fx.GOLD, 1.8f, 12, 0.25, 0.01);
                    ServerLogic.send(p, new Net.CutsceneMsg(8, "RATIO  7 : 3"));
                    msg(p, npc, "RATIO TECHNIQUE: 7:3");
                    ServerLogic.schedule(l, 8, () -> {
                        if (!m.isAlive() || !p.isAlive() || m.distanceTo(p) > 6) return;
                        Fx.burst(l, p.position().add(0, 1, 0), Fx.GOLD, 12);
                        p.hurt(l.damageSources().indirectMagic(m, m), 5f);    // the weak point: ignores armour
                    });
                }
                if (n % 9 == 4 && dist < 7) {                // COLLAPSE
                    Fx.dustRing(l, m.position().add(0, 0.2, 0), Fx.GOLD, 1.5f, 30, 3.0);
                    Fx.shockwave(l, m.position().add(0, 0.2, 0), Fx.GOLD, 3.5);
                    if (dist < 3.8) {
                        hurt(l, p, m, 7f);
                        Vec3 away = ServerLogic.flat(p.position().subtract(m.position()));
                        p.setDeltaMovement(away.x * 1.2, 0.4, away.z * 1.2); p.hurtMarked = true;
                    }
                    msg(p, npc, "COLLAPSE!");
                }
                if (low && !t.getBoolean("jjk_ot")) {         // OVERTIME
                    t.putBoolean("jjk_ot", true);
                    m.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 600, 1, false, false));
                    m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 600, 0, false, false));
                    Fx.dust(l, m.position().add(0, 1, 0), Fx.GOLD, 1.8f, 40, 0.6, 0.1);
                    msg(p, npc, "Overtime. I'll finish this.");
                }
            }
            case 5 -> { // Megumi: Divine Dogs, Nue
                long dogs = partners(l, p).stream().filter(x -> x.getPersistentData().getBoolean("jjk_spar_minion")).count();
                if (n % 8 == 2 && dogs < 2) {
                    for (int i = 0; i < 2; i++) {
                        Entity e = EntityType.WOLF.create(l);
                        if (!(e instanceof Mob w)) continue;
                        w.moveTo(m.getX() + (i == 0 ? 1.2 : -1.2), m.getY(), m.getZ(), 0f, 0f);
                        Bosses.attr(w, Attributes.MAX_HEALTH, 14);
                        w.setHealth(14f);
                        Bosses.attr(w, Attributes.ATTACK_DAMAGE, 3 + d.level * 0.05);
                        Bosses.attr(w, Attributes.MOVEMENT_SPEED, 0.42);
                        w.setCustomName(Component.literal("Divine Dog").withStyle(ChatFormatting.DARK_GRAY));
                        w.setCustomNameVisible(true);
                        CompoundTag wt = w.getPersistentData();
                        wt.putInt("jjk_spar", npc);
                        wt.putString("jjk_spar_owner", p.getUUID().toString());
                        wt.putBoolean("jjk_spar_minion", true);
                        wt.putInt("jjk_life", 25);
                        w.setTarget(p);
                        l.addFreshEntity(w);
                        Fx.dust(l, w.position().add(0, 0.5, 0), Fx.TEAL, 1.4f, 14, 0.4, 0.05);
                    }
                    msg(p, npc, "DIVINE DOGS!");
                }
                if (n % 10 == 6 && dist < 28) {              // NUE: lightning at your feet
                    final Vec3 at = p.position();
                    Fx.dustRing(l, at.add(0, 0.1, 0), Fx.BLUE, 1.5f, 24, 2.2);
                    Fx.dust(l, at.add(0, 5, 0), Fx.CYAN, 2.0f, 16, 0.4, 0.02);
                    msg(p, npc, "NUE!");
                    ServerLogic.schedule(l, 20, () -> {
                        if (!m.isAlive() || !p.isAlive()) return;
                        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(l);
                        if (bolt != null) { bolt.moveTo(at.x, at.y, at.z); bolt.setVisualOnly(true); l.addFreshEntity(bolt); }
                        if (p.position().distanceToSqr(at) < 9) hurt(l, p, m, 8f);
                    });
                }
            }
            case 6 -> { // Nobara: nails, Resonance, Hairpin
                if (n % 3 == 0 && dist > 4 && dist < 24) {   // NAIL SHOT
                    Fx.line(l, mc, pc, Fx.ORANGE, 0.9f, 0.45);
                    Fx.burst(l, pc, Fx.ORANGE, 8);
                    hurt(l, p, m, 4f);
                    msg(p, npc, "HAMMER AND NAILS!");
                }
                if (n % 7 == 4 && dist < 26) {               // RESONANCE: the straw doll marks your spot
                    final Vec3 at = p.position();
                    Fx.dustRing(l, at.add(0, 0.1, 0), Fx.PINK, 1.5f, 24, 1.6);
                    msg(p, npc, "RESONANCE!");
                    ServerLogic.schedule(l, 24, () -> {
                        if (!m.isAlive() || !p.isAlive()) return;
                        Fx.burst(l, at.add(0, 1, 0), Fx.PINK, 16);
                        Fx.shockwave(l, at.add(0, 0.2, 0), Fx.PINK, 3.0);
                        l.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION, at.x, at.y + 1, at.z, 2, 0.3, 0.3, 0.3, 0);
                        if (p.position().distanceToSqr(at) < 9) hurt(l, p, m, 9f);
                    });
                }
                if (low && n % 12 == 6 && dist < 12) {       // HAIRPIN
                    final Vec3 at = p.position();
                    Fx.dustRing(l, at.add(0, 0.1, 0), Fx.GOLD, 1.5f, 30, 3.0);
                    msg(p, npc, "HAIRPIN!");
                    ServerLogic.schedule(l, 16, () -> {
                        if (!m.isAlive() || !p.isAlive()) return;
                        Fx.shockwave(l, at.add(0, 0.2, 0), Fx.GOLD, 4.0);
                        if (p.position().distanceToSqr(at) < 16) hurt(l, p, m, 10f);
                    });
                }
            }
            case 7 -> { // Maki: spear slashes, dashes, Playful Cloud combo
                if (n % 2 == 0 && dist < 4.5) {              // SPEAR SLASH
                    hurt(l, p, m, 5f);
                    Fx.arc(l, mc, ServerLogic.flat(pc.subtract(mc)), 2.6, -80, 80, Fx.GREEN);
                    Fx.burst(l, pc, Fx.GREEN, 8);
                    l.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1f, 1.1f);
                }
                if (n % 5 == 1 && dist > 5 && dist < 18) {   // DASH: closes the gap in a blink
                    Vec3 to = ServerLogic.flat(p.position().subtract(m.position()));
                    m.setDeltaMovement(to.x * 1.6, 0.2, to.z * 1.6); m.hurtMarked = true;
                    Fx.trail(l, m.position().add(0, 1, 0), to, 3.5, Fx.GREEN);
                }
                if (n % 11 == 5 && dist < 7) {               // PLAYFUL CLOUD: three quick hits
                    msg(p, npc, "PLAYFUL CLOUD!");
                    for (int i = 0; i < 3; i++) {
                        final int k = i;
                        ServerLogic.schedule(l, i * 6, () -> {
                            if (!m.isAlive() || !p.isAlive() || m.distanceTo(p) > 7) return;
                            hurt(l, p, m, 4f);
                            Fx.arc(l, m.position().add(0, 1.3, 0), ServerLogic.flat(p.position().subtract(m.position())), 2.4,
                                    k % 2 == 0 ? -90 : 90, k % 2 == 0 ? 90 : -90, Fx.GREEN);
                            Fx.burst(l, p.position().add(0, 1, 0), Fx.GREEN, 6);
                        });
                    }
                }
            }
            case 8 -> { // Yuki: Star Rage leaps, Garuda dive, Bomb
                if (n % 5 == 2 && dist > 4 && dist < 20) {       // STAR RAGE: huge leap at you
                    Vec3 to = ServerLogic.flat(p.position().subtract(m.position()));
                    m.setDeltaMovement(to.x * 1.5, 0.7, to.z * 1.5); m.hurtMarked = true;
                    Fx.trail(l, m.position().add(0, 1, 0), to, 4.0, Fx.WHITE);
                    msg(p, npc, "STAR RAGE!");
                }
                if (n % 9 == 4 && dist < 24) {                   // GARUDA: a diving line of force
                    final Vec3 from = mc;
                    final Vec3 dir = pc.subtract(mc).normalize();
                    Fx.line(l, from, from.add(dir.scale(10)), Fx.GOLD, 0.9f, 1.0);
                    msg(p, npc, "GARUDA!");
                    ServerLogic.schedule(l, 14, () -> {
                        if (!m.isAlive() || !p.isAlive()) return;
                        Fx.line(l, from, from.add(dir.scale(16)), Fx.WHITE, 1.6f, 0.4);
                        Fx.line(l, from, from.add(dir.scale(16)), Fx.GOLD, 1.2f, 0.6);
                        if (distToLine(from, dir, p.position().add(0, 1, 0)) < 2.0) { hurt(l, p, m, 9f); Fx.burst(l, p.position().add(0, 1, 0), Fx.GOLD, 12); }
                    });
                }
                if (low && n % 8 == 5 && dist < 12) {            // BOMB: mass slam
                    final Vec3 at = m.position();
                    Fx.dustRing(l, at.add(0, 0.1, 0), Fx.WHITE, 1.5f, 30, 3.5);
                    msg(p, npc, "BOMB!");
                    ServerLogic.schedule(l, 16, () -> {
                        if (!m.isAlive() || !p.isAlive()) return;
                        Fx.shockwave(l, at.add(0, 0.2, 0), Fx.GOLD, 4.5);
                        if (p.position().distanceToSqr(at) < 20) {
                            hurt(l, p, m, 10f);
                            Vec3 away = ServerLogic.flat(p.position().subtract(at));
                            p.setDeltaMovement(away.x * 1.5, 0.5, away.z * 1.5); p.hurtMarked = true;
                        }
                    });
                }
            }
            default -> { }
        }
    }
}
