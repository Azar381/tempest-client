package com.tempestwings.update;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** What a release claims, and whether to believe it: versions, signed manifest, compatibility, JAR contents. */
public final class Release {
    public static final String MOD_ID = "tempestwings";
    private static final Pattern VERSION = Pattern.compile(
            "(\\d{1,9})\\.(\\d{1,9})\\.(\\d{1,9})(?:-([0-9A-Za-z.-]+))?(?:\\+[0-9A-Za-z.-]+)?");
    private static final Pattern JAR_NAME = Pattern.compile("tempest-client-[0-9A-Za-z.+-]+\\.jar");

    private Release() {
    }

    public static boolean isVersion(String v) {
        return v != null && VERSION.matcher(v).matches();
    }

    public static boolean isPrerelease(String v) {
        return parts(v).group(4) != null;
    }

    private static Matcher parts(String v) {
        Matcher m = VERSION.matcher(v);
        if (!m.matches()) {
            throw new IllegalArgumentException("Not a version: " + v);
        }
        return m;
    }

    /** Semantic version order: 1.10.0 &gt; 1.9.0 &gt; 1.9.0-rc.1 &gt; 1.9.0-beta.2 &gt; 1.9.0-beta. */
    public static int compare(String a, String b) {
        Matcher x = parts(a);
        Matcher y = parts(b);
        for (int i = 1; i <= 3; i++) {
            int c = Integer.compare(Integer.parseInt(x.group(i)), Integer.parseInt(y.group(i)));
            if (c != 0) {
                return c;
            }
        }
        String p = x.group(4);
        String q = y.group(4);
        if (p == null || q == null) {
            return p == null ? q == null ? 0 : 1 : -1;
        }
        String[] s = p.split("\\.");
        String[] t = q.split("\\.");
        for (int i = 0; i < Math.min(s.length, t.length); i++) {
            boolean m = s[i].matches("\\d+");
            boolean n = t[i].matches("\\d+");
            int c = m && n ? new java.math.BigInteger(s[i]).compareTo(new java.math.BigInteger(t[i]))
                    : m != n ? (m ? -1 : 1) : s[i].compareTo(t[i]);
            if (c != 0) {
                return Integer.signum(c);
            }
        }
        return Integer.compare(s.length, t.length);
    }

