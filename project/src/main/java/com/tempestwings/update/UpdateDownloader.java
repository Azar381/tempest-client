package com.tempestwings.update;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Downloads a manifest JAR to a temporary file, checks its size, SHA-256 and
 * Fabric metadata, and moves it to the staging folder. The active mod file in
 * mods/ is never touched.
 */
public final class UpdateDownloader {
    public static final class CancelledException extends IOException {
        CancelledException() {
            super("Download cancelled.");
        }
    }

    public static final class Staged {
        public String clientVersion = "";
        public String channel = "";
        public String sha256 = "";
        public String fileName = "";
        public String releaseNotesUrl = "";
        public long stagedAt;

        public File jarFile(File gameDir) {
            return new File(stagingDir(gameDir), fileName);
        }

        public boolean write(File gameDir) {
            File dir = stagingDir(gameDir);
            if (dir == null) {
                return false;
            }
            // staged.json lives next to the jar.
            File dirParent = dir.getParentFile();
            if (dirParent != null) {
                dir = dirParent;
            }
            File file = new File(dir, STAGED_NAME);
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("schema_version", 1);
            map.put("client_version", clientVersion);
            map.put("channel", channel);
            map.put("sha256", sha256);
            map.put("file_name", fileName);
            map.put("release_notes_url", releaseNotesUrl == null ? "" : releaseNotesUrl);
            map.put("staged_at", stagedAt);
            try {
                File parent = file.getParentFile();
                if (parent != null && !parent.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    parent.mkdirs();
                }
                File temp = new File(file.getAbsolutePath() + ".tmp");
                FileOutputStream out = new FileOutputStream(temp);
                try {
                    out.write(UpdateJson.write(map).getBytes(StandardCharsets.UTF_8));
                    out.flush();
                } finally {
                    out.close();
                }
                if (file.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    file.delete();
                }
                if (!temp.renameTo(file)) {
                    //noinspection ResultOfMethodCallIgnored
                    temp.delete();
                    return false;
                }
                return true;
            } catch (IOException e) {
                return false;
            }
        }

        public static Staged read(File gameDir) {
            File dir = updateDir(gameDir);
            File file = new File(dir, STAGED_NAME);
            if (!file.isFile()) {
                return null;
            }
            try {
                Map<String, Object> map = UpdateJson.parseObject(readText(file));
                Staged staged = new Staged();
                staged.clientVersion = UpdateJson.str(map, "client_version", "");
                staged.channel = UpdateJson.str(map, "channel", "");
                staged.sha256 = UpdateJson.str(map, "sha256", "");
                staged.fileName = UpdateJson.str(map, "file_name", "");
                staged.releaseNotesUrl = UpdateJson.str(map, "release_notes_url", "");
                staged.stagedAt = UpdateJson.num(map, "staged_at", 0);
                if (staged.clientVersion.isEmpty() || staged.fileName.isEmpty() || !SemVer.isValid(staged.clientVersion)
                        || staged.fileName.contains("/") || staged.fileName.contains("\\")
                        || staged.fileName.contains("..")) {
                    return null;
                }
                return staged;
            } catch (Exception e) {
                return null;
            }
        }

        /** Verifies the staged file is still intact and matches this manifest. */
        public String verify(File gameDir, UpdateManifest manifest) {
            File jar = jarFile(gameDir);
            if (!jar.isFile()) {
                return "The staged update file is missing.";
            }
            try {
                String actual = UpdateManifest.sha256(jar);
                if (!actual.equalsIgnoreCase(sha256)) {
                    return "The staged update file changed after download (SHA-256 mismatch).";
                }
                if (manifest != null && !manifest.clientVersion.equals(clientVersion)) {
                    return "The staged update version does not match the manifest.";
                }
            } catch (IOException e) {
                return "The staged update file could not be read: " + e.getMessage();
            }
            return UpdateManifest.validateJar(jar, clientVersion);
        }
    }

    public static final String STAGED_NAME = "staged.json";

    private UpdateDownloader() {
    }

