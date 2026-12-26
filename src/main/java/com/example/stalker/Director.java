package com.example.stalker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Decides which night-time scare happens. */
public class Director {
    static void run(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        if (p.isCreative() || p.isSpectator() || level.getDifficulty() == Difficulty.PEACEFUL
                || !StalkerEntity.isNight(level)) return;
        // Corpse piles are rare, and never close to another one
        if (p.getRandom().nextFloat() < 0.02F && piles(level, p, 96).isEmpty()) pile(level, p);
        if (p.getRandom().nextFloat() > 0.3F) return;
        if (!level.getEntitiesOfClass(StalkerEntity.class, p.getBoundingBox().inflate(64)).isEmpty()) return;

        if (!level.canSeeSky(BlockPos.containing(p.getEyePosition()))) { window(level, p); return; }
        float roll = p.getRandom().nextFloat();
        if (roll < 0.15F) mimic(level, p);
        else if (roll < 0.30F) eat(level, p);
        else if (roll < 0.45F) praise(level, p);
        else if (roll < 0.70F) tree(level, p);
        else behind(level, p);
    }

    private static List<Corpse> piles(ServerLevel level, ServerPlayer p, double range) {
        return level.getEntitiesOfClass(Corpse.class, p.getBoundingBox().inflate(range), c -> c.kind() == Corpse.Kind.PILE);
    }

    /** A standable spot 16 to 30 blocks away, outside the player's view. */
    private static Vec3 hidden(ServerLevel level, ServerPlayer p) {
        for (int i = 0; i < 60; i++) {
            double angle = p.getRandom().nextDouble() * Math.PI * 2, range = 16 + p.getRandom().nextInt(15);
            Vec3 at = p.position().add(Math.cos(angle) * range, 0, Math.sin(angle) * range);
            if (at.subtract(p.position()).normalize().dot(p.getLookAngle()) > 0.3) continue;
            for (int dy = 6; dy >= -6; dy--) {
                BlockPos pos = BlockPos.containing(at).above(dy);
                if (canStand(level, pos) && level.canSeeSky(pos)) return Vec3.atBottomCenterOf(pos);
            }
        }
        return null;
    }

    static Corpse pile(ServerLevel level, ServerPlayer p) {
        Vec3 at = hidden(level, p);
        return at == null ? null : Corpse.spawn(level, Corpse.Kind.PILE, at, p.getRandom().nextInt(360), null);
    }

    static boolean praise(ServerLevel level, ServerPlayer p) {
        List<Corpse> near = piles(level, p, 48);
        Corpse pile = near.isEmpty() ? pile(level, p) : near.get(0);
        if (pile == null) return false;
        Vec3 at = pile.position().add(2.2, 0, 0);
        StalkerEntity e = summon(level, p, at);
        if (e == null) return false;
        if (p.getRandom().nextBoolean()) e.useBody(pile, StalkerEntity.Mode.PRAISE);
        else e.useBody(Corpse.spawn(level, Corpse.Kind.BODY, at, 0, null), StalkerEntity.Mode.DRAG);
        return true;
    }

    static boolean eat(ServerLevel level, ServerPlayer p) {
        Vec3 at = hidden(level, p);
        if (at == null) return false;
        StalkerEntity e = summon(level, p, at.add(1.0, 0, 0));
        if (e == null) return false;
        e.useBody(Corpse.spawn(level, Corpse.Kind.BODY, at, p.getRandom().nextInt(360), null), StalkerEntity.Mode.EAT);
        return true;
    }

    static boolean mimic(ServerLevel level, ServerPlayer p) {
        Vec3 at = hidden(level, p);
        if (at == null) return false;
        List<ServerPlayer> others = new ArrayList<>(level.getServer().getPlayerList().getPlayers());
        others.remove(p);
        // Alone on the server, it copies you
        ServerPlayer copied = others.isEmpty() ? p : others.get(p.getRandom().nextInt(others.size()));
        StalkerEntity e = summon(level, p, at);
        if (e == null) return false;
        e.mimicPlayer(copied, p);
        return true;
    }

