package com.tempestwings.update;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongConsumer;

import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;

/** Reads the release feed and downloads from it. Blocking: call it off the game thread. */
public final class Engine {
    /** @param assetPrefix every download a manifest names must start with this */
    public record Source(URI releases, String assetPrefix, String publicKey) {
    }

    public record Offer(Release.Manifest manifest, String notes, String page) {
    }

    /** @param offer null when there is nothing to install; {@code problem} then says why if not simply up to date */
    public record Check(Offer offer, String problem) {
    }

    public static final class RateLimited extends IOException {
        public final long retryAt;

        RateLimited(long retryAt) {
            super("GitHub rate limit reached");
            this.retryAt = retryAt;
        }
    }

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL).build(); // NORMAL never drops from https to http
    private final Source source;
    long backoffMillis = 2000;
    long stallMillis = 30_000;

    public Engine(Source source) {
        this.source = source;
    }

    /** For tests: retries without real waiting. */
    public Engine fast(long backoff, long stall) {
        backoffMillis = backoff;
        stallMillis = stall;
        return this;
    }

    private static void requireSafe(URI u) throws IOException {
        boolean local = "127.0.0.1".equals(u.getHost()); // the tests' own server
        if (!"https".equals(u.getScheme()) && !(local && "http".equals(u.getScheme()))) {
            throw new IOException("Refusing a non-HTTPS address");
        }
    }

    private <T> HttpResponse<T> send(URI uri, String etag, HttpResponse.BodyHandler<T> body)
            throws IOException, InterruptedException {
        requireSafe(uri);
        HttpRequest.Builder request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30))
                .header("User-Agent", "TempestClient-Updater");
        if (etag != null) {
            request.header("If-None-Match", etag);
        }
        for (int attempt = 1; ; attempt++) {
            try {
                HttpResponse<T> r = http.send(request.build(), body);
                int code = r.statusCode();
                if (code == 200 || code == 304 && etag != null) {
                    return r;
                }
                if (r.body() instanceof InputStream in) {
                    in.close();
                }
                var h = r.headers();
                if (code == 429 || code == 403 && (h.firstValue("retry-after").isPresent()
                        || h.firstValue("x-ratelimit-remaining").orElse("").equals("0"))) {
                    long now = System.currentTimeMillis();
                    long at = h.firstValue("retry-after").map(s -> now + Long.parseLong(s) * 1000)
                            .orElseGet(() -> h.firstValue("x-ratelimit-reset")
                                    .map(s -> Long.parseLong(s) * 1000).orElse(now + 3_600_000));
                    throw new RateLimited(at);
                }
                if (code < 500 || attempt == 3) {
                    throw new IOException("Server answered " + code);
                }
            } catch (RateLimited e) {
                throw e;
            } catch (NumberFormatException e) {
                throw new IOException("Server sent a bad header", e);
            } catch (IOException e) {
                if (attempt == 3 || e.getMessage() != null && e.getMessage().startsWith("Server answered")) {
                    throw e;
                }
            }
            Thread.sleep(backoffMillis * attempt);
        }
    }

    private byte[] small(String url, int max) throws IOException, InterruptedException {
        try (InputStream in = send(URI.create(url), null, HttpResponse.BodyHandlers.ofInputStream()).body()) {
            byte[] data = in.readNBytes(max + 1);
            if (data.length > max) {
                throw new IOException("Release file is too large");
            }
            return data;
        }
    }

    /** The release list, from the cache when the server says it has not changed. */
    private String feed(Path cache) throws IOException, InterruptedException {
        Path body = cache.resolve("releases.json");
        Path tag = cache.resolve("releases.etag");
        String etag = Files.isRegularFile(body) && Files.isRegularFile(tag) ? Files.readString(tag).trim() : null;
        HttpResponse<InputStream> r = send(source.releases, etag, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = r.body()) {
            if (r.statusCode() == 304) {
                return Files.readString(body);
            }
            byte[] data = in.readNBytes((2 << 20) + 1);
            if (data.length > 2 << 20) {
                throw new IOException("Release list is too large");
            }
            Files.createDirectories(cache);
            Files.write(body, data);
            String next = r.headers().firstValue("etag").orElse(null);
            if (next != null) {
                Files.writeString(tag, next);
            } else {
                Files.deleteIfExists(tag);
            }
            return new String(data, StandardCharsets.UTF_8);
        }
    }

    private record Candidate(String version, boolean prerelease, Map<String, String> assets, String notes,
                             String page) {
    }

    /** The newest release of this channel that is newer than {@code installed}, signed, and able to run here. */
    public Check check(boolean beta, String installed, Release.Env env, Path cache)
            throws IOException, InterruptedException {
        List<Candidate> newer = new ArrayList<>();
        try {
            for (JsonElement e : JsonParser.parseString(feed(cache)).getAsJsonArray()) {
                JsonObject o = e.getAsJsonObject();
                String version = o.get("tag_name").getAsString().replaceFirst("^v", "");
                boolean pre = o.get("prerelease").getAsBoolean();
                if (o.get("draft").getAsBoolean() || !Release.isVersion(version)
                        || Release.compare(version, installed) <= 0
                        || !beta && (pre || Release.isPrerelease(version))) {
                    continue;
                }
                Map<String, String> assets = new HashMap<>();
                for (JsonElement a : o.getAsJsonArray("assets")) {
                    assets.put(a.getAsJsonObject().get("name").getAsString(),
                            a.getAsJsonObject().get("browser_download_url").getAsString());
                }
                JsonElement notes = o.get("body");
                newer.add(new Candidate(version, pre, assets, notes == null || notes.isJsonNull() ? ""
                        : notes.getAsString(), o.get("html_url").getAsString()));
            }
        } catch (RuntimeException e) {
            throw new IOException("Release list is malformed", e);
        }
        newer.sort((a, b) -> Release.compare(b.version, a.version));
        String problem = null;
        for (Candidate c : newer.subList(0, Math.min(5, newer.size()))) {
            String why = null;
            try {
                String manifestUrl = c.assets.get("manifest.json");
                String signatureUrl = c.assets.get("manifest.json.sig");
                if (manifestUrl == null || signatureUrl == null) {
                    why = c.version + " has no signed manifest";
                } else {
                    byte[] json = small(manifestUrl, 64 << 10);
                    if (!Release.verify(json, small(signatureUrl, 1024), source.publicKey)) {
                        why = c.version + " has an invalid signature and was ignored";
                    } else {
                        Release.Manifest m = Release.Manifest.parse(json);
                        // the signature covers the manifest, not the tag: an old manifest must not pose as a new one
                        if (!m.version().equals(c.version)
                                || m.channel().equals("stable") == Release.isPrerelease(m.version())
                                || !m.downloadUrl().startsWith(source.assetPrefix)) {
                            why = c.version + " has a manifest that does not match its release";
                        } else {
                            why = Release.incompatibility(m, env);
                            if (why == null) {
                                return new Check(new Offer(m, c.notes, c.page), null);
                            }
                        }
                    }
                }
            } catch (RateLimited e) {
                throw e;
            } catch (IOException | IllegalArgumentException e) {
                why = c.version + ": " + e.getMessage();
            }
            if (problem == null) {
                problem = why; // report the newest one's reason
            }
        }
        return new Check(null, problem);
    }

    /**
     * Downloads into {@code dir} as a .part file and renames it only after it passes every check.
     *
     * @param progress total bytes so far
     */
    public Path download(Offer offer, Path dir, Release.Env env, AtomicBoolean cancel, LongConsumer progress)
            throws IOException, InterruptedException {
        Release.Manifest m = offer.manifest();
        Files.createDirectories(dir);
        // room for the download, the copy beside the installed JAR and the backup
        if (Files.getFileStore(dir).getUsableSpace() < m.size() * 3 + (8 << 20)) {
            throw new IOException("Not enough free space");
        }
        Path part = dir.resolve(m.fileName() + ".part");
        Path done = dir.resolve(m.fileName());
        try {
            HttpResponse<InputStream> r = send(URI.create(m.downloadUrl()), null,
                    HttpResponse.BodyHandlers.ofInputStream());
            AtomicLong last = new AtomicLong(System.currentTimeMillis());
            try (InputStream in = r.body(); OutputStream out = Files.newOutputStream(part)) {
                // a read can block for ever on a dead connection: close the stream from outside on stall or cancel
                Thread watch = new Thread(() -> {
                    try {
                        while (!cancel.get() && System.currentTimeMillis() - last.get() < stallMillis) {
                            Thread.sleep(100);
                        }
                        in.close();
                    } catch (InterruptedException | IOException ignored) {
                        // the download finished first
                    }
                }, "tempest-download-watch");
                watch.setDaemon(true);
                watch.start();
                try {
                    byte[] buffer = new byte[1 << 16];
                    long total = 0;
                    for (int n; !cancel.get() && (n = in.read(buffer)) >= 0; ) {
                        total += n;
                        if (total > m.size()) {
                            throw new IOException("Download is larger than the manifest says");
                        }
                        out.write(buffer, 0, n);
                        last.set(System.currentTimeMillis());
                        progress.accept(total);
                    }
                } finally {
                    watch.interrupt();
                }
            }
            if (cancel.get()) {
                throw new IOException("Cancelled");
            }
            String bad = Release.checkJar(part, m, env);
            if (bad != null) {
                throw new IOException(bad);
            }
            Files.move(part, done, REPLACE_EXISTING);
            return done;
        } catch (IOException e) {
            throw cancel.get() ? new IOException("Cancelled") : e;
        } finally {
            Files.deleteIfExists(part);
        }
    }
}
