# PvP Helper

A client-side Mindustry mod that trains you to play PvP properly.

It helps you read the match, manage your economy and army, and make better decisions under pressure. The mod adds no blocks, units or other content, and it is marked `hidden`, so:

- it runs on vanilla servers, and the server doesn't need it installed;
- it doesn't change multiplayer compatibility for you or anyone else;
- everything it does stays on your client (UI, overlays, hints).

> **Made with Claude.** This mod is developed with the help of [Claude](https://claude.com/claude-code), Anthropic's AI assistant.

> Status: early scaffold (v0.1.0). No features yet.

## Requirements

- Mindustry build 160.3 or newer.
- JDK 17 or newer to build it.

## Building

### Desktop (for local testing)

```sh
./gradlew jar
```

The jar is written to `build/libs/pvp-helperDesktop.jar`. Import it in Mindustry via **Mods → Import mod**, or copy it into `~/.local/share/Mindustry/mods/`. **This jar works on desktop only.**

### Desktop + Android

`./gradlew deploy` builds a jar that works on both platforms. It needs the Android SDK: set `ANDROID_HOME` and add a `build-tools/<version>` folder to your `PATH`.

You can also let GitHub Actions build it. Every push produces the cross-platform jar as a workflow artifact, and publishing a GitHub release attaches the jar to that release.

## Project layout

| Path | Purpose |
|------|---------|
| `mod.hjson` | Mod metadata: name, version, main class, `hidden` flag |
| `src/io/pproton/pvphelper/PvPHelper.java` | Mod entry point |
| `assets/` | Sprites, bundles and other resources, packed into the jar (not created yet) |
| `build.gradle.kts` | Build script (Mindustry `v160`, compile-only) |

## Development notes

- Mindustry and Arc dependencies must stay `compileOnly`, never `implementation`.
- The mod must never register content. Content would break the client-side guarantee.

## License

[GPL-3.0](LICENSE).

---

Based on [Anuken/MindustryJavaModTemplate](https://github.com/Anuken/MindustryJavaModTemplate).
