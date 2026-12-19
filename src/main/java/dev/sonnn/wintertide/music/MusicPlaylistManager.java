package dev.sonnn.wintertide.music;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dev.sonnn.wintertide.config.ConfigManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Manages built-in 20 tracks, user imported audio files (.ogg/.wav), custom playlists,
 * direct audio URL downloads (strictly audio-validated), and opt-in yt-dlp platform downloads.
 */
public final class MusicPlaylistManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("Wintertide/Music");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final long MAX_DOWNLOAD_BYTES = 60L * 1024L * 1024L; // 60 MB safety cap

    private static final Path PLAYLISTS_FILE = ConfigManager.getConfigDir().resolve("playlists.json");
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(12))
            .build();

    public record TrackEntry(String id, String title, String subtitle, boolean builtIn, Path filePath) {}

    public static class Playlist {
        public String name;
        public List<String> trackIds = new ArrayList<>();

        public Playlist() {}
        public Playlist(String name, List<String> trackIds) {
            this.name = name;
            this.trackIds = new ArrayList<>(trackIds);
        }
    }

    private static final Map<String, Playlist> playlists = new LinkedHashMap<>();
    private static final List<TrackEntry> customTracks = new ArrayList<>();
    private static volatile String lastStatusMessage = "";

    private MusicPlaylistManager() {}

    public static void load() {
        try {
            Files.createDirectories(ConfigManager.getMusicDir());
            rescanCustomTracks();
            loadPlaylists();
        } catch (Exception e) {
            LOGGER.error("Failed to initialize music library", e);
        }
    }

    public static synchronized void rescanCustomTracks() {
        customTracks.clear();
        Path dir = ConfigManager.getMusicDir();
        try {
            Files.createDirectories(dir);
            try (var stream = Files.list(dir)) {
                stream.filter(Files::isRegularFile).forEach(p -> {
                    String name = p.getFileName().toString();
                    String lower = name.toLowerCase(Locale.ROOT);
                    if (lower.endsWith(".ogg") || lower.endsWith(".wav")) {
                        String title = name.substring(0, name.lastIndexOf('.')).replace('_', ' ');
                        String id = "custom:" + name;
                        customTracks.add(new TrackEntry(id, title, lower.endsWith(".ogg") ? "Custom OGG" : "Custom WAV", false, p));
                    }
                });
            }
        } catch (IOException e) {
            LOGGER.warn("Could not scan custom music folder", e);
        }
    }

    private static synchronized void loadPlaylists() {
        playlists.clear();
        if (Files.exists(PLAYLISTS_FILE)) {
            try {
                String json = Files.readString(PLAYLISTS_FILE, StandardCharsets.UTF_8);
                Type t = new TypeToken<Map<String, Playlist>>() {}.getType();
                Map<String, Playlist> loaded = GSON.fromJson(json, t);
                if (loaded != null) {
                    playlists.putAll(loaded);
                }
            } catch (Exception e) {
                LOGGER.warn("Failed to parse playlists.json, creating defaults", e);
            }
        }
        if (!playlists.containsKey("default")) {
            List<String> allIds = new ArrayList<>();
            for (var bt : BuiltInTrackLibrary.all()) allIds.add(bt.id());
            for (var ct : customTracks) allIds.add(ct.id());
            playlists.put("default", new Playlist("Wintertide Classics", allIds));
            savePlaylists();
        }
        if (!playlists.containsKey(ConfigManager.get().music.activePlaylist)) {
            ConfigManager.get().music.activePlaylist = "default";
            ConfigManager.save();
        }
    }

    public static synchronized void savePlaylists() {
        try {
            Files.createDirectories(ConfigManager.getConfigDir());
            Files.writeString(PLAYLISTS_FILE, GSON.toJson(playlists), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.error("Failed to save playlists.json", e);
        }
    }

    public static synchronized List<TrackEntry> getAllAvailableTracks() {
        List<TrackEntry> list = new ArrayList<>(BuiltInTrackLibrary.all().size() + customTracks.size());
        for (var bt : BuiltInTrackLibrary.all()) {
            list.add(new TrackEntry(bt.id(), bt.title(), bt.subtitle(), true, null));
        }
        list.addAll(customTracks);
        return list;
    }

    public static synchronized List<TrackEntry> getActivePlaylistTracks() {
        String activeKey = ConfigManager.get().music.activePlaylist;
        Playlist pl = playlists.getOrDefault(activeKey, playlists.get("default"));
        List<TrackEntry> all = getAllAvailableTracks();
        if (pl == null) return all;

        Map<String, TrackEntry> byId = new LinkedHashMap<>();
        for (TrackEntry te : all) byId.put(te.id(), te);

        List<TrackEntry> result = new ArrayList<>();
        for (String id : pl.trackIds) {
            TrackEntry te = byId.get(id);
            if (te != null) result.add(te);
        }
        return result;
    }

    public static synchronized Map<String, Playlist> getPlaylists() {
        return new LinkedHashMap<>(playlists);
    }

    public static synchronized Playlist getActivePlaylist() {
        String key = ConfigManager.get().music.activePlaylist;
        return playlists.getOrDefault(key, playlists.get("default"));
    }

    public static synchronized void createPlaylist(String displayName) {
        String clean = displayName.trim();
        if (clean.isEmpty()) return;
        String key = clean.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9а-яё_-]+", "_");
        if (key.isEmpty()) key = "playlist_" + (playlists.size() + 1);
        if (!playlists.containsKey(key)) {
            playlists.put(key, new Playlist(clean, new ArrayList<>()));
        }
        ConfigManager.get().music.activePlaylist = key;
        savePlaylists();
        ConfigManager.save();
    }

    public static synchronized void setActivePlaylist(String key) {
        if (playlists.containsKey(key)) {
            ConfigManager.get().music.activePlaylist = key;
            ConfigManager.save();
        }
    }

    public static synchronized void toggleTrackInActivePlaylist(String trackId) {
        Playlist pl = getActivePlaylist();
        if (pl == null) return;
        if (pl.trackIds.contains(trackId)) {
            pl.trackIds.remove(trackId);
        } else {
            pl.trackIds.add(trackId);
        }
        savePlaylists();
    }

    public static synchronized boolean isTrackInActivePlaylist(String trackId) {
        Playlist pl = getActivePlaylist();
        return pl != null && pl.trackIds.contains(trackId);
    }

    public static String getLastStatusMessage() {
        return lastStatusMessage;
    }

    /**
     * Imports a local audio file (.ogg or .wav), validates its header magic bytes,
     * copies it into config/wintertide/music/, and adds it to the active playlist.
     */
    public static String importLocalFile(Path source) {
        try {
            if (source == null || !Files.isRegularFile(source)) {
                return setStatus("File not found");
            }
            if (Files.size(source) > MAX_DOWNLOAD_BYTES) {
                return setStatus("File exceeds 60 MB limit");
            }
            String detectedExt = detectAudioExtension(source);
            if (detectedExt == null) {
                return setStatus("Not a valid OGG/WAV audio file");
            }
            String baseName = sanitizeFileName(source.getFileName().toString());
            if (!baseName.toLowerCase(Locale.ROOT).endsWith(detectedExt)) {
                int dot = baseName.lastIndexOf('.');
                baseName = (dot > 0 ? baseName.substring(0, dot) : baseName) + detectedExt;
            }
            Path dest = ConfigManager.getMusicDir().resolve(baseName);
            Files.createDirectories(ConfigManager.getMusicDir());
            Files.copy(source, dest, StandardCopyOption.REPLACE_EXISTING);
            rescanCustomTracks();
            addCustomTrackToActive("custom:" + baseName);
            return setStatus("Imported: " + baseName);
        } catch (Exception e) {
            LOGGER.error("Failed to import audio file", e);
            return setStatus("Import error: " + e.getMessage());
        }
    }

    /**
     * Downloads music from a direct audio URL (.ogg/.wav) or — if the user explicitly enabled
     * opt-in platform downloads (yt-dlp) — extracts audio-only from YouTube/SoundCloud/etc.
     */
    public static CompletableFuture<String> downloadFromUrlAsync(String rawUrl, Consumer<String> onComplete) {
        return CompletableFuture.supplyAsync(() -> {
            String url = rawUrl == null ? "" : rawUrl.trim();
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                return setStatus("URL must start with http:// or https://");
            }
            String lower = url.toLowerCase(Locale.ROOT);
            boolean looksDirectAudio = lower.contains(".ogg") || lower.contains(".wav");
            boolean looksPlatform = lower.contains("youtube.com") || lower.contains("youtu.be")
                    || lower.contains("soundcloud.com") || lower.contains("bandcamp.com")
                    || lower.contains("music.youtube.com");

            String result;
            if (looksPlatform || !looksDirectAudio) {
                if (looksPlatform) {
                    result = downloadViaYtDlp(url);
                } else {
                    // Try direct HTTP audio download first, then suggest yt-dlp if HTML page
                    result = downloadDirectAudio(url);
                }
            } else {
                result = downloadDirectAudio(url);
            }
            if (onComplete != null) onComplete.accept(result);
            return result;
        });
    }

    private static String downloadDirectAudio(String url) {
        Path temp = null;
        try {
            setStatus("Downloading audio...");
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(30))
                    .header("User-Agent", "Wintertide-Minecraft-Mod/1.0")
                    .GET().build();
            HttpResponse<InputStream> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream in = resp.body()) {
                if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                    return setStatus("HTTP " + resp.statusCode());
                }
                String contentType = resp.headers().firstValue("content-type").orElse("").toLowerCase(Locale.ROOT);
                if (contentType.contains("text/html") || contentType.contains("application/x-msdownload")) {
                    if (ConfigManager.get().music.allowExternalDownloader) {
                        return downloadViaYtDlp(url);
                    }
                    return setStatus("Link is not a direct audio file (enable yt-dlp for platforms)");
                }

                Files.createDirectories(ConfigManager.getMusicDir());
                temp = Files.createTempFile(ConfigManager.getMusicDir(), "dl_", ".tmp");
                long total = 0;
                try (var out = Files.newOutputStream(temp)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        total += n;
                        if (total > MAX_DOWNLOAD_BYTES) {
                            return setStatus("Audio exceeds 60 MB limit");
                        }
                        out.write(buf, 0, n);
                    }
                }
            }

            String ext = detectAudioExtension(temp);
            if (ext == null) {
                return setStatus("Rejected: downloaded file is not OGG/WAV audio");
            }
            String pathPart = URI.create(url).getPath();
            String rawName = pathPart != null && pathPart.contains("/")
                    ? pathPart.substring(pathPart.lastIndexOf('/') + 1)
                    : "track_" + System.currentTimeMillis();
            if (rawName.isBlank()) rawName = "track_" + System.currentTimeMillis();
            rawName = sanitizeFileName(rawName);
            if (!rawName.toLowerCase(Locale.ROOT).endsWith(ext)) {
                int dot = rawName.lastIndexOf('.');
                rawName = (dot > 0 ? rawName.substring(0, dot) : rawName) + ext;
            }
            Path finalPath = ConfigManager.getMusicDir().resolve(rawName);
            Files.move(temp, finalPath, StandardCopyOption.REPLACE_EXISTING);
            temp = null;

            rescanCustomTracks();
            addCustomTrackToActive("custom:" + rawName);
            return setStatus("Added: " + rawName);
        } catch (Exception e) {
            LOGGER.error("Direct audio download failed", e);
            return setStatus("Download failed: " + e.getMessage());
        } finally {
            if (temp != null) {
                try { Files.deleteIfExists(temp); } catch (IOException ignored) {}
            }
        }
    }

    /**
     * Opt-in platform audio extractor using user-installed yt-dlp (Modrinth compliant: never silently downloads executables).
     */
    private static String downloadViaYtDlp(String url) {
        if (!ConfigManager.get().music.allowExternalDownloader) {
            return setStatus("Enable 'Platform Downloader (yt-dlp)' in Music settings first");
        }
        String custom = ConfigManager.get().music.customYtDlpPath;
        String exe = (custom != null && !custom.isBlank()) ? custom.trim() : "yt-dlp";
        try {
            setStatus("Fetching audio via yt-dlp...");
            Path outDir = ConfigManager.getMusicDir();
            Files.createDirectories(outDir);
            String outTemplate = outDir.resolve("%(title).60s.%(ext)s").toString();

            ProcessBuilder pb = new ProcessBuilder(
                    exe,
                    "--no-playlist",
                    "-x",
                    "--audio-format", "vorbis",
                    "--max-filesize", "55m",
                    "-o", outTemplate,
                    url
            );
            pb.redirectErrorStream(true);
            Process proc = pb.start();
            StringBuilder output = new StringBuilder();
            try (var reader = proc.inputReader(StandardCharsets.UTF_8)) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append('\n');
                }
            }
            int code = proc.waitFor();
            if (code != 0) {
                LOGGER.warn("yt-dlp exited with {}: {}", code, output);
                return setStatus("yt-dlp failed (check yt-dlp + ffmpeg installation)");
            }
            List<String> before = new ArrayList<>();
            for (TrackEntry te : customTracks) before.add(te.id());
            rescanCustomTracks();
            for (TrackEntry te : customTracks) {
                if (!before.contains(te.id())) {
                    addCustomTrackToActive(te.id());
                }
            }
            return setStatus("Downloaded track via yt-dlp!");
        } catch (IOException e) {
            return setStatus("yt-dlp not found in PATH (install yt-dlp or set path in config)");
        } catch (Exception e) {
            LOGGER.error("yt-dlp error", e);
            return setStatus("Downloader error: " + e.getMessage());
        }
    }

    private static synchronized void addCustomTrackToActive(String trackId) {
        Playlist pl = getActivePlaylist();
        if (pl != null && !pl.trackIds.contains(trackId)) {
            pl.trackIds.add(trackId);
            savePlaylists();
        }
    }

    /**
     * Strictly verifies file magic bytes so non-audio files can never enter the music library.
     */
    private static String detectAudioExtension(Path file) throws IOException {
        byte[] header;
        try (InputStream in = Files.newInputStream(file)) {
            header = in.readNBytes(12);
            if (header.length < 4) return null;
        }
        // Ogg Vorbis: "OggS"
        if (header[0] == 'O' && header[1] == 'g' && header[2] == 'g' && header[3] == 'S') {
            return ".ogg";
        }
        // WAV: "RIFF" ... "WAVE"
        if (header.length >= 12
                && header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
                && header[8] == 'W' && header[9] == 'A' && header[10] == 'V' && header[11] == 'E') {
            return ".wav";
        }
        return null;
    }

    private static String sanitizeFileName(String name) {
        String clean = name.replaceAll("[^a-zA-Z0-9а-яА-ЯёЁ._ -]", "_").trim();
        return clean.isEmpty() ? "track" : clean;
    }

    private static String setStatus(String msg) {
        lastStatusMessage = msg;
        return msg;
    }
}
