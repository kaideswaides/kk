package com.example.stalker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Optional;
import java.util.UUID;

public class StalkerEntity extends Monster {
    public enum Mode { STALK, TREE, WINDOW, PRAISE, DRAG, EAT, MIMIC, CHASE, DOOR, REACH, MINE, HALL, POINT, OBSERVE, WATCH, HUNT, CONTACT, WALK, DEAD, RISE, PEEK, WRONG, SWITCH, STRANGER, PHOTO, COPY }

    private static final EntityDataAccessor<Boolean> GRABBING =
            SynchedEntityData.defineId(StalkerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CARRYING =
            SynchedEntityData.defineId(StalkerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CLIMBING =
            SynchedEntityData.defineId(StalkerEntity.class, EntityDataSerializers.BOOLEAN);
    /** Players currently in its grip; nothing else may hurt them. */
    static final java.util.Set<UUID> HELD = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private Vec3 runDir, lastPos;
    private int stuck, lifetime = 500;
    private double fleeAt = 12;
    private boolean canDig;
    private static final EntityDataAccessor<Boolean> SNAPPED =
            SynchedEntityData.defineId(StalkerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> STUNNED =
            SynchedEntityData.defineId(StalkerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> CHASING =
            SynchedEntityData.defineId(StalkerEntity.class, EntityDataSerializers.INT);
    private int snapTicks, stunTicks, moves, unseenTicks;
    private float hurtBank;
    private int gaze;
    private boolean sighted, wasSeen;
    private Vec3 crossTo;
    private static final EntityDataAccessor<Integer> MODE =
            SynchedEntityData.defineId(StalkerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<UUID>> DISGUISE =
            SynchedEntityData.defineId(StalkerEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    private ServerPlayer victim, target;
    private Corpse body, top, bottom;
    private boolean ripper;
    private int stared, modeTime, grabTime, mimicTimer = 100;
    private float healthAtGrab;
    private Vec3 holdAt;
    private BlockPos doorPos, mining;
    private Vec3 outside;
    private final java.util.List<Vec3> exit = new java.util.ArrayList<>();
    private int punches;

    public StalkerEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        setMaxUpStep(1.1F); // strides over single blocks without slowing
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 500).add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 64);
    }

    public static boolean isNight(Level level) {
        long t = level.getDayTime() % 24000;
        return level.dimensionType().hasSkyLight() && t >= 13000 && t < 23000;
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(GRABBING, false);
        entityData.define(MODE, 0);
        entityData.define(SNAPPED, false);
        entityData.define(STUNNED, false);
        entityData.define(CHASING, 0);
        entityData.define(CLIMBING, false);
        entityData.define(CARRYING, false);
        entityData.define(DISGUISE, Optional.empty());
    }

    public boolean isSnapped() { return entityData.get(SNAPPED); }
    public boolean isStunned() { return entityData.get(STUNNED); }
    /** Entity id of the player being chased, for the client's music. */
    public int chaseTarget() { return entityData.get(CHASING); }
    public boolean isGrabbing() { return entityData.get(GRABBING); }
    public Mode mode() { return Mode.values()[entityData.get(MODE)]; }
    public UUID disguise() { return entityData.get(DISGUISE).orElse(null); }

    /** Set when it bursts out of an animal in the daytime. */
    private boolean daylight;
    private Boolean bornAtNight;

    /** The dead of night, when it is at its worst. */
    static boolean midnight(Level level) {
        long t = level.getDayTime() % 24000;
        return t >= 17000 && t < 20000;
    }

    private double chaseSpeed() { return midnight(level()) ? 1.6 : 1.48; }

    private boolean violent(ServerPlayer p) {
        return Stage.of(p) >= 5 || (midnight(level()) && Stage.of(p) >= 3);
    }

    /** Sunrise: it usually goes, maybe leaving a sign. Sometimes it simply stays and watches. */
    private void sunrise() {
        if (!(level().getNearestPlayer(this, 64) instanceof ServerPlayer p) || !valid(p)) {
            discard();
            return;
        }
        if (random.nextFloat() < 0.25F) {
            getNavigation().stop();
            observe(p, 12, 1200);
            return;
        }
        if (mode() == Mode.DRAG) dropBody();
        Signs.leave(p, "dawn", blockPosition());
        discard();
    }

    void emerge(ServerPlayer p) {
        daylight = true;
        Advance.give(p, "animal");
        blood(getX(), getY() + 1, getZ(), 150, 0.4);
        play(SoundEvents.SLIME_SQUISH, 2F);
        play(SoundEvents.WOOL_BREAK, 2F);
        p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 160));
        startChase(p, false);
    }

    /** Client side: when the current behaviour began, for animation timing. */
    int modeStart, grabStart;
    private Vec3 carryFrom;
    private Corpse head, headless;

    // climbs walls with its claws, like a spider
    @Override
    protected net.minecraft.world.entity.ai.navigation.PathNavigation createNavigation(Level level) {
        return new net.minecraft.world.entity.ai.navigation.WallClimberNavigation(this, level);
    }

    @Override
    public boolean onClimbable() { return isClimbing(); }

    public boolean isClimbing() { return entityData.get(CLIMBING); }

    /** A brief sighting: the hallway or the top of the cellar stairs. */
    void apparition(Mode m, ServerPlayer p) {
        daylight = true;
        target = p;
        setMode(m);
    }

    private void apparitionTick(Mode mode, ServerPlayer p, double dist) {
        getNavigation().stop();
        faceAt(p.getX(), p.getZ());
        getLookControl().setLookAt(p, 90, 90);
        if (mode == Mode.HALL && (modeTime == 8 || modeTime == 26)) {
            p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 8, 0, false, false));
            play(SoundEvents.LEVER_CLICK, 2F);
        }
        boolean done = switch (mode) {
            case HALL -> modeTime >= 45 || dist < 4;
            case POINT -> modeTime >= 25 || dist < 4;
            case OBSERVE -> dist < fleeAt || modeTime > lifetime;
            case PHOTO -> modeTime >= 60;
            case WATCH -> modeTime >= 100; // five seconds, never attacks
            default -> modeTime >= 10;
        };
        if (!done) return;
        if (mode == Mode.HALL || mode == Mode.POINT) {
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false));
            play(StalkerMod.BREATH.get(), 1.5F);
        }
        discard();
    }

    void observe(ServerPlayer p, double flee, int ticks) {
        fleeAt = flee;
        lifetime = ticks;
        apparition(Mode.OBSERVE, p);
    }

    /** Trails at a distance and rushes closer whenever the player looks away. */
    private void huntTick(ServerPlayer p, double dist) {
        getLookControl().setLookAt(p, 60, 60);
        unstick(p);
        if (looking(p, 0.6) && p.hasLineOfSight(this)) {
            getNavigation().stop();
        } else if (dist < 7) {
            startChase(p, false);
        } else if (modeTime % 10 == 0) {
            boolean sprint = modeTime % 200 < 50;
            if (dist > 18 || sprint) getNavigation().moveTo(p, sprint ? 1.45 : 0.9);
            else getNavigation().stop();
        }
        if (modeTime % 240 == 100) play(StalkerMod.BREATH.get(), 2F);
        if (modeTime > 3600 || dist > 64) vanish();
    }

    /** Claws its way out, only when buried or when it has stopped making progress. */
    private void unstick(ServerPlayer p) {
        if (tickCount % 20 != 0) return;
        boolean buried = isInWall();
        boolean trying = !getNavigation().isDone() || horizontalCollision;
        stuck = trying && lastPos != null && position().distanceToSqr(lastPos) < 0.25 ? stuck + 1 : 0;
        lastPos = position();
        if (!buried && stuck < 2) return;
        BlockPos at = blockPosition();
        if (!buried) {
            double dx = p.getX() - getX(), dz = p.getZ() - getZ();
            at = at.relative(Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST)
                    : (dz > 0 ? Direction.SOUTH : Direction.NORTH));
        }
        boolean dug = false;
        if (level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING)) {
            for (int y = 0; y < 3; y++) {
                BlockPos b = at.above(y);
                if (!level().getBlockState(b).getCollisionShape(level(), b).isEmpty() && Director.soft(level(), b)) {
                    level().destroyBlock(b, true);
                    dug = true;
                }
            }
        }
        if (dug) {
            swing(InteractionHand.MAIN_HAND);
            stuck = 0;
        } else if (buried || stuck > 4) { // never breaks player builds: slips elsewhere instead
            Vec3 free = Director.near((ServerLevel) level(), p, 8, 16);
            if (free != null) moveTo(free.x, free.y, free.z);
            stuck = 0;
        }
    }

    public boolean isCarrying() { return entityData.get(CARRYING); }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (MODE.equals(key)) modeStart = tickCount;
        if (GRABBING.equals(key) || CARRYING.equals(key)) grabStart = tickCount;
    }

    @Override
    public boolean shouldBeSaved() { return false; }

    public void setMode(Mode m) {
        if (!level().isClientSide && mode() == Mode.DRAG && m != Mode.DRAG) dropBody();
        entityData.set(MODE, m.ordinal());
        modeTime = stared = 0;
    }

    /** Wear another player's skin and name, and follow the target. */
    public void mimicPlayer(ServerPlayer copied, ServerPlayer follow) {
        entityData.set(DISGUISE, Optional.of(copied.getUUID()));
        setCustomName(Component.literal(copied.getGameProfile().getName()));
        setCustomNameVisible(true);
        target = follow;
        daylight = canDig = true; // may be out by day
        ((net.minecraft.world.entity.ai.navigation.GroundPathNavigation) getNavigation()).setCanOpenDoors(true);
        setMode(Mode.MIMIC);
        holdRandomItem();
    }

    public void knockAt(BlockPos door) {
        doorPos = door;
        outside = position();
        setMode(Mode.DOOR);
    }

    private void dropBody() {
        Vec3 f = Vec3.directionFromRotation(0, yBodyRot);
        // same skin, and the feet stay where its hands were
        Corpse.spawn((ServerLevel) level(), Corpse.Kind.BODY, position().subtract(f.scale(1.83)), yBodyRot + 180, null)
                .setSeed(getId());
    }

    public void useBody(Corpse corpse, Mode m) {
        body = corpse;
        setMode(m);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide || !isAlive()) return;
        if (bornAtNight == null) bornAtNight = isNight(level());
        if (bornAtNight && !isNight(level()) && !isGrabbing()) {
            bornAtNight = false;
            sunrise();
            return;
        }
        if (stunTicks > 0) { // on its knees
            getNavigation().stop();
            setDeltaMovement(0, getDeltaMovement().y, 0);
            if (--stunTicks == 0) entityData.set(STUNNED, false);
            return;
        }
        entityData.set(CLIMBING, !isGrabbing() && horizontalCollision && tallWall()
                && (mode() == Mode.CHASE || mode() == Mode.STALK || mode() == Mode.HUNT));
        if (tickCount % 5 == 0) watchForSighting();
        if (vanishesWhenStared() && staredDown()) return;
        if (isGrabbing()) { grabTick(); return; }

        Mode mode = mode();
        ServerPlayer p = valid(target) ? target : (ServerPlayer) level().getNearestPlayer(getX(), getY(), getZ(), 64,
                e -> e instanceof ServerPlayer s && valid(s));
        if (p == null) { getNavigation().stop(); return; }
        modeTime++;
        double dist = distanceTo(p);

        switch (mode) {
            case MIMIC -> mimicTick(p, dist);
            case CHASE -> chaseTick(p, dist);
            case PRAISE, EAT, DRAG -> ritualTick(mode, p, dist);
            case DOOR, REACH -> doorTick(p);
            case MINE -> mineTick(p, dist);
            case HALL, POINT, OBSERVE, WATCH, CONTACT, PHOTO -> apparitionTick(mode, p, dist);
            case HUNT -> huntTick(p, dist);
            case WALK -> walkTick(p, dist);
            case DEAD, RISE -> deadTick(p, dist);
            case PEEK, WRONG, STRANGER -> lingerTick(mode, p, dist);
            case SWITCH -> switchTick(p, dist);
            case COPY -> copyTick(p, dist);
            default -> stalkTick(mode, p, dist);
        }
    }

    private boolean valid(ServerPlayer p) {
        return p != null && p.isAlive() && !p.hasDisconnected() && p.level() == level()
                && !p.isCreative() && !p.isSpectator();
    }

    private boolean rushing;

    /** Walks up like a friend, waves by crouching, edges closer, then breaks into a sprint. */
    private void mimicTick(ServerPlayer p, double dist) {
        getLookControl().setLookAt(p, 60, 60);
        unstick(p);
        useDoors();
        if (rushing) {
            setPose(Pose.STANDING);
            setSprinting(true);
            if (modeTime % 5 == 0) getNavigation().moveTo(p, chaseSpeed());
            if (dist < 2.5 && hasLineOfSight(p)) reveal(p);
            else if (modeTime > 1200) vanish();
            return;
        }
        if (dist < 3 && modeTime > 40 && hasLineOfSight(p)) { reveal(p); return; }
        boolean waving = modeTime % 100 < 30 && dist < 12;
        setPose(waving && modeTime / 4 % 2 == 0 ? Pose.CROUCHING : Pose.STANDING);
        if (waving || (dist < 5 && hasLineOfSight(p))) {
            getNavigation().stop();
            faceAt(p.getX(), p.getZ());
        } else if (modeTime % 10 == 0) {
            getNavigation().moveTo(p, 0.9);
        }
        if (modeTime % 37 == 0) swing(InteractionHand.MAIN_HAND);
        if (modeTime % 53 == 0 && onGround()) getJumpControl().jump();
        if (--mimicTimer <= 0) {
            VoicePlugin.mimic(this, p.getUUID(), disguise());
            mimicTimer = 160 + random.nextInt(200);
        }
        // had enough of pretending: after being close for a while, or after 30 seconds
        if ((dist < 8 && ++stared > 140) || modeTime > 600) {
            rushing = true;
            modeTime = 0;
        }
    }

    private BlockPos openedDoor;
    private int doorOpenedAt;

    /** Opens wooden doors in its way and shuts them behind itself, like a player would. */
    private void useDoors() {
        if (openedDoor != null) {
            BlockState s = level().getBlockState(openedDoor);
            if (tickCount - doorOpenedAt > 25 && position().distanceTo(Vec3.atBottomCenterOf(openedDoor)) > 1.8) {
                if (s.getBlock() instanceof DoorBlock door) door.setOpen(this, level(), s, openedDoor, false);
                openedDoor = null;
            }
            return;
        }
        for (BlockPos found : BlockPos.betweenClosed(blockPosition().offset(-1, 0, -1), blockPosition().offset(1, 0, 1))) {
            BlockState s = level().getBlockState(found);
            if (s.is(net.minecraft.tags.BlockTags.WOODEN_DOORS) && s.getBlock() instanceof DoorBlock door
                    && !s.getValue(DoorBlock.OPEN)) {
                openedDoor = found.immutable();
                doorOpenedAt = tickCount;
                door.setOpen(this, level(), s, openedDoor, true);
                swing(InteractionHand.MAIN_HAND);
                return;
            }
        }
    }

    private void holdRandomItem() {
        Item[] items = {Items.IRON_PICKAXE, Items.STONE_PICKAXE, Items.IRON_AXE, Items.STONE_AXE,
                Items.IRON_SWORD, Items.TORCH, Items.BREAD, Items.DIAMOND_PICKAXE};
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(items[random.nextInt(items.length)]));
        setDropChance(EquipmentSlot.MAINHAND, 0);
    }

    /** The stolen skin tears away and the chase starts. */
    private void reveal(ServerPlayer p) {
        entityData.set(DISGUISE, Optional.empty());
        setSprinting(false);
        Advance.give(p, "mimic");
        Advance.give(p, "seen");
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        setCustomName(null);
        setCustomNameVisible(false);
        setPose(Pose.STANDING);
        blood(getX(), getY() + 1.2, getZ(), 150, 0.4);
        play(SoundEvents.WOOL_BREAK, 2F);
        play(SoundEvents.SLIME_SQUISH, 2F);
        play(StalkerMod.GIGGLE.get(), 1.5F);
        p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200));
        startChase(p, true);
    }

    private void startChase(ServerPlayer p, boolean rips) {
        target = p;
        ripper = rips;
        Advance.give(p, "chase");
        body = null;
        getNavigation().stop();
        setMode(Mode.CHASE);
    }

    private void chaseTick(ServerPlayer p, double dist) {
        if (canDig) {
            unstick(p);
            useDoors();
        }
        getLookControl().setLookAt(p, 60, 60);
        entityData.set(CHASING, p.getId());
        if (modeTime >= 30 && modeTime % 8 == 6) getNavigation().moveTo(p, chaseSpeed());
        if (modeTime > 30 && dist < 2.3 && hasLineOfSight(p)) startGrab(p);
        else if (modeTime > 800 || dist > 48) vanish();
    }

    private void ritualTick(Mode mode, ServerPlayer p, double dist) {
        if (mode != Mode.DRAG) {
            if (snapTicks > 0) {
                getNavigation().stop();
                if (--snapTicks == 0) {
                    play(StalkerMod.GIGGLE.get(), 1.5F);
                    discard();
                }
                return;
            }
            if (modeTime > 20 && looking(p, 0.93) && p.hasLineOfSight(this)) {
                entityData.set(SNAPPED, true);
                snapTicks = 30;
                play(SoundEvents.SKELETON_HURT, 2F);
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0, false, false));
                return;
            }
        }
        if (dist < 9 && hasLineOfSight(p)) {
            play(StalkerMod.GIGGLE.get(), 1.5F);
            startChase(p, false);
            return;
        }
        if (modeTime > 900 || (mode != Mode.DRAG && (body == null || body.isRemoved()))) { vanish(); return; }
        if (mode == Mode.DRAG) {
            dragTick(p);
            return;
        }
        getNavigation().stop();
        {
            faceAt(body.getX(), body.getZ());
            if (mode == Mode.EAT && modeTime % 15 == 0) {
                play(SoundEvents.GENERIC_EAT, 1.5F);
                blood(body.getX(), body.getY() + 0.4, body.getZ(), 10, 0.15);
            }
            if (mode == Mode.PRAISE && modeTime % 80 == 0) play(StalkerMod.WHISPER.get(), 2F);
        }
    }

    private int pause;

    /** Goes where it likes, hauling the body behind it, stopping now and then to look or feed. */
    private void dragTick(ServerPlayer p) {
        if (pause > 0) {
            pause--;
            getNavigation().stop();
            if (pause > 20) getLookControl().setLookAt(p, 30, 30);
            return;
        }
        if (random.nextInt(160) == 0) {
            pause = 30 + random.nextInt(40);
            play(random.nextBoolean() ? StalkerMod.BREATH.get() : SoundEvents.GENERIC_EAT, 1.5F);
            return;
        }
        boolean blocked = false;
        if (tickCount % 30 == 0) {
            blocked = lastPos != null && position().distanceToSqr(lastPos) < 0.2;
            lastPos = position();
        }
        if (blocked || getNavigation().isDone()) {
            Vec3 to = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPos(this, 12, 4);
            if (to != null) getNavigation().moveTo(to.x, to.y, to.z, 0.5);
            if (blocked && onGround()) getJumpControl().jump();
        }
        if (modeTime % 18 == 0) play(SoundEvents.GRAVEL_STEP, 1.2F);
        if (modeTime % 6 == 0) {
            Vec3 behind = position().subtract(Vec3.directionFromRotation(0, yBodyRot).scale(1.5));
            Corpse.spawn((ServerLevel) level(), Corpse.Kind.BLOOD, behind, random.nextInt(360), null);
        }
    }

    /** Knocks, bursts in, seizes whoever it can reach and runs back out with them. */
    private void doorTick(ServerPlayer p) {
        getNavigation().stop();
        BlockState state = level().getBlockState(doorPos);
        Vec3 doorway = Vec3.atBottomCenterOf(doorPos);
        if (modeTime < 70) {
            if (!(state.getBlock() instanceof DoorBlock)) { vanish(); return; }
            faceAt(doorway.x, doorway.z);
            if (modeTime == 20 || modeTime == 32 || modeTime == 44) {
                swing(InteractionHand.MAIN_HAND);
                play(SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 1.3F);
            }
            return;
        }
        if (modeTime == 70) {
            if (state.getBlock() instanceof DoorBlock door) {
                door.setOpen(this, level(), state, doorPos, true);
                ((ServerLevel) level()).sendParticles(new net.minecraft.core.particles.BlockParticleOption(
                        net.minecraft.core.particles.ParticleTypes.BLOCK, state),
                        doorway.x, doorway.y + 1, doorway.z, 80, 0.3, 0.7, 0.3, 0.1);
            }
            entityData.set(MODE, Mode.REACH.ordinal());
            Advance.give(p, "door");
            play(SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, 2F);
            play(StalkerMod.GIGGLE.get(), 2F);
        }
        // through the doorway first, then straight at them
        boolean inside = position().subtract(doorway).dot(doorway.subtract(outside)) > 0.2;
        boolean reachable = p.position().distanceTo(doorway) < 10;
        if (!reachable || modeTime > 150) { vanish(); return; }
        glide(inside ? p.position() : doorway.add(doorway.subtract(outside).scale(0.4)), 0.34);
        if (inside && distanceTo(p) < 1.8) {
            ripper = false;
            startGrab(p);
            carryFrom = position();
            exit.clear();
            exit.add(doorway);
            exit.add(outside);
            runDir = outside.subtract(doorway).multiply(1, 0, 1).normalize();
            entityData.set(CARRYING, true);
            setMode(Mode.STALK);
        }
    }

    /** Moves straight toward a point, ignoring the low door frame. */
    private void glide(Vec3 to, double speed) {
        Vec3 d = to.subtract(position());
        Vec3 next = d.length() <= speed ? to : position().add(d.normalize().scale(speed));
        faceAt(to.x, to.z);
        moveTo(next.x, next.y, next.z);
        setDeltaMovement(Vec3.ZERO);
    }

    /** Punches a narrow tunnel through natural stone and dirt toward the player. */
    private void mineTick(ServerPlayer p, double dist) {
        getLookControl().setLookAt(p, 60, 60);
        if (dist < 9 && hasLineOfSight(p)) { startChase(p, false); return; }
        if (modeTime > 1200) { vanish(); return; }

        BlockPos feet = blockPosition();
        int dx = p.getBlockX() - feet.getX(), dz = p.getBlockZ() - feet.getZ();
        Direction d = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST)
                : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
        BlockPos next = feet.relative(d);
        if (p.getY() < getY() - 1.5) next = next.below();
        else if (p.getY() > getY() + 1.5) next = next.above();

        BlockPos[] column = {next.above(2), next.above(), next, feet.above(3), next.above(3)};
        int needed = next.getY() == feet.getY() ? 3 : next.getY() > feet.getY() ? 4 : 5;
        for (int i = 0; i < needed; i++) {
            BlockPos at = column[i];
            BlockState state = level().getBlockState(at);
            if (state.getCollisionShape(level(), at).isEmpty() && state.getFluidState().isEmpty()) continue;
            if (!Director.diggable(level(), at)) { vanish(); return; }
            getNavigation().stop();
            faceAt(at.getX() + 0.5, at.getZ() + 0.5);
            if (!at.equals(mining)) { mining = at; punches = 0; }
            if (modeTime % 5 == 0) {
                punches++;
                swing(InteractionHand.MAIN_HAND);
                play(state.getSoundType().getHitSound(), 1.5F);
                level().destroyBlockProgress(getId(), at, punches * 3);
                if (punches >= 3) {
                    level().destroyBlockProgress(getId(), at, -1);
                    level().destroyBlock(at, true);
                }
            }
            return;
        }
        getMoveControl().setWantedPosition(next.getX() + 0.5, next.getY(), next.getZ() + 0.5, 0.8);
        if (next.getY() > feet.getY() && onGround()) getJumpControl().jump();
    }

    private void stalkTick(Mode mode, ServerPlayer p, double dist) {
        getLookControl().setLookAt(p, 60, 60);
        if (dist < 2.3 && hasLineOfSight(p)) {
            if (!violent(p)) { vanish(); return; }
            ripper = false;
            startGrab(p);
            return;
        }
        if (mode == Mode.WINDOW) {
            // No line-of-sight test here: glass blocks that ray
            getNavigation().stop();
            faceAt(p.getX(), p.getZ());
            int beat = modeTime % 100;
            if (beat == 20 || beat == 30 || beat == 40) {
                swing(InteractionHand.MAIN_HAND);
                play(SoundEvents.GLASS_HIT, 1.6F);
            }
            if (modeTime > 400) vanish();
        } else if (mode == Mode.TREE) {
            getNavigation().stop();
            faceAt(p.getX(), p.getZ());
            if (dist < 8 || modeTime > 400) {
                if (violent(p)) setMode(Mode.STALK);
                else vanish();
            }
        } else if (looking(p, 0.6) && p.hasLineOfSight(this)) {
            getNavigation().stop();
            setDeltaMovement(0, getDeltaMovement().y, 0);
            if (++stared > 60) vanish();
        } else {
            stared = 0;
            if (modeTime % 10 == 0) getNavigation().moveTo(p, dist > 12 ? 1.32 : 0.95);
        }
        if (--mimicTimer <= 0) {
            VoicePlugin.mimic(this, p.getUUID(), null);
            mimicTimer = 300 + random.nextInt(500);
        }
    }

    private void startGrab(ServerPlayer p) {
        victim = p;
        grabTime = 0;
        healthAtGrab = getHealth();
        HELD.add(p.getUUID());
        entityData.set(GRABBING, true);
        getNavigation().stop();
        p.stopRiding();
        play(StalkerMod.GIGGLE.get(), 2F);
    }

    /** Head bite, or (after a disguise chase) a slow pull into two halves. Deal 10 damage early to escape. */
    private void grabTick() {
        boolean split = top != null;
        if (!valid(victim) || (!split && isStunned())) {
            release();
            setMode(Mode.STALK);
            return;
        }
        if (carryFrom != null) { carryTick(); return; }
        grabTime++;
        getNavigation().stop();
        if (grabTime < 36 || ripper) faceAt(victim.getX(), victim.getZ());
        Vec3 front = Vec3.directionFromRotation(0, getYRot());
        double reach = ripper ? 1.1 : 0.75;
        holdAt = new Vec3(getX() + front.x * reach, getY() + (ripper ? 0.35 : 0.1), getZ() + front.z * reach);
        victim.connection.teleport(holdAt.x, holdAt.y, holdAt.z, getYRot() + 180, 0);
        victim.setDeltaMovement(Vec3.ZERO);
        if (grabTime == 25) victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 120));
        if (!ripper) { biteTick(front); return; }
        if (grabTime % 15 == 0 && grabTime < 50) play(SoundEvents.LEASH_KNOT_PLACE, 2F);
        if (grabTime == 50) {
            victim.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 80, 0, false, false));
            top = Corpse.spawn((ServerLevel) level(), Corpse.Kind.TOP, holdAt, getYRot() + 180, victim.getUUID());
            bottom = Corpse.spawn((ServerLevel) level(), Corpse.Kind.BOTTOM, holdAt, getYRot() + 180, victim.getUUID());
            crunch();
        }
        if (grabTime > 50 && top != null && bottom != null) {
            double gap = (grabTime - 50) * 0.012;
            top.setPos(holdAt.x, holdAt.y + gap, holdAt.z);
            bottom.setPos(holdAt.x, holdAt.y - Math.min(gap, 0.3), holdAt.z);
            if (grabTime % 8 == 0) {
                play(SoundEvents.SLIME_SQUISH, 1.5F);
                blood(holdAt.x, holdAt.y + 0.8, holdAt.z, 30, 0.2);
            }
        }
        if (grabTime >= 110) killVictim();
    }

    /** Runs in a straight line away from the door, only swerving round obstacles. */
    private void carryTick() {
        grabTime++;
        double gone = position().subtract(carryFrom).multiply(1, 0, 1).length();
        if (!exit.isEmpty()) { // out the way it came in
            glide(exit.get(0), 0.42);
            if (position().distanceTo(exit.get(0)) < 0.1) exit.remove(0);
            Vec3 ahead = Vec3.directionFromRotation(0, getYRot());
            victim.connection.teleport(getX() + ahead.x * 0.6, getY() + 0.1, getZ() + ahead.z * 0.6, getYRot() + 180, 0);
            victim.setDeltaMovement(Vec3.ZERO);
            return;
        }
        Vec3 step = gone >= 50 || grabTime > 200 ? null : runStep();
        if (step == null) { // far enough (or boxed in): stop and feed
            carryFrom = null;
            grabTime = 0;
            entityData.set(CARRYING, false);
            return;
        }
        Vec3 d = step.subtract(position()).multiply(1, 0, 1).normalize();
        moveTo(step.x, step.y, step.z);
        setDeltaMovement(Vec3.ZERO);
        faceAt(step.x + d.x, step.z + d.z);
        if (grabTime % 6 == 0) play(SoundEvents.GRAVEL_STEP, 2F);
        victim.connection.teleport(getX() + d.x * 0.8, getY() + 0.4, getZ() + d.z * 0.8, getYRot() + 180, 0);
        victim.setDeltaMovement(Vec3.ZERO);
    }

    private Vec3 runStep() {
        // one side is always tried first, so it follows a wall instead of dithering
        for (int turn : new int[]{0, 25, 50, 75, 100, -25, -50, -75, -100}) {
            Vec3 d = runDir.yRot((float) Math.toRadians(turn));
            double x = getX() + d.x * 0.46, z = getZ() + d.z * 0.46;
            for (int dy : new int[]{0, 1, -1, -2, -3}) {
                BlockPos at = BlockPos.containing(x, getY() + dy + 0.01, z);
                if (!level().getBlockState(at.below()).getCollisionShape(level(), at.below()).isEmpty()
                        && level().getBlockState(at).getCollisionShape(level(), at).isEmpty()
                        && level().getBlockState(at.above()).getCollisionShape(level(), at.above()).isEmpty()
                        && level().getFluidState(at).isEmpty()) return new Vec3(x, at.getY(), z);
            }
        }
        return null;
    }

    /** Chomp at 36, spit the head out at 60, drop the body at 80. */
    private void biteTick(Vec3 front) {
        ServerLevel level = (ServerLevel) level();
        Vec3 mouth = position().add(front.x * 0.45, 1.7, front.z * 0.45);
        if (grabTime == 36) {
            crunch();
            blood(mouth.x, mouth.y, mouth.z, 120, 0.3);
            victim.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 80, 0, false, false));
            headless = Corpse.spawn(level, Corpse.Kind.HEADLESS, holdAt, getYRot() + 180, victim.getUUID());
            head = Corpse.spawn(level, Corpse.Kind.HEAD, mouth, getYRot() + 180, victim.getUUID());
        }
        if (grabTime > 36 && grabTime < 60 && grabTime % 6 == 0) blood(holdAt.x, holdAt.y + 1.4, holdAt.z, 25, 0.1);
        if (grabTime == 60) play(SoundEvents.LLAMA_SPIT, 2F);
        if (grabTime > 60 && head != null) { // the head arcs through the air and lands
            double t = grabTime - 60;
            double y = Math.max(getY() + 0.27, mouth.y + 0.12 * t - 0.016 * t * t);
            boolean flying = y > getY() + 0.28;
            if (flying) head.setPos(mouth.x + front.x * 0.14 * t, y, mouth.z + front.z * 0.14 * t);
            else if (head.getY() != y) {
                head.setPos(head.getX(), y, head.getZ());
                play(SoundEvents.SLIME_SQUISH_SMALL, 2F);
                Corpse.spawn(level, Corpse.Kind.BLOOD, new Vec3(head.getX(), getY(), head.getZ()), 0, null);
            }
        }
        if (grabTime >= 80) {
            if (headless != null) {
                Corpse.spawn(level, Corpse.Kind.NECK_BODY, position().add(front.scale(1.9)), getYRot(), victim.getUUID());
                headless.discard();
            }
            killVictim();
        }
    }

    private void crunch() {
        play(SoundEvents.PLAYER_ATTACK_CRIT, 2F);
        play(SoundEvents.SKELETON_HURT, 1.5F);
        blood(victim.getX(), victim.getEyeY(), victim.getZ(), 40, 0.25);
    }

    private void killVictim() {
        ServerPlayer p = victim;
        if (top != null) layDown(p);
        release();
        p.hurt(damageSources().mobAttack(this), Float.MAX_VALUE);
        vanish();
    }

    private void layDown(ServerPlayer p) {
        BlockPos floor = BlockPos.containing(holdAt);
        for (int i = 0; i < 8 && level().getBlockState(floor.below()).getCollisionShape(level(), floor.below()).isEmpty(); i++) {
            floor = floor.below();
        }
        Vec3 side = Vec3.directionFromRotation(0, getYRot() + 90).scale(0.7);
        Vec3 at = new Vec3(holdAt.x, floor.getY(), holdAt.z);
        Corpse.spawn((ServerLevel) level(), Corpse.Kind.LAID_TOP, at.add(side), getYRot() + 40, p.getUUID());
        Corpse.spawn((ServerLevel) level(), Corpse.Kind.LAID_BOTTOM, at.subtract(side), getYRot() - 30, p.getUUID());
    }

    private void release() {
        entityData.set(GRABBING, false);
        entityData.set(CARRYING, false);
        carryFrom = null;
        exit.clear();
        if (top != null) top.discard(); // never leave halves standing
        if (bottom != null) bottom.discard();
        top = bottom = null;
        if (victim != null) HELD.remove(victim.getUUID());
        victim = null;
    }

    private void blood(double x, double y, double z, int count, double spread) {
        ((ServerLevel) level()).sendParticles(new DustParticleOptions(new Vector3f(0.45F, 0, 0), 1.6F),
                x, y, z, count, spread, spread, spread, 0);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide && headless != null) headless.discard();
        if (!level().isClientSide && top != null) top.discard();
        if (!level().isClientSide && bottom != null) bottom.discard();
        if (!level().isClientSide && victim != null) HELD.remove(victim.getUUID());
                super.remove(reason);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL)) return false;
        if (!level().isClientSide && (mode() == Mode.HALL || mode() == Mode.POINT || mode() == Mode.OBSERVE
                || mode() == Mode.WATCH || mode() == Mode.CONTACT)) { discard(); return false; }
        float before = getHealth();
        boolean hit = super.hurt(source, amount);
        if (hit && !level().isClientSide && isAlive() && source.getEntity() instanceof ServerPlayer hero) {
            hurtBank += before - getHealth();
            if (hurtBank >= 20) { // ten hearts: knocked to its knees for two seconds
                hurtBank = 0;
                stunTicks = 40;
                entityData.set(STUNNED, true);
                if (isGrabbing()) {
                    release();
                    setMode(Mode.STALK);
                }
                Advance.give(hero, "stun");
                play(SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, 1F);
            }
        }
        if (hit && (mode() == Mode.WALK || mode() == Mode.PEEK || mode() == Mode.WRONG || mode() == Mode.STRANGER || mode() == Mode.COPY)) {
            discard();
            return hit;
        }
        if (hit && !level().isClientSide && isAlive() && !isGrabbing() && !isStunned()
                && source.getEntity() instanceof ServerPlayer p && valid(p)) {
            if (mode() == Mode.MIMIC) reveal(p);
            else if (mode() != Mode.CHASE) startChase(p, false);
        }
        return hit;
    }

    private void faceAt(double x, double z) {
        float yaw = (float) Math.toDegrees(Math.atan2(z - getZ(), x - getX())) - 90;
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    private boolean looking(ServerPlayer p, double threshold) {
        Vec3 toMe = getEyePosition().subtract(p.getEyePosition()).normalize();
        return p.getViewVector(1).normalize().dot(toMe) > threshold;
    }

    private void vanish() {
        if (stared > 20 && level().getNearestPlayer(this, 64) instanceof ServerPlayer seer && valid(seer)) {
            Signs.leave(seer, "seen", blockPosition());
        }
        if (mode() == Mode.DRAG) dropBody();
        play(StalkerMod.GIGGLE.get(), 1F);
        discard();
    }

    private void play(SoundEvent s, float volume) {
        level().playSound(null, getX(), getY(), getZ(), s, SoundSource.HOSTILE, volume, 0.8F + random.nextFloat() * 0.3F);
    }

    private boolean tallWall() {
        BlockPos ahead = blockPosition().relative(Direction.fromYRot(getYRot()));
        return !level().getBlockState(ahead.above()).getCollisionShape(level(), ahead.above()).isEmpty();
    }

    /** Records who has laid eyes on it, for advancements and its memory of places. */
    private void watchForSighting() {
        Mode m = mode();
        if (m == Mode.MIMIC || m == Mode.STRANGER || m == Mode.COPY) return;
        for (ServerPlayer p : ((ServerLevel) level()).players()) {
            if (!valid(p) || distanceToSqr(p) > 56 * 56 || !looking(p, 0.9)) continue;
            if (m != Mode.WINDOW && !p.hasLineOfSight(this)) continue;
            Advance.give(p, "seen");
            String id = switch (m) {
                case STALK -> null;
                case HALL -> "hallway";
                case REACH -> "door";
                case POINT -> "house";
                case WATCH -> "visit";
                case RISE, DEAD -> "fakedeath";
                case PEEK -> "corner";
                case WALK -> "longwalk";
                case SWITCH -> "treeswitch";
                default -> m.name().toLowerCase(java.util.Locale.ROOT);
            };
            if (id != null) Advance.give(p, id);
            if (p.getRandom().nextInt(60) == 0 && Stage.allows(p, "glitch")) Screens.run(p, "glitch");
            if (!sighted) {
                sighted = true;
                Haunts.remember(p, blockPosition());
            }
        }
    }

    void walkAcross(ServerPlayer p, Vec3 to) {
        crossTo = to;
        apparition(Mode.WALK, p);
    }

    /** The Long Walk: a silhouette crosses the view and never looks over. */
    private void walkTick(ServerPlayer p, double dist) {
        if (modeTime % 10 == 1) getNavigation().moveTo(crossTo.x, crossTo.y, crossTo.z, 0.55);
        if (dist < 16 || modeTime > 300 || position().distanceTo(crossTo) < 2) discard();
    }

    /** The Fake Death: lies still until approached, then gets up. */
    private void deadTick(ServerPlayer p, double dist) {
        getNavigation().stop();
        if (mode() == Mode.DEAD) {
            if (dist < 6) {
                setMode(Mode.RISE);
                play(SoundEvents.SKELETON_HURT, 2F);
                play(StalkerMod.GIGGLE.get(), 2F);
                Advance.give(p, "fakedeath");
            } else if (modeTime > 2400) discard();
        } else if (modeTime > 16) {
            startChase(p, false);
        }
    }

    private void lingerTick(Mode mode, ServerPlayer p, double dist) {
        getNavigation().stop();
        faceAt(p.getX(), p.getZ());
        if (mode == Mode.PEEK) {
            if (modeTime > 80 || dist < 6) discard();
        } else if (mode == Mode.WRONG) {
            if (dist < 8 || modeTime > 200) discard();
        } else if (dist < 16 || modeTime > 400) {
            discard();
        }
    }

    /** The Tree Switch: look away and back, and it is behind a nearer tree. */
    private void switchTick(ServerPlayer p, double dist) {
        getNavigation().stop();
        faceAt(p.getX(), p.getZ());
        boolean seeing = looking(p, 0.75) && p.hasLineOfSight(this);
        if (seeing) {
            wasSeen = true;
            unseenTicks = 0;
        } else if (wasSeen && ++unseenTicks > 25) {
            Vec3 next = Haunts.treeSpot((ServerLevel) level(), p, 8, dist - 3);
            if (next == null || ++moves > 3) { discard(); return; }
            moveTo(next.x, next.y, next.z);
            play(StalkerMod.WHISPER.get(), 0.8F);
            wasSeen = false;
            unseenTicks = 0;
        }
        if (dist < 7 || modeTime > 900) discard();
    }

    /** A player-shaped figure with no name. */
    void stranger(ServerPlayer p, UUID looksLike) {
        entityData.set(DISGUISE, Optional.of(looksLike));
        apparition(Mode.STRANGER, p);
    }

    /** Sightings that never attack. */
    private boolean vanishesWhenStared() {
        return switch (mode()) {
            case TREE, WINDOW, OBSERVE, HALL, POINT, WATCH, WALK, PEEK, WRONG, SWITCH, STRANGER, PHOTO -> true;
            default -> false;
        };
    }

    /** True once a player has held their crosshair on it for a full second. */
    private boolean staredDown() {
        Mode m = mode();
        ServerPlayer watcher = null;
        for (ServerPlayer p : ((ServerLevel) level()).players()) {
            if (!valid(p) || distanceToSqr(p) > 72 * 72) continue;
            Vec3 eye = p.getEyePosition();
            if (getBoundingBox().inflate(0.35).clip(eye, eye.add(p.getLookAngle().scale(72))).isPresent()
                    && (m == Mode.WINDOW || m == Mode.PEEK || p.hasLineOfSight(this))) watcher = p;
        }
        gaze = watcher == null ? 0 : gaze + 1;
        if (gaze < 20) return false;
        gaze = 0;
        if (m == Mode.STRANGER) Advance.give(watcher, watcher.getUUID().equals(disguise()) ? "doppel" : "stranger");
        if (m == Mode.SWITCH && ++moves <= 3) { // gone, and behind a nearer tree
            Vec3 next = Haunts.treeSpot((ServerLevel) level(), watcher, 7, distanceTo(watcher) - 3);
            if (next != null) {
                moveTo(next.x, next.y, next.z);
                wasSeen = false;
                unseenTicks = 0;
                return true;
            }
        }
        if (m != Mode.STRANGER) Signs.leave(watcher, "seen", blockPosition());
        discard();
        return true;
    }

    private record Step(Vec3 pos, float yaw, float head, float pitch, boolean crouch, boolean swing) {}
    private final java.util.ArrayDeque<Step> memory = new java.util.ArrayDeque<>();
    private Vec3 anchor, mimicked, hideAt;

    void copy(ServerPlayer p) {
        entityData.set(DISGUISE, Optional.of(p.getUUID()));
        apparition(Mode.COPY, p);
    }

    /** Repeats you three seconds late, then stops, looks, and walks off behind a tree for good. */
    private void copyTick(ServerPlayer p, double dist) {
        if (modeTime < 360 && dist > 5) {
            memory.add(new Step(p.position(), p.getYRot(), p.getYHeadRot(), p.getXRot(), p.isCrouching(), p.swinging));
            if (memory.size() <= 60) return;
            Step then = memory.poll();
            if (anchor == null) {
                anchor = position();
                mimicked = then.pos();
            }
            Vec3 to = anchor.add(then.pos().subtract(mimicked));
            BlockPos at = BlockPos.containing(to);
            if (level().getBlockState(at).getCollisionShape(level(), at).isEmpty()) moveTo(to.x, to.y, to.z);
            setDeltaMovement(Vec3.ZERO);
            setYRot(then.yaw());
            setYBodyRot(then.yaw());
            setYHeadRot(then.head());
            setXRot(then.pitch());
            setPose(then.crouch() ? Pose.CROUCHING : Pose.STANDING);
            if (then.swing()) swing(InteractionHand.MAIN_HAND);
            return;
        }
        if (hideAt == null) { // it stops copying
            setPose(Pose.STANDING);
            faceAt(p.getX(), p.getZ());
            getLookControl().setLookAt(p, 90, 90);
            hideAt = Haunts.treeSpot((ServerLevel) level(), p, dist + 3, dist + 18);
            if (hideAt == null) hideAt = position().add(position().subtract(p.position()).normalize().scale(14));
            stared = 0;
            return;
        }
        if (++stared > 50 && stared % 10 == 0) getNavigation().moveTo(hideAt.x, hideAt.y, hideAt.z, 0.8);
        if ((stared > 60 && position().distanceTo(hideAt) < 1.6) || stared > 260) {
            Advance.give(p, "copy");
            discard();
        }
    }
}
