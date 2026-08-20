package com.antier.pc.easytier;

import com.antier.pc.model.VersionInfo;
import com.antier.pc.util.Log;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * easytier 二进制管理：探测 / 下载（GitHub Releases）/ 解压 / 安装 / PATH / 版本。
 * 平台：Windows / macOS / Linux。
 */
public final class BinaryManager {

    public static final class ReleaseAsset {
        public final String name;
        public final String url;
        public final long size;

        ReleaseAsset(String name, String url, long size) {
            this.name = name;
            this.url = url;
            this.size = size;
        }
    }

    public static final class Release {
        public final String tag;
        public final String name;
        public final List<ReleaseAsset> assets = new ArrayList<>();

        Release(String tag, String name) {
            this.tag = tag;
            this.name = name;
        }
    }

    private static final String API_RELEASES =
            "https://api.github.com/repos/EasyTier/EasyTier/releases";
    private static final ObjectMapper JSON = new ObjectMapper();

    private final String os;
    private final String arch;
    private final String defaultBinDir;
    private Path bundledDir;

    public BinaryManager() {
        String osName = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (osName.contains("win")) {
            os = "windows";
        } else if (osName.contains("mac")) {
            os = "macos";
        } else {
            os = "linux";
        }
        String osArch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        arch = osArch.contains("aarch64") || osArch.contains("arm64") ? "aarch64" : "x86_64";
        String home = System.getProperty("user.home", ".");
        if ("windows".equals(os)) {
            String local = System.getenv("LOCALAPPDATA");
            defaultBinDir = (local == null || local.isBlank()
                    ? home + "\\.local\\share" : local) + "\\easytier\\bin";
        } else {
            defaultBinDir = home + "/.easytier/bin";
        }
    }

    public String os() {
        return os;
    }

    public String arch() {
        return arch;
    }

    public String defaultBinDir() {
        return defaultBinDir;
    }

    public void setBundledDir(Path dir) {
        this.bundledDir = dir;
    }

    // ---------------------------------------------------------------- 探测

    public VersionInfo probe() {
        VersionInfo info = new VersionInfo();
        String exe = "windows".equals(os) ? ".exe" : "";
        Path core = findInPath("easytier-core" + exe, info);
        Path cli = findInPath("easytier-cli" + exe, info);
        if (core == null && cli == null) {
            core = findInDir(Path.of(defaultBinDir), "easytier-core" + exe);
            cli = findInDir(Path.of(defaultBinDir), "easytier-cli" + exe);
            if (core != null || cli != null) {
                info.setSource("DEFAULT_DIR");
            }
        }
        if (core == null && cli == null && bundledDir != null) {
            core = findInDir(bundledDir, "easytier-core" + exe);
            cli = findInDir(bundledDir, "easytier-cli" + exe);
            if (core != null || cli != null) {
                info.setSource("BUNDLED");
            }
        }
        info.setCorePath(core == null ? "" : core.toString());
        info.setCliPath(cli == null ? "" : cli.toString());
        if (info.isAvailable()) {
            info.setVersion(version(core != null ? core.toString() : cli.toString()));
        }
        return info;
    }

    private Path findInPath(String name, VersionInfo info) {
        String pathEnv = System.getenv("PATH");
        if (pathEnv == null) {
            return null;
        }
        for (String dir : pathEnv.split(Pattern.quote(java.io.File.pathSeparator))) {
            if (dir == null || dir.isBlank()) {
                continue;
            }
            Path p = Path.of(dir, name);
            if (Files.isRegularFile(p)) {
                info.setInPath(true);
                info.setSource("PATH");
                return p;
            }
        }
        return null;
    }

    private static Path findInDir(Path dir, String name) {
        if (dir == null) {
            return null;
        }
        Path p = dir.resolve(name);
        return Files.isRegularFile(p) ? p : null;
    }

