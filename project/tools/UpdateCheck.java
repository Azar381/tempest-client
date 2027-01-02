import com.sun.net.httpserver.HttpServer;
import com.tempestwings.update.Engine;
import com.tempestwings.update.Installer;
import com.tempestwings.update.Release;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * The updater against a local release server, without Minecraft. Needs gson:
 * javac -d /tmp/uc -cp gson.jar -sourcepath src/main/java tools/UpdateCheck.java && java -cp /tmp/uc:gson.jar UpdateCheck
 */
public class UpdateCheck {
    static int passed;
    static KeyPair keys;
    static String base;
    /** path to body; a missing path is a 404 */
    static final Map<String, byte[]> files = new HashMap<>();
    static final AtomicInteger hits = new AtomicInteger();
    /** "", "limit", "flaky", "stall" */
    static volatile String mode = "";

    static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
        passed++;
    }

    static boolean fails(Callable c, String containing) {
        try {
            c.run();
            return false;
        } catch (Exception e) {
            return String.valueOf(e.getMessage()).contains(containing);
        }
    }

    interface Callable {
        void run() throws Exception;
    }

    static byte[] jar(String id, String version, String minecraft, byte[] extra) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("fabric.mod.json"));
            zip.write(("{\"id\":\"" + id + "\",\"version\":\"" + version + "\",\"depends\":{\"minecraft\":\"" + minecraft
                    + "\",\"fabricloader\":\">=0.18.1\",\"java\":\">=21\",\"fabric-api\":\"*\"}}").getBytes());
            zip.putNextEntry(new ZipEntry("padding"));
            zip.write(extra);
        }
        return bytes.toByteArray();
    }

    static String hash(byte[] data) throws Exception {
        Path t = Files.createTempFile("h", null);
        Files.write(t, data);
        String h = Installer.sha256(t);
        Files.delete(t);
        return h;
    }

    static String manifest(String version, String channel, byte[] jar) throws Exception {
        return "{\"schema_version\":1,\"mod_id\":\"tempestwings\",\"version\":\"" + version + "\",\"channel\":\""
                + channel + "\",\"minecraft_versions\":[\"1.21.11\"],\"loader\":\"fabric\","
                + "\"minimum_loader_version\":\"0.18.1\",\"minimum_java_version\":21,\"required_mods\":[\"fabric-api\"],"
                + "\"file_name\":\"tempest-client-" + version + ".jar\",\"download_url\":\"" + base + "dl/" + version
                + ".jar\",\"sha256\":\"" + hash(jar) + "\",\"size_bytes\":" + jar.length
                + ",\"release_notes_url\":\"" + base + "notes\",\"published_at\":\"2027-01-02T00:00:00Z\"}";
    }

    static byte[] sign(byte[] data, KeyPair with) throws Exception {
        Signature s = Signature.getInstance("Ed25519");
        s.initSign(with.getPrivate());
        s.update(data);
        return Base64.getEncoder().encode(s.sign());
    }

    static final List<String> releases = new ArrayList<>();

    static void publish(String version, byte[] jar, String manifestText, KeyPair with) throws Exception {
        boolean pre = version.contains("-");
        String m = manifestText != null ? manifestText : manifest(version, pre ? "beta" : "stable", jar);
        files.put("/m/" + version, m.getBytes());
        files.put("/s/" + version, sign(m.getBytes(), with));
        files.put("/dl/" + version + ".jar", jar);
        releases.add("{\"tag_name\":\"v" + version + "\",\"prerelease\":" + pre + ",\"draft\":false,\"body\":\"notes\","
                + "\"html_url\":\"" + base + "page\",\"assets\":[{\"name\":\"manifest.json\",\"browser_download_url\":\""
                + base + "m/" + version + "\"},{\"name\":\"manifest.json.sig\",\"browser_download_url\":\"" + base + "s/"
                + version + "\"}]}");
        files.put("/releases", ("[" + String.join(",", releases) + "]").getBytes());
    }

    static void reset() {
        releases.clear();
        files.clear();
        files.put("/releases", "[]".getBytes());
        mode = "";
    }

    static Release.Env env(String mc, String loader, int java, boolean api) {
        Map<String, String> mods = new HashMap<>(Map.of("minecraft", mc, "fabricloader", loader));
        if (api) {
            mods.put("fabric-api", "0.141.6+1.21.11");
        }
        return new Release.Env(mods::get, java, (range, have) -> range.equals("*")
                || range.startsWith(">=") && (!Release.isVersion(have) ? Integer.parseInt(have)
                >= Integer.parseInt(range.substring(2)) : Release.compare(have, range.substring(2)) >= 0)
                || range.equals("~" + have));
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 0) { // the "game" of the install test: arm the update, linger, exit
            Path updates = Path.of(args[1]);
            Path installed = Path.of(args[2]);
            Installer.adapter(false, false, installed).onExit(updates, installed);
            Thread.sleep(1500);
            return;
        }
        versions();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r);
            t.setDaemon(true);
            return t;
        }));
        server.createContext("/", x -> {
            String path = x.getRequestURI().getPath();
            int n = hits.incrementAndGet();
            byte[] body = files.get(path);
            if (mode.equals("limit")) {
                x.getResponseHeaders().add("x-ratelimit-remaining", "0");
                x.getResponseHeaders().add("x-ratelimit-reset", "4102444800");
                x.sendResponseHeaders(403, -1);
            } else if (mode.equals("flaky") && n % 3 != 0) {
                x.sendResponseHeaders(502, -1);
            } else if (body == null) {
                x.sendResponseHeaders(404, -1);
            } else if (path.equals("/releases") && ("\"" + Arrays.hashCode(body) + "\"")
                    .equals(x.getRequestHeaders().getFirst("If-None-Match"))) {
                x.sendResponseHeaders(304, -1);
            } else {
                x.getResponseHeaders().add("ETag", "\"" + Arrays.hashCode(body) + "\"");
                x.sendResponseHeaders(200, body.length);
                if (mode.equals("stall") && path.startsWith("/dl/")) {
                    x.getResponseBody().write(body, 0, 10);
                    x.getResponseBody().flush();
                    return; // and never finish
                }
                x.getResponseBody().write(body);
            }
            x.close();
        });
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort() + "/";
        KeyPairGenerator gen = KeyPairGenerator.getInstance("Ed25519");
        keys = gen.generateKeyPair();
        KeyPair other = gen.generateKeyPair();
        String pub = Base64.getEncoder().encodeToString(keys.getPublic().getEncoded());
        Engine engine = new Engine(new Engine.Source(URI.create(base + "releases"), base + "dl/", pub)).fast(5, 600);

        byte[] good = jar("tempestwings", "1.9.0", "~1.21.11", new byte[5000]);
        byte[] beta = jar("tempestwings", "2.0.0-beta.1", "~1.21.11", new byte[5000]);
        Release.Env here = env("1.21.11", "0.18.1", 21, true);
        Path tmp = Files.createTempDirectory("update-check");

        // channels, downgrade, up to date
        reset();
        check(engine.check(false, "1.8.0-beta", here, tmp.resolve("c0")).offer() == null, "empty feed is up to date");
        publish("1.9.0", good, null, keys);
        publish("2.0.0-beta.1", beta, null, keys);
        var stable = engine.check(false, "1.8.0-beta", here, tmp.resolve("c1"));
        check(stable.offer().manifest().version().equals("1.9.0"), "stable channel gets the stable release");
        check(engine.check(true, "1.8.0-beta", here, tmp.resolve("c1")).offer().manifest().version()
                .equals("2.0.0-beta.1"), "beta channel gets the beta");
        check(engine.check(false, "1.9.0", here, tmp.resolve("c1")).offer() == null, "same version is not offered");
        check(engine.check(false, "2.0.0-beta.1", here, tmp.resolve("c1")).offer() == null, "no downgrade to stable");

        // cache, retry, rate limit, offline
        int before = hits.get();
        engine.check(false, "9.0.0", here, tmp.resolve("c1"));
        check(hits.get() == before + 1 && Files.exists(tmp.resolve("c1/releases.etag")), "cached list answers 304");
        mode = "flaky";
        hits.set(0);
        check(engine.check(false, "9.0.0", here, tmp.resolve("c1")).offer() == null && hits.get() == 3, "5xx retried");
        mode = "limit";
        hits.set(0);
        try {
            engine.check(false, "1.8.0", here, tmp.resolve("c1"));
            check(false, "rate limit must throw");
        } catch (Engine.RateLimited e) {
            check(e.retryAt == 4102444800000L && hits.get() == 1, "rate limit carries the reset time, no retry");
        }
        mode = "";
        check(fails(() -> new Engine(new Engine.Source(URI.create("http://127.0.0.1:1/x"), base, pub)).fast(1, 100)
                .check(false, "1.8.0", here, tmp.resolve("off")), ""), "offline throws");
        check(fails(() -> new Engine(new Engine.Source(URI.create("http://example.com/x"), base, pub))
                .check(false, "1.8.0", here, tmp.resolve("off")), "non-HTTPS"), "plain http refused");

        // compatibility
        check(engine.check(false, "1.8.0", env("1.22.0", "0.18.1", 21, true), tmp.resolve("c1")).problem()
                .contains("Minecraft"), "wrong Minecraft");
        check(engine.check(false, "1.8.0", env("1.21.11", "0.17.0", 21, true), tmp.resolve("c1")).problem()
                .contains("Fabric Loader"), "old loader");
        check(engine.check(false, "1.8.0", env("1.21.11", "0.18.1", 17, true), tmp.resolve("c1")).problem()
                .contains("Java"), "old Java");
        check(engine.check(false, "1.8.0", env("1.21.11", "0.18.1", 21, false), tmp.resolve("c1")).problem()
                .contains("fabric-api"), "missing dependency");

        // signature and manifest
        reset();
        publish("1.9.0", good, null, other);
        var forged = engine.check(false, "1.8.0", here, tmp.resolve("s"));
        check(forged.offer() == null && forged.problem().contains("signature"), "wrong key rejected");
        reset();
        publish("1.9.0", good, "{\"schema_version\":1}", keys);
        check(engine.check(false, "1.8.0", here, tmp.resolve("s")).offer() == null, "incomplete manifest rejected");
        reset();
        publish("1.9.1", good, manifest("1.9.0", "stable", good), keys);
        check(engine.check(false, "1.8.0", here, tmp.resolve("s")).problem().contains("does not match"),
                "old manifest under a new tag rejected");

        // downloads
        reset();
        publish("1.9.0", good, null, keys);
        Engine.Offer offer = engine.check(false, "1.8.0", here, tmp.resolve("d")).offer();
        AtomicBoolean cancel = new AtomicBoolean();
        long[] seen = {0};
        Path staged = engine.download(offer, tmp.resolve("d"), here, cancel, n -> seen[0] = n);
        check(Arrays.equals(Files.readAllBytes(staged), good) && seen[0] == good.length, "download staged");
        Files.delete(staged);
        byte[] tampered = good.clone();
        tampered[tampered.length - 1] ^= 1;
        files.put("/dl/1.9.0.jar", tampered);
        check(fails(() -> engine.download(offer, tmp.resolve("d"), here, cancel, n -> { }), "Checksum"), "bad hash");
        files.put("/dl/1.9.0.jar", Arrays.copyOf(good, 100));
        check(fails(() -> engine.download(offer, tmp.resolve("d"), here, cancel, n -> { }), "size"), "truncated");
        files.put("/dl/1.9.0.jar", good);
        mode = "stall";
        check(fails(() -> engine.download(offer, tmp.resolve("d"), here, cancel, n -> { }), ""), "stalled download");
        mode = "";
        check(fails(() -> engine.download(offer, tmp.resolve("d"), here, new AtomicBoolean(true), n -> { }),
                "Cancelled"), "cancel");
        try (var left = Files.list(tmp.resolve("d"))) {
            check(left.noneMatch(p -> p.toString().endsWith(".jar") || p.toString().endsWith(".part")),
                    "a failed download leaves nothing behind");
        }
        for (var bad : Map.of("mod id", jar("other", "1.9.0", "~1.21.11", new byte[1]),
                "does not match", jar("tempestwings", "1.9.9", "~1.21.11", new byte[1]),
                "Needs minecraft", jar("tempestwings", "1.9.0", "~1.22", new byte[1]),
                "Not a valid JAR", new byte[200]).entrySet()) {
            reset();
            publish("1.9.0", bad.getValue(), null, keys);
            Engine.Offer o = engine.check(false, "1.8.0", here, tmp.resolve("j")).offer();
            check(fails(() -> engine.download(o, tmp.resolve("j"), here, cancel, n -> { }), bad.getKey()),
                    "JAR refused: " + bad.getKey());
        }
        install(tmp);
        server.stop(0);
        System.out.println("UPDATE-CHECK OK (" + passed + " checks)");
    }

    static void versions() {
        String[] order = {"1.8.0-beta", "1.8.0", "1.9.0-alpha", "1.9.0-beta", "1.9.0-beta.1", "1.9.0-beta.2",
                "1.9.0-beta.10", "1.9.0-rc.1", "1.9.0", "1.10.0", "2.0.0"};
        for (int i = 0; i < order.length; i++) {
            for (int j = 0; j < order.length; j++) {
                check(Integer.signum(Release.compare(order[i], order[j])) == Integer.signum(i - j),
                        order[i] + " against " + order[j]);
            }
        }
        check(Release.compare("1.0.0+a", "1.0.0+b") == 0 && !Release.isVersion("1.9") && !Release.isVersion("v1.9.0"),
                "build metadata ignored, short and prefixed forms refused");
    }

    /** The install adapters, with a real second process standing in for the game. */
    static void install(Path tmp) throws Exception {
        Path updates = Files.createDirectories(tmp.resolve("game/tempestclient/updates"));
        Path mods = Files.createDirectories(tmp.resolve("game/mods"));
        Path installed = mods.resolve("tempest-client-1.8.0.jar");
        // a JAR that really holds the helper, as the shipped mod does
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            Path classes = Path.of(Installer.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            try (var list = Files.list(classes.resolve("com/tempestwings/update"))) {
                for (Path c : list.filter(p -> p.getFileName().toString().startsWith("Installer")).toList()) {
                    zip.putNextEntry(new ZipEntry("com/tempestwings/update/" + c.getFileName()));
                    zip.write(Files.readAllBytes(c));
                }
            }
        }
        byte[] old = bytes.toByteArray();
        Files.write(installed, old);
        byte[] next = "the new version".getBytes();
        Path staged = Files.write(updates.resolve("tempest-client-1.9.0.jar"), next);
        var pending = new java.util.Properties();
        pending.setProperty("installed_jar", installed.toString());
        pending.setProperty("staged_jar", staged.toString());
        pending.setProperty("sha256", hash(next));
        pending.setProperty("target_version", "1.9.0");
        Installer.write(updates.resolve(Installer.PENDING), pending);

        Process game = new ProcessBuilder(ProcessHandle.current().info().command().orElseThrow(), "-cp",
                System.getProperty("java.class.path"), "UpdateCheck", "game", updates.toString(), installed.toString())
                .inheritIO().start();
        Thread.sleep(700);
        check(game.isAlive() && Arrays.equals(Files.readAllBytes(installed), old), "untouched while the game runs");
        game.waitFor();
        Path result = updates.resolve(Installer.RESULT);
        for (int i = 0; i < 200 && !Files.exists(result); i++) {
            Thread.sleep(100);
        }
        check("1.9.0".equals(Installer.read(result).getProperty("version")), "helper reports success");
        check(Arrays.equals(Files.readAllBytes(installed), next), "new JAR in place after exit");
        check(Arrays.equals(Files.readAllBytes(updates.resolve(Installer.PREVIOUS)), old), "old JAR backed up");
        check(!Files.exists(staged) && !Files.exists(updates.resolve(Installer.PENDING)), "staging cleared");
        try (var list = Files.list(mods)) {
            check(list.count() == 1, "exactly one JAR in mods");
        }

        // a failed replacement keeps the installed file and the download
        Files.write(staged, "damaged".getBytes());
        Installer.write(updates.resolve(Installer.PENDING), pending);
        check(!Installer.applyPending(updates, 1), "damaged staged file refused");
        check(Arrays.equals(Files.readAllBytes(installed), next) && Files.exists(staged)
                && Installer.read(result).getProperty("error") != null, "installed JAR kept, retry possible");

        check(!Installer.adapter(false, true, installed).automatic(), "Android: manual");
        check(!Installer.adapter(true, false, installed).automatic(), "Tempest Launcher: left to the launcher");
        check(!Installer.adapter(false, false, null).automatic(), "unknown location: manual");
        check(Installer.adapter(false, false, installed).automatic(), "writable desktop: automatic");
    }
}
