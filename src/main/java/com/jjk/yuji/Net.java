package com.jjk.yuji;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

public class Net {
    private static final String V = "1";
    public static final SimpleChannel CH = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(JJKMod.MODID, "main"), () -> V, V::equals, V::equals);

    public record AbilityMsg(int id) {}
    public record EnergyMsg(float energy, int mastery, boolean yuji) {}
    public record CutsceneMsg(int ticks, String text) {}

    public static void init() {
        int i = 0;
        CH.registerMessage(i++, AbilityMsg.class,
                (AbilityMsg m, FriendlyByteBuf b) -> b.writeVarInt(m.id()),
                (FriendlyByteBuf b) -> new AbilityMsg(b.readVarInt()),
                (AbilityMsg m, Supplier<NetworkEvent.Context> c) -> {
                    NetworkEvent.Context ctx = c.get();
                    ctx.enqueueWork(() -> {
                        ServerPlayer p = ctx.getSender();
                        if (p != null) ServerLogic.use(p, m.id());
                    });
                    ctx.setPacketHandled(true);
                });

        CH.registerMessage(i++, EnergyMsg.class,
                (EnergyMsg m, FriendlyByteBuf b) -> {
                    b.writeFloat(m.energy()); b.writeVarInt(m.mastery()); b.writeBoolean(m.yuji());
                },
                (FriendlyByteBuf b) -> new EnergyMsg(b.readFloat(), b.readVarInt(), b.readBoolean()),
                (EnergyMsg m, Supplier<NetworkEvent.Context> c) -> {
                    NetworkEvent.Context ctx = c.get();
                    ctx.enqueueWork(() -> {
                        ClientState.energy = m.energy();
                        ClientState.mastery = m.mastery();
                        ClientState.yuji = m.yuji();
                    });
                    ctx.setPacketHandled(true);
                });

        CH.registerMessage(i++, CutsceneMsg.class,
                (CutsceneMsg m, FriendlyByteBuf b) -> { b.writeVarInt(m.ticks()); b.writeUtf(m.text()); },
                (FriendlyByteBuf b) -> new CutsceneMsg(b.readVarInt(), b.readUtf()),
                (CutsceneMsg m, Supplier<NetworkEvent.Context> c) -> {
                    NetworkEvent.Context ctx = c.get();
                    ctx.enqueueWork(() -> {
                        ClientState.cutTicks = m.ticks();
                        ClientState.cutMax = Math.max(1, m.ticks());
                        ClientState.cutText = m.text();
                    });
                    ctx.setPacketHandled(true);
                });
    }
}
