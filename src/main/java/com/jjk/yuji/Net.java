package com.jjk.yuji;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class Net {
    private static final String V = "9";
    public static final SimpleChannel CH = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(JJKMod.MODID, "main"), () -> V, V::equals, V::equals);

    // client -> server
    public record AbilityMsg(int id) {}
    public record SelectMsg(int character) {}
    public record TalkMsg(int kind) {}
    public record MenuMsg(int action, int arg) {}
    // server -> client
    public record StateMsg(float energy, float maxEn, int level, int xp, int xpNeed, int mastery, int fingers, int flags, int[] cd) {}
    public record HubMsg(int cp, int sp, int[] ranks, int[] prog, int claimed, int ach) {}
    public record CutsceneMsg(int ticks, String text) {}
    public record AnimMsg(int kind) {}
    public record TalkReplyMsg(String text) {}
    public record CurseTagMsg(int id, int grade, int variant) {}
    public record DealMsg() {}
    public record ScreenFxMsg(int kind, int ticks) {}
    public record DialogMsg(int npc, int entityId, String line) {}
    public record SkinMsg(java.util.UUID id, int mode) {}
    public record DomainMsg(double x, double y, double z, float dx, float dz, int ticks) {}
    public record TrainStateMsg(int ctrl, int reps, int blend) {}
    public record FxStateMsg(int streak, int zoneTicks) {}

    private static <T> BiConsumer<T, Supplier<NetworkEvent.Context>> toServer(BiConsumer<ServerPlayer, T> h) {
        return (m, s) -> {
            NetworkEvent.Context ctx = s.get();
            ctx.enqueueWork(() -> {
                ServerPlayer p = ctx.getSender();
                if (p != null) h.accept(p, m);
            });
            ctx.setPacketHandled(true);
        };
    }

    private static <T> BiConsumer<T, Supplier<NetworkEvent.Context>> toClient(Consumer<T> h) {
        return (m, s) -> {
            NetworkEvent.Context ctx = s.get();
            ctx.enqueueWork(() -> h.accept(m));
            ctx.setPacketHandled(true);
        };
    }

    public static void init() {
        int i = 0;
        CH.registerMessage(i++, AbilityMsg.class,
                (AbilityMsg m, FriendlyByteBuf b) -> b.writeVarInt(m.id()),
                (FriendlyByteBuf b) -> new AbilityMsg(b.readVarInt()),
                Net.<AbilityMsg>toServer((p, m) -> ServerLogic.use(p, m.id())));

        CH.registerMessage(i++, SelectMsg.class,
                (SelectMsg m, FriendlyByteBuf b) -> b.writeVarInt(m.character()),
                (FriendlyByteBuf b) -> new SelectMsg(b.readVarInt()),
                Net.<SelectMsg>toServer((p, m) -> ServerLogic.select(p, m.character())));

        CH.registerMessage(i++, TalkMsg.class,
                (TalkMsg m, FriendlyByteBuf b) -> b.writeVarInt(m.kind()),
                (FriendlyByteBuf b) -> new TalkMsg(b.readVarInt()),
                Net.<TalkMsg>toServer((p, m) -> ServerLogic.talk(p, m.kind())));

        CH.registerMessage(i++, MenuMsg.class,
                (MenuMsg m, FriendlyByteBuf b) -> { b.writeVarInt(m.action()); b.writeVarInt(m.arg()); },
                (FriendlyByteBuf b) -> new MenuMsg(b.readVarInt(), b.readVarInt()),
                Net.<MenuMsg>toServer((p, m) -> ServerLogic.menu(p, m.action(), m.arg())));

        CH.registerMessage(i++, StateMsg.class,
                (StateMsg m, FriendlyByteBuf b) -> {
                    b.writeFloat(m.energy()); b.writeFloat(m.maxEn());
                    b.writeVarInt(m.level()); b.writeVarInt(m.xp()); b.writeVarInt(m.xpNeed());
                    b.writeVarInt(m.mastery()); b.writeVarInt(m.fingers()); b.writeVarInt(m.flags());
                    for (int k = 0; k < ClientState.NA; k++) b.writeVarInt(m.cd()[k]);
                },
                (FriendlyByteBuf b) -> {
                    float e = b.readFloat(), mx = b.readFloat();
                    int lv = b.readVarInt(), xp = b.readVarInt(), xn = b.readVarInt();
                    int ma = b.readVarInt(), fi = b.readVarInt(), fl = b.readVarInt();
                    int[] cd = new int[ClientState.NA];
                    for (int k = 0; k < ClientState.NA; k++) cd[k] = b.readVarInt();
                    return new StateMsg(e, mx, lv, xp, xn, ma, fi, fl, cd);
                },
                Net.<StateMsg>toClient(m -> {
                    ClientState.energy = m.energy(); ClientState.maxEn = m.maxEn();
                    ClientState.level = m.level(); ClientState.xp = m.xp(); ClientState.xpNeed = m.xpNeed();
                    ClientState.mastery = m.mastery(); ClientState.fingers = m.fingers();
                    ClientState.active = (m.flags() & 1) != 0;
                    ClientState.combat = (m.flags() & 2) != 0;
                    ClientState.sukuna = (m.flags() & 4) != 0;
                    ClientState.dfWindow = (m.flags() & 8) != 0;
                    ClientState.soul = (m.flags() & 16) != 0;
                    ClientState.inner = (m.flags() & 32) != 0;
                    ClientState.charYuji = (m.flags() & 64) != 0;
                    ClientState.charSukuna = (m.flags() & 128) != 0;
                    ClientState.rct = (m.flags() & 256) != 0;
                    ClientState.blood = (m.flags() & 512) != 0;
                    ClientState.trapped = (m.flags() & 1024) != 0;
                    ClientState.training = (m.flags() & 2048) != 0;
                    ClientState.zone = (m.flags() & 4096) != 0;
                    ClientState.form = (m.flags() >> 13) & 3;
                    ClientState.cd = m.cd();
                }));

        CH.registerMessage(i++, HubMsg.class,
                (HubMsg m, FriendlyByteBuf b) -> {
                    b.writeVarInt(m.cp()); b.writeVarInt(m.sp()); b.writeVarInt(m.claimed()); b.writeVarInt(m.ach());
                    for (int k = 0; k < 6; k++) b.writeVarInt(m.ranks()[k]);
                    for (int k = 0; k < Missions.NAME.length; k++) b.writeVarInt(m.prog()[k]);
                },
                (FriendlyByteBuf b) -> {
                    int cp = b.readVarInt(), sp = b.readVarInt(), cl = b.readVarInt(), ac = b.readVarInt();
                    int[] rk = new int[6]; int[] pr = new int[Missions.NAME.length];
                    for (int k = 0; k < 6; k++) rk[k] = b.readVarInt();
                    for (int k = 0; k < pr.length; k++) pr[k] = b.readVarInt();
                    return new HubMsg(cp, sp, rk, pr, cl, ac);
                },
                Net.<HubMsg>toClient(m -> {
                    ClientState.cp = m.cp(); ClientState.sp = m.sp(); ClientState.claimed = m.claimed(); ClientState.ach = m.ach();
                    ClientState.ranks = m.ranks(); ClientState.prog = m.prog();
                    if (ClientState.hubRefresh != null) ClientState.hubRefresh.run();
                }));

        CH.registerMessage(i++, CutsceneMsg.class,
                (CutsceneMsg m, FriendlyByteBuf b) -> { b.writeVarInt(m.ticks()); b.writeUtf(m.text()); },
                (FriendlyByteBuf b) -> new CutsceneMsg(b.readVarInt(), b.readUtf()),
                Net.<CutsceneMsg>toClient(m -> {
                    ClientState.cutTicks = m.ticks();
                    ClientState.cutMax = Math.max(1, m.ticks());
                    ClientState.cutText = m.text();
                }));

        CH.registerMessage(i++, AnimMsg.class,
                (AnimMsg m, FriendlyByteBuf b) -> b.writeVarInt(m.kind()),
                (FriendlyByteBuf b) -> new AnimMsg(b.readVarInt()),
                Net.<AnimMsg>toClient(m -> ClientState.setAnim(m.kind())));

        CH.registerMessage(i++, TalkReplyMsg.class,
                (TalkReplyMsg m, FriendlyByteBuf b) -> b.writeUtf(m.text()),
                (FriendlyByteBuf b) -> new TalkReplyMsg(b.readUtf()),
                Net.<TalkReplyMsg>toClient(m -> ClientState.sukunaLine = m.text()));

        CH.registerMessage(i++, CurseTagMsg.class,
                (CurseTagMsg m, FriendlyByteBuf b) -> { b.writeVarInt(m.id()); b.writeVarInt(m.grade()); b.writeVarInt(m.variant()); },
                (FriendlyByteBuf b) -> new CurseTagMsg(b.readVarInt(), b.readVarInt(), b.readVarInt()),
                Net.<CurseTagMsg>toClient(m -> ClientState.CURSES.put(m.id(), new int[]{m.grade(), m.variant()})));

        CH.registerMessage(i++, ScreenFxMsg.class,
                (ScreenFxMsg m, FriendlyByteBuf b) -> { b.writeVarInt(m.kind()); b.writeVarInt(m.ticks()); },
                (FriendlyByteBuf b) -> new ScreenFxMsg(b.readVarInt(), b.readVarInt()),
                Net.<ScreenFxMsg>toClient(m -> {
                    if (m.kind() == 1) { ClientState.bfTicks = m.ticks(); ClientState.bfMax = Math.max(1, m.ticks()); }
                    if (m.kind() == 2) { ClientState.tfTicks = m.ticks(); ClientState.tfMax = Math.max(1, m.ticks()); }
                    if (m.kind() == 3) { ClientState.colTicks = m.ticks(); ClientState.colMax = Math.max(1, m.ticks()); }
                    if (m.kind() == 4) { ClientState.mgTicks = m.ticks(); ClientState.mgMax = Math.max(1, m.ticks()); }
                }));

        CH.registerMessage(i++, DealMsg.class,
                (DealMsg m, FriendlyByteBuf b) -> { },
                (FriendlyByteBuf b) -> new DealMsg(),
                Net.<DealMsg>toClient(m -> ClientState.openDeal = true));

        CH.registerMessage(i++, DialogMsg.class,
                (DialogMsg m, FriendlyByteBuf b) -> { b.writeVarInt(m.npc()); b.writeVarInt(m.entityId()); b.writeUtf(m.line()); },
                (FriendlyByteBuf b) -> new DialogMsg(b.readVarInt(), b.readVarInt(), b.readUtf()),
                Net.<DialogMsg>toClient(m -> {
                    ClientState.sukunaLine = m.line();
                    ClientState.dialogEntity = m.entityId();
                    ClientState.openDialog = m.npc();
                }));

        CH.registerMessage(i++, SkinMsg.class,
                (SkinMsg m, FriendlyByteBuf b) -> { b.writeUUID(m.id()); b.writeVarInt(m.mode()); },
                (FriendlyByteBuf b) -> new SkinMsg(b.readUUID(), b.readVarInt()),
                Net.<SkinMsg>toClient(m -> {
                    if (m.mode() == 0) ClientState.SKINS.remove(m.id()); else ClientState.SKINS.put(m.id(), m.mode());
                }));

        CH.registerMessage(i++, DomainMsg.class,
                (DomainMsg m, FriendlyByteBuf b) -> { b.writeDouble(m.x()); b.writeDouble(m.y()); b.writeDouble(m.z());
                    b.writeFloat(m.dx()); b.writeFloat(m.dz()); b.writeVarInt(m.ticks()); },
                (FriendlyByteBuf b) -> new DomainMsg(b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(), b.readFloat(), b.readVarInt()),
                Net.<DomainMsg>toClient(m -> {
                    ClientState.domActive = true; ClientState.domAge = 0; ClientState.domMax = Math.max(1, m.ticks());
                    ClientState.domX = m.x(); ClientState.domY = m.y(); ClientState.domZ = m.z();
                    ClientState.domDx = m.dx(); ClientState.domDz = m.dz();
                }));

        CH.registerMessage(i++, TrainStateMsg.class,
                (TrainStateMsg m, FriendlyByteBuf b) -> { b.writeVarInt(m.ctrl()); b.writeVarInt(m.reps()); b.writeVarInt(m.blend()); },
                (FriendlyByteBuf b) -> new TrainStateMsg(b.readVarInt(), b.readVarInt(), b.readVarInt()),
                Net.<TrainStateMsg>toClient(m -> { ClientState.ctrl = m.ctrl(); ClientState.reps = m.reps(); ClientState.blend = m.blend(); }));

        CH.registerMessage(i++, FxStateMsg.class,
                (FxStateMsg m, FriendlyByteBuf b) -> { b.writeVarInt(m.streak()); b.writeVarInt(m.zoneTicks()); },
                (FriendlyByteBuf b) -> new FxStateMsg(b.readVarInt(), b.readVarInt()),
                Net.<FxStateMsg>toClient(m -> { ClientState.bfStreak = m.streak(); ClientState.zoneLeft = m.zoneTicks(); ClientState.zoneMax = Math.max(ClientState.zoneMax, m.zoneTicks()); if (m.zoneTicks() <= 0) ClientState.zoneMax = 0; }));
    }
}
