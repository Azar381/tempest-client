package com.tempestwings.update;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Reads GitHub Releases for Tempest Client, picks the newest release for the
 * selected channel and compares it with the installed version. It never
 * offers a version older than or equal to the installed one, so changing the
 * channel cannot downgrade the client. ETags and the last manifest are cached
 * in {@link UpdatePreferences} to avoid contacting GitHub again when nothing
 * changed.
 */
public final class UpdateChecker {
    public enum Status { UP_TO_DATE, UPDATE_AVAILABLE, INCOMPATIBLE, ERROR }

    public static final class Result {
        public final Status status;
        public final UpdateManifest manifest;
        public final String latestVersion;
        public final String message;
        public final boolean fromCache;

        Result(Status status, UpdateManifest manifest, String latestVersion, String message, boolean fromCache) {
            this.status = status;
            this.manifest = manifest;
            this.latestVersion = latestVersion;
            this.message = message;
            this.fromCache = fromCache;
        }
    }

    private static final class Release {
        String tag;
        String version;
        boolean prerelease;
        String manifestUrl;
        String notesUrl;
        SemVer semVer;
    }

    private final UpdateHttp http;
    private final String apiBase;
    private final String ownerRepo;
    private final boolean allowHttpForLocalTest;

    public UpdateChecker(UpdateHttp http, String apiBase, String ownerRepo, boolean allowHttpForLocalTest) {
        this.http = http;
        this.apiBase = apiBase.endsWith("/") ? apiBase.substring(0, apiBase.length() - 1) : apiBase;
        this.ownerRepo = ownerRepo;
        this.allowHttpForLocalTest = allowHttpForLocalTest;
    }

    public Result check(UpdatePreferences prefs, String installedVersion, String mcVersion, String loaderVersion,
                        int javaMajor, long now) throws IOException {
        SemVer installed;
        try {
            installed = SemVer.parse(installedVersion);
        } catch (RuntimeException e) {
            return new Result(Status.ERROR, null, "", "Installed version cannot be read: " + installedVersion, false);
        }
        String releasesUrl = apiBase + "/repos/" + ownerRepo + "/releases?per_page=30";
        UpdateHttp.Response releasesResponse = http.get(releasesUrl, prefs.releasesEtag);
        boolean fromCache = releasesResponse.status == 304;
        if (fromCache) {
            UpdateManifest cached = cachedManifest(prefs);
            prefs.lastCheckAt = now;
            prefs.save();
            if (cached == null) {
                return new Result(Status.ERROR, null, "", "GitHub returned no new release data and no saved copy exists.", true);
            }
            return finish(prefs, cached, installed, mcVersion, loaderVersion, javaMajor, true);
        }

        List<Release> releases;
        try {
            releases = parseReleases(releasesResponse.body);
        } catch (RuntimeException e) {
            return new Result(Status.ERROR, null, "", "GitHub release list could not be read.", false);
        }
        UpdateChannel channel = prefs.channel;
        List<Release> candidates = new ArrayList<>();
        for (Release release : releases) {
            if (channel == UpdateChannel.STABLE && release.prerelease) {
                continue;
            }
            if (release.manifestUrl == null || release.manifestUrl.isEmpty()) {
                continue;
            }
            candidates.add(release);
        }
        candidates.sort((a, b) -> b.semVer.compareTo(a.semVer));
        String failure = null;
        for (Release release : candidates) {
            boolean sameAsCached = release.tag.equals(prefs.cachedReleaseTag);
            UpdateHttp.Response manifestResponse = http.get(release.manifestUrl,
                    sameAsCached ? prefs.manifestEtag : "");
            UpdateManifest manifest;
            if (manifestResponse.status == 304) {
                manifest = cachedManifest(prefs);
                if (manifest == null) {
                    continue;
                }
            } else {
                try {
                    manifest = UpdateManifest.parse(manifestResponse.body);
                } catch (RuntimeException e) {
                    failure = "The update manifest could not be read.";
                    continue;
                }
            }
            String invalid = manifest.validate(allowHttpForLocalTest);
            if (invalid != null) {
                failure = invalid;
                continue;
            }
            if (!release.version.equals(SemVer.parse(manifest.clientVersion).normalized())) {
                failure = "Release tag " + release.tag + " does not match manifest version " + manifest.clientVersion + ".";
                continue;
            }
            boolean manifestPrerelease = !"stable".equals(manifest.channel);
            if (release.prerelease != manifestPrerelease) {
                failure = "Release channel does not match the manifest channel.";
                continue;
            }
            if (channel == UpdateChannel.STABLE && manifestPrerelease) {
                continue;
            }
            prefs.releasesEtag = releasesResponse.etag == null ? "" : releasesResponse.etag;
            prefs.manifestEtag = manifestResponse.etag == null ? "" : manifestResponse.etag;
            prefs.cachedManifest = manifestResponse.status == 304 ? prefs.cachedManifest : manifestResponse.body;
            prefs.cachedReleaseTag = release.tag;
            prefs.lastCheckAt = now;
            return finish(prefs, manifest, installed, mcVersion, loaderVersion, javaMajor, false);
        }

        // No usable release for this channel.
        prefs.releasesEtag = releasesResponse.etag == null ? "" : releasesResponse.etag;
        prefs.lastCheckAt = now;
        prefs.save();
        String message = failure != null ? failure
                : candidates.isEmpty() ? "No releases are published for the " + channel.label.toLowerCase() + " channel yet."
                : "No valid update is available.";
        return new Result(Status.ERROR, null, installed.normalized(), message, false);
    }

