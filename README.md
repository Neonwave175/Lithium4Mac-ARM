<img src="common/src/main/resources/assets/lithium/lithium-icon.png" width="128">

# Lithium4Mac

Lithium4Mac is an Apple silicon optimized fork of
[Lithium](https://github.com/CaffeineMC/lithium), the free and open-source
Minecraft performance mod by CaffeineMC. It optimizes many areas of the game
to provide better overall performance on Mac, without changing any game
mechanics or visuals — it just makes the game run faster.

It works on both the **client and server**, and **doesn't require the mod to
be installed on both sides**.

## Requirements

- An Apple silicon Mac (M1 or later)
- Java 25 to build from source
- Fabric or NeoForge mod loader, matching the artifact you built

## Installation

There are no prebuilt downloads yet — build from source (see
[Building from sources](#building-from-sources) below) and place the
resulting jar in your `mods` folder.

### Optional NEON acceleration

On Apple silicon, add `--add-modules=jdk.incubator.vector` to Minecraft's
**JVM arguments** to enable NEON acceleration for chunk palette repacking
and bounding-box filtering in crowded entity sections. Apply the flag to the
JVM that runs the world (the client for singleplayer, or the dedicated
server for multiplayer). The F3 overlay shows the local process's SIMD
status. Everywhere else, and whenever NEON is unavailable, Lithium4Mac falls
back to the normal scalar code paths.

## JVM flags

Optional — add to Minecraft's **JVM arguments**, then restart.

| Flag | Purpose | Default |
|:-----|:--------|:--------|
| `--add-modules=jdk.incubator.vector` | Enable NEON on Apple silicon | Off |
| `-Dlithium.simd.entityCollision=false` | NEON collision filtering off (packing unaffected) | On with NEON |
| `-Dlithium.maxRenderDistance=8` | Cap render distance, e.g. 8 (≥2) | No cap |
| `-Dlithium.test.disable_all_mixins=true` | Disable all mixins (debug only) | Off |

Example: `--add-modules=jdk.incubator.vector -Dlithium.maxRenderDistance=8`

`mixin.client_debug=false` is a config-file setting, not a JVM flag.

## What's different from upstream

- **NEON-accelerated chunk palette packing** — vectorized repacking of chunk
  palettes (4–12 bit) on Apple silicon.
- **NEON-accelerated entity collision filtering** — bounding-box checks in
  crowded entity sections are vectorized, with scalar checks in smaller
  sections and when almost all sampled candidates overlap. Disable this path
  alone with `-Dlithium.simd.entityCollision=false`.
- **F3 overlay refresh rate** — debug text refreshes at most five times per
  second during normal play; the text stays visible between updates and
  debug charts keep their normal refresh rate. Set
  `mixin.client_debug=false` in `config/lithium.properties` to restore
  vanilla text updates.
- **Optional render-distance cap** — add `-Dlithium.maxRenderDistance=8` to
  the client's JVM arguments and restart to cap the effective render
  distance at 8 chunks (any whole number ≥ 2). Video settings and server
  limits still apply, and the saved setting is preserved.

## Issues

If you hit a bug or a mod incompatibility, please
[open an issue](https://github.com/Neonwave175/Lithium4Mac-ARM/issues) and
check first that it hasn't already been reported.

## Configuration

No configuration is necessary out of the box. Lithium is made of many
largely independent optimizations, so problematic ones can be disabled
individually; optimizations with known major issues are disabled by default.
For the full list of options, see the
[configuration file summary](lithium-mixin-config.md).

## Building from sources

Lithium4Mac uses the [Gradle build tool](https://gradle.org/) with Java 25:

```sh
./gradlew build
```

On Windows, use `gradlew.bat` instead. The mod jars are produced in each
module's `build/libs` directory. The NEON compile flag
(`--add-modules=jdk.incubator.vector`) is already wired into the build.

## Original authors

Lithium was created by **JellySquid** and has been actively developed by
**2No2Name** since JellySquid stepped down from active development in 2020.
Many other contributors have helped along the way — we are grateful for
[their contributions](https://github.com/CaffeineMC/lithium/graphs/contributors).

| | Author | Role | Links |
|:-:|:-------|:-----|:------|
| ![2No2Name's Avatar](https://avatars3.githubusercontent.com/u/50278648?s=32) | 2No2Name | Developer | [Patreon](https://patreon.com/2No2Name) |
| ![jellysquid3's Avatar](https://avatars3.githubusercontent.com/u/1363084?s=32) | JellySquid | Former Developer (original author) | |

Lithium4Mac is a fork of that work, maintained for Apple silicon Macs. All
original authors keep their full credit above.

## License

Lithium4Mac is licensed under the GNU LGPLv3, the same license as upstream
Lithium. For more information, please see the [license file](LICENSE.md).
