package com.jjk.yuji;

import net.minecraft.commands.Commands;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.*;

@Mod.EventBusSubscriber(modid = JJKMod.MODID)
public class ServerLogic {

    static class Data {
        float energy = 100f;
        int mastery = 0;
        boolean yuji = false;
        long[] cd = new long[4];
    }

    record Pending(UUID player, UUID target, int dueTick, float dmg) {}

    static final Map<UUID, Data> DATA = new HashMap<>();
    static final List<Pending> PENDING = new ArrayList<>();

    // 0 Divergent Fist, 1 Black Flash, 2 Manji Kick, 3 Focus
    static final float[] COST = {20f, 40f, 25f, 0f};
    static final int[] COOLDOWN = {20, 50, 30, 200};

    static Data get(Player p) { return DATA.computeIfAbsent(p.getUUID(), k -> new Data()); }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("yuji").executes(c -> {
            ServerPlayer p = c.getSource().getPlayerOrException();
            Data d = get(p);
            d.yuji = !d.yuji;
            p.sendSystemMessage(Component.literal(d.yuji
                    ? "Yuji Itadori mode: ON  (Z / X / C / V)" : "Yuji Itadori mode: OFF"));
            return 1;
        }));
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        if (!(e.player instanceof ServerPlayer p)) return;
        Data d = get(p);
        if (d.yuji) d.energy = Math.min(100f, d.energy + 0.2f + d.mastery * 0.01f);
        if (p.tickCount % 5 == 0)
            Net.CH.send(PacketDistributor.PLAYER.with(() -> p), new Net.EnergyMsg(d.energy, d.mastery, d.yuji));
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || PENDING.isEmpty()) return;
        MinecraftServer s = ServerLifecycleHooks.getCurrentServer();
        if (s == null) return;
        Iterator<Pending> it = PENDING.iterator();
        while (it.hasNext()) {
            Pending pe = it.next();
            if (pe.dueTick() > s.getTickCount()) continue;
            it.remove();
            ServerPlayer p = s.getPlayerList().getPlayer(pe.player());
            if (p == null) continue;
            for (ServerLevel l : s.getAllLevels()) {
                Entity t = l.getEntity(pe.target());
                if (t instanceof LivingEntity le && le.isAlive()) {
                    le.hurt(l.damageSources().playerAttack(p), pe.dmg());
                    l.sendParticles(ParticleTypes.ELECTRIC_SPARK, le.getX(), le.getY() + 1, le.getZ(), 25, 0.4, 0.5, 0.4, 0.3);
                    l.playSound(null, le.getX(), le.getY(), le.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1f, 0.7f);
                }
            }
        }
    }

    static LivingEntity findTarget(Player p, double range) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        AABB box = p.getBoundingBox().expandTowards(look.scale(range)).inflate(1.5);
        LivingEntity best = null;
        double bestD = range * range;
        for (Entity e : p.level().getEntities(p, box, x -> x instanceof LivingEntity && x.isAlive())) {
            Vec3 to = e.getEyePosition().subtract(eye);
            double dist = to.lengthSqr();
            if (dist < bestD && to.normalize().dot(look) > 0.85) { best = (LivingEntity) e; bestD = dist; }
        }
        return best;
    }

    static void use(ServerPlayer p, int id) {
        Data d = get(p);
        if (!d.yuji || id < 0 || id > 3) return;
        ServerLevel lvl = (ServerLevel) p.level();
        long now = lvl.getGameTime();
        if (now < d.cd[id]) return;
        if (d.energy < COST[id]) {
            p.displayClientMessage(Component.literal("Not enough cursed energy!"), true);
            return;
        }
        float mult = 1f + d.mastery * 0.1f;
        LivingEntity t;

        switch (id) {
            case 0 -> { // Divergent Fist: hit now + delayed second impact
                t = findTarget(p, 4);
                if (t == null) return;
                float dmg = 6f * mult;
                t.hurt(lvl.damageSources().playerAttack(p), dmg);
                PENDING.add(new Pending(p.getUUID(), t.getUUID(), lvl.getServer().getTickCount() + 8, dmg * 1.3f));
                lvl.sendParticles(ParticleTypes.CRIT, t.getX(), t.getY() + 1, t.getZ(), 20, 0.3, 0.4, 0.3, 0.2);
                lvl.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1f, 0.9f);
                p.displayClientMessage(Component.literal("Divergent Fist!"), true);
            }
            case 1 -> { // Black Flash
                t = findTarget(p, 6);
                if (t == null) return;
                Vec3 dash = p.getLookAngle().scale(1.5);
                p.setDeltaMovement(dash.x, 0.2, dash.z);
                p.hurtMarked = true;
                float chance = Math.min(0.6f, 0.3f + d.mastery * 0.01f);
                boolean flash = p.getRandom().nextFloat() < chance;
                float dmg = 10f * mult;
                if (flash) {
                    dmg *= 2.5f;
                    d.mastery++;
                    lvl.sendParticles(ParticleTypes.ELECTRIC_SPARK, t.getX(), t.getY() + 1, t.getZ(), 80, 0.6, 0.8, 0.6, 0.6);
                    lvl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, t.getX(), t.getY() + 1, t.getZ(), 40, 0.5, 0.7, 0.5, 0.1);
                    lvl.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 1.5f, 0.8f);
                    Net.CH.send(PacketDistributor.PLAYER.with(() -> p), new Net.CutsceneMsg(50, "BLACK FLASH"));
                    p.displayClientMessage(Component.literal("Mastery: " + d.mastery), true);
                } else {
                    lvl.sendParticles(ParticleTypes.CRIT, t.getX(), t.getY() + 1, t.getZ(), 15, 0.3, 0.4, 0.3, 0.2);
                    lvl.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1f, 1f);
                }
                t.hurt(lvl.damageSources().playerAttack(p), dmg);
            }
            case 2 -> { // Manji Kick
                t = findTarget(p, 4);
                if (t == null) return;
                t.hurt(lvl.damageSources().playerAttack(p), 7f * mult);
                Vec3 dir = t.position().subtract(p.position()).normalize();
                t.setDeltaMovement(dir.x * 2.0, 0.5, dir.z * 2.0);
                t.hurtMarked = true;
                lvl.sendParticles(ParticleTypes.EXPLOSION, t.getX(), t.getY() + 1, t.getZ(), 1, 0, 0, 0, 0);
                lvl.playSound(null, t.getX(), t.getY(), t.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1f, 0.8f);
                p.displayClientMessage(Component.literal("Manji Kick!"), true);
            }
            case 3 -> { // Focus: recover cursed energy
                d.energy = Math.min(100f, d.energy + 30f);
                lvl.sendParticles(ParticleTypes.SOUL, p.getX(), p.getY() + 1, p.getZ(), 15, 0.4, 0.6, 0.4, 0.05);
                p.displayClientMessage(Component.literal("Cursed Energy focused"), true);
            }
        }
        d.energy -= COST[id];
        d.cd[id] = now + COOLDOWN[id];
    }
}
