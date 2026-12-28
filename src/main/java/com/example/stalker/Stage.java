package com.example.stalker;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Player;

/** 1 Observation, 2 Presence, 3 Intrusion, 4 Intimidation, 5 Hunting, 6 Escalation. */
public class Stage {
    static int of(ServerPlayer p) {
        if (!Config.STAGES.get()) return 6;
        int forced = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getInt("stalkerForce");
        if (forced > 0) return forced;
        long days = p.server.overworld().getDayTime() / 24000;
        return 1 + (int) Math.min(5, days / Config.DAYS_PER_STAGE.get());
    }

    /** Up to twice as busy the longer you stay alive (full after ten days). */
    static double survival(ServerPlayer p) {
        return 1 + Math.min(1, p.getStats().getValue(Stats.CUSTOM.get(Stats.TIME_SINCE_DEATH)) / 240000.0);
    }

    static boolean allows(ServerPlayer p, String event) {
        int first = switch (event) {
            case "observer", "tree", "walk" -> 1;
            case "window", "peek", "switch", "stranger" -> 2;
            case "eat", "praise", "drag", "home", "animal", "wrong" -> 3;
            case "mimic", "mine", "door", "hallway", "tunnel" -> 4;
            case "hunt", "dead" -> 5;
            case "username", "reply" -> 2;
            case "glitch", "hotbar", "replacement" -> 3;
            case "warning", "achievement", "deathmsg", "screenshot", "doppel" -> 4;
            case "coords" -> 5;
            case "stalk" -> 2;
            case "copy", "unlocked", "villager" -> 3;
            default -> 6;
        };
        return of(p) >= first;
    }
}
