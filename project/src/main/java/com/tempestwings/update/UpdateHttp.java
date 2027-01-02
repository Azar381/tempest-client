package com.tempestwings.update;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** HTTPS access for the updater, with ETag support and streaming downloads. */
public class UpdateHttp {
    public static final class Response {
        public final int status;
        public final String body;
        public final String etag;

        Response(int status, String body, String etag) {
            this.status = status;
            this.body = body;
            this.etag = etag;
        }
    }

    public interface Progress {
        void onProgress(long done, long total);
    }

    public interface Cancel {
        boolean isCancelled();
    }

    private final boolean allowHttpForLocalTest;

    public UpdateHttp(boolean allowHttpForLocalTest) {
        this.allowHttpForLocalTest = allowHttpForLocalTest;
    }

    /** True only for automated tests that serve a local HTTP server. */
    public boolean allowsLocalHttp() {
        return allowHttpForLocalTest;
    }

    public Response get(String url, String etag) throws IOException {
        checkUrl(url);
        HttpURLConnection connection = open(url);
        try {
            connection.setRequestMethod("GET");
            connection.setRequestProperty("Accept", "application/vnd.github+json, application/json");
            connection.setRequestProperty("User-Agent", "TempestClient-Updater");
            if (etag != null && !etag.isEmpty()) {
                connection.setRequestProperty("If-None-Match", etag);
            }
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(20000);
            int status = connection.getResponseCode();
            String newEtag = connection.getHeaderField("ETag");
            if (status == 304) {
                return new Response(304, "", newEtag == null ? etag : newEtag);
            }
            InputStream in = status >= 200 && status < 300 ? connection.getInputStream() : connection.getErrorStream();
            String body = read(in);
            if (status < 200 || status >= 300) {
                throw new IOException("Server returned HTTP " + status + " for " + url);
            }
            return new Response(status, body, newEtag == null ? "" : newEtag);
        } finally {
            connection.disconnect();
        }
    }

    /**
     * Downloads a URL to a file. Retries transient network failures.
     *
     * @return true when the full file was written; false when cancelled
     */
    public boolean download(String url, File dest, Progress progress, Cancel cancel, int attempts) throws IOException {
        checkUrl(url);
        IOException last = null;
        for (int attempt = 1; attempt <= Math.max(1, attempts); attempt++) {
            if (cancel != null && cancel.isCancelled()) {
                return false;
            }
            HttpURLConnection connection = null;
            InputStream in = null;
            FileOutputStream out = null;
            try {
                connection = open(url);
                connection.setRequestMethod("GET");
                connection.setRequestProperty("User-Agent", "TempestClient-Updater");
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(30000);
                int status = connection.getResponseCode();
                if (status < 200 || status >= 300) {
                    throw new IOException("Server returned HTTP " + status);
                }
                long total = connection.getContentLengthLong();
                in = connection.getInputStream();
                out = new FileOutputStream(dest);
                byte[] buffer = new byte[65536];
                long done = 0;
                int read;
                while ((read = in.read(buffer)) != -1) {
                    if (cancel != null && cancel.isCancelled()) {
                        out.close();
                        out = null;
                        //noinspection ResultOfMethodCallIgnored
                        dest.delete();
                        return false;
                    }
                    out.write(buffer, 0, read);
                    done += read;
                    if (progress != null) {
                        progress.onProgress(done, total > 0 ? total : -1);
                    }
                }
                out.flush();
                return true;
            } catch (IOException e) {
                last = e;
                //noinspection ResultOfMethodCallIgnored
                dest.delete();
            } finally {
                if (out != null) {
                    try {
                        out.close();
                    } catch (IOException ignored) {
                    }
                }
                if (in != null) {
                    try {
                        in.close();
                    } catch (IOException ignored) {
                    }
                }
                if (connection != null) {
                    connection.disconnect();
                }
            }
            if (cancel != null && cancel.isCancelled()) {
                return false;
            }
            if (attempt < attempts) {
                try {
                    Thread.sleep(300L * attempt);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
        }
        throw last == null ? new IOException("Download failed") : last;
    }

    private void checkUrl(String url) throws IOException {
        if (!UpdateManifest.isAllowedUrl(url, allowHttpForLocalTest)) {
            throw new IOException("Blocked URL (HTTPS is required): " + url);
        }
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setInstanceFollowRedirects(true);
        return connection;
    }

    private static String read(InputStream in) throws IOException {
        if (in == null) {
            return "";
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
                if (out.size() > 8 * 1024 * 1024) {
                    throw new IOException("Response is too large");
                }
            }
            return new String(out.toByteArray(), "UTF-8");
        } finally {
            in.close();
        }
    }
}