    /** 读取 easytier-core --version 第一行。 */
    public String version(String binaryPath) {
        try {
            Process p = new ProcessBuilder(binaryPath, "--version")
                    .redirectErrorStream(true).start();
            byte[] out = p.getInputStream().readAllBytes();
            p.waitFor(10, java.util.concurrent.TimeUnit.SECONDS);
            String text = new String(out, StandardCharsets.UTF_8).trim();
            String first = text.lines().findFirst().orElse("").trim();
            return first.isEmpty() ? text : first;
        } catch (Exception e) {
            return "";
        }
    }

    // ---------------------------------------------------------------- GitHub Releases

    public List<Release> listReleases() {
        List<Release> out = new ArrayList<>();
        JsonNode root = getJson(API_RELEASES + "?per_page=30");
        if (root == null || !root.isArray()) {
            return out;
        }
        for (JsonNode r : root) {
            String tag = r.path("tag_name").asText("");
            String name = r.path("name").asText("");
            if (tag.isEmpty()) {
                continue;
            }
            Release rel = new Release(tag, name.isEmpty() ? tag : name);
            JsonNode assets = r.path("assets");
            if (assets.isArray()) {
                for (JsonNode a : assets) {
                    String an = a.path("name").asText("");
                    if (an.contains(os + "-" + arch)
                            && (an.endsWith(".zip") || an.endsWith(".tar.gz"))) {
                        rel.assets.add(new ReleaseAsset(an,
                                a.path("browser_download_url").asText(""),
                                a.path("size").asLong(0)));
                    }
                }
            }
            out.add(rel);
        }
        return out;
    }

    public Release latestRelease() {
        JsonNode r = getJson(API_RELEASES + "/latest");
        if (r == null) {
            return null;
        }
        Release rel = new Release(r.path("tag_name").asText(""), r.path("name").asText(""));
        JsonNode assets = r.path("assets");
        if (assets.isArray()) {
            for (JsonNode a : assets) {
                String an = a.path("name").asText("");
                if (an.contains(os + "-" + arch)
                        && (an.endsWith(".zip") || an.endsWith(".tar.gz"))) {
                    rel.assets.add(new ReleaseAsset(an,
                            a.path("browser_download_url").asText(""),
                            a.path("size").asLong(0)));
                }
            }
        }
        return rel;
    }