    /** Ed25519 over the manifest's exact bytes. Anything unreadable counts as not signed. */
    public static boolean verify(byte[] data, byte[] signatureBase64, String publicKeyBase64) {
        try {
            var key = KeyFactory.getInstance("Ed25519").generatePublic(
                    new X509EncodedKeySpec(Base64.getDecoder().decode(publicKeyBase64.trim())));
            Signature s = Signature.getInstance("Ed25519");
            s.initVerify(key);
            s.update(data);
            return s.verify(Base64.getDecoder()
                    .decode(new String(signatureBase64, StandardCharsets.US_ASCII).trim()));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    public record Manifest(String version, String channel, List<String> minecraft, String minLoader, int minJava,
                           List<String> requiredMods, String fileName, String downloadUrl, String sha256, long size,
                           String notesUrl, String publishedAt) {
        /** @throws IOException for anything missing, mistyped or out of bounds */
        public static Manifest parse(byte[] json) throws IOException {
            try {
                JsonObject o = JsonParser.parseString(new String(json, StandardCharsets.UTF_8)).getAsJsonObject();
                if (o.get("schema_version").getAsInt() != 1) {
                    throw new IOException("Unknown manifest schema: this build is too old to read it");
                }
                if (!MOD_ID.equals(o.get("mod_id").getAsString()) || !"fabric".equals(o.get("loader").getAsString())) {
                    throw new IOException("Manifest is for another mod or loader");
                }
                Manifest m = new Manifest(o.get("version").getAsString(), o.get("channel").getAsString(),
                        strings(o.getAsJsonArray("minecraft_versions")), o.get("minimum_loader_version").getAsString(),
                        o.get("minimum_java_version").getAsInt(),
                        o.has("required_mods") ? strings(o.getAsJsonArray("required_mods")) : List.of(),
                        o.get("file_name").getAsString(), o.get("download_url").getAsString(),
                        o.get("sha256").getAsString(), o.get("size_bytes").getAsLong(),
                        o.get("release_notes_url").getAsString(), o.get("published_at").getAsString());
                if (!isVersion(m.version) || !isVersion(m.minLoader) || !JAR_NAME.matcher(m.fileName).matches()
                        || !m.sha256.matches("[0-9a-fA-F]{64}") || m.size <= 0 || m.size > 256L << 20
                        || !(m.channel.equals("stable") || m.channel.equals("beta"))) {
                    throw new IOException("Manifest has a bad value");
                }
                return m;
            } catch (RuntimeException e) {
                throw new IOException("Manifest is malformed", e);
            }
        }
    }

    private static List<String> strings(JsonArray a) {
        List<String> out = new ArrayList<>();
        a.forEach(e -> out.add(e.getAsString()));
        return out;
    }

    /** The running game. {@code modVersion} gives the version of a loaded mod id, or null when it is not there. */
    public record Env(Function<String, String> modVersion, int java, BiPredicate<String, String> satisfies) {
        String version(String id) {
            return modVersion.apply(id);
        }
    }

    /** Why this release cannot run here, or null when it can. */
    public static String incompatibility(Manifest m, Env env) {
        String mc = env.version("minecraft");
        if (!m.minecraft.contains(mc)) {
            return m.version + " needs Minecraft " + String.join(" or ", m.minecraft) + " (you have " + mc + ")";
        }
        String loader = env.version("fabricloader");
        if (loader == null || !isVersion(loader) || compare(loader, m.minLoader) < 0) {
            return m.version + " needs Fabric Loader " + m.minLoader + " or newer (you have " + loader + ")";
        }
        if (env.java < m.minJava) {
            return m.version + " needs Java " + m.minJava + " (you have " + env.java + ")";
        }
        for (String id : m.requiredMods) {
            if (env.version(id) == null) {
                return m.version + " needs the mod " + id;
            }
        }
        return null;
    }

    public static JsonObject fabricJson(Path jar) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry e = zip.getEntry("fabric.mod.json");
            if (e == null) {
                throw new IOException("No fabric.mod.json: not a Fabric mod");
            }
            try (InputStream in = zip.getInputStream(e)) {
                return JsonParser.parseString(new String(in.readNBytes(1 << 20), StandardCharsets.UTF_8))
                        .getAsJsonObject();
            } catch (RuntimeException bad) {
                throw new IOException("fabric.mod.json is not readable", bad);
            }
        }
    }

    /** Why a downloaded JAR must not be installed, or null when its contents agree with the manifest. */
    public static String checkJar(Path jar, Manifest m, Env env) {
        try {
            if (Files.size(jar) != m.size) {
                return "Wrong file size";
            }
            if (!Installer.sha256(jar).equalsIgnoreCase(m.sha256)) {
                return "Checksum mismatch";
            }
            JsonObject o = fabricJson(jar);
            if (!MOD_ID.equals(o.get("id").getAsString())) {
                return "Wrong mod id";
            }
            if (!m.version.equals(o.get("version").getAsString())) {
                return "Version inside the JAR does not match the manifest";
            }
            for (var dep : o.getAsJsonObject("depends").entrySet()) {
                String have = dep.getKey().equals("java") ? Integer.toString(env.java) : env.version(dep.getKey());
                if (have == null || !matches(dep.getValue(), have, env)) {
                    return "Needs " + dep.getKey() + " " + dep.getValue() + " (you have " + have + ")";
                }
            }
            return null;
        } catch (IOException | RuntimeException e) {
            return "Not a valid JAR: " + e.getMessage();
        }
    }

    private static boolean matches(JsonElement ranges, String have, Env env) {
        if (ranges.isJsonArray()) { // any one of them
            return strings(ranges.getAsJsonArray()).stream().anyMatch(r -> env.satisfies.test(r, have));
        }
        return env.satisfies.test(ranges.getAsString(), have);
    }
}