    private static StalkerEntity summon(ServerLevel level, ServerPlayer p, Vec3 at) {
        StalkerEntity e = StalkerMod.STALKER.get().spawn(level, BlockPos.containing(at), MobSpawnType.EVENT);
        if (e == null) return null;
        float yaw = (float) Math.toDegrees(Math.atan2(p.getZ() - at.z, p.getX() - at.x)) - 90;
        e.moveTo(at.x, at.y, at.z, yaw, 0);
        return e;
    }

    private static boolean window(ServerLevel level, ServerPlayer p) {
        BlockPos eye = BlockPos.containing(p.getEyePosition());
        List<BlockPos> panes = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(eye.offset(-10, -1, -10), eye.offset(10, 2, 10))) {
            BlockState s = level.getBlockState(pos);
            if (s.is(Tags.Blocks.GLASS) || s.is(Tags.Blocks.GLASS_PANES)) panes.add(pos.immutable());
        }
        Collections.shuffle(panes);
        for (BlockPos pane : panes) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos out = pane.relative(d);
                // the outside is farther from the player than the glass and open to the sky
                if (out.distSqr(eye) <= pane.distSqr(eye) || !level.canSeeSky(out)) continue;
                for (int down = 1; down <= 2; down++) {
                    BlockPos stand = out.below(down);
                    if (canStand(level, stand)) return spawn(level, p, Vec3.atBottomCenterOf(stand), StalkerEntity.Mode.WINDOW);
                }
            }
        }
        return false;
    }

    static boolean tree(ServerLevel level, ServerPlayer p) {
        for (int i = 0; i < 300; i++) {
            BlockPos log = p.blockPosition().offset(p.getRandom().nextInt(49) - 24,
                    p.getRandom().nextInt(7) - 2, p.getRandom().nextInt(49) - 24);
            if (!level.getBlockState(log).is(BlockTags.LOGS) || !level.getBlockState(log.above()).is(BlockTags.LOGS)) continue;
            Vec3 center = Vec3.atBottomCenterOf(log);
            Vec3 away = center.subtract(p.position()).multiply(1, 0, 1);
            if (away.length() < 10) continue;
            away = away.normalize();
            Vec3 side = new Vec3(-away.z, 0, away.x).scale(p.getRandom().nextBoolean() ? 0.65 : -0.65);
            Vec3 spot = center.add(away.scale(0.9)).add(side);
            for (int dy = 1; dy >= -4; dy--) {
                BlockPos stand = BlockPos.containing(spot).above(dy);
                if (canStand(level, stand))
                    return spawn(level, p, new Vec3(spot.x, stand.getY(), spot.z), StalkerEntity.Mode.TREE);
            }
        }
        return false;
    }

    private static boolean behind(ServerLevel level, ServerPlayer p) {
        Vec3 back = p.getLookAngle().multiply(-1, 0, -1).normalize();
        for (int i = 0; i < 12; i++) {
            Vec3 at = p.position().add(back.scale(14 + p.getRandom().nextInt(12)))
                    .add(p.getRandom().nextInt(9) - 4, 0, p.getRandom().nextInt(9) - 4);
            for (int dy = 5; dy >= -5; dy--) {
                BlockPos pos = BlockPos.containing(at).above(dy);
                if (canStand(level, pos)) return spawn(level, p, Vec3.atBottomCenterOf(pos), StalkerEntity.Mode.STALK);
            }
        }
        return false;
    }

    private static boolean canStand(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos.below()).isSolidRender(level, pos.below())
                && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                && level.getBlockState(pos.above(2)).getCollisionShape(level, pos.above(2)).isEmpty()
                && level.getFluidState(pos).isEmpty();
    }

    private static boolean spawn(ServerLevel level, ServerPlayer p, Vec3 at, StalkerEntity.Mode mode) {
        StalkerEntity e = summon(level, p, at);
        if (e == null) return false;
        e.setMode(mode);
        return true;
    }
}
