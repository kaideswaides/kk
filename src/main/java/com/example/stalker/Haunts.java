package com.example.stalker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The newer sightings, and its memory of where you saw it. */
class Haunts {
    static CompoundTag saved(ServerPlayer p) {
        CompoundTag tag = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, tag);
        return tag;
    }

    static void remember(ServerPlayer p, BlockPos at) {
        var biome = p.serverLevel().getBiome(at);
        if (!(biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA))) return;
        CompoundTag tag = saved(p);
        tag.putLong("stalkerForest", at.asLong());
        tag.putInt("stalkerForestSeen", tag.getInt("stalkerForestSeen") + 1);
    }

    /** How strongly it has attached itself to the forest the player is standing in (0 = not at all). */
    static int haunting(ServerPlayer p) {
        CompoundTag tag = saved(p);
        int seen = tag.getInt("stalkerForestSeen");
        boolean here = seen >= 2 && BlockPos.of(tag.getLong("stalkerForest")).closerThan(p.blockPosition(), 96);
        return here ? Math.min(seen, 6) : 0;
    }

    static boolean forestEvent(String name) {
        return name.equals("tree") || name.equals("observer") || name.equals("switch");
    }

    private static boolean solid(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).isSolidRender(level, pos);
    }

    private static Vec3 stand(ServerLevel level, Vec3 near) {
        for (int dy : Director.HEIGHTS) {
            BlockPos pos = BlockPos.containing(near).above(dy);
            if (!level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()
                    && !level.getBlockState(pos.below()).is(BlockTags.LEAVES)
                    && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                    && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty())
                return new Vec3(near.x, pos.getY(), near.z);
        }
        return null;
    }

    /** The base of every trunk nearby, on any slope. */
    private static List<BlockPos> trunks(ServerLevel level, ServerPlayer p) {
        List<BlockPos> found = new ArrayList<>();
        BlockPos me = p.blockPosition();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int x = -32; x <= 32; x++) {
            for (int z = -32; z <= 32; z++) {
                for (int y = -8; y <= 12; y++) {
                    at.set(me.getX() + x, me.getY() + y, me.getZ() + z);
                    if (level.getBlockState(at).is(BlockTags.LOGS) && level.getBlockState(at.above()).is(BlockTags.LOGS)) {
                        found.add(at.immutable());
                        break;
                    }
                }
            }
        }
        return found;
    }

    /** A place just peeking out from behind a tree, preferably one in front of the player. */
    static Vec3 treeSpot(ServerLevel level, ServerPlayer p, double min, double max) {
        List<BlockPos> trees = trunks(level, p);
        Collections.shuffle(trees);
        Vec3 behind = null;
        for (BlockPos log : trees) {
            Vec3 center = Vec3.atBottomCenterOf(log);
            Vec3 away = center.subtract(p.position()).multiply(1, 0, 1);
            if (away.length() < min || away.length() > max) continue;
            away = away.normalize();
            Vec3 side = new Vec3(-away.z, 0, away.x).scale(p.getRandom().nextBoolean() ? 0.65 : -0.65);
            Vec3 at = stand(level, center.add(away.scale(0.9)).add(side));
            if (at == null) continue;
            if (away.dot(p.getLookAngle()) > 0.3) return at;
            behind = at;
        }
        return behind;
    }

    private static Vec3 cover(ServerLevel level, ServerPlayer p, double min, double max) {
        var random = p.getRandom();
        for (int i = 0; i < 1500; i++) {
            BlockPos block = p.blockPosition().offset(random.nextInt(49) - 24, random.nextInt(9) - 3, random.nextInt(49) - 24);
            if (!solid(level, block) || !solid(level, block.above())) continue;
            Vec3 center = Vec3.atBottomCenterOf(block);
            Vec3 away = center.subtract(p.position()).multiply(1, 0, 1);
            if (away.length() < min || away.length() > max) continue;
            away = away.normalize();
            if (away.dot(p.getLookAngle()) < 0.3) continue;
            Vec3 side = new Vec3(-away.z, 0, away.x).scale(random.nextBoolean() ? 0.7 : -0.7);
            // a corner needs open air beside it
            if (solid(level, BlockPos.containing(center.add(side.scale(1.5)).add(0, 1, 0)))) continue;
            Vec3 at = stand(level, center.add(away.scale(0.9)).add(side));
            if (at != null) return at;
        }
        return null;
    }

    private static StalkerEntity put(ServerLevel level, ServerPlayer p, Vec3 at) {
        return at == null ? null : Director.summonAt(level, p, at);
    }

    static boolean longWalk(ServerLevel level, ServerPlayer p) {
        Vec3 look = p.getLookAngle().multiply(1, 0, 1).normalize();
        Vec3 side = new Vec3(-look.z, 0, look.x).scale(p.getRandom().nextBoolean() ? 18 : -18);
        Vec3 middle = p.position().add(look.scale(32));
        Vec3 from = stand(level, middle.add(side)), to = stand(level, middle.subtract(side));
        if (from == null) from = Director.near(level, p, 20, 32);
        if (to == null) to = Director.near(level, p, 20, 32);
        if (from == null) return false;
        if (to == null) return false;
        StalkerEntity e = put(level, p, from);
        if (e == null) return false;
        e.walkAcross(p, to);
        return true;
    }

    static boolean fakeDeath(ServerLevel level, ServerPlayer p) {
        Vec3 at = Director.near(level, p, 14, 24);
        StalkerEntity e = put(level, p, at);
        if (e == null) return false;
        e.apparition(StalkerEntity.Mode.DEAD, p);
        for (int i = 0; i < 5; i++) {
            Corpse.spawn(level, Corpse.Kind.BLOOD, at.add(p.getRandom().nextDouble() * 2.4 - 1.2, 0,
                    p.getRandom().nextDouble() * 2.4 - 1.2), p.getRandom().nextInt(360), null);
        }
        return true;
    }

    static boolean peek(ServerLevel level, ServerPlayer p) {
        StalkerEntity e = put(level, p, cover(level, p, 7, 22));
        if (e == null) return false;
        e.apparition(StalkerEntity.Mode.PEEK, p);
        return true;
    }

    static boolean wrong(ServerLevel level, ServerPlayer p) {
        StalkerEntity e = put(level, p, Director.near(level, p, 14, 22));
        if (e == null) return false;
        e.apparition(StalkerEntity.Mode.WRONG, p);
        return true;
    }

    static boolean treeSwitch(ServerLevel level, ServerPlayer p) {
        if (trunks(level, p).size() < 5) return false; // needs a forest
        StalkerEntity e = put(level, p, treeSpot(level, p, 14, 34));
        if (e == null) return false;
        e.apparition(StalkerEntity.Mode.SWITCH, p);
        return true;
    }

    static boolean stranger(ServerLevel level, ServerPlayer p) {
        StalkerEntity e = put(level, p, Director.near(level, p, 30, 40));
        if (e == null) return false;
        e.stranger(p, java.util.UUID.randomUUID());
        return true;
    }

    /** You, standing quite still, far away. */
    static boolean doppelganger(ServerLevel level, ServerPlayer p) {
        Vec3 at = null;
        for (int i = 0; i < 12; i++) {
            Vec3 next = Director.near(level, p, 18, 30);
            if (next == null) continue;
            at = next;
            if (next.subtract(p.position()).normalize().dot(p.getLookAngle()) > 0.5) break;
        }
        StalkerEntity e = put(level, p, at);
        if (e == null) return false;
        e.stranger(p, p.getUUID());
        return true;
    }

    /** A crawlway dug under the base. Only natural stone and soil are ever removed. */
    static boolean tunnel(ServerLevel level, ServerPlayer p) {
        BlockPos home = p.getRespawnPosition() != null ? p.getRespawnPosition() : p.blockPosition();
        if (!level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)) return false;
        Direction d = Direction.Plane.HORIZONTAL.getRandomDirection(p.getRandom());
        int dug = 0;
        for (int i = -10; i <= 3; i++) {
            BlockPos at = home.below(6).relative(d, i);
            for (int y = 0; y < 3; y++) {
                if (Director.diggable(level, at.above(y))) {
                    level.setBlock(at.above(y), Blocks.AIR.defaultBlockState(), 3);
                    dug++;
                }
            }
        }
        if (dug < 12) return false;
        BlockPos end = home.below(6).relative(d, -10);
        if (level.getBlockState(end.below()).isFaceSturdy(level, end.below(), Direction.UP) && level.getBlockState(end).isAir())
            Signs.write(level, end, p, "I can hear|you up there.");
        level.playSound(null, home.below(3), net.minecraft.sounds.SoundEvents.STONE_BREAK,
                net.minecraft.sounds.SoundSource.HOSTILE, 1.5F, 0.6F);
        Advance.give(p, "tunnel");
        return true;
    }
}
