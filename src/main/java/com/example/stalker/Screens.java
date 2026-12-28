package com.example.stalker;

import com.mojang.authlib.GameProfile;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/** Things that happen to your screen and your chat. */
@Mod.EventBusSubscriber(modid = StalkerMod.ID)
public class Screens {
    private record Later(long when, Runnable what) {}
    private static final List<Later> QUEUE = new ArrayList<>();
    private static final String[] NAMES = {"Hushed_", "it_sees_u", "Tom_", "behind_you", "Elias"};
    private static final String[] REPLIES = {"who are you talking to", "i can hear you", "say it again",
            "they can't see that message", "turn around", "no", "i was here first"};
    private static final String[] ALL = {"username", "warning", "achievement", "glitch", "deathmsg", "coords",
            "hotbar", "screenshot", "replacement", "doppel"};

    private static void later(ServerPlayer p, int ticks, Runnable what) {
        QUEUE.add(new Later(p.server.overworld().getGameTime() + ticks, what));
    }

    /** Called now and then by the paranoia system. */
    static void random(ServerPlayer p) {
        if (!Config.UI_EVENTS.get()) return;
        List<String> open = new ArrayList<>();
        for (String name : ALL) if (Stage.allows(p, name)) open.add(name);
        if (!open.isEmpty()) run(p, open.get(p.getRandom().nextInt(open.size())));
    }

    private static Component red(String text) {
        return Component.literal(text).withStyle(ChatFormatting.DARK_RED);
    }

    private static <T> T pick(ServerPlayer p, T[] from) { return from[p.getRandom().nextInt(from.length)]; }

    static boolean run(ServerPlayer p, String name) {
        switch (name) {
            case "username" -> username(p);
            case "warning" -> {
                p.connection.send(new ClientboundSetTitlesAnimationPacket(5, 40, 15));
                p.connection.send(new ClientboundSetTitleTextPacket(red("DO NOT TURN AROUND")));
                Advance.only(p, "warning");
            }
            case "achievement" -> { // a real toast, taken back a few seconds later
                Advance.only(p, "found");
                later(p, 120, () -> {
                    Advance.take(p, "found");
                    Advance.only(p, "falseach");
                });
            }
            case "glitch" -> {
                Net.send(p, 0);
                Advance.only(p, "glitch");
            }
            case "deathmsg" -> {
                String who = p.server.getPlayerList().getPlayers().stream().filter(o -> o != p)
                        .map(o -> o.getGameProfile().getName()).findAny().orElse(p.getGameProfile().getName());
                p.sendSystemMessage(Component.literal(who + " was slain by HUSHWRAITH"));
                Advance.only(p, "deathmsg");
            }
            case "coords" -> {
                p.sendSystemMessage(red("I know where you are: " + p.getBlockX() + " " + p.getBlockY() + " " + p.getBlockZ()));
                Advance.only(p, "coords");
            }
            case "reply" -> reply(p);
            case "hotbar" -> {
                Net.send(p, 1);
                Advance.only(p, "hotbar");
            }
            case "screenshot" -> { return photo(p); }
            case "replacement" -> { return Events.replacement(p.serverLevel(), p); }
            case "doppel" -> { return Haunts.doppelganger(p.serverLevel(), p); }
            default -> { return false; }
        }
        return true;
    }

    /** It steps up behind you, your game takes a real picture, and the print lands at your feet. */
    private static boolean photo(ServerPlayer p) {
        var level = p.serverLevel();
        var back = p.getLookAngle().multiply(-1, 0, -1).normalize();
        var side = new net.minecraft.world.phys.Vec3(-back.z, 0, back.x);
        for (double off : new double[]{0.8, -0.8, 0}) {
            for (double range : new double[]{2.6, 2.0, 1.4}) {
                var spot = p.position().add(back.scale(range)).add(side.scale(off));
                for (int dy : new int[]{0, 1, -1}) {
                    var at = net.minecraft.core.BlockPos.containing(spot.x, p.getY() + dy + 0.1, spot.z);
                    if (level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty()
                            || !level.getBlockState(at).getCollisionShape(level, at).isEmpty()
                            || !level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty()) continue;
                    var e = Director.summonAt(level, p, new net.minecraft.world.phys.Vec3(spot.x, at.getY(), spot.z));
                    if (e == null) return false;
                    e.apparition(StalkerEntity.Mode.PHOTO, p);
                    String file = "hushwraith_" + System.currentTimeMillis() + ".png";
                    Net.send(p, 2, file);
                    later(p, 80, () -> {
                        var print = new net.minecraft.world.item.ItemStack(StalkerMod.PHOTO.get());
                        print.getOrCreateTag().putString("file", file);
                        print.setHoverName(Component.literal("A photograph of you"));
                        var drop = p.drop(print, false, false);
                        if (drop != null) drop.setDeltaMovement(0, 0.1, 0);
                        Advance.only(p, "screenshot");
                    });
                    return true;
                }
            }
        }
        return false;
    }

    /** A stranger in the player list for five seconds. */
    private static void username(ServerPlayer p) {
        String name = pick(p, NAMES);
        GameProfile profile = new GameProfile(UUID.randomUUID(), name);
        var fake = FakePlayerFactory.get(p.serverLevel(), profile);
        p.connection.send(new ClientboundPlayerInfoUpdatePacket(
                EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER,
                        ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED), List.of(fake)));
        p.sendSystemMessage(Component.literal(name + " joined the game").withStyle(ChatFormatting.YELLOW));
        later(p, 100, () -> {
            p.connection.send(new ClientboundPlayerInfoRemovePacket(List.of(profile.getId())));
            p.sendSystemMessage(Component.literal(name + " left the game").withStyle(ChatFormatting.YELLOW));
        });
        Advance.only(p, "username");
    }

    private static void reply(ServerPlayer p) {
        String text = pick(p, REPLIES);
        later(p, 50, () -> {
            p.sendSystemMessage(Component.literal("<\u00a7k??\u00a7r> " + text));
            Advance.only(p, "chatreply");
        });
    }

    @SubscribeEvent
    public static void chatted(ServerChatEvent e) {
        ServerPlayer p = e.getPlayer();
        if (Config.UI_EVENTS.get() && Stage.allows(p, "reply") && !p.isCreative()
                && p.getRandom().nextFloat() < 0.06F * Config.PARANOIA.get()) reply(p);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || QUEUE.isEmpty()) return;
        long now = e.getServer().overworld().getGameTime();
        for (Later l : new ArrayList<>(QUEUE)) {
            if (now >= l.when()) {
                QUEUE.remove(l);
                l.what().run();
            }
        }
    }
}