    private JsonNode getJson(String url) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(20))
                    .header("User-Agent", "AnTierPC")
                    .header("Accept", "application/vnd.github+json")
                    .GET().build();
            HttpResponse<String> resp = HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build()
                    .send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                Log.warn("GitHub API " + resp.statusCode() + ": " + url);
                return null;
            }
            return JSON.readTree(resp.body());
        } catch (Exception e) {
            Log.warn("GitHub API 请求失败: " + e.getMessage());
            return null;
        }
    }

    // ---------------------------------------------------------------- 下载/解压/安装

    /** 下载资产到目标文件，返回是否成功。 */
    public boolean download(String url, Path target) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(120))
                    .header("User-Agent", "AnTierPC")
                    .GET().build();
            HttpResponse<Path> resp = HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build()
                    .send(req, HttpResponse.BodyHandlers.ofFile(target));
            return resp.statusCode() == 200;
        } catch (Exception e) {
            Log.error("下载失败: " + url, e);
            return false;
        }
    }

    /** 解压 zip 或 tar.gz 到 destDir。 */
    public void extract(Path archive, Path destDir) throws IOException {
        Files.createDirectories(destDir);
        String name = archive.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".zip")) {
            extractZip(archive, destDir);
        } else if (name.endsWith(".tar.gz") || name.endsWith(".tgz")) {
            extractTarGz(archive, destDir);
        } else {
            throw new IOException("不支持的压缩格式: " + name);
        }
    }

    private static void extractZip(Path archive, Path destDir) throws IOException {
        try (ZipInputStream zin = new ZipInputStream(Files.newInputStream(archive))) {
            ZipEntry entry;
            byte[] buf = new byte[8192];
            while ((entry = zin.getNextEntry()) != null) {
                Path out = safeResolve(destDir, entry.getName());
                if (entry.isDirectory()) {
                    Files.createDirectories(out);
                } else {
                    Files.createDirectories(out.getParent());
                    try (var fos = Files.newOutputStream(out)) {
                        int n;
                        while ((n = zin.read(buf)) > 0) {
                            fos.write(buf, 0, n);
                        }
                    }
                    makeExecutable(out);
                }
                zin.closeEntry();
            }
        }
    }

    private static void extractTarGz(Path archive, Path destDir) throws IOException {
        try (GZIPInputStream gzin = new GZIPInputStream(Files.newInputStream(archive))) {
            byte[] header = new byte[512];
            byte[] buf = new byte[8192];
            while (true) {
                int read = readFully(gzin, header);
                if (read == -1) {
                    break;
                }
                if (isAllZero(header)) {
                    continue;
                }
                String name = readString(header, 0, 100);
                long size = parseOctal(header, 124, 12);
                String type = String.valueOf((char) header[156]);
                Path out = safeResolve(destDir, name);
                if ("5".equals(type)) {
                    Files.createDirectories(out);
                } else if (name.isEmpty() || name.endsWith("/")) {
                    Files.createDirectories(out);
                } else {
                    Files.createDirectories(out.getParent());
                    try (var fos = Files.newOutputStream(out)) {
                        long remaining = size;
                        while (remaining > 0) {
                            int n = gzin.read(buf, 0, (int) Math.min(buf.length, remaining));
                            if (n <= 0) {
                                break;
                            }
                            fos.write(buf, 0, n);
                            remaining -= n;
                        }
                    }
                    makeExecutable(out);
                }
                long pad = (size + 511) / 512 * 512 - size;
                skipFully(gzin, pad);
            }
        }
    }

    /** 安装：解压到临时目录，找到 easytier-core/cli 复制到安装目录。 */
    public boolean install(ReleaseAsset asset, String tag, Path installDir) {
        try {
            Files.createDirectories(installDir);
            Path tmpDir = Files.createTempDirectory("antierpc-dl-");
            Path archive = tmpDir.resolve(asset.name);
            if (!download(asset.url, archive)) {
                Log.error("下载失败: " + asset.url);
                return false;
            }
            Path extractDir = tmpDir.resolve("extract");
            extract(archive, extractDir);
            String exe = "windows".equals(os) ? ".exe" : "";
            Path core = findRecursive(extractDir, "easytier-core" + exe);
            Path cli = findRecursive(extractDir, "easytier-cli" + exe);
            if (core == null && cli == null) {
                Log.error("压缩包内未找到 easytier-core/cli");
                return false;
            }
            if (core != null) {
                Files.copy(core, installDir.resolve("easytier-core" + exe),
                        StandardCopyOption.REPLACE_EXISTING);
            }
            if (cli != null) {
                Files.copy(cli, installDir.resolve("easytier-cli" + exe),
                        StandardCopyOption.REPLACE_EXISTING);
            }
            makeExecutable(installDir.resolve("easytier-core" + exe));
            makeExecutable(installDir.resolve("easytier-cli" + exe));
            deleteTree(tmpDir);
            Log.info("已安装 easytier " + tag + " 到 " + installDir);
            return true;
        } catch (Exception e) {
            Log.error("安装失败", e);
            return false;
        }
    }

    // ---------------------------------------------------------------- PATH

    /** 把安装目录加入用户 PATH，返回是否成功。 */
    public boolean addToPath(Path binDir) {
        try {
            String dir = binDir.toAbsolutePath().toString();
            return "windows".equals(os) ? addWindowsPath(dir) : addUnixPath(dir);
        } catch (Exception e) {
            Log.error("加入 PATH 失败", e);
            return false;
        }
    }

    private static boolean addWindowsPath(String dir) throws IOException, InterruptedException {
        String current = queryWindowsPath();
        if (current != null && current.toLowerCase(Locale.ROOT)
                .contains(dir.toLowerCase(Locale.ROOT))) {
            return true;
        }
        String next = (current == null ? "" : current)
                + (current == null || current.isBlank() ? "" : ";") + dir;
        Process p = new ProcessBuilder("reg", "add",
                "HKCU\\Environment", "/v", "Path", "/t", "REG_EXPAND_SZ",
                "/d", next, "/f").redirectErrorStream(true).start();
        p.waitFor(15, java.util.concurrent.TimeUnit.SECONDS);
        return p.exitValue() == 0;
    }

    private static String queryWindowsPath() throws IOException, InterruptedException {
        Process p = new ProcessBuilder("reg", "query", "HKCU\\Environment", "/v", "Path")
                .redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        p.waitFor(15, java.util.concurrent.TimeUnit.SECONDS);
        for (String line : out.split("\\R")) {
            int eq = line.indexOf("REG_EXPAND_SZ");
            if (eq >= 0) {
                return line.substring(eq + "REG_EXPAND_SZ".length()).trim();
            }
        }
        return null;
    }

    private static boolean addUnixPath(String dir) throws IOException {
        Path rc = unixRcFile();
        if (rc == null) {
            return false;
        }
        Files.createDirectories(rc.getParent());
        String content = Files.exists(rc) ? Files.readString(rc) : "";
        if (content.contains(dir)) {
            return true;
        }
        String line = "\n# AnTierPC: easytier\nexport PATH=\""
                + dir.replace("\\", "\\\\").replace("\"", "\\\"") + ":$PATH\"\n";
        Files.writeString(rc, content + line, StandardCharsets.UTF_8);
        return true;
    }

    private static Path unixRcFile() {
        String shell = System.getenv("SHELL");
        String home = System.getProperty("user.home", ".");
        if (shell != null && shell.contains("zsh")) {
            return Path.of(home, ".zshrc");
        }
        if (shell != null && shell.contains("fish")) {
            return Path.of(home, ".config/fish/config.fish");
        }
        if (shell != null && shell.contains("bash")) {
            return Path.of(home, ".bashrc");
        }
        return Path.of(home, ".profile");
    }

    // ---------------------------------------------------------------- 工具

    private static Path findRecursive(Path root, String name) throws IOException {
        try (var stream = Files.walk(root)) {
            return stream.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().equalsIgnoreCase(name))
                    .findFirst().orElse(null);
        }
    }

    private static Path safeResolve(Path root, String name) {
        Path p = root.resolve(name).normalize();
        if (!p.startsWith(root.normalize())) {
            throw new IllegalArgumentException("非法路径: " + name);
        }
        return p;
    }

    private static void makeExecutable(Path p) {
        if (p == null) {
            return;
        }
        try {
            if (Files.exists(p) && !Files.isExecutable(p)) {
                Files.setPosixFilePermissions(p,
                        PosixFilePermissions.fromString("rwxr-xr-x"));
            }
        } catch (IOException | UnsupportedOperationException ignored) {
            // 非 POSIX 平台忽略
        }
    }

    private static void deleteTree(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try (var stream = Files.walk(dir)) {
            stream.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // ignore
                }
            });
        } catch (IOException ignored) {
            // ignore
        }
    }

    private static int readFully(InputStream in, byte[] buf) throws IOException {
        int off = 0;
        while (off < buf.length) {
            int n = in.read(buf, off, buf.length - off);
            if (n < 0) {
                return off == 0 ? -1 : off;
            }
            off += n;
        }
        return off;
    }

    private static void skipFully(InputStream in, long n) throws IOException {
        long remaining = n;
        byte[] buf = new byte[8192];
        while (remaining > 0) {
            int r = in.read(buf, 0, (int) Math.min(buf.length, remaining));
            if (r <= 0) {
                break;
            }
            remaining -= r;
        }
    }

    private static boolean isAllZero(byte[] buf) {
        for (byte b : buf) {
            if (b != 0) {
                return false;
            }
        }
        return true;
    }

    private static String readString(byte[] buf, int off, int len) {
        int end = off;
        int max = Math.min(buf.length, off + len);
        while (end < max && buf[end] != 0) {
            end++;
        }
        return new String(buf, off, end - off, StandardCharsets.UTF_8);
    }

    private static long parseOctal(byte[] buf, int off, int len) {
        long v = 0;
        int max = Math.min(buf.length, off + len);
        for (int i = off; i < max; i++) {
            if (buf[i] >= '0' && buf[i] <= '7') {
                v = v * 8 + (buf[i] - '0');
            }
        }
        return v;
    }
}
