# Contributing to TEMPEST CLIENT

Thanks for your interest in improving TEMPEST CLIENT.

## Before making changes

1. Check existing issues and pull requests to avoid duplicated work.
2. Keep changes focused and explain the reason for them.
3. Do not commit secrets, personal data, game logs containing sensitive information, or generated build output.
4. Preserve existing behavior unless a change is intentional and documented.

## Development environment

- Minecraft target: 1.21.11
- Mod loader: Fabric
- Java: 21
- Build system: Gradle Wrapper

The project source is currently distributed in `tempest-client-source.zip`. Extract it before making source changes. Keep the archive and build workflow consistent when preparing repository updates.

## Build and verify

Run the Gradle wrapper from the extracted project directory:

```bash
./gradlew --no-daemon clean build
```

On Windows, use `gradlew.bat --no-daemon clean build`.

A successful build is necessary but not sufficient. Test relevant behavior in Minecraft whenever possible, and state clearly what was and was not tested.

## Pull requests

A useful pull request should include:

- A concise summary of the change.
- The motivation and relevant context.
- A list of affected features or files.
- Build results.
- In-game test results, or a clear note that in-game testing was not performed.
- Screenshots or clips for visual changes, where useful.

Keep pull requests small and avoid unrelated formatting or refactoring.

## Reporting issues

Use the bug report template and provide reproduction steps, expected behavior, actual behavior, Minecraft/Fabric versions, and relevant logs.

Please be respectful and constructive in discussions.
