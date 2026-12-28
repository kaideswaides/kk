package com.example.stalker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/** Hidden dread. Most of what it causes is only in your head; a little of it is not. */
@Mod.EventBusSubscriber(modid = StalkerMod.ID)
public class Paranoia {
    private static final double[] BASE = {0.01, 0.015, 0.022, 0.03, 0.036, 0.045};
    private static final Map<UUID, Integer> STEPS = new HashMap<>();
    private static final Map<UUID, List<BlockPos>> DARK = new HashMap<>();
    private static final Map<UUID, Long> DARK_UNTIL = new HashMap<>();

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        ServerLevel level = p.serverLevel();
        UUID id = p.getUUID();

        Integer left = STEPS.get(id); // footsteps coming up behind
        if (left != null && p.tickCount % 8 == 0) {
            Vec3 back = p.getLookAngle().multiply(-1, 0, -1).normalize().scale(1.5 + left);
            send(p, SoundEvents.GRAVEL_STEP, p.position().add(back), 1F, 0.8F);
            if (left <= 0) STEPS.remove(id);
            else STEPS.put(id, left - 1);
        }
        Long until = DARK_UNTIL.get(id); // lights come back
        if (until != null && level.getGameTime() > until) {
            for (BlockPos pos : DARK.remove(id)) p.connection.send(new ClientboundBlockUpdatePacket(level, pos));
            DARK_UNTIL.remove(id);
        }

        if (p.tickCount % 100 != 0 || p.isCreative() || p.isSpectator() || p.isSleeping()
                || level.getDifficulty() == Difficulty.PEACEFUL) return;
        float dread = p.getPersistentData().getFloat("stalkerDread");
        boolean dark = level.getMaxLocalRawBrightness(p.blockPosition()) < 8;
        boolean alone = level.players().size() < 2 || level.players().stream()
                .noneMatch(o -> o != p && o.distanceToSqr(p) < 400);
        dread = Math.max(0, Math.min(1, dread + (dark ? 0.03F : -0.04F) + (alone && dark ? 0.01F : 0)));
        p.getPersistentData().putFloat("stalkerDread", dread);

        int stage = Stage.of(p);
        double chance = BASE[stage - 1] * (0.5 + 1.5 * dread) * Stage.survival(p) * Config.PARANOIA.get();
        if (p.getRandom().nextDouble() < chance) fire(p, stage);
        else if (p.getRandom().nextDouble() < chance * 0.4) Screens.random(p);
    }

    static boolean fire(ServerPlayer p, int stage) {
        ServerLevel level = p.serverLevel();
        var random = p.getRandom();
        double angle = random.nextDouble() * Math.PI * 2;
        Vec3 far = p.position().add(Math.cos(angle) * 14, 0, Math.sin(angle) * 14);
        // each stage adds new tricks to the ones before
        int[] tricks = {2, 5, 7, 11};
        int trick = random.nextInt(tricks[Math.min(stage, 4) - 1]);
        switch (trick) {
            case 0 -> send(p, StalkerMod.BREATH.get(), far, 1.5F, 0.8F);
            case 1 -> send(p, SoundEvents.WOOD_BREAK, far, 1.5F, 0.6F); // a snapped branch
            case 2 -> STEPS.put(p.getUUID(), 5);
            case 3 -> knock(p, stage);
            case 4 -> {
                BlockPos glass = find(p, s -> s.is(Tags.Blocks.GLASS_PANES) || s.is(Tags.Blocks.GLASS), 10);
                if (glass == null) STEPS.put(p.getUUID(), 4);
                else send(p, SoundEvents.GLASS_HIT, Vec3.atCenterOf(glass), 2F, 0.7F);
            }
            case 5 -> send(p, SoundEvents.WOODEN_DOOR_OPEN, far.lerp(p.position(), 0.5), 1F, 0.7F);
            case 6 -> send(p, SoundEvents.CHEST_OPEN, far.lerp(p.position(), 0.6), 1F, 0.8F);
            case 7 -> powerFailure(p);
            case 8 -> send(p, SoundEvents.CREEPER_PRIMED, p.position().subtract(p.getLookAngle().scale(2)), 1F, 0.8F);
            case 9 -> {
                String name = level.players().stream().filter(o -> o != p)
                        .map(o -> o.getGameProfile().getName()).findAny().orElse("Tom");
                p.sendSystemMessage(Component.literal("<" + name + "> " + (random.nextBoolean() ? "behind you" : "open the door")));
            }
            default -> { // a figure at the edge of sight, gone almost at once
                Vec3 at = Director.near(level, p, 14, 24);
                if (at == null) return false;
                StalkerEntity s = Director.summonAt(level, p, at);
                if (s != null) s.observe(p, 8, 12);
            }
        }
        return true;
    }

    /** Usually just a sound. Now and then the door really does swing open. */
    private static void knock(ServerPlayer p, int stage) {
        ServerLevel level = p.serverLevel();
        BlockPos pos = find(p, s -> s.is(BlockTags.WOODEN_DOORS), 10);
        if (pos == null) {
            STEPS.put(p.getUUID(), 4);
            return;
        }
        send(p, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, Vec3.atCenterOf(pos), 0.7F, 0.8F);
        BlockState s = level.getBlockState(pos);
        if (stage >= 3 && p.getRandom().nextInt(6) == 0 && s.getBlock() instanceof DoorBlock door) {
            door.setOpen(null, level, s, pos, true);
        }
    }

    /** Nearby torches and lanterns vanish on this player's screen only. */
    private static void powerFailure(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        List<BlockPos> lights = new ArrayList<>();
        BlockPos me = p.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(me.offset(-10, -4, -10), me.offset(10, 5, 10))) {
            Block b = level.getBlockState(pos).getBlock();
            if (b instanceof TorchBlock || b instanceof LanternBlock) lights.add(pos.immutable());
        }
        for (BlockPos pos : lights) p.connection.send(new ClientboundBlockUpdatePacket(pos, Blocks.AIR.defaultBlockState()));
        DARK.computeIfAbsent(p.getUUID(), k -> new ArrayList<>()).addAll(lights);
        DARK_UNTIL.put(p.getUUID(), level.getGameTime() + 70);
        send(p, SoundEvents.FIRE_EXTINGUISH, p.position(), 0.8F, 0.6F);
    }

    private static BlockPos find(ServerPlayer p, java.util.function.Predicate<BlockState> test, int r) {
        BlockPos me = p.blockPosition();
        return BlockPos.findClosestMatch(me, r, 3, pos -> test.test(p.level().getBlockState(pos))).orElse(null);
    }

    /** Only this player hears it. */
    private static void send(ServerPlayer p, SoundEvent sound, Vec3 at, float volume, float pitch) {
        p.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound),
                SoundSource.HOSTILE, at.x, at.y, at.z, volume, pitch, p.getRandom().nextLong()));
    }
}
