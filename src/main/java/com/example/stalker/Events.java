package com.example.stalker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerWakeUpEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Someone Was Here, and the very rare ones. */
@Mod.EventBusSubscriber(modid = StalkerMod.ID)
public class Events {
    private static final String GONE = "stalkerGone";

    private static boolean playing(ServerPlayer p) {
        return !p.isCreative() && !p.isSpectator() && p.serverLevel().getDifficulty() != Difficulty.PEACEFUL;
    }

    private static BlockPos home(ServerPlayer p) {
        return p.getRespawnDimension() == p.level().dimension() ? p.getRespawnPosition() : null;
    }

    /** Doors open, chests rearranged, furnaces lit, a few things missing and a sign. */
    static boolean someoneWasHere(ServerLevel level, ServerPlayer p) {
        BlockPos home = home(p) != null ? home(p) : p.blockPosition();
        List<BlockPos> doors = new ArrayList<>(), furnaces = new ArrayList<>(), loose = new ArrayList<>();
        List<ChestBlockEntity> chests = new ArrayList<>();
        for (BlockPos found : BlockPos.betweenClosed(home.offset(-10, -3, -10), home.offset(10, 6, 10))) {
            BlockState s = level.getBlockState(found);
            BlockPos pos = found.immutable();
            if (s.is(BlockTags.WOODEN_DOORS) && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) doors.add(pos);
            else if (s.getBlock() instanceof AbstractFurnaceBlock) furnaces.add(pos);
            else if (s.getBlock() instanceof TorchBlock || s.is(Blocks.GLASS_PANE) || s.is(Blocks.GLASS)
                    || s.is(BlockTags.WOOL_CARPETS) || s.is(BlockTags.FLOWER_POTS)) loose.add(pos);
            if (level.getBlockEntity(pos) instanceof ChestBlockEntity chest) chests.add(chest);
        }
        for (BlockPos pos : doors) {
            BlockState s = level.getBlockState(pos);
            ((DoorBlock) s.getBlock()).setOpen(null, level, s, pos, true);
        }
        for (ChestBlockEntity chest : chests) { // same items, different places
            List<ItemStack> items = new ArrayList<>();
            for (int i = 0; i < chest.getContainerSize(); i++) items.add(chest.getItem(i).copy());
            Collections.shuffle(items);
            for (int i = 0; i < items.size(); i++) chest.setItem(i, items.get(i));
        }
        for (BlockPos pos : furnaces) {
            BlockEntity be = level.getBlockEntity(pos);
            if (!(be instanceof AbstractFurnaceBlockEntity)) continue;
            CompoundTag data = be.saveWithoutMetadata();
            data.putShort("BurnTime", (short) 1200);
            be.load(data);
            level.setBlock(pos, level.getBlockState(pos).setValue(AbstractFurnaceBlock.LIT, true), 3);
        }
        if (level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)) {
            Collections.shuffle(loose);
            for (BlockPos pos : loose.subList(0, Math.min(3, loose.size()))) {
                ItemStack taken = new ItemStack(level.getBlockState(pos).getBlock());
                level.removeBlock(pos, false);
                stash(level, chests, home, taken); // moved, never destroyed
            }
        }
        for (int i = 0; i < 60; i++) {
            BlockPos at = home.offset(level.random.nextInt(9) - 4, level.random.nextInt(3) - 1, level.random.nextInt(9) - 4);
            if (!level.getBlockState(at).isAir() || !level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP))
                continue;
            Signs.write(level, at, p, "WELCOME|BACK");
            break;
        }
        return true;
    }

    private static void stash(ServerLevel level, List<ChestBlockEntity> chests, BlockPos home, ItemStack item) {
        if (item.isEmpty()) return;
        for (ChestBlockEntity chest : chests) {
            for (int i = 0; i < chest.getContainerSize(); i++) {
                if (chest.getItem(i).isEmpty()) {
                    chest.setItem(i, item);
                    return;
                }
            }
        }
        ItemEntity drop = new ItemEntity(level, home.getX() + 0.5, home.getY() + 1, home.getZ() + 0.5, item);
        drop.setUnlimitedLifetime();
        level.addFreshEntity(drop);
    }

    /** Standing indoors when you wake. It only watches. */
    static boolean visit(ServerLevel level, ServerPlayer p) {
        for (int i = 0; i < 200; i++) {
            BlockPos at = p.blockPosition().offset(level.random.nextInt(11) - 5, level.random.nextInt(3) - 1,
                    level.random.nextInt(11) - 5);
            if (at.distSqr(p.blockPosition()) < 5 || Director.sky(level, at)
                    || !level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)
                    || !level.getBlockState(at).getCollisionShape(level, at).isEmpty()
                    || !level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty()) continue;
            StalkerEntity e = Director.summonAt(level, p, Vec3.atBottomCenterOf(at));
            if (e == null) return false;
            if (!p.hasLineOfSight(e)) { e.discard(); continue; }
            e.apparition(StalkerEntity.Mode.WATCH, p);
            return true;
        }
        return false;
    }

    static boolean hunt(ServerLevel level, ServerPlayer p) {
        Vec3 at = Director.near(level, p, 24, 36);
        if (at == null) return false;
        StalkerEntity e = Director.summonAt(level, p, at);
        if (e == null) return false;
        e.apparition(StalkerEntity.Mode.HUNT, p);
        return true;
    }

    /** Every creature is hidden (not removed), all sound stops, and one figure waits far off. */
    static boolean emptyWorld(ServerLevel level, ServerPlayer p) {
        Vec3 at = Director.near(level, p, 32, 44);
        if (at == null) return false;
        StalkerEntity e = Director.summonAt(level, p, at);
        if (e == null) return false;
        e.observe(p, 14, 1200);
        Advance.give(p, "empty");
        p.getPersistentData().putLong("stalkerSilence", level.getGameTime() + 1200);
        hide(level, p);
        return true;
    }

    private static void hide(ServerLevel level, ServerPlayer p) {
        long until = p.getPersistentData().getLong("stalkerSilence");
        for (Mob m : level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(64),
                m -> !(m instanceof StalkerEntity) && !m.getPersistentData().contains(GONE))) {
            hideOne(m, until);
        }
    }

    private static void hideOne(Mob m, long until) {
        CompoundTag old = new CompoundTag();
        old.putLong("until", until);
        old.putBoolean("ai", m.isNoAi());
        old.putBoolean("silent", m.isSilent());
        old.putBoolean("safe", m.isInvulnerable());
        old.putBoolean("seen", m.isInvisible());
        m.getPersistentData().put(GONE, old);
        m.setNoAi(true);
        m.setSilent(true);
        m.setInvulnerable(true);
        m.setInvisible(true);
    }

    private static final String SWAP = "stalkerSwap";

    /** A nearby animal is swapped for something that only watches. The real one comes back. */
    static boolean replacement(ServerLevel level, ServerPlayer p) {
        var animals = level.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class,
                p.getBoundingBox().inflate(24), a -> !a.getPersistentData().contains(GONE)
                        && !a.getPersistentData().contains(SWAP) && !Animals.isDisguise(a));
        if (animals.isEmpty()) return false;
        Mob real = animals.get(p.getRandom().nextInt(animals.size()));
        if (!(real.getType().create(level) instanceof Mob copy)) return false;
        copy.moveTo(real.getX(), real.getY(), real.getZ(), real.getYRot(), 0);
        copy.setNoAi(true);
        copy.setSilent(true);
        CompoundTag swap = new CompoundTag();
        swap.putUUID("real", real.getUUID());
        swap.putLong("until", level.getGameTime() + 600);
        copy.getPersistentData().put(SWAP, swap);
        hideOne(real, level.getGameTime() + 600);
        level.addFreshEntity(copy);
        return true;
    }

    @SubscribeEvent
    public static void watching(LivingEvent.LivingTickEvent e) {
        if (!(e.getEntity() instanceof Mob m) || !(m.level() instanceof ServerLevel level)
                || !m.getPersistentData().contains(SWAP)) return;
        CompoundTag swap = m.getPersistentData().getCompound(SWAP);
        boolean done = level.getGameTime() > swap.getLong("until");
        if (level.getNearestPlayer(m, 48) instanceof ServerPlayer p) {
            float yaw = (float) Math.toDegrees(Math.atan2(p.getZ() - m.getZ(), p.getX() - m.getX())) - 90;
            m.setYRot(yaw);
            m.setYBodyRot(yaw);
            m.setYHeadRot(yaw);
            Vec3 eye = p.getEyePosition();
            boolean on = m.getBoundingBox().inflate(0.3).clip(eye, eye.add(p.getLookAngle().scale(48))).isPresent()
                    && p.hasLineOfSight(m);
            swap.putInt("gaze", on ? swap.getInt("gaze") + 1 : 0);
            if (swap.getInt("gaze") >= 20) {
                done = true;
                Advance.give(p, "replacement");
            }
        }
        if (done) vanishCopy(level, m);
    }

    private static void vanishCopy(ServerLevel level, Mob copy) {
        var real = level.getEntity(copy.getPersistentData().getCompound(SWAP).getUUID("real"));
        if (real != null) real.getPersistentData().getCompound(GONE).putLong("until", 0);
        copy.discard();
    }

    @SubscribeEvent
    public static void struck(net.minecraftforge.event.entity.living.LivingAttackEvent e) {
        if (e.getEntity() instanceof Mob m && m.level() instanceof ServerLevel level && m.getPersistentData().contains(SWAP)) {
            e.setCanceled(true);
            vanishCopy(level, m);
        }
    }

    @SubscribeEvent
    public static void restore(LivingEvent.LivingTickEvent e) {
        if (!(e.getEntity() instanceof Mob m) || m.level().isClientSide || !m.getPersistentData().contains(GONE)) return;
        CompoundTag old = m.getPersistentData().getCompound(GONE);
        if (m.level().getGameTime() < old.getLong("until")) {
            m.setInvisible(true);
            return;
        }
        m.setNoAi(old.getBoolean("ai"));
        m.setSilent(old.getBoolean("silent"));
        m.setInvulnerable(old.getBoolean("safe"));
        m.setInvisible(old.getBoolean("seen"));
        m.getPersistentData().remove(GONE);
    }

    /** Right in your face, one distorted shriek, gone. */
    static boolean firstContact(ServerLevel level, ServerPlayer p) {
        Vec3 look = p.getLookAngle().multiply(1, 0, 1).normalize();
        Vec3 at = new Vec3(p.getX() + look.x * 1.1, p.getEyeY() - 1.75, p.getZ() + look.z * 1.1);
        StalkerEntity e = Director.summonAt(level, p, at);
        if (e == null) return false;
        e.setNoGravity(true);
        e.moveTo(at.x, at.y, at.z, p.getYRot() + 180, 0);
        e.apparition(StalkerEntity.Mode.CONTACT, p);
        p.playNotifySound(StalkerMod.DISTORT.get(), SoundSource.HOSTILE, 1F, 1F);
        return true;
    }

    @SubscribeEvent
    public static void wake(PlayerWakeUpEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && playing(p) && Stage.allows(p, "visit") && p.level().getDayTime() % 24000 < 1000
                && p.getRandom().nextDouble() < Config.VISIT_CHANCE.get()) visit(p.serverLevel(), p);
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p) || p.tickCount % 5 != 0) return;
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        if (p.getPersistentData().getLong("stalkerSilence") > now) {
            p.connection.send(new ClientboundStopSoundPacket(null, null));
            if (p.tickCount % 20 == 0) hide(level, p);
        }
        if (p.tickCount % 200 != 0 || !playing(p)) return;
        CompoundTag tag = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);

        BlockPos home = home(p);
        if (home != null) {
            double far = home.distSqr(p.blockPosition());
            if (far > 80 * 80) tag.putBoolean("stalkerAway", true);
            else if (far < 20 * 20 && tag.getBoolean("stalkerAway")) {
                tag.putBoolean("stalkerAway", false);
                if (Stage.allows(p, "home") && p.getRandom().nextDouble() < Config.HOME_CHANCE.get()) someoneWasHere(level, p);
            }
        }
        // the rare ones: at night, at least three days apart
        if (level.dimension() == Level.OVERWORLD && StalkerEntity.isNight(level) && Stage.allows(p, "hunt")
                && (!tag.contains("stalkerRare") || now - tag.getLong("stalkerRare") > 72000)
                && p.getRandom().nextDouble() < Config.RARE_CHANCE.get()) {
            boolean contactReady = !tag.contains("stalkerContact")
                    || now - tag.getLong("stalkerContact") > Config.CONTACT_DAYS.get() * 24000L;
            int roll = p.getRandom().nextInt(Stage.of(p) < 6 ? 1 : contactReady ? 3 : 2);
            boolean done = roll == 0 ? hunt(level, p) : roll == 1 ? emptyWorld(level, p) : firstContact(level, p);
            if (done) {
                tag.putLong("stalkerRare", now);
                if (roll == 2) tag.putLong("stalkerContact", now);
            }
        }
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, tag);
    }
}
