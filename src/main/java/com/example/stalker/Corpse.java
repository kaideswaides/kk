package com.example.stalker;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import java.util.Optional;
import java.util.UUID;

/** Scenery: a pile, a single body, or one half of a player. */
public class Corpse extends Entity {
    public enum Kind { PILE, BODY, TOP, BOTTOM, BLOOD, HEADLESS, HEAD, NECK_BODY }

    private static final EntityDataAccessor<Integer> KIND =
            SynchedEntityData.defineId(Corpse.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<UUID>> SKIN =
            SynchedEntityData.defineId(Corpse.class, EntityDataSerializers.OPTIONAL_UUID);

    private static final EntityDataAccessor<Integer> SEED =
            SynchedEntityData.defineId(Corpse.class, EntityDataSerializers.INT);

    public int seed() { return entityData.get(SEED); }
    void setSeed(int seed) { entityData.set(SEED, seed); }

    @Override
    public net.minecraft.world.phys.AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(2.5); }

    public Corpse(EntityType<?> type, Level level) { super(type, level); }

    static Corpse spawn(ServerLevel level, Kind kind, Vec3 at, float yaw, UUID skin) {
        Corpse c = new Corpse(StalkerMod.CORPSE.get(), level);
        c.entityData.set(KIND, kind.ordinal());
        c.entityData.set(SKIN, Optional.ofNullable(skin));
        c.setSeed(level.random.nextInt(100000));
        c.moveTo(at.x, at.y, at.z, yaw, 0);
        level.addFreshEntity(c);
        return c;
    }

    public Kind kind() { return Kind.values()[entityData.get(KIND)]; }
    public UUID skin() { return entityData.get(SKIN).orElse(null); }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && kind() == Kind.HEADLESS && tickCount > 200) discard();
        if (!level().isClientSide && (kind() == Kind.BLOOD || kind() == Kind.HEAD || kind() == Kind.NECK_BODY) && tickCount > 2400) discard(); // trail fades after 2 minutes
        // Player halves clean themselves up after a minute
        if (!level().isClientSide && (kind() == Kind.TOP || kind() == Kind.BOTTOM) && tickCount > 1200) discard();
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(KIND, 0);
        entityData.define(SEED, 0);
        entityData.define(SKIN, Optional.empty());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(KIND, tag.getInt("kind"));
        setSeed(tag.getInt("seed"));
        if (tag.hasUUID("skin")) entityData.set(SKIN, Optional.of(tag.getUUID("skin")));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("kind", kind().ordinal());
        tag.putInt("seed", seed());
        if (skin() != null) tag.putUUID("skin", skin());
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