    private Result finish(UpdatePreferences prefs, UpdateManifest manifest, SemVer installed, String mcVersion,
                          String loaderVersion, int javaMajor, boolean fromCache) {
        prefs.lastCheckAt = System.currentTimeMillis();
        prefs.save();
        String latest = manifest.clientVersion;
        if (!manifest.compatibleWith(mcVersion, loaderVersion, javaMajor)) {
            String reason = "Tempest Client " + latest + " needs Minecraft " + manifest.minecraftCompatibility
                    + ", Fabric Loader " + manifest.loaderRequirement + " and Java " + manifest.javaRequirement
                    + ". This game has Minecraft " + mcVersion + ", Fabric Loader " + loaderVersion + " and Java " + javaMajor + ".";
            return new Result(Status.INCOMPATIBLE, manifest, latest, reason, fromCache);
        }
        SemVer newest;
        try {
            newest = SemVer.parse(latest);
        } catch (RuntimeException e) {
            return new Result(Status.ERROR, null, latest, "Manifest version cannot be read.", fromCache);
        }
        if (newest.compareTo(installed) > 0) {
            return new Result(Status.UPDATE_AVAILABLE, manifest, latest,
                    "Version " + latest + " is available.", fromCache);
        }
        return new Result(Status.UP_TO_DATE, manifest, latest,
                "You have the newest version for the " + prefs.channel.label.toLowerCase() + " channel.", fromCache);
    }

    private UpdateManifest cachedManifest(UpdatePreferences prefs) {
        if (prefs.cachedManifest == null || prefs.cachedManifest.isEmpty()) {
            return null;
        }
        try {
            UpdateManifest manifest = UpdateManifest.parse(prefs.cachedManifest);
            return manifest.validate(allowHttpForLocalTest) == null ? manifest : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    static List<Release> parseReleases(String body) {
        List<Object> array = UpdateJson.parseArray(body);
        List<Release> out = new ArrayList<>();
        for (Object item : array) {
            Map<String, Object> map = UpdateJson.obj(item);
            if (map == null || UpdateJson.bool(map, "draft", false)) {
                continue;
            }
            Release release = new Release();
            release.tag = UpdateJson.str(map, "tag_name", "");
            release.prerelease = UpdateJson.bool(map, "prerelease", false);
            release.notesUrl = UpdateJson.str(map, "html_url", "");
            if (!SemVer.isValid(release.tag)) {
                continue;
            }
            release.semVer = SemVer.parse(release.tag);
            release.version = release.semVer.normalized();
            List<Object> assets = UpdateJson.arr(map.get("assets"));
            if (assets != null) {
                for (Object assetItem : assets) {
                    Map<String, Object> asset = UpdateJson.obj(assetItem);
                    if (asset != null && UpdateManifest.ASSET_NAME.equals(UpdateJson.str(asset, "name"))) {
                        release.manifestUrl = UpdateJson.str(asset, "browser_download_url", "");
                        break;
                    }
                }
            }
            out.add(release);
        }
        out.sort(Comparator.comparing(r -> r.semVer));
        return out;
    }
}
