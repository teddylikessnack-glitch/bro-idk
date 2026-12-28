package dev.bearclient.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Installs Bear Client the way a launcher-profile installer does: Fabric version file, Fabric API, the Bear Client
 * jar, the optional Basic Textures pack, and a "Bear Client" profile (icon, RAM, optimized JVM flags) in the
 * official Minecraft Launcher. Pure JDK, no dependencies.
 */
final class Installer {
    static final String MC_VERSION = "26.3";
    static final String PROFILE_ID = "bear-client";
    static final String FALLBACK_LOADER = "0.19.5";
    static final String PACK_FILE = "Bear Basic Textures.zip";
    static final String PACK_ID = "file/" + PACK_FILE;

    interface Log { void log(String message); }

    static final class Config {
        Path mcDir = defaultMinecraftDir();
        int ramGb = 4;
        boolean optimizedJvm = true;
        boolean basicTextures = true;
        boolean enablePack = true;
        boolean separateFolder = false;

        Path gameDir() { return separateFolder ? mcDir.resolve("bearclient") : mcDir; }
    }

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(20))
            .build();

    private Installer() {}

    // ------------------------------------------------------------------ environment

    static String os() { return System.getProperty("os.name", "").toLowerCase(); }
    static boolean isWindows() { return os().contains("win"); }
    static boolean isMac() { return os().contains("mac"); }

    static Path defaultMinecraftDir() {
        String home = System.getProperty("user.home");
        if (isWindows()) {
            String appData = System.getenv("APPDATA");
            return Paths.get(appData != null ? appData : home + "\\AppData\\Roaming", ".minecraft");
        }
        if (isMac()) return Paths.get(home, "Library", "Application Support", "minecraft");
        return Paths.get(home, ".minecraft");
    }

    static boolean launcherReady(Path mc) { return Files.exists(mc.resolve("launcher_profiles.json")); }

    /** Recommended launch arguments for a client: fixed heap + low-pause G1 settings. */
    static String jvmArgs(int ramGb, boolean optimized) {
        StringBuilder sb = new StringBuilder("-Xmx").append(ramGb).append("G -Xms").append(Math.min(ramGb, 2)).append("G");
        if (optimized) {
            sb.append(" -XX:+UseG1GC -XX:+UnlockExperimentalVMOptions -XX:MaxGCPauseMillis=40")
              .append(" -XX:G1NewSizePercent=20 -XX:G1ReservePercent=20 -XX:G1HeapRegionSize=16M")
              .append(" -XX:+ParallelRefProcEnabled -XX:+DisableExplicitGC -XX:+PerfDisableSharedMem");
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ http

    static String getText(String url) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60))
                .header("User-Agent", "BearClientInstaller/1.0").build();
        HttpResponse<String> r = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() / 100 != 2) throw new IOException("HTTP " + r.statusCode() + " from " + url);
        return r.body();
    }

    static void download(String url, Path dest) throws IOException, InterruptedException {
        Path tmp = dest.resolveSibling(dest.getFileName() + ".part");
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(5))
                .header("User-Agent", "BearClientInstaller/1.0").build();
        HttpResponse<Path> r = HTTP.send(req, HttpResponse.BodyHandlers.ofFile(tmp));
        if (r.statusCode() / 100 != 2) { Files.deleteIfExists(tmp); throw new IOException("HTTP " + r.statusCode() + " from " + url); }
        Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING);
    }

    private static byte[] resource(String name) throws IOException {
        try (InputStream in = Installer.class.getResourceAsStream(name)) {
            return in == null ? null : in.readAllBytes();
        }
    }

    // ------------------------------------------------------------------ install

    static void install(Config c, Log log) throws IOException, InterruptedException {
        Path mc = c.mcDir;
        if (!launcherReady(mc)) {
            throw new IOException("No launcher_profiles.json in " + mc + ". Open the official Minecraft Launcher once "
                    + "(sign in), close it, then try again.");
        }
        byte[] bearJar = resource("/bearclient.jar");
        if (bearJar == null) {
            throw new IOException("This build of the app doesn't contain bearclient.jar. Download the app from the "
                    + "GitHub Actions / Releases page of the project instead of building it by hand.");
        }

        log.log("Looking up Fabric Loader for Minecraft " + MC_VERSION + " ...");
        String loader = latestLoader();
        log.log("  Fabric Loader " + loader);
        String profileJson = getText("https://meta.fabricmc.net/v2/versions/loader/" + MC_VERSION + "/" + loader + "/profile/json");
        Matcher idm = Pattern.compile("\"id\"\\s*:\\s*\"([^\"]+)\"").matcher(profileJson);
        if (!idm.find()) throw new IOException("Unexpected Fabric profile response.");
        String versionId = idm.group(1);
        Path vdir = mc.resolve("versions").resolve(versionId);
        Files.createDirectories(vdir);
        Files.writeString(vdir.resolve(versionId + ".json"), profileJson, StandardCharsets.UTF_8);
        log.log("  wrote versions/" + versionId);

        Path game = c.gameDir();
        Path mods = game.resolve("mods");
        Files.createDirectories(mods);
        Files.createDirectories(game.resolve("resourcepacks"));

        log.log("Downloading Fabric API ...");
        String api = getText("https://api.modrinth.com/v2/project/fabric-api/version?loaders=%5B%22fabric%22%5D&game_versions=%5B%22"
                + MC_VERSION + "%22%5D");
        Matcher um = Pattern.compile("\"url\"\\s*:\\s*\"(https://cdn\\.modrinth\\.com/[^\"]+\\.jar)\"").matcher(api);
        if (!um.find()) throw new IOException("Couldn't find a Fabric API build for " + MC_VERSION + " on Modrinth.");
        String apiUrl = um.group(1);
        Matcher fm = Pattern.compile("\"filename\"\\s*:\\s*\"([^\"]+\\.jar)\"").matcher(api);
        String apiName = fm.find(um.end()) ? fm.group(1) : "fabric-api.jar";
        deleteMatching(mods, "fabric-api-");
        download(apiUrl, mods.resolve(apiName));
        log.log("  " + apiName);

        log.log("Installing Bear Client ...");
        deleteMatching(mods, "bearclient");
        Files.write(mods.resolve("bearclient.jar"), bearJar);
        log.log("  mods/bearclient.jar (" + bearJar.length / 1024 + " KB)");

        if (c.basicTextures) {
            byte[] pack = resource("/BearBasicTextures.zip");
            if (pack == null) {
                log.log("  (this build has no Basic Textures pack, skipped)");
            } else {
                Files.write(game.resolve("resourcepacks").resolve(PACK_FILE), pack);
                log.log("  resourcepacks/" + PACK_FILE);
                Path options = game.resolve("options.txt");
                if (c.enablePack && Files.exists(options)) {
                    enablePack(options);
                    log.log("  enabled the pack in options.txt");
                } else if (c.enablePack) {
                    log.log("  enable it in Options > Resource Packs after the first launch");
                }
            }
        }

        log.log("Creating the \"Bear Client\" profile ...");
        Path profiles = mc.resolve("launcher_profiles.json");
        Path backup = mc.resolve("launcher_profiles.json.bearbackup");
        if (!Files.exists(backup)) Files.copy(profiles, backup);
        String json = Files.readString(profiles, StandardCharsets.UTF_8);
        json = removeProfile(json, PROFILE_ID);
        json = addProfile(json, buildProfile(c, versionId));
        Files.writeString(profiles, json, StandardCharsets.UTF_8);
        log.log("Done. Close the Minecraft Launcher if it was open, reopen it and pick \"Bear Client\".");
    }

    private static String latestLoader() {
        try {
            String list = getText("https://meta.fabricmc.net/v2/versions/loader/" + MC_VERSION);
            Matcher m = Pattern.compile("\"loader\"\\s*:\\s*\\{([^}]*)\\}").matcher(list);
            String first = null;
            while (m.find()) {
                String body = m.group(1);
                Matcher v = Pattern.compile("\"version\"\\s*:\\s*\"([^\"]+)\"").matcher(body);
                if (!v.find()) continue;
                if (first == null) first = v.group(1);
                if (body.matches("(?s).*\"stable\"\\s*:\\s*true.*")) return v.group(1);
            }
            if (first != null) return first;
        } catch (IOException | InterruptedException ignored) {}
        return FALLBACK_LOADER;
    }

    private static void deleteMatching(Path dir, String prefix) throws IOException {
        if (!Files.isDirectory(dir)) return;
        try (Stream<Path> s = Files.list(dir)) {
            for (Path p : (Iterable<Path>) s::iterator) {
                String n = p.getFileName().toString().toLowerCase();
                if (n.startsWith(prefix.toLowerCase()) && n.endsWith(".jar")) Files.deleteIfExists(p);
            }
        }
    }

    // ------------------------------------------------------------------ uninstall / status

    static void uninstall(Config c, Log log) throws IOException {
        Path game = c.gameDir();
        deleteMatching(game.resolve("mods"), "bearclient");
        Files.deleteIfExists(game.resolve("resourcepacks").resolve(PACK_FILE));
        Path options = game.resolve("options.txt");
        if (Files.exists(options)) disablePack(options);
        Path profiles = c.mcDir.resolve("launcher_profiles.json");
        if (Files.exists(profiles)) {
            String json = Files.readString(profiles, StandardCharsets.UTF_8);
            Files.writeString(profiles, removeProfile(json, PROFILE_ID), StandardCharsets.UTF_8);
        }
        log.log("Bear Client removed. Fabric API and the Fabric version were left in place (other mods may use them).");
    }

    static List<String> status(Config c) {
        List<String> out = new ArrayList<>();
        boolean ready = launcherReady(c.mcDir);
        out.add((ready ? "OK   " : "MISS ") + "Minecraft Launcher data: " + c.mcDir + (ready ? "" : "  (open the launcher once)"));
        Path jar = c.gameDir().resolve("mods").resolve("bearclient.jar");
        out.add((Files.exists(jar) ? "OK   " : "--   ") + "Bear Client mod " + (Files.exists(jar) ? "installed" : "not installed"));
        boolean prof = false;
        try { prof = ready && Files.readString(c.mcDir.resolve("launcher_profiles.json")).contains("\"" + PROFILE_ID + "\""); } catch (IOException ignored) {}
        out.add((prof ? "OK   " : "--   ") + "Launcher profile \"Bear Client\" " + (prof ? "present" : "not created"));
        boolean pack = Files.exists(c.gameDir().resolve("resourcepacks").resolve(PACK_FILE));
        out.add((pack ? "OK   " : "--   ") + "Basic Textures pack " + (pack ? "installed" : "not installed"));
        return out;
    }

    // ------------------------------------------------------------------ options.txt

    static void enablePack(Path options) throws IOException {
        List<String> lines = new ArrayList<>(Files.readAllLines(options, StandardCharsets.UTF_8));
        boolean found = false;
        for (int i = 0; i < lines.size(); i++) {
            String l = lines.get(i);
            if (!l.startsWith("resourcePacks:")) continue;
            found = true;
            if (l.contains(PACK_ID)) break;
            int open = l.indexOf('['), close = l.lastIndexOf(']');
            if (open < 0 || close < open) break;
            String inner = l.substring(open + 1, close).trim();
            String add = "\"" + PACK_ID + "\"";
            lines.set(i, "resourcePacks:[" + (inner.isEmpty() ? add : inner + "," + add) + "]");
            break;
        }
        if (!found) lines.add("resourcePacks:[\"vanilla\",\"" + PACK_ID + "\"]");
        Files.write(options, lines, StandardCharsets.UTF_8);
    }

    static void disablePack(Path options) throws IOException {
        List<String> lines = new ArrayList<>(Files.readAllLines(options, StandardCharsets.UTF_8));
        String q = "\"" + PACK_ID + "\"";
        for (int i = 0; i < lines.size(); i++) {
            String l = lines.get(i);
            if (l.startsWith("resourcePacks:") && l.contains(q)) {
                lines.set(i, l.replace("," + q, "").replace(q + ",", "").replace(q, ""));
            }
        }
        Files.write(options, lines, StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------ launcher_profiles.json editing

    static String jsonEscape(String s) {
        StringBuilder sb = new StringBuilder();
        for (char ch : s.toCharArray()) {
            switch (ch) {
                case '\\': sb.append("\\\\"); break;
                case '"': sb.append("\\\""); break;
                case '\n': sb.append("\\n"); break;
                default: sb.append(ch);
            }
        }
        return sb.toString();
    }

    static String buildProfile(Config c, String versionId) throws IOException {
        String now = ZonedDateTime.now(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'"));
        byte[] icon = resource("/icon.png");
        StringBuilder sb = new StringBuilder();
        sb.append("\"").append(PROFILE_ID).append("\" : {\n");
        sb.append("      \"name\" : \"Bear Client\",\n");
        sb.append("      \"type\" : \"custom\",\n");
        sb.append("      \"created\" : \"").append(now).append("\",\n");
        sb.append("      \"lastUsed\" : \"").append(now).append("\",\n");
        if (icon != null) sb.append("      \"icon\" : \"data:image/png;base64,").append(Base64.getEncoder().encodeToString(icon)).append("\",\n");
        if (c.separateFolder) sb.append("      \"gameDir\" : \"").append(jsonEscape(c.gameDir().toString())).append("\",\n");
        sb.append("      \"javaArgs\" : \"").append(jsonEscape(jvmArgs(c.ramGb, c.optimizedJvm))).append("\",\n");
        sb.append("      \"lastVersionId\" : \"").append(jsonEscape(versionId)).append("\"\n");
        sb.append("    }");
        return sb.toString();
    }

    private static int skipString(String s, int i) {
        i++;
        while (i < s.length()) {
            char ch = s.charAt(i);
            if (ch == '\\') i += 2;
            else if (ch == '"') return i + 1;
            else i++;
        }
        return s.length();
    }

    private static int matchBrace(String s, int open) {
        int depth = 0;
        for (int i = open; i < s.length(); ) {
            char ch = s.charAt(i);
            if (ch == '"') { i = skipString(s, i); continue; }
            if (ch == '{') depth++;
            else if (ch == '}' && --depth == 0) return i;
            i++;
        }
        return -1;
    }

    static String removeProfile(String json, String id) {
        Matcher m = Pattern.compile("\"" + Pattern.quote(id) + "\"\\s*:\\s*\\{").matcher(json);
        if (!m.find()) return json;
        int start = m.start();
        int end = matchBrace(json, m.end() - 1);
        if (end < 0) return json;
        int after = end + 1;
        int k = after;
        while (k < json.length() && Character.isWhitespace(json.charAt(k))) k++;
        if (k < json.length() && json.charAt(k) == ',') after = k + 1;
        else {
            int b = start - 1;
            while (b >= 0 && Character.isWhitespace(json.charAt(b))) b--;
            if (b >= 0 && json.charAt(b) == ',') start = b;
        }
        return json.substring(0, start) + json.substring(after);
    }

    static String addProfile(String json, String profile) throws IOException {
        Matcher m = Pattern.compile("\"profiles\"\\s*:\\s*\\{").matcher(json);
        if (!m.find()) throw new IOException("launcher_profiles.json has no \"profiles\" section.");
        int pos = m.end();
        int k = pos;
        while (k < json.length() && Character.isWhitespace(json.charAt(k))) k++;
        boolean empty = k < json.length() && json.charAt(k) == '}';
        return json.substring(0, pos) + "\n    " + profile + (empty ? "" : ",") + json.substring(pos);
    }

    // ------------------------------------------------------------------ opening the official launcher

    static boolean openLauncher() {
        List<String[]> attempts = new ArrayList<>();
        if (isWindows()) {
            for (String env : new String[]{"ProgramFiles(x86)", "ProgramFiles"}) {
                String base = System.getenv(env);
                if (base != null) attempts.add(new String[]{base + "\\Minecraft Launcher\\MinecraftLauncher.exe"});
            }
            attempts.add(new String[]{"explorer.exe", "shell:AppsFolder\\Microsoft.4297127D64EC6_8wekyb3d8bbwe!Minecraft"});
        } else if (isMac()) {
            attempts.add(new String[]{"open", "-a", "Minecraft Launcher"});
            attempts.add(new String[]{"open", "-a", "Minecraft"});
        } else {
            attempts.add(new String[]{"minecraft-launcher"});
            attempts.add(new String[]{"flatpak", "run", "com.mojang.Minecraft"});
        }
        for (String[] cmd : attempts) {
            try {
                if (cmd.length == 1 && cmd[0].contains(":\\") && !Files.exists(Paths.get(cmd[0]))) continue;
                new ProcessBuilder(cmd).start();
                return true;
            } catch (IOException ignored) {}
        }
        return false;
    }
}
