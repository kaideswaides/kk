package com.example.stalker;

import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.*;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.*;

@Mod(StalkerMod.ID)
public class StalkerMod {
    public static final String ID = "stalker";

    static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, ID);

    public static final RegistryObject<EntityType<StalkerEntity>> STALKER = ENTITIES.register("stalker",
            () -> EntityType.Builder.of(StalkerEntity::new, MobCategory.MONSTER)
                    .sized(0.7F, 2.2F).clientTrackingRange(10).build("stalker"));
    public static final RegistryObject<EntityType<Corpse>> CORPSE = ENTITIES.register("corpse",
            () -> EntityType.Builder.<Corpse>of(Corpse::new, MobCategory.MISC)
                    .sized(1.6F, 0.6F).clientTrackingRange(8).updateInterval(1).build("corpse"));
    static final RegistryObject<Item> EGG = ITEMS.register("stalker_spawn_egg",
            () -> new ForgeSpawnEggItem(STALKER, 0x111111, 0x8B0000, new Item.Properties()));

    public static final RegistryObject<Item> PHOTO = ITEMS.register("photograph", PhotoItem::new);

    public static final RegistryObject<SoundEvent> WHISPER = sound("whisper");
    public static final RegistryObject<SoundEvent> BREATH = sound("breath");
    public static final RegistryObject<SoundEvent> GIGGLE = sound("giggle");
    public static final RegistryObject<SoundEvent> CHASE = sound("chase");
    public static final RegistryObject<SoundEvent> SCREAM = sound("scream");
    public static final RegistryObject<SoundEvent> CAVE = sound("cave");
    public static final RegistryObject<SoundEvent> DISTORT = sound("distort");

    private static RegistryObject<SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(ID, name)));
    }

    public StalkerMod() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        net.minecraftforge.fml.ModLoadingContext.get().registerConfig(
                net.minecraftforge.fml.config.ModConfig.Type.COMMON, Config.SPEC);
        Net.register();
        ENTITIES.register(bus);
        ITEMS.register(bus);
        SOUNDS.register(bus);
        bus.addListener((EntityAttributeCreationEvent e) -> e.put(STALKER.get(), StalkerEntity.attributes().build()));
        bus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.SPAWN_EGGS) e.accept(EGG);
        });
        MinecraftForge.EVENT_BUS.addListener(this::commands);
        MinecraftForge.EVENT_BUS.addListener(this::login);
        MinecraftForge.EVENT_BUS.addListener(this::logout);
        MinecraftForge.EVENT_BUS.addListener(this::tick);
    }

    private void commands(RegisterCommandsEvent e) {
        var events = Commands.literal("event").requires(s -> s.hasPermission(2));
        for (String name : new String[]{"mimic", "eat", "praise", "drag", "pile", "tree", "observer", "home", "visit", "hunt", "empty", "contact", "paranoia", "stalk", "copy", "unlocked", "villager", "villagestare", "username", "warning", "achievement", "glitch", "deathmsg", "coords", "reply", "hotbar", "screenshot", "replacement", "doppel", "walk", "dead", "peek", "wrong", "switch", "stranger", "tunnel", "window", "door", "mine", "animal", "house", "hallway", "sign"}) {
            events.then(Commands.literal(name).executes(c -> event(c, name)));
        }
        e.getDispatcher().register(Commands.literal("stalker").then(Commands.literal("stage")
                .requires(s -> s.hasPermission(2))
                .then(Commands.argument("stage", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 6))
                        .executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            CompoundTag tag = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
                            tag.putInt("stalkerForce",
                                    com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "stage"));
                            p.getPersistentData().put(Player.PERSISTED_NBT_TAG, tag);
                            p.sendSystemMessage(Component.literal("HUSHWRAITH stage: " + Stage.of(p)));
                            return 1;
                        }))));
        e.getDispatcher().register(Commands.literal("stalker").then(Commands.literal("voice")
                .then(Commands.literal("on").executes(c -> setVoice(c, true)))
                .then(Commands.literal("off").executes(c -> setVoice(c, false))))
                .then(events));
    }

    private int event(CommandContext<CommandSourceStack> c, String name)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        boolean ok = Director.start(name, p.serverLevel(), p);
        String need = switch (name) {
            case "window" -> " Stand under a roof near glass that has open sky outside.";
            case "door" -> " Stand near a closed wooden door.";
            case "mine" -> " Stand in a cave with solid stone around you.";
            case "animal" -> " Needs daytime and open, flat ground.";
            default -> " Try open, flat ground.";
        };
        p.sendSystemMessage(Component.literal(ok ? "Started " + name + " (use survival; all but animal need night)" : "Couldn't start." + need));
        return ok ? 1 : 0;
    }

    private int setVoice(CommandContext<CommandSourceStack> c, boolean on)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = c.getSource().getPlayerOrException();
        CompoundTag tag = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        tag.putBoolean("stalkerVoice", on);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, tag);
        VoicePlugin.setConsent(p.getUUID(), on);
        p.sendSystemMessage(Component.literal(on ? "It is listening now..." : "Voice mimicry off. Your clips were erased."));
        return 1;
    }

    private void login(PlayerEvent.PlayerLoggedInEvent e) {
        Player p = e.getEntity();
        boolean on = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getBoolean("stalkerVoice");
        VoicePlugin.setConsent(p.getUUID(), on);
        p.sendSystemMessage(Component.literal("HUSHWRAITH can mimic your voice if you allow it: /stalker voice on|off (currently "
                + (on ? "ON" : "OFF") + "). Clips stay in server memory only."));
    }

    private void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        VoicePlugin.setConsent(e.getEntity().getUUID(), false);
    }

    private void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase == TickEvent.Phase.END && e.player instanceof ServerPlayer p && p.tickCount % 200 == 0) Director.run(p);
    }
}
