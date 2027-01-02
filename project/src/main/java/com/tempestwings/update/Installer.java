package com.tempestwings.update;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.TimeUnit;

import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;

/**
 * Puts a staged JAR in place of the installed one. JDK classes only: after the game closes this runs as its own Java
 * process, with nothing of Minecraft or Fabric on the classpath.
 */
public final class Installer {
    public static final String PENDING = "pending.properties";
    public static final String RESULT = "result.properties";
    public static final String PREVIOUS = "backup/previous.jar";

    private Installer() {
    }

    /** How a pending update gets installed on this machine. */
    public interface InstallAdapter {
        /** What the player is told. */
        String explain(Path staged, Path target);

        /** True when {@link #onExit} installs by itself. */
        default boolean automatic() {
            return false;
        }

        /** Called as the game closes with an update armed. */
        default void onExit(Path updates, Path installed) throws IOException {
        }
    }

    public static InstallAdapter adapter(boolean tempestLauncher, boolean android, Path installed) {
        if (installed == null) {
            return (staged, target) -> "The installed JAR could not be identified. Close Minecraft, then replace the "
                    + "Tempest JAR with " + staged;
        }
        if (tempestLauncher) {
            // the launcher reads pending.properties after the game exits
            return (staged, target) -> "Tempest Launcher installs it after you close Minecraft.";
        }
        if (android || !Files.isWritable(installed) || !Files.isWritable(installed.toAbsolutePath().getParent())) {
            return (staged, target) -> "Close Minecraft. In your launcher, remove " + target.getFileName()
                    + " and add " + staged;
        }
        return new InstallAdapter() {
            @Override
            public String explain(Path staged, Path target) {
                return "Installs into " + target + " after you close Minecraft. The old JAR is kept as a backup.";
            }

            @Override
            public boolean automatic() {
                return true;
            }

            @Override
            public void onExit(Path updates, Path installed) throws IOException {
                // run from a copy of the installed (already trusted) JAR, so the file being replaced is not in use
                Path helper = updates.resolve("helper.jar");
                Files.copy(installed, helper, REPLACE_EXISTING);
                List<String> cmd = new ArrayList<>();
                cmd.add(ProcessHandle.current().info().command()
                        .orElse(Path.of(System.getProperty("java.home"), "bin", "java").toString()));
                cmd.add("-cp");
                cmd.add(helper.toString());
                cmd.add(Installer.class.getName());
                cmd.add(Long.toString(ProcessHandle.current().pid()));
                cmd.add(updates.toAbsolutePath().toString());
                new ProcessBuilder(cmd).redirectErrorStream(true)
                        .redirectOutput(updates.resolve("helper.log").toFile()).start();
            }
        };
    }

    public static String sha256(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            in.transferTo(new java.security.DigestOutputStream(OutputStream.nullOutputStream(), md));
            return java.util.HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static Properties read(Path file) throws IOException {
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            p.load(in);
        }
        return p;
    }

    public static void write(Path file, Properties p) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try (OutputStream out = Files.newOutputStream(tmp)) {
            p.store(out, null);
        }
        Files.move(tmp, file, REPLACE_EXISTING);
    }

    /**
     * Replaces {@code target} with {@code staged}, keeping the file name so there is never a moment with two Tempest
     * JARs or none. The old file is copied to the backup first and put back if the replacement fails.
     */
    public static void apply(Path target, Path staged, String sha, Path backup) throws IOException {
        if (!Files.isRegularFile(target)) {
            throw new IOException("Installed JAR is gone: " + target);
        }
        if (!sha256(staged).equalsIgnoreCase(sha)) {
            throw new IOException("Staged file no longer matches its checksum");
        }
        // not named .jar, so Fabric never loads a half-written copy
        Path part = target.resolveSibling(target.getFileName() + ".new");
        try {
            Files.copy(staged, part, REPLACE_EXISTING);
            if (!sha256(part).equalsIgnoreCase(sha)) {
                throw new IOException("Copy was damaged");
            }
            Files.createDirectories(backup.getParent());
            Path tmp = backup.resolveSibling("previous.tmp");
            Files.copy(target, tmp, REPLACE_EXISTING);
            Files.move(tmp, backup, REPLACE_EXISTING);
            try {
                Files.move(part, target, ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                try {
                    Files.move(part, target, REPLACE_EXISTING);
                } catch (IOException failed) {
                    Files.copy(backup, target, REPLACE_EXISTING);
                    throw failed;
                }
            }
        } finally {
            Files.deleteIfExists(part);
        }
    }

    /** Applies the pending update in {@code updates} and records how it went. */
    public static boolean applyPending(Path updates, int attempts) throws IOException {
        Properties result = new Properties();
        boolean ok = false;
        try {
            Properties p = read(updates.resolve(PENDING));
            Path staged = Path.of(p.getProperty("staged_jar"));
            for (int i = 1; !ok; i++) {
                try {
                    apply(Path.of(p.getProperty("installed_jar")), staged, p.getProperty("sha256"),
                            updates.resolve(PREVIOUS));
                    ok = true;
                } catch (IOException e) {
                    if (i >= attempts) {
                        throw e;
                    }
                    Thread.sleep(1000); // Windows can hold the old file for a moment after the game exits
                }
            }
            result.setProperty("version", p.getProperty("target_version", "?"));
            Files.deleteIfExists(staged);
            Files.delete(updates.resolve(PENDING));
        } catch (IOException | RuntimeException e) {
            result.setProperty("error", String.valueOf(e.getMessage()));
        } catch (InterruptedException e) {
            result.setProperty("error", "interrupted");
        }
        write(updates.resolve(RESULT), result);
        return ok;
    }

    public static void main(String[] args) throws Exception {
        var game = ProcessHandle.of(Long.parseLong(args[0]));
        if (game.isPresent()) {
            game.get().onExit().get(10, TimeUnit.MINUTES); // never touch the JAR while the game is still running
        }
        System.exit(applyPending(Path.of(args[1]), 10) ? 0 : 1);
    }
}
