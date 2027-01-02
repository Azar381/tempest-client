# Updates

TEMPEST checks GitHub Releases of `Azar381/tempest-client` itself. No launcher is needed.
Menu > Settings > Updates.

## What happens
1. At the title screen, at most once a day (or 3 days, or weekly), or when you press **Check now**.
2. The release's `manifest.json` must carry a valid Ed25519 signature from the key shipped in the mod.
3. The version must be newer, on your channel (Stable or Beta) and able to run on your Minecraft, Loader and Java.
4. **Download** saves to `tempestclient/updates/`. Size, SHA-256, mod id, version and dependencies are checked.
5. Nothing is installed until you switch on **Install when I close Minecraft**, or install the file yourself.

## Installing
| Where | What happens |
|---|---|
| Desktop, writable mods folder | A small Java process waits for the game to exit, then replaces the JAR. |
| Android, read-only folder, unknown location | You replace the file in your launcher. The Updates tab shows its path. |
| Tempest Launcher | The launcher installs it (contract below). |

The installed file keeps its old name, so the mods folder never holds two Tempest JARs. The replaced JAR is kept in
`tempestclient/updates/backup/previous.jar` (one copy). **Roll back** stages it again.

## Tempest Launcher contract
Start the game with `-Dtempest.launcher=1`. After it exits, read `tempestclient/updates/pending.properties`. Act only
when `armed=true`: check that `staged_jar` hashes to `sha256`, back up `installed_jar`, replace it, then delete
`pending.properties`.

## Release signing setup (once)
Releases cannot be published, and shipped builds do not check for updates, until this is done.

1. On your own computer:
   `openssl genpkey -algorithm ed25519 -out tempest-signing.pem`
2. Print the public half:
   `openssl pkey -in tempest-signing.pem -pubout -outform DER | base64 -w0`
3. Put that one line in `project/src/main/resources/tempestwings-update.pub` and commit it.
4. In GitHub: repository Settings > Secrets and variables > Actions > New repository secret, name
   `TEMPEST_SIGNING_KEY`, value = the whole content of `tempest-signing.pem`.
5. Keep the `.pem` file somewhere safe and never commit it. If it is lost or leaks, installed clients cannot accept a
   new key by themselves; users must install a new build by hand.

## Publishing a release
1. Set `mod_version` in `project/gradle.properties` and add a matching `## <version>` section to `CHANGELOG.md`.
2. Push the tag `v<version>`. A version with `-` is published as a prerelease on the Beta channel.

The workflow builds, verifies, smoke tests, signs and publishes. Any failure publishes nothing.

## Limits
- Modrinth: no TEMPEST project is configured, so nothing is published there.
- A download that stops restarts from the beginning.
- No real release has been published yet, so the update has not been run end to end against GitHub.
