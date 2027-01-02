package com.tempestwings.update;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.LoggerFactory;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.util.Util;

/**
 * Tempest Client's independent update service: checks GitHub Releases from the
 * title screen (at most once per session and once per 24 hours), downloads in
 * the background with cancellation and retries, verifies and stages the new
 * JAR and installs it only when safe. It does not need Tempest Launcher.
 */
public final class UpdateService {
    public enum State { IDLE, CHECKING, UPDATE_AVAILABLE, UP_TO_DATE, INCOMPATIBLE, DOWNLOADING, VERIFYING, STAGED, ERROR }

    public static final String REPO = "Azar381/tempest-client";
    private static final long CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L;
    private static final UpdateService INSTANCE = new UpdateService();

    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "Tempest-Update");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean cancel = new AtomicBoolean(false);

    private volatile State state = State.IDLE;
    private volatile String message = "Not checked yet.";
    private volatile UpdateManifest manifest;
    private volatile UpdateDownloader.Staged staged;
    private volatile long progressDone = -1;
    private volatile long progressTotal = -1;
    private volatile boolean initialised;
    private volatile boolean busy;
    private volatile boolean titleChecked;
    private volatile boolean installOnExit;
    private volatile boolean allowLocalTest;

    private File gameDir;
    private UpdatePreferences prefs;
    private String installedVersion = "unknown";
    private String mcVersion = "unknown";
    private String loaderVersion = "unknown";
    private int javaMajor = Runtime.version().feature();
    private String apiBase = "https://api.github.com";
    private String repo = REPO;

    private UpdateService() {
    }

    public static UpdateService get() {
        return INSTANCE;
    }

    public synchronized void init() {
        if (initialised) {
            return;
        }
        try {
            FabricLoader loader = FabricLoader.getInstance();
            gameDir = loader.getGameDir().toFile();
            ModContainer self = loader.getModContainer("tempestwings").orElse(null);
            if (self != null) {
                installedVersion = self.getMetadata().getVersion().getFriendlyString();
            }
            ModContainer mc = loader.getModContainer("minecraft").orElse(null);
            if (mc != null) {
                mcVersion = mc.getMetadata().getVersion().getFriendlyString();
            }
            ModContainer fl = loader.getModContainer("fabricloader").orElse(null);
            if (fl != null) {
                loaderVersion = fl.getMetadata().getVersion().getFriendlyString();
            }
        } catch (Throwable t) {
            LoggerFactory.getLogger("Tempest-Update").warn("Could not read version information", t);
        }
        allowLocalTest = Boolean.getBoolean("tempest.update.allowLocalTest");
        apiBase = System.getProperty("tempest.update.apiBase", "https://api.github.com");
        repo = System.getProperty("tempest.update.repo", REPO);
        if (!allowLocalTest) {
            apiBase = "https://api.github.com";
            repo = REPO;
        }
        try {
            prefs = UpdatePreferences.load(new File(new File(gameDir, "config"), "tempest-client-updater.json"));
            if (!prefs.file().isFile()) {
                boolean prerelease = false;
                try {
                    prerelease = SemVer.parse(installedVersion).isPrerelease();
                } catch (RuntimeException ignored) {
                }
                prefs.channel = prerelease ? UpdateChannel.BETA : UpdateChannel.STABLE;
                prefs.save();
            }
        } catch (Throwable t) {
            prefs = new UpdatePreferences(new File(new File(gameDir, "config"), "tempest-client-updater.json"));
        }
        staged = UpdateDownloader.Staged.read(gameDir);
        if (staged != null) {
            state = State.STAGED;
            message = "Version " + staged.clientVersion + " is staged and verified.";
        }
        if (prefs.cachedManifest != null && !prefs.cachedManifest.isEmpty() && staged == null) {
            try {
                UpdateManifest cached = UpdateManifest.parse(prefs.cachedManifest);
                if (cached.validate(allowLocalTest) == null) {
                    manifest = cached;
                }
            } catch (RuntimeException ignored) {
            }
        }
        initialised = true;
    }

    public boolean isReady() {
        return initialised;
    }

    public State state() {
        return state;
    }

    public String message() {
        return message;
    }

    public UpdateManifest manifest() {
        return manifest;
    }

    public UpdateDownloader.Staged staged() {
        return staged;
    }

    public String installedVersion() {
        return installedVersion;
    }

    public UpdateChannel channel() {
        init();
        return prefs.channel;
    }

    public int channelIndex() {
        return channel() == UpdateChannel.STABLE ? 0 : 1;
    }

    public void setChannelIndex(int index) {
        setChannel(index == 0 ? UpdateChannel.STABLE : UpdateChannel.BETA);
    }

    public void setChannel(UpdateChannel next) {
        init();
        if (next == null || next == prefs.channel) {
            return;
        }
        prefs.channel = next;
        // Clear cached release metadata so the next check reads the new channel.
        prefs.releasesEtag = "";
        prefs.manifestEtag = "";
        prefs.cachedManifest = "";
        prefs.cachedReleaseTag = "";
        prefs.save();
        message = "Channel changed to " + next.label + ". Check for updates to see the newest version.";
        if (state == State.UPDATE_AVAILABLE || state == State.UP_TO_DATE || state == State.INCOMPATIBLE) {
            state = State.IDLE;
        }
        if (!busy) {
            checkNow(true);
        }
    }

    public boolean updateAvailable() {
        return state == State.UPDATE_AVAILABLE && manifest != null;
    }

    /** True when the menu should show an update badge (reminders hide it for 24 hours). */
    public boolean badgeVisible() {
        if (!updateAvailable() || prefs == null) {
            return false;
        }
        if (manifest.clientVersion.equals(prefs.remindedVersion) && System.currentTimeMillis() < prefs.remindedUntil) {
            return false;
        }
        return true;
    }

    /** Called every client tick. Automatic checks only happen at the title screen. */
    public void tick(MinecraftClient client) {
        init();
        if (client == null) {
            return;
        }
        if (!(client.currentScreen instanceof TitleScreen)) {
            return;
        }
        long now = System.currentTimeMillis();
        if (!titleChecked) {
            titleChecked = true;
            checkNow(false);
        } else if (now - prefs.lastCheckAt > CHECK_INTERVAL_MS) {
            checkNow(false);
        }
    }

    public void checkNow(boolean manual) {
        init();
        if (busy) {
            return;
        }
        if (state == State.DOWNLOADING) {
            if (manual) {
                message = "An update download is running. Cancel it before checking again.";
            }
            return;
        }
        busy = true;
        state = State.CHECKING;
        message = "Checking for updates...";
        final String channelAtStart = prefs.channel.key;
        executor.submit(() -> {
            try {
                UpdateHttp http = new UpdateHttp(allowLocalTest);
                UpdateChecker checker = new UpdateChecker(http, apiBase, repo, allowLocalTest);
                UpdateChecker.Result result = checker.check(prefs, installedVersion, mcVersion, loaderVersion, javaMajor,
                        System.currentTimeMillis());
                if (!channelAtStart.equals(prefs.channel.key)) {
                    return;
                }
                manifest = result.manifest;
                message = result.message;
                switch (result.status) {
                    case UPDATE_AVAILABLE -> state = State.UPDATE_AVAILABLE;
                    case UP_TO_DATE -> state = State.UP_TO_DATE;
                    case INCOMPATIBLE -> state = State.INCOMPATIBLE;
                    default -> state = State.ERROR;
                }
                LoggerFactory.getLogger("Tempest-Update").info("Update check: {} ({})", result.status, result.message);
            } catch (Throwable t) {
                state = State.ERROR;
                message = "Update check failed: " + shortError(t);
                LoggerFactory.getLogger("Tempest-Update").warn("Update check failed", t);
            } finally {
                busy = false;
            }
        });
    }

    public void download() {
        init();
        if (busy) {
            return;
        }
        if (manifest == null) {
            state = State.ERROR;
            message = "Check for updates before downloading.";
            return;
        }
        if (state == State.INCOMPATIBLE) {
            message = "This update is not compatible with this game.";
            return;
        }
        String invalid = manifest.validate(allowLocalTest);
        if (invalid != null) {
            state = State.ERROR;
            message = invalid;
            return;
        }
        busy = true;
        cancel.set(false);
        progressDone = 0;
        progressTotal = manifest.fileSize;
        state = State.DOWNLOADING;
        message = "Downloading Tempest Client " + manifest.clientVersion + "...";
        final UpdateManifest target = manifest;
        executor.submit(() -> {
            try {
                UpdateHttp http = new UpdateHttp(allowLocalTest);
                UpdateDownloader.Staged result = UpdateDownloader.download(gameDir, target, http,
                        (done, total) -> {
                            progressDone = done;
                            if (total > 0) {
                                progressTotal = total;
                            }
                        }, cancel::get);
                staged = result;
                progressDone = -1;
                progressTotal = -1;
                state = State.STAGED;
                message = "Version " + result.clientVersion + " is verified and staged. " + installHint();
                LoggerFactory.getLogger("Tempest-Update").info("Staged update {}", result.clientVersion);
            } catch (UpdateDownloader.CancelledException e) {
                progressDone = -1;
                progressTotal = -1;
                state = State.UPDATE_AVAILABLE;
                message = "Download cancelled.";
            } catch (Throwable t) {
                progressDone = -1;
                progressTotal = -1;
                state = State.ERROR;
                message = "Download failed: " + shortError(t);
                LoggerFactory.getLogger("Tempest-Update").warn("Update download failed", t);
            } finally {
                busy = false;
            }
        });
    }

    public void cancel() {
        init();
        if (state == State.DOWNLOADING) {
            cancel.set(true);
            message = "Cancelling download...";
        } else if (state == State.CHECKING) {
            message = "The check will finish in a moment.";
        }
    }

    public void remindLater() {
        init();
        if (manifest == null) {
            return;
        }
        prefs.remindedVersion = manifest.clientVersion;
        prefs.remindedUntil = System.currentTimeMillis() + CHECK_INTERVAL_MS;
        prefs.save();
        message = "Reminder set. The badge stays hidden for 24 hours.";
    }

    private String installHint() {
        if (isAndroid()) {
            return "Tempest Launcher installs it after Minecraft closes. Other launchers: use Install to export the verified file.";
        }
        return "Press Install to apply it when Minecraft closes.";
    }

    public void installUpdate() {
        init();
        if (staged == null) {
            staged = UpdateDownloader.Staged.read(gameDir);
        }
        if (staged == null) {
            message = "There is no staged update to install.";
            return;
        }
        String error = staged.verify(gameDir, manifest);
        if (error != null) {
            state = State.ERROR;
            message = error;
            return;
        }
        if (isAndroid()) {
            UpdateInstaller.Result exported = UpdateInstaller.exportForManualInstall(gameDir, staged);
            message = exported.message;
            if (!exported.ok) {
                state = State.ERROR;
            }
            return;
        }
        installOnExit = true;
        message = "Version " + staged.clientVersion + " will be installed when Minecraft closes. The old JAR is backed up.";
    }

    public void onStopping() {
        if (!installOnExit || staged == null) {
            return;
        }
        installOnExit = false;
        UpdateInstaller.Result result = UpdateInstaller.install(gameDir, staged);
        LoggerFactory.getLogger("Tempest-Update").info("Install on exit: {} {}", result.ok, result.message);
        if (result.ok) {
            staged = null;
            state = State.UP_TO_DATE;
            message = result.message;
        } else {
            state = State.ERROR;
            message = result.message;
        }
    }

    public void viewStaged() {
        init();
        if (staged == null) {
            staged = UpdateDownloader.Staged.read(gameDir);
        }
        if (staged == null) {
            message = "There is no staged update. Download an update first.";
            return;
        }
        File folder = UpdateDownloader.stagingDir(gameDir);
        try {
            Util.getOperatingSystem().open(folder);
        } catch (Throwable ignored) {
        }
        message = "Staged file: " + staged.jarFile(gameDir).getAbsolutePath();
    }

    public void openReleaseNotes() {
        init();
        String url = manifest != null ? manifest.releaseNotesUrl : staged != null ? staged.releaseNotesUrl : "";
        if (url == null || url.isEmpty()) {
            message = "No release notes link is available yet.";
            return;
        }
        try {
            Util.getOperatingSystem().open(url);
            message = "Release notes: " + url;
        } catch (Throwable t) {
            message = "Release notes: " + url;
        }
    }

    public List<String> statusLines() {
        init();
        List<String> lines = new ArrayList<>();
        lines.add("Installed: " + installedVersion);
        String latest = manifest != null ? manifest.clientVersion : (state == State.IDLE ? "Not checked" : "Unknown");
        lines.add("Latest: " + latest);
        lines.add("Channel: " + prefs.channel.label);
        lines.add("Minecraft: " + mcVersion + (manifest != null ? " (needs " + manifest.minecraftCompatibility + ")" : ""));
        lines.add("Fabric Loader: " + loaderVersion + (manifest != null ? " (needs " + manifest.loaderRequirement + ")" : ""));
        lines.add("Java: " + javaMajor + (manifest != null ? " (needs " + manifest.javaRequirement + ")" : ""));
        String status = message;
        if (state == State.DOWNLOADING && progressTotal > 0 && progressDone >= 0) {
            int pct = (int) Math.min(100, progressDone * 100 / progressTotal);
            status = "Downloading " + pct + "% (" + (progressDone / 1024) + " / " + (progressTotal / 1024) + " KB)";
        }
        lines.add("Status: " + status);
        if (staged != null) {
            lines.add("Staged: " + staged.clientVersion + " (" + staged.fileName + ")");
        }
        return lines;
    }

    public static boolean isAndroid() {
        String version = System.getProperty("os.version", "").toLowerCase(Locale.ROOT);
        String vendor = System.getProperty("java.vendor", "").toLowerCase(Locale.ROOT);
        String pojav = System.getProperty("pojav.launcher", "");
        return version.contains("android") || vendor.contains("android") || (pojav != null && !pojav.isEmpty());
    }

    private static String shortError(Throwable t) {
        String text = t.getMessage();
        if (text == null || text.trim().isEmpty()) {
            text = t.getClass().getSimpleName();
        }
        return text.length() > 160 ? text.substring(0, 160) + "..." : text;
    }

    public ExecutorService executor() {
        return executor;
    }
}