    /** Folder that holds the staged jar and staged.json. */
    public static File updateDir(File gameDir) {
        return new File(gameDir, "tempest-update");
    }

    public static File stagingDir(File gameDir) {
        return new File(updateDir(gameDir), "staged");
    }

    public static File tmpDir(File gameDir) {
        return new File(updateDir(gameDir), "tmp");
    }

    /**
     * Downloads, verifies and stages an update.
     *
     * @return the staged update, or null when cancelled
     */
    public static Staged download(File gameDir, UpdateManifest manifest, UpdateHttp http,
                                  UpdateHttp.Progress progress, UpdateHttp.Cancel cancel) throws IOException {
        String invalid = manifest.validate(http.allowsLocalHttp());
        if (invalid != null) {
            throw new IOException(invalid);
        }
        long free = gameDir.getUsableSpace();
        long needed = manifest.fileSize * 2L + 16L * 1024L * 1024L;
        if (free > 0 && free < needed) {
            throw new IOException("Not enough free storage for the update. Needed about "
                    + ((needed + 1024 * 1024 - 1) / (1024 * 1024)) + " MB.");
        }
        File tmp = tmpDir(gameDir);
        if (!tmp.exists() && !tmp.mkdirs() && !tmp.exists()) {
            throw new IOException("Could not create the update folder.");
        }
        File part = new File(tmp, manifest.fileName + ".part");
        if (part.exists()) {
            //noinspection ResultOfMethodCallIgnored
            part.delete();
        }
        boolean complete = http.download(manifest.downloadUrl, part, progress, cancel, 3);
        if (!complete) {
            //noinspection ResultOfMethodCallIgnored
            part.delete();
            throw new CancelledException();
        }
        if (part.length() != manifest.fileSize) {
            //noinspection ResultOfMethodCallIgnored
            part.delete();
            throw new IOException("Downloaded file size does not match the manifest.");
        }
        String sha = UpdateManifest.sha256(part);
        if (!sha.equalsIgnoreCase(manifest.sha256)) {
            //noinspection ResultOfMethodCallIgnored
            part.delete();
            throw new IOException("Downloaded file failed SHA-256 verification.");
        }
        String jarError = UpdateManifest.validateJar(part, manifest.clientVersion);
        if (jarError != null) {
            //noinspection ResultOfMethodCallIgnored
            part.delete();
            throw new IOException(jarError);
        }
        File stagedDir = stagingDir(gameDir);
        if (!stagedDir.exists() && !stagedDir.mkdirs() && !stagedDir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            part.delete();
            throw new IOException("Could not create the staging folder.");
        }
        File dest = new File(stagedDir, manifest.fileName);
        if (dest.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dest.delete();
        }
        if (!part.renameTo(dest)) {
            copy(part, dest);
            //noinspection ResultOfMethodCallIgnored
            part.delete();
        }
        Staged staged = new Staged();
        staged.clientVersion = manifest.clientVersion;
        staged.channel = manifest.channel;
        staged.sha256 = manifest.sha256;
        staged.fileName = manifest.fileName;
        staged.releaseNotesUrl = manifest.releaseNotesUrl;
        staged.stagedAt = System.currentTimeMillis();
        // staged.json goes next to the jar: tempest-update/staged.json.
        if (!staged.write(gameDir)) {
            //noinspection ResultOfMethodCallIgnored
            dest.delete();
            throw new IOException("Could not write the staging record.");
        }
        return staged;
    }

    public static String readText(File file) throws IOException {
        InputStream in = new FileInputStream(file);
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            in.close();
        }
    }

    public static void copy(File from, File to) throws IOException {
        File parent = to.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.exists()) {
            throw new IOException("Could not create folder " + parent);
        }
        FileInputStream in = new FileInputStream(from);
        try {
            FileOutputStream out = new FileOutputStream(to);
            try {
                byte[] buffer = new byte[65536];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                out.flush();
            } finally {
                out.close();
            }
        } finally {
            in.close();
        }
    }
}
