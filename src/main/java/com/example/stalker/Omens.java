package com.example.stalker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The very rare ones: your copy, your unlocked door, and the villager that is wrong. */
@Mod.EventBusSubscriber(modid = StalkerMod.ID)
public class Omens {
    private static final String WRONG = "stalkerWrong", STARE = "stalkerStare";

    private static final class Visit {
        BlockPos door;
        int knocks, wait;
    }
    private static final Map<UUID, Visit> VISITS = new HashMap<>();

    static boolean copy(ServerLevel level, ServerPlayer p) {
        Vec3 look = p.getLookAngle().multiply(1, 0, 1).normalize(), at = null;
        for (int i = 0; i < 16; i++) {
            Vec3 next = Director.near(level, p, 12, 20);
            if (next == null) continue;
            at = next;
            if (next.subtract(p.position()).normalize().dot(look) > 0.6) break;
        }
        if (at == null) return false;
        StalkerEntity e = Director.summonAt(level, p, at);
        if (e == null) return false;
        e.copy(p);
        return true;
    }

    // ---- The Unlocked Door ----
    static boolean unlockedDoor(ServerLevel level, ServerPlayer p) {
        BlockPos from = p.getRespawnPosition() != null && p.getRespawnPosition().closerThan(p.blockPosition(), 32)
                ? p.getRespawnPosition() : p.blockPosition();
        BlockPos door = BlockPos.findClosestMatch(from, 16, 4, pos -> {
            BlockState s = level.getBlockState(pos);
            return s.is(BlockTags.WOODEN_DOORS) && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER
                    && !s.getValue(DoorBlock.OPEN);
        }).orElse(null);
        if (door == null) return false;
        Visit v = new Visit();
        v.door = door.immutable();
        v.wait = 20;
        VISITS.put(p.getUUID(), v);
        return true;
    }

