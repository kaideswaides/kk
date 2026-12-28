package com.example.stalker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Loops while something is chasing you, and fades away once it has gone or you are dead. */
public class ChaseMusic extends AbstractTickableSoundInstance {
    private static ChaseMusic playing;

    private ChaseMusic() {
        super(StalkerMod.CHASE.get(), SoundSource.RECORDS, SoundInstance.createUnseededRandom());
        looping = true;
        relative = true;
        attenuation = SoundInstance.Attenuation.NONE;
        volume = 0.05F;
    }

    private static boolean hunted() {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !mc.player.isAlive()) return false;
        for (var e : mc.level.entitiesForRendering()) {
            if (e instanceof StalkerEntity s && s.isAlive() && s.chaseTarget() == mc.player.getId()) return true;
        }
        return false;
    }

    @Override
    public void tick() {
        if (hunted()) volume = Math.min(0.6F, volume + 0.04F);
        else if ((volume -= 0.01F) <= 0) { // about three seconds
            stop();
            if (playing == this) playing = null;
        }
    }

    @Mod.EventBusSubscriber(modid = StalkerMod.ID, value = Dist.CLIENT)
    public static class Watcher {
        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent e) {
            var mc = Minecraft.getInstance();
            if (e.phase != TickEvent.Phase.END || mc.player == null || mc.player.tickCount % 10 != 0) return;
            if (playing != null && !mc.getSoundManager().isActive(playing)) playing = null;
            if (playing == null && hunted()) {
                playing = new ChaseMusic();
                mc.getSoundManager().play(playing);
            }
        }
    }
}
