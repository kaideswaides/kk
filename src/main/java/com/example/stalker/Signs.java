package com.example.stalker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.player.*;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

/** It answers what you do, on signs. Also the hallway sighting and grab protection. */
@Mod.EventBusSubscriber(modid = StalkerMod.ID)
public class Signs {
    // "|" starts a new line on the sign
    private static final Map<String, String[]> LINES = Map.ofEntries(
            Map.entry("dawn", new String[]{"I stayed|all night.", "Good morning.", "Sleep well?"}),
            Map.entry("seen", new String[]{"I see you too.", "You looked|for so long.", "Don't look|away again."}),
            Map.entry("torch", new String[]{"Your little|light helps me|find you.", "Leave it dark.|For me."}),
            Map.entry("door", new String[]{"I know how|to knock.", "Nice door.|Thin, too."}),
            Map.entry("bed", new String[]{"Which side|is mine?", "I will watch|you sleep."}),
            Map.entry("wake", new String[]{"You talk|in your sleep.", "You never|woke up once."}),
            Map.entry("dig", new String[]{"I hear you|digging.", "Deeper.|Yes. Deeper."}),
            Map.entry("eat", new String[]{"Save some|for me.", "Eat more.|Get soft."}),
            Map.entry("kill", new String[]{"You're good|at that.", "Did it look|at you too?"}),
            Map.entry("died", new String[]{"Welcome back.", "You came back.|He didn't."}),
            Map.entry("chest", new String[]{"I liked what|you kept there.", "I counted|your things."}),
            Map.entry("run", new String[]{"Run. I like|when you run.", "Where are|we going?"}),
            Map.entry("armor", new String[]{"Metal tastes|so cold.", "I'll peel|that off."}));

    static void leave(ServerPlayer p, String why, BlockPos preferred) {
        ServerLevel level = p.serverLevel();
        if (p.isCreative() || p.isSpectator() || Stage.of(p) < 3) return;
        CompoundTag tag = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        long now = level.getGameTime();
        if (tag.contains("stalkerSign") && now - tag.getLong("stalkerSign") < Config.SIGN_COOLDOWN.get() * 20L) return;
        if (p.getRandom().nextDouble() >= Config.SIGN_CHANCE.get()) return;
        for (int i = 0; i < 40; i++) {
            BlockPos at = preferred != null && i == 0 ? preferred
                    : p.blockPosition().offset(p.getRandom().nextInt(15) - 7, p.getRandom().nextInt(5) - 2,
                            p.getRandom().nextInt(15) - 7);
            Vec3 to = Vec3.atCenterOf(at).subtract(p.position());
            // appear where the player is not looking, so it is discovered
            if (to.length() < 3 || (i < 30 && to.normalize().dot(p.getLookAngle()) > 0.3)) continue;
            if (!level.getBlockState(at).canBeReplaced() || !level.getFluidState(at).isEmpty()
                    || !level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)) continue;
            write(level, at, p, LINES.get(why)[p.getRandom().nextInt(LINES.get(why).length)]);
            tag.putLong("stalkerSign", now);
            p.getPersistentData().put(Player.PERSISTED_NBT_TAG, tag);
            return;
        }
    }

    static void write(ServerLevel level, BlockPos at, ServerPlayer p, String text) {
        float yaw = (float) Math.toDegrees(Math.atan2(p.getZ() - at.getZ() - 0.5, p.getX() - at.getX() - 0.5)) - 90;
        level.setBlock(at, Blocks.DARK_OAK_SIGN.defaultBlockState()
                .setValue(StandingSignBlock.ROTATION, RotationSegment.convertToSegment(yaw)), 3);
        if (level.getBlockEntity(at) instanceof SignBlockEntity sign) {
            String[] lines = text.split("\\|");
            sign.updateText(t -> {
                t = t.setColor(DyeColor.RED).setHasGlowingText(true);
                for (int i = 0; i < lines.length; i++) t = t.setMessage(i, Component.literal(lines[i]));
                return t;
            }, true);
        }
    }

    @SubscribeEvent
    public static void protect(LivingAttackEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && StalkerEntity.HELD.contains(p.getUUID())
                && !(e.getSource().getEntity() instanceof StalkerEntity)
                && !e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void placed(BlockEvent.EntityPlaceEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        Block b = e.getPlacedBlock().getBlock();
        if (b instanceof TorchBlock) leave(p, "torch", null);
        else if (b instanceof DoorBlock) leave(p, "door", null);
        else if (b instanceof BedBlock) leave(p, "bed", null);
    }

    @SubscribeEvent
    public static void broke(BlockEvent.BreakEvent e) {
        if (e.getPlayer() instanceof ServerPlayer p && e.getPos().getY() < 50
                && e.getState().is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD)
                && p.getRandom().nextInt(20) == 0) leave(p, "dig", null);
    }

    @SubscribeEvent
    public static void ate(LivingEntityUseItemEvent.Finish e) {
        if (e.getEntity() instanceof ServerPlayer p && e.getItem().isEdible()) leave(p, "eat", null);
    }

    @SubscribeEvent
    public static void killed(LivingDeathEvent e) {
        if (e.getEntity() instanceof Mob && e.getSource().getEntity() instanceof ServerPlayer p) leave(p, "kill", null);
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && !e.isEndConquered()) leave(p, "died", null);
    }

    @SubscribeEvent
    public static void woke(PlayerWakeUpEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) leave(p, "wake", null);
    }

    @SubscribeEvent
    public static void chest(PlayerContainerEvent.Open e) {
        if (e.getEntity() instanceof ServerPlayer p && e.getContainer() instanceof ChestMenu) leave(p, "chest", null);
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p) || p.tickCount % 20 != 0) return;
        if (p.tickCount % 200 == 0) {
            if (p.isSprinting()) leave(p, "run", null);
            else if (p.getArmorValue() >= 10) leave(p, "armor", null);
        }
        // The Hallway Incident: rolled at the moment a player walks into a cave or tunnel
        ServerLevel level = p.serverLevel();
        BlockPos eye = BlockPos.containing(p.getEyePosition());
        boolean under = level.dimension() == Level.OVERWORLD && !level.canSeeSky(eye)
                && level.getBrightness(net.minecraft.world.level.LightLayer.SKY, eye) < 8;
        boolean was = p.getPersistentData().getBoolean("stalkerUnder");
        p.getPersistentData().putBoolean("stalkerUnder", under);
        if (!under || was || !Stage.allows(p, "hallway") || p.isCreative() || p.isSpectator()
                || level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return;
        long now = level.getGameTime(), last = p.getPersistentData().getLong("stalkerHall");
        if ((last != 0 && now - last < 6000) || p.getRandom().nextDouble() >= Config.HALL_CHANCE.get()) return;
        if (Director.hallway(level, p)) p.getPersistentData().putLong("stalkerHall", now);
    }
}
