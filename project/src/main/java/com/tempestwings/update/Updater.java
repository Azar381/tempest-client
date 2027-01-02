package com.tempestwings.update;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.toast.SystemToast;
import net.minecraft.text.Text;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The updater as the game sees it: preferences, state for the Updates tab, and one background thread for everything
 * that touches the network or the disk. Nothing here runs from a render callback except reading the fields.
 */
public final class Updater {
    private static final Logger LOG = LoggerFactory.getLogger("tempestclient");
    private static final String REPO = "Azar381/tempest-client";
    public static final String RELEASES_PAGE = "https://github.com/" + REPO + "/releases";
    private static final long DAY = 86_400_000L;
    public static final int[] FREQUENCY_DAYS = {1, 3, 7};

    private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "tempest-updater");
        t.setDaemon(true);
        return t;
    });
    private static final AtomicBoolean CANCEL = new AtomicBoolean();
    private static final Properties PREFS = new Properties();

    private static Path dir;
    private static Path installedJar;
    private static String installed = "?";
    private static Engine engine;
    private static Installer.InstallAdapter adapter;
    private static boolean autoChecked;
    private static long retryAt;

    /** Bumped on every change the Updates tab shows. */
    public static volatile int revision;
    private static volatile Engine.Offer offer;
    private static volatile String status = "Not checked yet";
    private static volatile boolean busy;
    private static volatile boolean downloading;
    private static volatile Properties pending;

    private Updater() {
    }

    public static void init() {
        FabricLoader loader = FabricLoader.getInstance();
        dir = loader.getGameDir().resolve("tempestclient/updates");
        ModContainer self = loader.getModContainer(Release.MOD_ID).orElse(null);
        if (self != null) {
            installed = self.getMetadata().getVersion().getFriendlyString();
            if (self.getOrigin().getKind() == ModOrigin.Kind.PATH && self.getOrigin().getPaths().size() == 1) {
                Path p = self.getOrigin().getPaths().get(0);
                if (Files.isRegularFile(p) && p.toString().endsWith(".jar")) {
                    installedJar = p;
                }
            }
        }
        boolean android = System.getenv("ANDROID_ROOT") != null || System.getenv("POJAV_NATIVEDIR") != null
                || Files.exists(Path.of("/system/build.prop"));
        adapter = Installer.adapter(System.getProperty("tempest.launcher") != null, android, installedJar);
        String key = publicKey();
        if (!key.isEmpty()) {
            engine = new Engine(new Engine.Source(URI.create("https://api.github.com/repos/" + REPO
                    + "/releases?per_page=30"), "https://github.com/" + REPO + "/releases/download/", key));
        } else {
            status = "This build has no release signing key, so it cannot check for updates";
        }
        WORK.execute(Updater::restore);
        ClientTickEvents.END_CLIENT_TICK.register(Updater::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> installOnExit());
    }

    /** The release key's public half, shipped in the JAR. Lines starting with # are comments. */
    private static String publicKey() {
        try (InputStream in = Updater.class.getResourceAsStream("/tempestwings-update.pub")) {
            if (in == null) {
                return "";
            }
            return new String(in.readAllBytes(), StandardCharsets.US_ASCII).lines().map(String::trim)
                    .filter(l -> !l.isEmpty() && !l.startsWith("#")).findFirst().orElse("");
        } catch (IOException e) {
            return "";
        }
    }

    /** Preferences, and what an earlier session left behind. */
    private static void restore() {
        try {
            if (Files.isRegularFile(prefsFile())) {
                Properties p = Installer.read(prefsFile());
                synchronized (PREFS) {
                    p.putAll(PREFS); // a choice made while this was loading wins
                    PREFS.putAll(p);
                }
            }
            Path result = dir.resolve(Installer.RESULT);
            if (Files.isRegularFile(result)) {
                Properties r = Installer.read(result);
                status = r.getProperty("error") != null ? "Last install failed: " + r.getProperty("error")
                        : "Updated to " + r.getProperty("version");
                Files.delete(result);
            }
            Path file = dir.resolve(Installer.PENDING);
            if (Files.isRegularFile(file)) {
                Properties p = Installer.read(file);
                Path staged = Path.of(p.getProperty("staged_jar", ""));
                boolean rollback = "true".equals(p.getProperty("rollback"));
                String target = p.getProperty("target_version", "");
                boolean done = target.equals(installed) || !rollback && Release.isVersion(target)
                        && Release.isVersion(installed) && Release.compare(target, installed) <= 0;
                if (done || !Files.isRegularFile(staged)) {
                    Files.deleteIfExists(staged);
                    Files.delete(file);
                } else {
                    pending = p;
                }
            }
        } catch (IOException | RuntimeException e) {
            LOG.warn("Could not read updater state", e);
        }
        revision++;
    }

    private static void tick(MinecraftClient client) {
        // only at the title screen: never a request or a pop-up in the middle of a game
        if (!(client.currentScreen instanceof TitleScreen)) {
            return;
        }
        if (!autoChecked && engine != null && auto()
                && System.currentTimeMillis() - number("lastCheck") >= FREQUENCY_DAYS[frequency()] * DAY) {
            autoChecked = true;
            check();
        }
        Engine.Offer o = offer;
        if (o != null && notifications() && hasNotice() && !o.manifest().version().equals(pref("notified", ""))) {
            set("notified", o.manifest().version());
            SystemToast.add(client.getToastManager(), SystemToast.Type.PERIODIC_NOTIFICATION,
                    Text.literal("TEMPEST " + o.manifest().version() + " is available"),
                    Text.literal("Menu > Settings > Updates"));
        }
    }

    // ------------------------------------------------------------------------------------------------ actions

    public static void check() {
        if (engine == null || busy) {
            return;
        }
        if (System.currentTimeMillis() < retryAt) {
            say("GitHub rate limit: try again after " + time(retryAt));
            return;
        }
        busy = true;
        say("Checking…");
        boolean beta = beta();
        WORK.execute(() -> {
            try {
                Engine.Check c = engine.check(beta, installed, env(), dir.resolve("cache"));
                offer = c.offer();
                set("lastCheck", Long.toString(System.currentTimeMillis()));
                status = c.offer() != null ? c.offer().manifest().version() + " is available"
                        : c.problem() != null ? c.problem() : "Up to date";
                if (c.offer() != null && autoDownload() && !isStaged(c.offer())) {
                    fetch(c.offer());
                }
            } catch (Engine.RateLimited e) {
                retryAt = e.retryAt;
                status = "GitHub rate limit: try again after " + time(retryAt);
            } catch (IOException e) {
                status = "Could not check (offline?): " + e.getMessage();
            } catch (Exception e) {
                LOG.warn("Update check failed", e);
                status = "Could not check: " + e.getMessage();
            } finally {
                busy = false;
                revision++;
            }
        });
    }

    public static void download() {
        Engine.Offer o = offer;
        if (o == null || busy) {
            return;
        }
        busy = true;
        CANCEL.set(false);
        WORK.execute(() -> {
            try {
                fetch(o);
            } finally {
                busy = false;
                revision++;
            }
        });
    }

    private static void fetch(Engine.Offer o) {
        downloading = true;
        long size = o.manifest().size();
        long start = System.currentTimeMillis();
        long[] shown = {0};
        say("Downloading…");
        try {
            Path staged = engine.download(o, dir, env(), CANCEL, total -> {
                long now = System.currentTimeMillis();
                if (now - shown[0] > 250) {
                    shown[0] = now;
                    say(String.format(Locale.ROOT, "Downloading %d%%  %s of %s  %s/s", total * 100 / size,
                            bytes(total), bytes(size), bytes(total * 1000 / Math.max(1, now - start))));
                }
            });
            arm(staged, o.manifest().version(), o.manifest().sha256(), false);
            status = o.manifest().version() + " is downloaded and verified";
        } catch (Exception e) {
            status = "Cancelled".equals(e.getMessage()) ? "Download cancelled" : "Download failed: " + e.getMessage();
        } finally {
            downloading = false;
            revision++;
        }
    }

    public static void cancel() {
        CANCEL.set(true);
    }

    private static void arm(Path staged, String version, String sha, boolean rollback) throws IOException {
        Properties p = new Properties();
        p.setProperty("schema", "1");
        p.setProperty("installed_jar", installedJar == null ? "" : installedJar.toAbsolutePath().toString());
        p.setProperty("installed_version", installed);
        p.setProperty("target_version", version);
        p.setProperty("staged_jar", staged.toAbsolutePath().toString());
        p.setProperty("sha256", sha);
        p.setProperty("armed", "false");
        p.setProperty("rollback", Boolean.toString(rollback));
        Installer.write(dir.resolve(Installer.PENDING), p);
        pending = p;
    }

    /** The player's yes: install after the game closes. Never happens without this. */
    public static void setArmed(boolean on) {
        Properties p = pending;
        if (p == null) {
            return;
        }
        p.setProperty("armed", Boolean.toString(on));
        WORK.execute(() -> {
            try {
                Installer.write(dir.resolve(Installer.PENDING), p);
            } catch (IOException e) {
                say("Could not save: " + e.getMessage());
            }
        });
        revision++;
    }

    /** Stages the backup of the previous JAR, to be installed like any other version. */
    public static void rollback() {
        if (busy) {
            return;
        }
        WORK.execute(() -> {
            try {
                Path copy = dir.resolve("rollback.jar");
                Files.copy(dir.resolve(Installer.PREVIOUS), copy, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                var o = Release.fabricJson(copy);
                if (!Release.MOD_ID.equals(o.get("id").getAsString())) {
                    throw new IOException("The backup is not a Tempest JAR");
                }
                String version = o.get("version").getAsString();
                arm(copy, version, Installer.sha256(copy), true);
                status = "Previous version " + version + " is ready";
            } catch (Exception e) {
                status = "Rollback not possible: " + e.getMessage();
            }
            revision++;
        });
    }

    private static void installOnExit() {
        Properties p = pending;
        if (p != null && "true".equals(p.getProperty("armed")) && installedJar != null) {
            try {
                adapter.onExit(dir, installedJar);
            } catch (IOException | RuntimeException e) {
                LOG.warn("Could not start the update installer; the download is kept in {}", dir, e);
            }
        }
    }

    public static void remindLater() {
        set("snoozeUntil", Long.toString(System.currentTimeMillis() + DAY));
        revision++;
    }

    public static void clearCache() {
        if (busy) {
            return;
        }
        offer = null;
        WORK.execute(() -> {
            try {
                Files.deleteIfExists(dir.resolve("cache/releases.json"));
                Files.deleteIfExists(dir.resolve("cache/releases.etag"));
                set("lastCheck", "0");
                set("notified", "");
                status = "Update cache cleared";
            } catch (IOException e) {
                status = "Could not clear: " + e.getMessage();
            }
            revision++;
        });
    }

    // ------------------------------------------------------------------------------------------------ state

    public static String installedVersion() {
        return installed;
    }

    public static String status() {
        return status;
    }

    public static Engine.Offer offer() {
        return offer;
    }

    public static boolean busy() {
        return busy;
    }

    public static boolean downloading() {
        return downloading;
    }

    /** A downloaded version waiting to be installed, or null. */
    public static String stagedVersion() {
        Properties p = pending;
        return p == null ? null : p.getProperty("target_version");
    }

    public static String stagedPath() {
        Properties p = pending;
        return p == null ? "" : p.getProperty("staged_jar");
    }

    public static boolean armed() {
        Properties p = pending;
        return p != null && "true".equals(p.getProperty("armed"));
    }

    public static boolean automaticInstall() {
        return adapter.automatic();
    }

    public static String installHint() {
        return adapter.explain(Path.of(stagedPath()), installedJar);
    }

    public static boolean hasBackup() {
        return Files.isRegularFile(dir.resolve(Installer.PREVIOUS));
    }

    public static Path folder() {
        return dir;
    }

    /** True while there is an update the player has not put off. */
    public static boolean hasNotice() {
        return offer != null && System.currentTimeMillis() >= number("snoozeUntil") && !isStaged(offer);
    }

    private static boolean isStaged(Engine.Offer o) {
        return o.manifest().version().equals(stagedVersion());
    }

    public static String lastChecked() {
        long at = number("lastCheck");
        return at == 0 ? "never" : time(at);
    }

    public static boolean auto() {
        return !"false".equals(pref("auto", "true"));
    }

    public static void setAuto(boolean on) {
        set("auto", Boolean.toString(on));
    }

    public static boolean beta() {
        return "beta".equals(pref("channel", "stable"));
    }

    public static void setBeta(boolean beta) {
        if (beta == beta() || busy) {
            return;
        }
        set("channel", beta ? "beta" : "stable");
        offer = null;
        String staged = stagedVersion();
        if (!beta && staged != null && Release.isVersion(staged) && Release.isPrerelease(staged)) {
            setArmed(false); // leaving the beta channel must not leave a beta queued to install
        }
        check();
        revision++;
    }

    public static boolean autoDownload() {
        return "true".equals(pref("autoDownload", "false"));
    }

    public static void setAutoDownload(boolean on) {
        set("autoDownload", Boolean.toString(on));
    }

    public static boolean notifications() {
        return !"false".equals(pref("notify", "true"));
    }

    public static void setNotifications(boolean on) {
        set("notify", Boolean.toString(on));
    }

    public static int frequency() {
        return (int) Math.max(0, Math.min(FREQUENCY_DAYS.length - 1, number("frequency")));
    }

    public static void setFrequency(int i) {
        set("frequency", Integer.toString(i));
    }

    private static Path prefsFile() {
        return dir.resolve("updates.properties");
    }

    private static String pref(String key, String fallback) {
        synchronized (PREFS) {
            return PREFS.getProperty(key, fallback);
        }
    }

    private static long number(String key) {
        try {
            return Long.parseLong(pref(key, "0"));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static void set(String key, String value) {
        synchronized (PREFS) {
            PREFS.setProperty(key, value);
        }
        WORK.execute(() -> {
            try {
                Properties copy = new Properties();
                synchronized (PREFS) {
                    copy.putAll(PREFS);
                }
                Installer.write(prefsFile(), copy);
            } catch (IOException e) {
                LOG.warn("Could not save update preferences", e);
            }
        });
    }

    private static void say(String text) {
        status = text;
        revision++;
    }

    public static String bytes(long n) {
        return n < 1 << 20 ? n / 1024 + " KB" : String.format(Locale.ROOT, "%.1f MB", n / 1048576.0);
    }

    private static String time(long at) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(new Date(at));
    }

    private static Release.Env env() {
        FabricLoader loader = FabricLoader.getInstance();
        return new Release.Env(
                id -> loader.getModContainer(id).map(c -> c.getMetadata().getVersion().getFriendlyString())
                        .orElse(null),
                Runtime.version().feature(),
                (range, have) -> {
                    try {
                        return VersionPredicate.parse(range).test(Version.parse(have));
                    } catch (VersionParsingException e) {
                        return false;
                    }
                });
    }
}
