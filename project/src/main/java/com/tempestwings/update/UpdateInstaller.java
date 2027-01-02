package com.tempestwings.update;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Safe file operations for installing and rolling back a staged update.
 * Nothing is replaced while a JAR is in use: the client only installs on
 * shutdown (desktop, when the OS allows replacing the file) or exports the
 * verified JAR for another launcher, and Tempest Launcher installs after the
 * game process has closed.
 */
public final class UpdateInstaller {
    public static final class Result {
        public final boolean ok;
        public final String message;
        public final File path;

        Result(boolean ok, String message, File path) {
            this.ok = ok;
            this.message = message;
            this.path = path;
        }
    }

    public static final String INSTALLED_NAME = "installed.json";

    private UpdateInstaller() {
    }

    public static File exportDir(File gameDir) {
        return new File(UpdateDownloader.updateDir(gameDir), "export");
    }

    public static File backupsDir(File gameDir) {
        return new File(new File(gameDir, "mods"), ".tempest-backups");
    }

    /** Copies a verified staged JAR to an export folder for manual import. */
    public static Result exportForManualInstall(File gameDir, UpdateDownloader.Staged staged) {
        if (staged == null) {
            return new Result(false, "There is no staged update.", null);
        }
        String error = staged.verify(gameDir, null);
        if (error != null) {
            return new Result(false, error, null);
        }
        try {
            File dir = exportDir(gameDir);
            if (!dir.exists() && !dir.mkdirs() && !dir.exists()) {
                return new Result(false, "Could not create the export folder.", null);
            }
            File dest = new File(dir, staged.fileName);
            UpdateDownloader.copy(staged.jarFile(gameDir), dest);
            return new Result(true, "Verified update exported to " + dest.getAbsolutePath()
                    + ". Import this file in your launcher's mods folder, replacing the old Tempest Client JAR.", dest);
        } catch (IOException e) {
            return new Result(false, "Could not export the update: " + e.getMessage(), null);
        }
    }

    /**
     * Installs a staged update into mods/ and keeps the previous JARs in
     * mods/.tempest-backups. Call only when Minecraft has released the mod file
     * (on shutdown or from a launcher after the game closed).
     */
    public static Result install(File gameDir, UpdateDownloader.Staged staged) {
        if (staged == null) {
            return new Result(false, "There is no staged update.", null);
        }
        String error = staged.verify(gameDir, null);
        if (error != null) {
            return new Result(false, error, null);
        }
        File modsDir = new File(gameDir, "mods");
        if (!modsDir.exists() && !modsDir.mkdirs() && !modsDir.exists()) {
            return new Result(false, "Could not create the mods folder.", null);
        }
        File target = new File(modsDir, staged.fileName);
        try {
            String modsPath = modsDir.getCanonicalPath() + File.separator;
            if (!target.getCanonicalPath().startsWith(modsPath)) {
                return new Result(false, "The update path is not inside the mods folder.", null);
            }
        } catch (IOException e) {
            return new Result(false, "Could not resolve the mods folder.", null);
        }
        List<File> replaced = activeClientJars(modsDir);
        if (!replaced.contains(target) && target.exists()) {
            replaced.add(target);
        }
        File backupDir = backupsDir(gameDir);
        if (!backupDir.exists() && !backupDir.mkdirs() && !backupDir.exists()) {
            return new Result(false, "Could not create the backup folder.", null);
        }
        long stamp = System.currentTimeMillis();
        List<Map<String, Object>> backups = new ArrayList<>();
        List<File> movedToBackup = new ArrayList<>();
        File temp = new File(modsDir, staged.fileName + ".tempest-new");
        try {
            UpdateDownloader.copy(staged.jarFile(gameDir), temp);
            for (File old : replaced) {
                File backup = new File(backupDir, old.getName() + "." + stamp + ".bak");
                if (old.exists()) {
                    if (!old.renameTo(backup)) {
                        throw new IOException("Could not move the old JAR to the backup folder.");
                    }
                    movedToBackup.add(old);
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("name", old.getName());
                    entry.put("backup", backup.getName());
                    backups.add(entry);
                }
            }
            if (target.exists()) {
                // The target exists but could not be moved (for example a locked file).
                throw new IOException("The old Tempest Client JAR is in use. Close Minecraft and try again.");
            }
            if (!temp.renameTo(target)) {
                throw new IOException("Could not place the new JAR in the mods folder.");
            }
            writeInstalled(gameDir, staged, backups);
            File stagedJar = staged.jarFile(gameDir);
            if (stagedJar.exists() && !stagedJar.equals(target)) {
                //noinspection ResultOfMethodCallIgnored
                stagedJar.delete();
            }
            File record = new File(UpdateDownloader.updateDir(gameDir), UpdateDownloader.STAGED_NAME);
            if (record.exists()) {
                //noinspection ResultOfMethodCallIgnored
                record.delete();
            }
            return new Result(true, "Installed Tempest Client " + staged.clientVersion
                    + ". The previous file is kept in mods/.tempest-backups.", target);
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            for (int i = 0; i < movedToBackup.size() && i < backups.size(); i++) {
                File old = movedToBackup.get(i);
                File backup = new File(backupDir, String.valueOf(backups.get(i).get("backup")));
                if (backup.exists() && !old.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    backup.renameTo(old);
                }
            }
            return new Result(false, e.getMessage() == null ? "Could not install the update." : e.getMessage(), null);
        }
    }

