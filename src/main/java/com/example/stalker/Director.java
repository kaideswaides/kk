package com.example.stalker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;

import java.util.ArrayList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import java.util.Collections;
import java.util.List;

/** Decides which night-time scare happens. */
public class Director {
    /** Once per night, after a player has stayed awake for a minute of it. */
    static void run(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        if (p.isCreative() || p.isSpectator() || p.isSleeping() || level.getDifficulty() == Difficulty.PEACEFUL
                || !level.dimensionType().hasSkyLight()) return;
        if (p.getRandom().nextDouble() < Config.HOUSE_CHANCE.get() && level.dimension() == Level.OVERWORLD
                && sky(level, BlockPos.containing(p.getEyePosition())) && House.allowed(level)) House.tryBuild(level, p);
        long time = level.getDayTime() % 24000, day = level.getDayTime() / 24000 + 1;
        CompoundTag tag = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);

        if (time < 12000) { // daytime is never quite safe
            if (daySighting(level, p, tag, day)) return;
            int mimics = tag.getLong("stalkerMimicDay") == day ? tag.getInt("stalkerMimicCount") : 0;
            if (mimics < Config.DAY_MIMICS.get() && time > 2000 && Stage.allows(p, "mimic")
                    && (time > 9000 || p.getRandom().nextDouble() < Config.DAY_CHANCE.get() / 2)
                    && level.getEntitiesOfClass(StalkerEntity.class, p.getBoundingBox().inflate(64)).isEmpty()
                    && start("mimic", level, p)) {
                tag.putLong("stalkerMimicDay", day);
                tag.putInt("stalkerMimicCount", mimics + 1);
                p.getPersistentData().put(Player.PERSISTED_NBT_TAG, tag);
                return;
            }
            int done = tag.getLong("stalkerDay") == day ? tag.getInt("stalkerDayCount") : 0;
            if (done >= Config.DAY_EVENTS.get() || !Stage.allows(p, "animal") || !sky(level, BlockPos.containing(p.getEyePosition()))) return;
            if (done > 0 && level.getDayTime() - tag.getLong("stalkerDayLast") < 2400) return;
            // random moment, but forced late in the day so it is not skipped
            if (time < 8000 && p.getRandom().nextDouble() >= Config.DAY_CHANCE.get()) return;
            if (!level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(64), Animals::isDisguise).isEmpty()) return;
            if (animal(level, p)) {
                tag.putLong("stalkerDay", day);
                tag.putInt("stalkerDayCount", done + 1);
                tag.putLong("stalkerDayLast", level.getDayTime());
                p.getPersistentData().put(Player.PERSISTED_NBT_TAG, tag);
            }
            return;
        }
        if (time < 13000) { // sunset: it gathers among the trees
            if (tag.getLong("stalkerSunset") != day
                    && level.getEntitiesOfClass(StalkerEntity.class, p.getBoundingBox().inflate(64)).isEmpty()) {
                List<String> dusk = new ArrayList<>(List.of("switch", "tree", "observer"));
                Collections.shuffle(dusk);
                for (String name : dusk) {
                    if (Stage.allows(p, name) && start(name, level, p)) {
                        tag.putLong("stalkerSunset", day);
                        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, tag);
                        break;
                    }
                }
            }
            return;
        }
        if (!StalkerEntity.isNight(level)) return;
        boolean midnight = StalkerEntity.midnight(level);
        // once per home, rarely, something digs underneath it
        BlockPos home = p.getRespawnPosition();
        if (home != null && Stage.allows(p, "tunnel") && home.closerThan(p.blockPosition(), 24)
                && Haunts.saved(p).getLong("stalkerTunnel") != home.asLong() && p.getRandom().nextFloat() < 0.003F
                && Haunts.tunnel(level, p)) Haunts.saved(p).putLong("stalkerTunnel", home.asLong());
        if (Stage.of(p) >= 3 && p.getRandom().nextDouble() < Config.PILE_CHANCE.get() && piles(level, p, 96).isEmpty()) pile(level, p);

        int done = tag.getLong("stalkerNight") == day ? tag.getInt("stalkerCount") : 0;
        int stage = Stage.of(p), base = Config.NIGHT_EVENTS.get();
        int most = base == 0 ? 0 : stage <= 2 ? Math.max(1, base - 1) : stage == 6 ? base + 1 : base;
        int haunt = Haunts.haunting(p);
        if (haunt > 0 && most > 0) most++;
        if (midnight && most > 0) most++;
        if (done >= most) return;
        if (done == 0 && time < 13000 + Config.FIRST_DELAY.get() * 20) return;
        if (done > 0 && level.getDayTime() - tag.getLong("stalkerLast") < Config.COOLDOWN.get() * 20 / Stage.survival(p) / (midnight ? 2 : 1)) return;
        if (!level.getEntitiesOfClass(StalkerEntity.class, p.getBoundingBox().inflate(64)).isEmpty()) return;

        boolean outside = sky(level, BlockPos.containing(p.getEyePosition()));
        List<String> events = new ArrayList<>(outside
                ? List.of("mimic", "eat", "praise", "drag", "tree", "observer", "walk", "dead", "peek", "wrong", "switch", "stranger")
                : List.of("window", "door", "mine"));
        if (outside) events.add("stalk");
        events.removeIf(n -> Config.weight(n) <= 0 || !Stage.allows(p, n));
        while (!events.isEmpty()) {
            // weighted pick; if that event has no suitable spot, try another
            java.util.function.ToIntFunction<String> odds =
                    n -> Config.weight(n) * (haunt > 0 && Haunts.forestEvent(n) ? haunt + 1 : 1);
            int roll = p.getRandom().nextInt(events.stream().mapToInt(odds).sum());
            int i = 0;
            while ((roll -= odds.applyAsInt(events.get(i))) >= 0) i++;
            if (start(events.remove(i), level, p)) {
                tag.putLong("stalkerNight", day);
                tag.putInt("stalkerCount", done + 1);
                tag.putLong("stalkerLast", level.getDayTime());
                p.getPersistentData().put(Player.PERSISTED_NBT_TAG, tag);
                return;
            }
        }
    }

    /** A rare glimpse in daylight, likelier when nobody else is near. */
    private static boolean daySighting(ServerLevel level, ServerPlayer p, CompoundTag tag, long day) {
        if (tag.getLong("stalkerGlimpse") == day) return false;
        boolean alone = level.players().stream().noneMatch(o -> o != p && o.distanceToSqr(p) < 48 * 48);
        if (p.getRandom().nextDouble() >= Config.DAY_SIGHTING.get() * (alone ? 2 : 1)) return false;
        if (!level.getEntitiesOfClass(StalkerEntity.class, p.getBoundingBox().inflate(64)).isEmpty()) return false;
        List<String> glimpses = new ArrayList<>(List.of("observer", "walk", "window"));
        Collections.shuffle(glimpses);
        for (String name : glimpses) {
            if (Stage.allows(p, name) && start(name, level, p)) {
                tag.putLong("stalkerGlimpse", day);
                p.getPersistentData().put(Player.PERSISTED_NBT_TAG, tag);
                return true;
            }
        }
        return false;
    }

    private static boolean stalk(ServerLevel level, ServerPlayer p) {
        Vec3 back = p.getLookAngle().multiply(-1, 0, -1).normalize();
        Vec3 at = null;
        for (int i = 0; i < 16; i++) {
            Vec3 next = near(level, p, 14, 26);
            if (next == null) continue;
            at = next;
            if (next.subtract(p.position()).normalize().dot(back) > 0.4) break;
        }
        return at != null && spawn(level, p, at, StalkerEntity.Mode.STALK);
    }

    private static boolean animal(ServerLevel level, ServerPlayer p) {
        Vec3 at = hidden(level, p);
        if (at == null) return false;
        EntityType<?>[] types = {EntityType.VILLAGER, EntityType.PIG, EntityType.COW, EntityType.SHEEP, EntityType.CHICKEN};
        if (!(types[p.getRandom().nextInt(types.length)].spawn(level, BlockPos.containing(at), MobSpawnType.EVENT) instanceof Mob m))
            return false;
        Animals.mark(m);
        m.setPersistenceRequired();
        return true;
    }

    /** Stands it at the far end of the longest clear passage in front of the player. */
    static boolean hallway(ServerLevel level, ServerPlayer p) {
        BlockPos best = null;
        double score = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos at = p.blockPosition(), far = null;
            int length = 0;
            for (int i = 1; i <= 24; i++) {
                BlockPos next = at.relative(d);
                if (!open(level, next)) next = open(level, next.below()) ? next.below() : next.above();
                if (!open(level, next)) break;
                at = next;
                if (i >= 7 && !sky(level, at)) { far = at; length = i; }
            }
            double s = far == null ? 0 : length + 20 * (1 + p.getLookAngle().dot(Vec3.atLowerCornerOf(d.getNormal())));
            if (s > score) { score = s; best = far; }
        }
        if (best == null) return false;
        StalkerEntity e = summon(level, p, Vec3.atBottomCenterOf(best));
        if (e == null) return false;
        e.apparition(StalkerEntity.Mode.HALL, p);
        return true;
    }

    private static boolean open(ServerLevel level, BlockPos at) {
        return level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)
                && level.getBlockState(at).getCollisionShape(level, at).isEmpty()
                && level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty()
                && level.getFluidState(at).isEmpty();
    }

    static StalkerEntity summonAt(ServerLevel level, ServerPlayer p, Vec3 at) { return summon(level, p, at); }

    static boolean start(String name, ServerLevel level, ServerPlayer p) {
        boolean ok = switch (name) {
            case "mimic" -> mimic(level, p);
            case "eat" -> eat(level, p);
            case "praise" -> praise(level, p, false);
            case "drag" -> praise(level, p, true);
            case "tree" -> tree(level, p);
            case "window" -> window(level, p);
            case "door" -> door(level, p);
            case "mine" -> mine(level, p);
            case "pile" -> pile(level, p) != null;
            case "animal" -> animal(level, p);
            case "house" -> House.tryBuild(level, p);
            case "hallway" -> hallway(level, p);
            case "sign" -> {
                BlockPos at = p.blockPosition().relative(p.getDirection(), 3);
                Signs.write(level, at, p, "I see you too.");
                yield true;
            }
            case "observer" -> observer(level, p);
            case "home" -> Events.someoneWasHere(level, p);
            case "visit" -> Events.visit(level, p);
            case "hunt" -> Events.hunt(level, p);
            case "empty" -> Events.emptyWorld(level, p);
            case "contact" -> Events.firstContact(level, p);
            case "paranoia" -> Paranoia.fire(p, Stage.of(p));
            case "walk" -> Haunts.longWalk(level, p);
            case "dead" -> Haunts.fakeDeath(level, p);
            case "peek" -> Haunts.peek(level, p);
            case "wrong" -> Haunts.wrong(level, p);
            case "switch" -> Haunts.treeSwitch(level, p);
            case "stranger" -> Haunts.stranger(level, p);
            case "tunnel" -> Haunts.tunnel(level, p);
            case "username", "warning", "achievement", "glitch", "deathmsg", "coords", "reply", "hotbar", "screenshot", "replacement", "doppel" -> Screens.run(p, name);
            case "stalk" -> stalk(level, p);
            case "copy" -> Omens.copy(level, p);
            case "unlocked" -> Omens.unlockedDoor(level, p);
            case "villager" -> Omens.wrongVillager(level, p);
            case "villagestare" -> Omens.villageStare(level, p);
            default -> false;
        };
        if (ok && !name.equals("pile") && !name.equals("animal") && !name.equals("house")
                && !java.util.Set.of("observer", "home", "visit", "hunt", "empty", "contact").contains(name)
                && !java.util.Set.of("stalk", "copy", "unlocked", "villager", "villagestare").contains(name)
                && !java.util.Set.of("username", "warning", "achievement", "glitch", "deathmsg", "coords", "reply", "hotbar", "screenshot", "replacement", "doppel").contains(name)
                && !java.util.Set.of("walk", "dead", "peek", "wrong", "switch", "stranger", "tunnel").contains(name)
                && !name.equals("paranoia")) {
            if (name.equals("mine")) level.playSound(null, p.getX(), p.getY(), p.getZ(), StalkerMod.CAVE.get(),
                    SoundSource.HOSTILE, 1.3F, 1F);
            else if (!name.equals("hallway") && !name.equals("sign")) scream(level, p);
        } // animals scream on emerging
        return ok;
    }

    static void scream(ServerLevel level, ServerPlayer p) {
        double angle = p.getRandom().nextDouble() * Math.PI * 2;
        level.playSound(null, p.getX() + Math.cos(angle) * 24, p.getY(), p.getZ() + Math.sin(angle) * 24,
                StalkerMod.SCREAM.get(), SoundSource.HOSTILE, 4F, 1F);
    }

    private static boolean door(ServerLevel level, ServerPlayer p) {
        BlockPos me = p.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(me.offset(-12, -2, -12), me.offset(12, 2, 12))) {
            BlockState s = level.getBlockState(pos);
            if (!s.is(BlockTags.WOODEN_DOORS) || s.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER
                    || s.getValue(DoorBlock.OPEN)) continue;
            Direction facing = s.getValue(DoorBlock.FACING);
            for (Direction d : new Direction[]{facing, facing.getOpposite()}) {
                BlockPos out = pos.relative(d);
                if (out.distSqr(me) <= pos.distSqr(me) || !canStand(level, out)) continue;
                StalkerEntity e = summon(level, p, Vec3.atBottomCenterOf(out));
                if (e == null) return false;
                e.knockAt(pos.immutable());
                return true;
            }
        }
        return false;
    }

    static boolean diggable(Level level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (!(s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.DIRT) || s.is(Blocks.GRAVEL))) return false;
        for (Direction d : Direction.values())
            if (!level.getFluidState(pos.relative(d)).isEmpty()) return false; // never floods the cave
        return true;
    }

    private static boolean mine(ServerLevel level, ServerPlayer p) {
        if (sky(level, BlockPos.containing(p.getEyePosition()))
                || !level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return false;
        List<Direction> dirs = new ArrayList<>(List.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST));
        Collections.shuffle(dirs);
        for (int range = 10; range >= 6; range--) {
            for (Direction d : dirs) {
                BlockPos at = p.blockPosition().relative(d, range);
                if (!diggable(level, at) || !diggable(level, at.above()) || !diggable(level, at.above(2))
                        || !level.getBlockState(at.below()).isSolidRender(level, at.below())) continue;
                for (int y = 0; y < 3; y++) level.destroyBlock(at.above(y), false);
                StalkerEntity e = summon(level, p, Vec3.atBottomCenterOf(at));
                if (e == null) return false;
                e.setMode(StalkerEntity.Mode.MINE);
                return true;
            }
        }
        return false;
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
            for (int dy : HEIGHTS) {
                BlockPos pos = BlockPos.containing(at).above(dy);
                if (canStand(level, pos) && (i >= 30 || sky(level, pos))) return Vec3.atBottomCenterOf(pos);
            }
        }
        return null;
    }

    static Corpse pile(ServerLevel level, ServerPlayer p) {
        Vec3 at = hidden(level, p);
        return at == null ? null : Corpse.spawn(level, Corpse.Kind.PILE, at, p.getRandom().nextInt(360), null);
    }

    static boolean praise(ServerLevel level, ServerPlayer p, boolean drag) {
        List<Corpse> near = piles(level, p, 48);
        Corpse pile = near.isEmpty() ? pile(level, p) : near.get(0);
        if (pile == null) return false;
        StalkerEntity e = summon(level, p, pile.position().add(2.2, 0, 0));
        if (e == null) return false;
        if (drag) e.setMode(StalkerEntity.Mode.DRAG);
        else e.useBody(pile, StalkerEntity.Mode.PRAISE);
        return true;
    }

    static boolean eat(ServerLevel level, ServerPlayer p) {
        Vec3 at = hidden(level, p);
        if (at == null) return false;
        float yaw = p.getRandom().nextInt(360);
        // kneel at the body's side, exactly one mouth-length from its chest
        Vec3 f = Vec3.directionFromRotation(0, yaw + 90);
        StalkerEntity e = summon(level, p, at.subtract(f.scale(0.68)));
        if (e == null) return false;
        e.moveTo(e.getX(), e.getY(), e.getZ(), yaw + 90, 0);
        e.useBody(Corpse.spawn(level, Corpse.Kind.BODY, at, yaw, null), StalkerEntity.Mode.EAT);
        return true;
    }

    static boolean mimic(ServerLevel level, ServerPlayer p) {
        Vec3 at = near(level, p, 12, 24);
        if (at == null) { // nowhere open: it starts in the ground and digs out
            double angle = p.getRandom().nextDouble() * Math.PI * 2;
            at = p.position().add(Math.cos(angle) * 12, 0, Math.sin(angle) * 12);
        }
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
                if (out.distSqr(eye) <= pane.distSqr(eye) || !sky(level, out)) continue;
                for (int down = 1; down <= 2; down++) {
                    BlockPos stand = out.below(down);
                    if (canStand(level, stand)) return spawn(level, p, Vec3.atBottomCenterOf(stand), StalkerEntity.Mode.WINDOW);
                }
            }
        }
        return false;
    }

    static boolean tree(ServerLevel level, ServerPlayer p) { // one tree is enough
        Vec3 at = Haunts.treeSpot(level, p, 6, 32);
        return at != null && spawn(level, p, at, StalkerEntity.Mode.TREE);
    }

    /** The Distant Observer: watches from the trees, and each time it is a little closer. */
    private static boolean observer(ServerLevel level, ServerPlayer p) {
        CompoundTag tag = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        int stage = tag.getInt("stalkerStage") % 5;
        int range = Math.max(12, 40 - stage * 7 - Haunts.haunting(p) * 4);
        BlockPos bed = p.getRespawnPosition();
        // after enough sightings it starts turning up near home
        if (bed != null && Haunts.haunting(p) >= 4 && bed.closerThan(p.blockPosition(), 48)) range = 14;
        Vec3 best = null;
        for (int i = 0; i < 80; i++) {
            Vec3 at = near(level, p, range - 3, range + 4);
            if (at == null) continue;
            Vec3 to = at.subtract(p.position()).normalize();
            boolean inFront = to.dot(p.getLookAngle()) > 0.4;
            BlockPos pos = BlockPos.containing(at);
            boolean trees = BlockPos.betweenClosedStream(pos.offset(-3, 0, -3), pos.offset(3, 3, 3))
                    .anyMatch(b -> level.getBlockState(b).is(BlockTags.LOGS));
            if (best == null || inFront && trees) best = at;
            if (inFront && trees) break;
        }
        if (best == null) return false;
        StalkerEntity e = summon(level, p, best);
        if (e == null) return false;
        e.observe(p, range * 0.65, 600);
        tag.putInt("stalkerStage", stage + 1);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, tag);
        return true;
    }

    /** A standable spot between min and max blocks away, at whatever height the ground is. */
    // level with the player first, then working further up and down
    static final int[] HEIGHTS = new int[33];
    static {
        for (int i = 0; i < 33; i++) HEIGHTS[i] = i % 2 == 0 ? i / 2 : -(i + 1) / 2;
    }

    static Vec3 near(ServerLevel level, ServerPlayer p, int min, int max) {
        for (int i = 0; i < 48; i++) {
            double angle = p.getRandom().nextDouble() * Math.PI * 2;
            double range = min + p.getRandom().nextInt(max - min + 1);
            Vec3 at = p.position().add(Math.cos(angle) * range, 0, Math.sin(angle) * range);
            for (int dy : HEIGHTS) {
                BlockPos pos = BlockPos.containing(at).above(dy);
                if (canStand(level, pos)) return Vec3.atBottomCenterOf(pos);
            }
        }
        // cramped terrain: settle for closer
        return min > 4 ? near(level, p, 4, Math.max(8, min)) : null;
    }

    /** Natural blocks it is allowed to claw through. */
    static boolean soft(Level level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        return diggable(level, pos) || (level.getFluidState(pos).isEmpty()
                && (s.is(BlockTags.SAND) || s.is(BlockTags.LEAVES) || s.is(Blocks.GRAVEL)));
    }

    /** Outdoors, counting a spot under trees as outdoors. */
    static boolean sky(ServerLevel level, BlockPos pos) {
        return pos.getY() >= level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                pos.getX(), pos.getZ());
    }

    // any footing and room for a body will do: slopes, roots, slabs, paths
    private static boolean canStand(ServerLevel level, BlockPos pos) {
        return !level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()
                && !level.getBlockState(pos.below()).is(BlockTags.LEAVES)
                && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                && level.getFluidState(pos).isEmpty();
    }

    private static boolean spawn(ServerLevel level, ServerPlayer p, Vec3 at, StalkerEntity.Mode mode) {
        StalkerEntity e = summon(level, p, at);
        if (e == null) return false;
        e.setMode(mode);
        return true;
    }
}
