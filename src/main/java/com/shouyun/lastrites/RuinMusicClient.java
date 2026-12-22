package com.shouyun.lastrites;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client-side ambient music controller for Last Rites ruins.
 * Smoothly fades in a random track from the 4 ceremonial pieces while inside a ruin,
 * suppresses vanilla background music so tracks never clash, and fades out on leaving.
 */
final class RuinMusicClient {
    private static boolean inRuin;
    private static RuinTrackSound current;
    private static int lastTrackIndex = -1;
    private static int cooldownTicks;

    static void register() {
        RuinMusic.clientReceiver = state -> inRuin = state;
        NeoForge.EVENT_BUS.addListener(RuinMusicClient::onClientTick);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> stopImmediately());
    }

    private static void stopImmediately() {
        inRuin = false;
        cooldownTicks = 0;
        if (current != null) {
            Minecraft.getInstance().getSoundManager().stop(current);
            current = null;
        }
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            stopImmediately();
            return;
        }

        if (current != null && (current.isStopped() || !mc.getSoundManager().isActive(current))) {
            current = null;
        }

        if (inRuin) {
            mc.getMusicManager().stopPlaying();
            if (current != null) {
                current.cancelFadeOut();
            } else if (cooldownTicks > 0) {
                cooldownTicks--;
            } else {
                RuinMusic.Track[] tracks = RuinMusic.Track.values();
                RandomSource rand = mc.level.getRandom();
                int idx = rand.nextInt(tracks.length);
                if (tracks.length > 1 && idx == lastTrackIndex) {
                    idx = (idx + 1 + rand.nextInt(tracks.length - 1)) % tracks.length;
                }
                lastTrackIndex = idx;
                current = new RuinTrackSound(tracks[idx].sound.get(), rand);
                mc.getSoundManager().play(current);
                cooldownTicks = 120 + rand.nextInt(120); // 6-12s pause before starting another random track
            }
        } else {
            cooldownTicks = 0;
            if (current != null) {
                current.beginFadeOut();
            }
        }
    }

    private static final class RuinTrackSound extends AbstractTickableSoundInstance {
        private static final float TARGET_VOLUME = 0.85f;
        private boolean fadingOut;

        RuinTrackSound(SoundEvent sound, RandomSource random) {
            super(sound, SoundSource.RECORDS, random);
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.relative = true;
            this.looping = false;
            this.volume = 0.02f;
            this.pitch = 1.0f;
            this.x = 0;
            this.y = 0;
            this.z = 0;
        }

        void beginFadeOut() {
            this.fadingOut = true;
        }

        void cancelFadeOut() {
            this.fadingOut = false;
        }

        @Override
        public void tick() {
            if (fadingOut) {
                volume -= 0.018f;
                if (volume <= 0.005f) {
                    volume = 0.0f;
                    stop();
                }
            } else if (volume < TARGET_VOLUME) {
                volume = Math.min(TARGET_VOLUME, volume + 0.02f);
            }
        }
    }
}
