package com.example.stalker;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Ordinary-looking mobs that have the stalker inside. */
@Mod.EventBusSubscriber(modid = StalkerMod.ID)
public class Animals {
    static final String TAG = "stalkerDisguise";
    /** Max health is sent to clients, so a tiny modifier tells them which mobs to give the face. */
    static final java.util.UUID MARK = java.util.UUID.fromString("6f1c2b7e-8a4d-4f7b-9c55-1d2e3f4a5b6c");

    static void mark(Mob m) {
        m.getPersistentData().putBoolean(TAG, true);
        m.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).addPermanentModifier(
                new net.minecraft.world.entity.ai.attributes.AttributeModifier(MARK, "stalker", 0.01,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION));
    }

    static boolean isDisguise(Entity e) { return e.getPersistentData().getBoolean(TAG); }

    private static boolean survival(ServerPlayer p) { return p.isAlive() && !p.isCreative() && !p.isSpectator(); }

    @SubscribeEvent
    public static void tick(LivingEvent.LivingTickEvent e) {
        if (!(e.getEntity() instanceof Mob m) || m.level().isClientSide || m.tickCount % 5 != 0 || !isDisguise(m)) return;
        if (StalkerEntity.isNight(m.level())) { m.discard(); return; }
        if (m.tickCount < 40) return;
        if (m.level().getNearestPlayer(m, 3) instanceof ServerPlayer p && survival(p) && m.hasLineOfSight(p)) emerge(m, p);
    }

    @SubscribeEvent
    public static void attacked(LivingAttackEvent e) {
        if (e.getEntity() instanceof Mob m && !m.level().isClientSide && isDisguise(m)
                && e.getSource().getEntity() instanceof ServerPlayer p && survival(p)) {
            e.setCanceled(true);
            emerge(m, p);
        }
    }

    @SubscribeEvent
    public static void used(PlayerInteractEvent.EntityInteract e) {
        if (e.getTarget() instanceof Mob m && isDisguise(m) && e.getEntity() instanceof ServerPlayer p && survival(p)) {
            e.setCanceled(true);
            emerge(m, p);
        }
    }

    private static void emerge(Mob m, ServerPlayer p) {
        if (m.isRemoved()) return;
        ServerLevel level = (ServerLevel) m.level();
        StalkerEntity s = StalkerMod.STALKER.get().spawn(level, m.blockPosition(), MobSpawnType.EVENT);
        if (s == null) return;
        s.moveTo(m.getX(), m.getY(), m.getZ(), m.getYRot(), 0);
        m.discard();
        s.emerge(p);
        Director.scream(level, p);
    }
}
