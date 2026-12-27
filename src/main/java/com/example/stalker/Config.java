package com.example.stalker;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.HashMap;
import java.util.Map;

/** config/stalker-common.toml */
public class Config {
    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder();
    public static final ForgeConfigSpec.IntValue NIGHT_EVENTS, FIRST_DELAY, COOLDOWN, DAY_EVENTS, MAX_HOUSES;
    public static final ForgeConfigSpec.DoubleValue DAY_CHANCE, PILE_CHANCE, HOUSE_CHANCE;
    public static final ForgeConfigSpec.BooleanValue ROUNDED;
    private static final Map<String, ForgeConfigSpec.IntValue> WEIGHTS = new HashMap<>();
    public static final ForgeConfigSpec SPEC;

    static {
        B.push("spawning");
        NIGHT_EVENTS = B.comment("Events per player per night").defineInRange("eventsPerNight", 2, 0, 10);
        FIRST_DELAY = B.comment("Seconds of night before the first event").defineInRange("firstEventDelaySeconds", 60, 0, 450);
        COOLDOWN = B.comment("Seconds between night events").defineInRange("secondsBetweenEvents", 180, 10, 450);
        DAY_EVENTS = B.comment("Animal disguises per player per day").defineInRange("disguisesPerDay", 1, 0, 5);
        DAY_CHANCE = B.comment("Chance every 10 seconds that the day disguise appears").defineInRange("dayChance", 0.08, 0.0, 1.0);
        PILE_CHANCE = B.comment("Chance every 10 seconds at night of a corpse pile").defineInRange("corpsePileChance", 0.02, 0.0, 1.0);
        HOUSE_CHANCE = B.comment("Chance every 10 seconds outdoors that the abandoned house appears").defineInRange("houseChance", 0.004, 0.0, 1.0);
        MAX_HOUSES = B.comment("Most houses per world").defineInRange("maxHouses", 1, 0, 20);
        B.pop().comment("Higher = picked more often, 0 = off").push("eventWeights");
        for (String name : new String[]{"mimic", "eat", "praise", "drag", "tree", "behind", "window", "door", "mine"}) {
            WEIGHTS.put(name, B.defineInRange(name, 10, 0, 100));
        }
        B.pop().push("visuals");
        ROUNDED = B.comment("Rounded stalker model; false = the blocky one").define("roundedModel", true);
        B.pop();
        SPEC = B.build();
    }

    static int weight(String name) { return WEIGHTS.get(name).get(); }
}
