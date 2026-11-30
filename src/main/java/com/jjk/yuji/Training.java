package com.jjk.yuji;

import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Training: push-ups (press Space when the marker is on the line) while controlling your cursed energy (press the W / A / S / D
 * key that appears on screen). The prompts are drawn and judged on the client (TrainingClient); the server rate-limits them and pays out.
 * More cursed-energy control (ctrl, 0..100) = more max energy, more damage and faster regeneration.
 */
public class Training {
    /** ids: 23 = toggle training (key O), 24 = a push-up was timed right, 25 = a WASD prompt was answered right */
    static void handle(ServerPlayer p, PlayerData d, ServerLevel l, long now, int id) {
        if (id == 23) {
            if (d.training) { d.training = false; ServerLogic.bar(p, "Training finished. Cursed-energy control: " + d.ctrl + "/100"); }
            else if (l.dimension() != Level.OVERWORLD || Spar.inArena(p)) ServerLogic.bar(p, "Train in the overworld");
            else if (!d.active) ServerLogic.bar(p, "Pick a character first (Hub, I)");
            else {
                d.training = true; d.combat = false;
                ServerLogic.bar(p, "TRAINING: Space = push-up when the marker is on the line, W/A/S/D = answer the prompts");
            }
            ServerLogic.sendState(p, d, now);
            ServerLogic.sendHub(p, d);
            return;
        }
        if (!d.training) return;
        if (now - d.trainLast < 5) return;                 // no faster than a human can press
        d.trainLast = now;
        Vec3 c = p.position().add(0, 0.4, 0);
        if (id == 24) {
            d.reps++;
            ServerLogic.addXp(p, d, 2 + d.level / 4);
            d.energy = Math.min(ServerLogic.maxEnergy(d), d.energy + 2f);
            if (d.reps % 5 == 0) raise(p, d, 1);
            if (d.reps % 25 == 0) d.mastery++;
            Fx.dustRing(l, c, Fx.BLUE, 1.2f, 14, 0.7);
        } else {
            ServerLogic.addXp(p, d, 3 + d.level / 3);
            raise(p, d, 2);
            Fx.dust(l, p.position().add(0, 1.0, 0), Fx.CYAN, 1.2f, 16, 0.4, 0.08);
            Fx.column(l, p.position(), Fx.BLUE, 2.4, 8);
        }
        ServerLogic.sendHub(p, d);
    }

    static void raise(ServerPlayer p, PlayerData d, int amt) {
        if (d.ctrl >= 100) return;
        d.ctrl = Math.min(100, d.ctrl + amt);
        if (d.ctrl == 100) ServerLogic.say(p, "Your cursed-energy control is perfect (100/100)!", ChatFormatting.AQUA);
        else if (d.ctrl % 10 == 0) ServerLogic.say(p, "Cursed-energy control " + d.ctrl + "/100: more energy and more power.", ChatFormatting.AQUA);
    }
}