    private static void door(ServerPlayer p, Visit v) {
        ServerLevel level = p.serverLevel();
        BlockState s = level.getBlockState(v.door);
        if (!(s.getBlock() instanceof DoorBlock door) || !v.door.closerThan(p.blockPosition(), 48)) {
            VISITS.remove(p.getUUID());
            return;
        }
        boolean checking = v.door.closerThan(p.blockPosition(), 3.5);
        if (checking && v.wait > 60) v.wait = 60; // they came to look: soon after they turn away, again
        if (--v.wait > 0 || checking) return;
        if (++v.knocks <= 3) { // only in their ears: the door never moved
            p.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.WOODEN_DOOR_OPEN),
                    SoundSource.BLOCKS, v.door.getX() + 0.5, v.door.getY() + 0.5, v.door.getZ() + 0.5,
                    1.4F, 0.9F, p.getRandom().nextLong()));
            v.wait = 500;
            return;
        }
        door.setOpen(null, level, s, v.door, true);
        sign(p, v.door, s.getValue(DoorBlock.FACING));
        Advance.give(p, "unlocked");
        VISITS.remove(p.getUUID());
    }

    private static void sign(ServerPlayer p, BlockPos door, Direction facing) {
        ServerLevel level = p.serverLevel();
        // outside is the side open to the sky
        Direction out = Director.sky(level, door.relative(facing)) ? facing : facing.getOpposite();
        for (int step : new int[]{2, 3, 1}) {
            for (Direction side : new Direction[]{out.getClockWise(), out.getCounterClockWise()}) {
                for (int dy : new int[]{0, -1, 1}) {
                    BlockPos at = door.relative(out, step).relative(side).above(dy);
                    if (level.getBlockState(at).canBeReplaced()
                            && level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)) {
                        Signs.write(level, at, p, "THANK YOU|FOR LETTING|ME IN.");
                        return;
                    }
                }
            }
        }
    }

    // ---- The Wrong Villager ----
    static boolean wrongVillager(ServerLevel level, ServerPlayer p) {
        Vec3 at = Director.near(level, p, 14, 22);
        if (at == null) return false;
        Villager v = EntityType.VILLAGER.spawn(level, BlockPos.containing(at), MobSpawnType.EVENT);
        if (v == null) return false;
        v.setNoAi(true);
        v.setSilent(true);
        v.setPersistenceRequired();
        CompoundTag tag = new CompoundTag();
        tag.putLong("until", level.getGameTime() + 4800);
        v.getPersistentData().put(WRONG, tag);
        return true;
    }

    private static void face(Villager v, float yaw, boolean body) {
        if (body) {
            v.setYRot(yaw);
            v.setYBodyRot(yaw);
        }
        v.setYHeadRot(yaw);
    }

    private static float yawTo(Vec3 from, Vec3 to) {
        return (float) Math.toDegrees(Math.atan2(to.z - from.z, to.x - from.x)) - 90;
    }

    @SubscribeEvent
    public static void villagers(LivingEvent.LivingTickEvent e) {
        if (!(e.getEntity() instanceof Villager v) || !(v.level() instanceof ServerLevel level)) return;
        CompoundTag data = v.getPersistentData();
        if (data.contains(STARE)) {
            CompoundTag stare = data.getCompound(STARE);
            if (level.getGameTime() < stare.getLong("until")
                    && level.getNearestPlayer(v, 48) instanceof ServerPlayer p) {
                face(v, yawTo(v.position(), p.position()), true);
            } else {
                v.setNoAi(stare.getBoolean("ai"));
                data.remove(STARE);
            }
            return;
        }
        if (!data.contains(WRONG)) return;
        CompoundTag tag = data.getCompound(WRONG);
        if (level.getGameTime() > tag.getLong("until")) {
            v.discard();
            return;
        }
        if (!(level.getNearestPlayer(v, 48) instanceof ServerPlayer p)) return;
        if (!tag.getBoolean("leaving")) {
            face(v, yawTo(v.position(), p.position()), false); // only its head follows you
            if (v.distanceTo(p) < 7) leave(level, v, p);
            return;
        }
        Vec3 to = new Vec3(tag.getDouble("x"), v.getY(), tag.getDouble("z"));
        Vec3 step = to.subtract(v.position()).multiply(1, 0, 1).normalize().scale(0.09);
        double x = v.getX() + step.x, z = v.getZ() + step.z;
        for (int dy : new int[]{0, 1, -1}) {
            BlockPos at = BlockPos.containing(x, v.getY() + dy + 0.01, z);
            if (level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty()
                    || !level.getBlockState(at).getCollisionShape(level, at).isEmpty()) continue;
            v.moveTo(x, at.getY(), z);
            break;
        }
        face(v, yawTo(v.position(), to), true);
        int walked = tag.getInt("walked") + 1;
        tag.putInt("walked", walked);
        if (walked > 220 || v.position().distanceTo(to) < 1.5) {
            Haunts.saved(p).putBoolean("stalkerVillage", true);
            Advance.give(p, "villager");
            v.discard();
        }
    }

    private static void leave(ServerLevel level, Villager v, ServerPlayer p) {
        Vec3 to = Haunts.treeSpot(level, p, v.distanceTo(p) + 4, v.distanceTo(p) + 24);
        if (to == null) to = v.position().add(v.position().subtract(p.position()).normalize().scale(18));
        CompoundTag tag = v.getPersistentData().getCompound(WRONG);
        tag.putBoolean("leaving", true);
        tag.putDouble("x", to.x);
        tag.putDouble("z", to.z);
        tag.putLong("until", level.getGameTime() + 400);
    }

    /** Every villager in sight turns to you at once. */
    static boolean villageStare(ServerLevel level, ServerPlayer p) {
        var all = level.getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(32),
                v -> !v.getPersistentData().contains(WRONG) && !v.getPersistentData().contains(STARE) && !v.isSleeping());
        if (all.size() < 2) return false;
        for (Villager v : all) {
            CompoundTag stare = new CompoundTag();
            stare.putLong("until", level.getGameTime() + 200);
            stare.putBoolean("ai", v.isNoAi());
            v.getPersistentData().put(STARE, stare);
            v.setNoAi(true);
        }
        Advance.give(p, "villagestare");
        return true;
    }

    @SubscribeEvent
    public static void struck(LivingAttackEvent e) {
        if (e.getEntity() instanceof Villager v && v.getPersistentData().contains(WRONG)
                && v.level() instanceof ServerLevel level && e.getSource().getEntity() instanceof ServerPlayer p) {
            e.setCanceled(true);
            if (!v.getPersistentData().getCompound(WRONG).getBoolean("leaving")) leave(level, v, p);
        }
    }

    @SubscribeEvent
    public static void spoken(PlayerInteractEvent.EntityInteract e) {
        if (e.getTarget() instanceof Villager v && v.getPersistentData().contains(WRONG)) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p)) return;
        Visit v = VISITS.get(p.getUUID());
        if (v != null) door(p, v);
        if (p.tickCount % 200 != 0 || p.isCreative() || p.isSpectator()
                || p.serverLevel().getDifficulty() == Difficulty.PEACEFUL) return;
        ServerLevel level = p.serverLevel();
        CompoundTag tag = Haunts.saved(p);
        if (tag.getBoolean("stalkerVillage") && villageStare(level, p)) tag.putBoolean("stalkerVillage", false);

        long now = level.getGameTime();
        if ((tag.contains("stalkerOmen") && now - tag.getLong("stalkerOmen") < 72000)
                || p.getRandom().nextDouble() >= Config.OMEN_CHANCE.get()) return;
        BlockPos home = p.getRespawnPosition();
        boolean atHome = home != null && home.closerThan(p.blockPosition(), 32);
        String name = atHome ? new String[]{"copy", "unlocked", "villager"}[p.getRandom().nextInt(3)] : "copy";
        if (Stage.allows(p, name) && Director.start(name, level, p)) tag.putLong("stalkerOmen", now);
    }
}
