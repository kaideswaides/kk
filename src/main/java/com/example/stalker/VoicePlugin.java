package com.example.stalker;

import de.maxhenkel.voicechat.api.*;
import de.maxhenkel.voicechat.api.audiochannel.AudioPlayer;
import de.maxhenkel.voicechat.api.audiochannel.EntityAudioChannel;
import de.maxhenkel.voicechat.api.events.*;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@ForgeVoicechatPlugin
public class VoicePlugin implements VoicechatPlugin {
    private static VoicechatServerApi api;
    private static final Set<UUID> consent = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Recording> live = new ConcurrentHashMap<>();
    private static final Map<UUID, Deque<List<byte[]>>> clips = new ConcurrentHashMap<>();

    private static class Recording {
        final List<byte[]> frames = new ArrayList<>();
        long last;
    }

    @Override
    public String getPluginId() { return StalkerMod.ID; }

    @Override
    public void registerEvents(EventRegistration r) {
        r.registerEvent(VoicechatServerStartedEvent.class, e -> api = e.getVoicechat());
        r.registerEvent(VoicechatServerStoppedEvent.class, e -> { api = null; live.clear(); clips.clear(); consent.clear(); });
        r.registerEvent(MicrophonePacketEvent.class, this::onMic);
    }

    static synchronized void setConsent(UUID id, boolean on) {
        if (on) consent.add(id);
        else { consent.remove(id); live.remove(id); clips.remove(id); }
    }

    private void onMic(MicrophonePacketEvent e) {
        if (e.getSenderConnection() == null) return;
        UUID id = e.getSenderConnection().getPlayer().getUuid();
        byte[] data = e.getPacket().getOpusEncodedData();
        synchronized (VoicePlugin.class) {
            if (!consent.contains(id)) return;
            Recording rec = live.computeIfAbsent(id, k -> new Recording());
            long now = System.currentTimeMillis();
            if (now - rec.last > 500) finish(id, rec);
            rec.last = now;
            if (data.length == 0) finish(id, rec);
            else {
                rec.frames.add(data.clone());
                if (rec.frames.size() >= 200) finish(id, rec); // 4 seconds
            }
        }
    }

    private static void finish(UUID id, Recording rec) {
        if (rec.frames.size() >= 30) { // ignore clicks under 0.6s
            Deque<List<byte[]>> q = clips.computeIfAbsent(id, k -> new ArrayDeque<>());
            q.add(new ArrayList<>(rec.frames));
            while (q.size() > 6) q.poll();
        }
        rec.frames.clear();
    }

    /** Plays a saved clip from the stalker, preferring someone other than the victim. */
    static void mimic(StalkerEntity entity, UUID victim, UUID only) {
        if (api == null) return;
        List<byte[]> clip;
        synchronized (VoicePlugin.class) {
            List<UUID> ids = new ArrayList<>(clips.keySet());
            if (only != null) ids.retainAll(List.of(only));
            else if (ids.size() > 1) ids.remove(victim);
            if (ids.isEmpty()) return;
            List<List<byte[]>> q = new ArrayList<>(clips.get(ids.get(new Random().nextInt(ids.size()))));
            clip = q.get(new Random().nextInt(q.size()));
        }
        OpusDecoder decoder = api.createDecoder();
        List<short[]> parts = new ArrayList<>();
        int length = 0;
        for (byte[] frame : clip) {
            short[] pcm = decoder.decode(frame);
            parts.add(pcm);
            length += pcm.length;
        }
        decoder.close();
        // Slightly slowed, so it sounds almost like your friend but wrong
        short[] audio = new short[length];
        int at = 0;
        for (short[] part : parts) {
            System.arraycopy(part, 0, audio, at, part.length);
            at += part.length;
        }
        short[] slow = new short[(int) (length / 0.92)];
        for (int i = 0; i < slow.length; i++) slow[i] = audio[Math.min(length - 1, (int) (i * 0.92))];

        EntityAudioChannel channel = api.createEntityAudioChannel(UUID.randomUUID(), api.fromEntity(entity));
        if (channel == null) return;
        channel.setDistance(32);
        AudioPlayer player = api.createAudioPlayer(channel, api.createEncoder(), slow);
        player.startPlaying();
    }
}
