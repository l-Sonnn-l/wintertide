package dev.sonnn.wintertide.music;

import dev.sonnn.wintertide.config.ConfigManager;
import dev.sonnn.wintertide.config.WintertideConfig;
import dev.sonnn.wintertide.events.CozyWarmthController;
import dev.sonnn.wintertide.snow.DynamicWeatherController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.JOrbisAudioStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Lightweight background audio engine for Wintertide:
 * - Plays all 20 built-in synthesized festive melodies + custom .ogg (via Minecraft's JOrbisAudioStream) and .wav files
 * - Handles shuffle, loop, silence delay, pause/skip/prev, and smooth volume scaling
 * - Optional procedural winter wind ambience reacting to blizzards & indoor Cozy Warmth muffling
 */
public final class WintertideMusicEngine {
    private static final Logger LOGGER = LoggerFactory.getLogger("Wintertide/Audio");
    private static final AudioFormat STEREO_16 = new AudioFormat(44100f, 16, 2, true, false);

    private static final AtomicBoolean running = new AtomicBoolean(false);
    private static final AtomicBoolean skipRequested = new AtomicBoolean(false);
    private static final AtomicBoolean prevRequested = new AtomicBoolean(false);
    private static volatile boolean userPaused = false;

    private static volatile MusicPlaylistManager.TrackEntry currentTrack = null;
    private static volatile float nowPlayingToastTimer = 0f;
    private static volatile String pendingSpecificTrackId = null;

    private static final List<MusicPlaylistManager.TrackEntry> queue = new ArrayList<>();
    private static int queueIndex = -1;
    private static String lastPlaylistKey = "";
    private static final Random RNG = new Random();

    private static Thread musicThread;
    private static Thread windThread;

    private WintertideMusicEngine() {}

    public static void start() {
        if (!running.compareAndSet(false, true)) return;
        MusicPlaylistManager.load();

        musicThread = new Thread(WintertideMusicEngine::musicLoop, "Wintertide-Music");
        musicThread.setDaemon(true);
        musicThread.start();

        windThread = new Thread(WintertideMusicEngine::windLoop, "Wintertide-Wind");
        windThread.setDaemon(true);
        windThread.start();
    }

    public static void stop() {
        running.set(false);
        skipRequested.set(true);
    }

    public static void tickClient() {
        if (nowPlayingToastTimer > 0f) {
            nowPlayingToastTimer = Math.max(0f, nowPlayingToastTimer - 0.05f);
        }
    }

    public static void togglePause() {
        userPaused = !userPaused;
    }

    public static boolean isPaused() {
        return userPaused;
    }

    public static void nextTrack() {
        userPaused = false;
        skipRequested.set(true);
    }

    public static void prevTrack() {
        userPaused = false;
        prevRequested.set(true);
        skipRequested.set(true);
    }

    public static void playSpecificTrack(String trackId) {
        userPaused = false;
        pendingSpecificTrackId = trackId;
        skipRequested.set(true);
    }

    public static MusicPlaylistManager.TrackEntry getCurrentTrack() {
        return currentTrack;
    }

    public static float getNowPlayingToastAlpha() {
        if (nowPlayingToastTimer <= 0f) return 0f;
        return Math.min(1f, nowPlayingToastTimer * 1.4f);
    }

    private static boolean shouldPlayMusic() {
        WintertideConfig cfg = ConfigManager.get();
        Minecraft mc = Minecraft.getInstance();
        return running.get() && cfg.modEnabled && cfg.music.enabled && !userPaused && mc != null;
    }

    private static float effectiveMusicVolume() {
        WintertideConfig cfg = ConfigManager.get();
        if (!cfg.modEnabled || !cfg.music.enabled || userPaused) return 0f;
        Minecraft mc = Minecraft.getInstance();
        float master = 1.0f;
        if (mc != null && mc.options != null) {
            master = mc.options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.MASTER);
        }
        return Math.max(0f, Math.min(1f, cfg.music.volume * master));
    }

    private static void rebuildQueue() {
        queue.clear();
        queue.addAll(MusicPlaylistManager.getActivePlaylistTracks());
        if (ConfigManager.get().music.shuffle && queue.size() > 1) {
            Collections.shuffle(queue, RNG);
        }
        queueIndex = -1;
    }

    private static MusicPlaylistManager.TrackEntry pickNextTrack() {
        String specific = pendingSpecificTrackId;
        if (specific != null) {
            pendingSpecificTrackId = null;
            for (var te : MusicPlaylistManager.getAllAvailableTracks()) {
                if (te.id().equals(specific)) return te;
            }
        }

        List<MusicPlaylistManager.TrackEntry> active = MusicPlaylistManager.getActivePlaylistTracks();
        if (active.isEmpty()) return null;

        String currentPlKey = ConfigManager.get().music.activePlaylist;
        if (queue.isEmpty() || queue.size() != active.size() || !currentPlKey.equals(lastPlaylistKey)) {
            lastPlaylistKey = currentPlKey;
            rebuildQueue();
        }
        if (queue.isEmpty()) return null;

        if (prevRequested.getAndSet(false)) {
            queueIndex = (queueIndex - 1 + queue.size()) % queue.size();
        } else {
            queueIndex++;
            if (queueIndex >= queue.size()) {
                if (!ConfigManager.get().music.loopPlaylist) {
                    userPaused = true;
                    return null;
                }
                rebuildQueue();
                queueIndex = 0;
            }
        }
        return queue.get(queueIndex);
    }

    private static void musicLoop() {
        // Brief startup settle
        sleepQuietly(1500);

        while (running.get()) {
            try {
                if (!shouldPlayMusic()) {
                    currentTrack = null;
                    sleepQuietly(250);
                    continue;
                }

                skipRequested.set(false);
                MusicPlaylistManager.TrackEntry track = pickNextTrack();
                if (track == null) {
                    currentTrack = null;
                    sleepQuietly(600);
                    continue;
                }

                currentTrack = track;
                nowPlayingToastTimer = 5.0f;

                if (track.builtIn()) {
                    BuiltInTrackLibrary.BuiltInTrack bt = BuiltInTrackLibrary.byId(track.id());
                    if (bt != null) {
                        byte[] pcm = BuiltInTrackLibrary.synthesizeStereoPcm(bt);
                        streamPcmBytes(pcm, STEREO_16);
                    }
                } else if (track.filePath() != null && Files.isRegularFile(track.filePath())) {
                    String lower = track.filePath().getFileName().toString().toLowerCase();
                    if (lower.endsWith(".ogg")) {
                        playOggFile(track.filePath());
                    } else if (lower.endsWith(".wav")) {
                        playWavFile(track.filePath());
                    }
                }

                // Silence delay between tracks unless user manually skipped
                if (!skipRequested.get() && running.get()) {
                    int delayMs = Math.max(0, ConfigManager.get().music.silenceDelaySeconds) * 1000;
                    int waited = 0;
                    while (waited < delayMs && running.get() && !skipRequested.get() && shouldPlayMusic()) {
                        sleepQuietly(200);
                        waited += 200;
                    }
                }
            } catch (Exception e) {
                LOGGER.warn("Audio playback cycle interrupted: {}", e.getMessage());
                sleepQuietly(1000);
            }
        }
    }

    private static void streamPcmBytes(byte[] pcm, AudioFormat format) {
        try (InputStream in = new ByteArrayInputStream(pcm)) {
            streamFromPcmStream(in, format);
        } catch (Exception e) {
            LOGGER.warn("Built-in PCM playback error: {}", e.getMessage());
        }
    }

    private static void playWavFile(java.nio.file.Path path) {
        try (AudioInputStream raw = AudioSystem.getAudioInputStream(new BufferedInputStream(Files.newInputStream(path)))) {
            AudioFormat base = raw.getFormat();
            AudioFormat decoded = new AudioFormat(
                    AudioFormat.Encoding.PCM_SIGNED,
                    base.getSampleRate(),
                    16,
                    base.getChannels(),
                    base.getChannels() * 2,
                    base.getSampleRate(),
                    false
            );
            try (AudioInputStream ais = AudioSystem.getAudioInputStream(decoded, raw)) {
                streamFromPcmStream(ais, decoded);
            }
        } catch (Exception e) {
            LOGGER.warn("WAV playback error for {}: {}", path.getFileName(), e.getMessage());
        }
    }

    private static void playOggFile(java.nio.file.Path path) {
        try (InputStream fis = new BufferedInputStream(Files.newInputStream(path));
             JOrbisAudioStream ogg = new JOrbisAudioStream(fis)) {
            AudioFormat fmt = ogg.getFormat();
            DataLine.Info info = new DataLine.Info(SourceDataLine.class, fmt);
            if (!AudioSystem.isLineSupported(info)) return;

            try (SourceDataLine line = (SourceDataLine) AudioSystem.getLine(info)) {
                line.open(fmt, 16384);
                line.start();
                byte[] chunk = new byte[4096];
                while (running.get() && !skipRequested.get()) {
                    if (!shouldPlayMusic()) {
                        if (userPaused) {
                            line.stop();
                            while (userPaused && running.get() && !skipRequested.get()) {
                                sleepQuietly(120);
                            }
                            line.start();
                            continue;
                        }
                        break;
                    }
                    ByteBuffer buf = ogg.read(4096);
                    int len = buf.remaining();
                    if (len <= 0) break;
                    if (chunk.length < len) chunk = new byte[len];
                    buf.get(chunk, 0, len);
                    scalePcm16(chunk, len, effectiveMusicVolume());
                    line.write(chunk, 0, len);
                }
                if (!skipRequested.get() && running.get()) {
                    line.drain();
                }
            }
        } catch (Exception e) {
            LOGGER.warn("OGG playback error for {}: {}", path.getFileName(), e.getMessage());
        }
    }

    private static void streamFromPcmStream(InputStream in, AudioFormat fmt) throws Exception {
        DataLine.Info info = new DataLine.Info(SourceDataLine.class, fmt);
        if (!AudioSystem.isLineSupported(info)) return;

        try (SourceDataLine line = (SourceDataLine) AudioSystem.getLine(info)) {
            line.open(fmt, 16384);
            line.start();
            byte[] buf = new byte[4096];
            int read;
            while (running.get() && !skipRequested.get() && (read = in.read(buf)) != -1) {
                if (!shouldPlayMusic()) {
                    if (userPaused) {
                        line.stop();
                        while (userPaused && running.get() && !skipRequested.get()) {
                            sleepQuietly(120);
                        }
                        if (!running.get() || skipRequested.get()) break;
                        line.start();
                    } else {
                        break;
                    }
                }
                if (!running.get() || skipRequested.get()) break;
                if (read > 0) {
                    scalePcm16(buf, read, effectiveMusicVolume());
                    line.write(buf, 0, read);
                }
            }
            if (!skipRequested.get()) {
                line.drain();
            }
        }
    }

    private static void scalePcm16(byte[] buf, int len, float gain) {
        if (gain >= 0.995f) return;
        for (int i = 0; i + 1 < len; i += 2) {
            short s = (short) ((buf[i] & 0xFF) | (buf[i + 1] << 8));
            short scaled = (short) Math.max(-32767, Math.min(32767, Math.round(s * gain)));
            buf[i] = (byte) (scaled & 0xFF);
            buf[i + 1] = (byte) ((scaled >>> 8) & 0xFF);
        }
    }

    /**
     * Gentle procedural winter wind ambience (OFF by default) that rises in blizzards
     * and muffles smoothly when indoors / near warmth via CozyWarmthController.
     */
    private static void windLoop() {
        SourceDataLine line = null;
        try {
            AudioFormat monoFmt = new AudioFormat(22050f, 16, 1, true, false);
            DataLine.Info info = new DataLine.Info(SourceDataLine.class, monoFmt);
            if (!AudioSystem.isLineSupported(info)) return;

            byte[] buf = new byte[2048];
            float lp1 = 0f, lp2 = 0f, phase = 0f;
            Random rng = new Random(0x412D);

            while (running.get()) {
                WintertideConfig cfg = ConfigManager.get();
                Minecraft mc = Minecraft.getInstance();
                boolean active = cfg.modEnabled && cfg.music.ambientSounds
                        && mc != null && mc.level != null && !mc.isPaused();

                if (!active) {
                    if (line != null) {
                        line.stop();
                        line.close();
                        line = null;
                    }
                    sleepQuietly(300);
                    continue;
                }

                if (line == null) {
                    line = (SourceDataLine) AudioSystem.getLine(info);
                    line.open(monoFmt, 8192);
                    line.start();
                }

                float blizzard = DynamicWeatherController.getBlizzardFactor();
                float warmth = CozyWarmthController.getWarmthFactor(); // 0 = outdoors cold, 1 = indoors/warm
                float muffle = cfg.events.cozyWarmthEffect ? (1.0f - warmth * 0.72f) : 1.0f;
                float cutoff = (0.025f + blizzard * 0.065f) * (1.0f - warmth * 0.55f);
                float master = mc.options != null
                        ? mc.options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.MASTER)
                        : 1.0f;
                float gain = cfg.music.ambientVolume * master * (0.14f + blizzard * 0.34f) * muffle;

                for (int i = 0; i < buf.length; i += 2) {
                    phase += 0.00018f;
                    float gust = 0.72f + 0.28f * (float) Math.sin(phase) * (float) Math.cos(phase * 0.37f);
                    float white = rng.nextFloat() * 2f - 1f;
                    lp1 += (white - lp1) * cutoff;
                    lp2 += (lp1 - lp2) * (cutoff * 0.75f);
                    short s = (short) Math.max(-32767, Math.min(32767, Math.round(lp2 * gust * gain * 32767f)));
                    buf[i] = (byte) (s & 0xFF);
                    buf[i + 1] = (byte) ((s >>> 8) & 0xFF);
                }
                line.write(buf, 0, buf.length);
            }
        } catch (Exception e) {
            LOGGER.warn("Wind ambience thread stopped: {}", e.getMessage());
        } finally {
            if (line != null) {
                line.stop();
                line.close();
            }
        }
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }
}
