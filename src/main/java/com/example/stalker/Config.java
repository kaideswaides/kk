package com.example.stalker;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.HashMap;
import java.util.Map;

/** config/stalker-common.toml */
public class Config {
    private static final ForgeConfigSpec.Builder B = new ForgeConfigSpec.Builder();
    public static final ForgeConfigSpec.IntValue NIGHT_EVENTS, FIRST_DELAY, COOLDOWN, DAY_EVENTS, MAX_HOUSES, SIGN_COOLDOWN, DAY_MIMICS, CONTACT_DAYS, DAYS_PER_STAGE;
    public static final ForgeConfigSpec.DoubleValue DAY_SIGHTING, OMEN_CHANCE;
    public static final ForgeConfigSpec.DoubleValue DAY_CHANCE, PILE_CHANCE, HOUSE_CHANCE, SIGN_CHANCE, HALL_CHANCE, HOME_CHANCE, VISIT_CHANCE, RARE_CHANCE, PARANOIA;
    public static final ForgeConfigSpec.BooleanValue ROUNDED, STAGES, UI_EVENTS;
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
        SIGN_CHANCE = B.comment("Chance that something you do gets a sign").defineInRange("signChance", 0.25, 0.0, 1.0);
        SIGN_COOLDOWN = B.comment("Fewest seconds between signs").defineInRange("secondsBetweenSigns", 300, 0, 100000);
        HALL_CHANCE = B.comment("Chance of the hallway sighting on entering a cave").defineInRange("hallwayChance", 0.35, 0.0, 1.0);
        DAY_MIMICS = B.comment("Daytime mimics per player per day").defineInRange("dayMimicsPerDay", 1, 0, 5);
        HOME_CHANCE = B.comment("Chance of Someone Was Here when returning home").defineInRange("someoneWasHereChance", 0.1, 0.0, 1.0);
        VISIT_CHANCE = B.comment("Chance of The House Visit on waking").defineInRange("houseVisitChance", 0.03, 0.0, 1.0);
        RARE_CHANCE = B.comment("Chance every 10 seconds at night of Hunt, Empty World or First Contact").defineInRange("rareEventChance", 0.0006, 0.0, 1.0);
        CONTACT_DAYS = B.comment("Days before First Contact can repeat").defineInRange("firstContactCooldownDays", 30, 1, 1000);
        STAGES = B.comment("Grow more aggressive as the world ages; false = everything from day one").define("stages", true);
        DAYS_PER_STAGE = B.comment("In-game days before the next stage").defineInRange("daysPerStage", 3, 1, 100);
        PARANOIA = B.comment("How often fake sounds and sights happen; 0 = never").defineInRange("paranoia", 1.0, 0.0, 10.0);
        UI_EVENTS = B.comment("Screen and chat scares: fake messages, glitches, hidden hotbar").define("screenEvents", true);
        DAY_SIGHTING = B.comment("Chance every 10 seconds of a daytime sighting").defineInRange("daySightingChance", 0.004, 0.0, 1.0);
        OMEN_CHANCE = B.comment("Chance every 10 seconds of The Copy, The Unlocked Door or The Wrong Villager").defineInRange("omenChance", 0.0008, 0.0, 1.0);
        B.pop().comment("Higher = picked more often, 0 = off").push("eventWeights");
        for (String name : new String[]{"mimic", "eat", "praise", "drag", "tree", "observer", "window", "door", "mine",
                "stalk", "walk", "dead", "peek", "wrong", "switch", "stranger"}) {
            WEIGHTS.put(name, B.defineInRange(name, 10, 0, 100));
        }
        B.pop().push("visuals");
        ROUNDED = B.comment("Rounded stalker model; false = the blocky one").define("roundedModel", true);
        B.pop();
        SPEC = B.build();
    }

    static int weight(String name) { return WEIGHTS.get(name).get(); }
}
