package com.tempestwings.update;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** Persistent updater settings and cached metadata in config/. */
public final class UpdatePreferences {
    public UpdateChannel channel = UpdateChannel.BETA;
    public long lastCheckAt;
    public String releasesEtag = "";
    public String manifestEtag = "";
    public String cachedManifest = "";
    public String cachedReleaseTag = "";
    public String remindedVersion = "";
    public long remindedUntil;

    private final File file;

    public UpdatePreferences(File file) {
        this.file = file;
    }

    public File file() {
        return file;
    }

    public static UpdatePreferences load(File file) {
        UpdatePreferences prefs = new UpdatePreferences(file);
        if (file == null || !file.isFile()) {
            return prefs;
        }
        try {
            String text = read(file);
            Map<String, Object> map = UpdateJson.parseObject(text);
            prefs.channel = UpdateChannel.parse(UpdateJson.str(map, "channel", "beta"));
            prefs.lastCheckAt = UpdateJson.num(map, "last_check_at", 0);
            prefs.releasesEtag = UpdateJson.str(map, "releases_etag", "");
            prefs.manifestEtag = UpdateJson.str(map, "manifest_etag", "");
            prefs.cachedManifest = UpdateJson.str(map, "cached_manifest", "");
            prefs.cachedReleaseTag = UpdateJson.str(map, "cached_release_tag", "");
            prefs.remindedVersion = UpdateJson.str(map, "reminded_version", "");
            prefs.remindedUntil = UpdateJson.num(map, "reminded_until", 0);
        } catch (Exception ignored) {
            // A damaged settings file falls back to safe defaults.
        }
        return prefs;
    }

    public synchronized void save() {
        if (file == null) {
            return;
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("schema_version", 1);
        map.put("channel", channel.key);
        map.put("last_check_at", lastCheckAt);
        map.put("releases_etag", releasesEtag == null ? "" : releasesEtag);
        map.put("manifest_etag", manifestEtag == null ? "" : manifestEtag);
        map.put("cached_manifest", cachedManifest == null ? "" : cachedManifest);
        map.put("cached_release_tag", cachedReleaseTag == null ? "" : cachedReleaseTag);
        map.put("reminded_version", remindedVersion == null ? "" : remindedVersion);
        map.put("reminded_until", remindedUntil);
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.exists()) {
                return;
            }
            File temp = new File(file.getAbsolutePath() + ".tmp");
            FileOutputStream out = new FileOutputStream(temp);
            try {
                out.write(UpdateJson.write(map).getBytes(StandardCharsets.UTF_8));
                out.flush();
            } finally {
                out.close();
            }
            if (file.exists() && !file.delete()) {
                // Keep the temp file and try a direct write.
            }
            if (!temp.renameTo(file)) {
                FileOutputStream direct = new FileOutputStream(file);
                try {
                    direct.write(UpdateJson.write(map).getBytes(StandardCharsets.UTF_8));
                    direct.flush();
                } finally {
                    direct.close();
                }
                //noinspection ResultOfMethodCallIgnored
                temp.delete();
            }
        } catch (IOException ignored) {
        }
    }

    private static String read(File file) throws IOException {
        FileInputStream in = new FileInputStream(file);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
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
}
