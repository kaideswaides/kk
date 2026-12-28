package com.example.stalker;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** Tells one player's screen to do something. */
public class Net {
    public record Fx(int type, String file) {}

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(StalkerMod.ID, "main"), () -> "1", "1"::equals, "1"::equals);

    static void register() {
        CHANNEL.registerMessage(0, Fx.class, (msg, buf) -> { buf.writeInt(msg.type()); buf.writeUtf(msg.file(), 64); },
                buf -> new Fx(buf.readInt(), buf.readUtf(64)),
                (msg, context) -> {
                    context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                            () -> () -> ScreenFx.start(msg.type(), msg.file())));
                    context.get().setPacketHandled(true);
                });
    }

    static void send(ServerPlayer p, int type) { send(p, type, ""); }

    static void send(ServerPlayer p, int type, String file) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Fx(type, file));
    }
}