    /** Restores the JARs saved by the last {@link #install}. */
    public static Result rollback(File gameDir) {
        File record = new File(UpdateDownloader.updateDir(gameDir), INSTALLED_NAME);
        if (!record.isFile()) {
            return new Result(false, "There is no installed Tempest Client update to roll back.", null);
        }
        File modsDir = new File(gameDir, "mods");
        File backupDir = backupsDir(gameDir);
        try {
            Map<String, Object> map = UpdateJson.parseObject(UpdateDownloader.readText(record));
            String currentName = UpdateJson.str(map, "file_name", "");
            if (!currentName.isEmpty() && !currentName.contains("/") && !currentName.contains("\\")) {
                File current = new File(modsDir, currentName);
                if (current.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    current.delete();
                }
            }
            List<Object> backups = UpdateJson.arr(map.get("backups"));
            int restored = 0;
            if (backups != null) {
                for (Object item : backups) {
                    Map<String, Object> entry = UpdateJson.obj(item);
                    String name = UpdateJson.str(entry, "name", "");
                    String backupName = UpdateJson.str(entry, "backup", "");
                    if (name.isEmpty() || backupName.isEmpty() || name.contains("/") || name.contains("\\")
                            || backupName.contains("/") || backupName.contains("\\") || backupName.contains("..")) {
                        continue;
                    }
                    File backup = new File(backupDir, backupName);
                    File target = new File(modsDir, name);
                    if (backup.isFile()) {
                        if (target.exists()) {
                            //noinspection ResultOfMethodCallIgnored
                            target.delete();
                        }
                        if (backup.renameTo(target)) {
                            restored++;
                        }
                    }
                }
            }
            //noinspection ResultOfMethodCallIgnored
            record.delete();
            return new Result(restored > 0, restored > 0
                    ? "Restored " + restored + " previous Tempest Client file(s). Restart Minecraft to use them."
                    : "The backup files were not found.", modsDir);
        } catch (Exception e) {
            return new Result(false, "Could not roll back the update: " + e.getMessage(), null);
        }
    }

    private static void writeInstalled(File gameDir, UpdateDownloader.Staged staged,
                                       List<Map<String, Object>> backups) throws IOException {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("schema_version", 1);
        map.put("version", staged.clientVersion);
        map.put("channel", staged.channel);
        map.put("file_name", staged.fileName);
        map.put("installed_at", System.currentTimeMillis());
        map.put("backups", backups);
        File dir = UpdateDownloader.updateDir(gameDir);
        if (!dir.exists() && !dir.mkdirs() && !dir.exists()) {
            throw new IOException("Could not create the update folder.");
        }
        File file = new File(dir, INSTALLED_NAME);
        FileOutputStream out = new FileOutputStream(file);
        try {
            out.write(UpdateJson.write(map).getBytes(StandardCharsets.UTF_8));
            out.flush();
        } finally {
            out.close();
        }
    }

    /** All active Tempest Client JARs in a mods folder. */
    public static List<File> activeClientJars(File modsDir) {
        List<File> out = new ArrayList<>();
        File[] files = modsDir.listFiles();
        if (files == null) {
            return out;
        }
        for (File file : files) {
            if (!file.isFile()) {
                continue;
            }
            String name = file.getName();
            if (name.startsWith("tempest-client-") && name.endsWith(".jar") && !name.endsWith("-sources.jar")) {
                out.add(file);
            }
        }
        return out;
    }
}
