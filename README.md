# RiftCore · DEV 18

**English** · [Русский](README.ru.md)  |  [Build](#build) · [Commands](#commands) · [Architecture](#architecture)

Minecraft Java **26.4.1** · JDK **25** · Paper API · By **Jake_J2K**

RiftCore is an experimental Paper fork for operators who want to investigate slow ticks without automatically cutting simulation distance or imposing farm quotas. The server includes the `/rift` tools.

> Back up your world before switching builds. DEV 18 has no published load-test results. Vanilla parity and compatibility with every plugin remain unverified.

## Download and run

[**Get v0.1.0-alpha.18**](https://github.com/twiks228/RiftCore/releases/tag/v0.1.0-alpha.18) · [JDK 25](https://adoptium.net/temurin/releases/?version=25) · [Git for Windows](https://git-scm.com/download/win)

Choose **RiftCore-26.4.1.jar** under Assets to run the server. The source archives are for developers. The release identifies itself as **DEV 18** in `/rift version`. Place the JAR in a new directory, open PowerShell there and run the following commands. Compare the hash with the one below before starting.

```powershell
Get-FileHash .\RiftCore-26.4.1.jar -Algorithm SHA256
java -Xms1G -Xmx4G -jar RiftCore-26.4.1.jar nogui
```

Published JAR SHA-256 — `f273137d1d6ea70998a6163958131c039bebe1312ff9cb4c455ddfc019b20606`. Local builds may have different timestamps and hashes. The example reserves 1 GiB initially and allows a 4 GiB Java heap. Leave memory for the OS and native allocations.

## What changed in DEV 18

- **Regional recording** groups operations by world and 32 × 32 chunk area. Use it to distinguish mob AI, collisions, hopper transfers, explosions, villager point-of-interest searches and scheduled block or fluid updates. Recording is opt-in.
- **Queue preparation** distributes snapshot work by pending tick count. A single busy area can use several workers. The `splitJobs` counter in `/rift regions` counts additional batches. It does not measure saved milliseconds.
- **Operator tools** now include language switching, clickable help and advice based on observed load. Recommendations leave player settings alone.

## Build environment

Install a 64-bit **Temurin JDK 25** with PATH and JAVA_HOME enabled, Git and PowerShell. Reopen the terminal. Use a short path such as `C:\src`. The project supplies Gradle through Paper's wrapper. No IDE or separate Gradle installation is needed.

| Component | Published build |
|---|---|
| Compiler | Eclipse Temurin 25.0.5.1+2 LTS, UTF-8, Java release 25 |
| Gradle launcher on the author's PC | Oracle JDK 27.0.1.1+4-22. JDK 25 can run both stages locally. |
| Build tools | Gradle 9.9.3 · paperweight 2.0.0-beta.24 |
| Settings | 4 workers, parallel projects, build cache on, configuration cache off |
| Tasks | `applyPatches`, then `createPaperclipJar -x test -x check` |

## Build

Use Windows, PowerShell, Git, a JDK 25 on PATH and internet access. Use a short writable path. Paperweight downloads upstream sources and dependencies on first build.

```powershell
git clone --branch v0.1.0-alpha.18 https://github.com/twiks228/RiftCore.git
cd RiftCore
./build.ps1
cd RiftCore-26.4.1-DEV18
java -Xms1G -Xmx4G -jar RiftCore-26.4.1.jar nogui
```

The script pins [Paper](https://github.com/PaperMC/Paper/commit/287332f2c9591e54bba6373ba9e910f038fa77a2), applies three patches and prints the JAR checksum. Each bootstrap needs a fresh checkout without a `core` folder. Keep live worlds outside the checkout. Adjust the example heap for your host.

On first launch, allow Paperclip to download its dependencies. Read the [Minecraft EULA](https://aka.ms/MinecraftEULA). Only if you accept it, set `eula=true` in `eula.txt` and repeat the Java command. Run `rift` in the console or use `/rift` in game with `rift.admin` (operators by default).

### Troubleshooting the build

- Open `build.cmd` in the source folder or run `./build.ps1`. If Windows PowerShell restricts scripts, use PowerShell 7 where local scripts are permitted.
- Check `git --version`, `java -version` and `javac -version`. With several JDKs installed, point to the directory containing bin, for example `./build.ps1 -Jdk 'C:\Java\jdk-25' -Workers 2`. Two workers reduce concurrent build load.
- If Git asks for an author, configure your Git identity for local Paperweight commits. Cloning the public sources requires no GitHub account.
- If downloads fail, check access to GitHub, Gradle, Paper and Mojang. Move the incomplete core directory aside before retrying. The script leaves existing directories intact.

### Operator reference

| Goal | Example |
|---|---|
| Open the profile menu or inspect the current profile | `/rift menu` · `/rift profile` |
| Inspect the environment and write a report under plugins/RiftCore | `/rift doctor` · `/rift report` |
| Inspect plugins and activity | `/rift plugins` · `/rift heatmap` |

Profiles control background file workers. VANILLA and AUTO adapt to load. QUALITY requests 4 workers, BALANCED 3, PERFORMANCE 2 and EXTREME 1. CUSTOM reads `background-workers` from 1 to 4. Available processors cap the result. The build option `-Workers` affects Gradle only.

Pregeneration covers a square around the spawn chunk. Radius 8 visits 17 × 17 = 289 chunk positions. The command accepts radii from 1 to 128. Stopping leaves generated chunks in place.

## Commands

| Goal | Try |
|---|---|
| Browse help and server details | `/rift` · `/rift version` · `/rift status` |
| Change the server-wide language | `/rift language en` · `/rift language ru` |
| Investigate slow ticks | `/rift tps` · `/rift spikes` · `/rift history` · `/rift advice` |
| Record a 30-second sample | `/rift regions start` then `/rift regions 1` for page one |
| Inspect activity | `/rift farms` · `/rift worlds` · `/rift memory` · `/rift network` |
| Observe a workload | `/rift benchmark start 60` · `/rift benchmark stop` |
| Generate terrain ahead of play | `/rift pregen world 8` · `/rift pregen stop` |
| Manage settings | `/rift hints` · `/rift reload` · `/rift backup` |

A benchmark observes existing activity. It creates no bots. Pregeneration writes chunks and consumes disk space. Backup covers RiftCore settings and translations only.

### Tracking a spike

At 20 TPS each tick has 50 ms. Start a region sample during the slowdown. After 30 seconds, compare operation counts, total time and the slowest call across 32 × 32 chunk areas. Inspect the same area again with the suspected machine idle. Nested timings can overlap. A busy area is a lead, not proof of causation. Advice is informational and changes no settings.

### Configuration

Edit [the defaults](riftcmd/resources/config.yml) in your installed `plugins/RiftCore/config.yml` and run `/rift reload`. New installs use English. Existing language choices persist. Some diagnostics retain English technical labels.

- `profile: VANILLA` keeps world distances under server control.
- `command-hints: CLEAN` hides namespaced suggestions such as `minecraft:help`. Use `OFF` for no suggestions or `PAPER` for upstream behavior. Permissions still govern execution.
- `panel: false` disables the optional local dashboard at `127.0.0.1:8787`.

## Architecture

| Layer | Current behavior |
|---|---|
| Simulation | Workers prepare scheduled tick snapshots in parallel. Large groups split by queue size, even within one area. World changes and redstone still share the server thread. No independent region clocks, dynamic region merging or cross-thread entity handoff. |
| Mobs | Selected sensor work and path searches use snapshots with synchronous fallback. AI still runs on the server thread. |
| Region samples | Scheduled blocks and fluids, mob AI, collisions, explosions, hopper transfers and selected POI searches. No complete per-plugin attribution. |
| Chunks and networking | Terrain and visibility patches supplement Paper. Lighting, storage and packet delivery still rely on upstream systems. |

For plugins, use the [Paper repository](https://docs.papermc.io/paper/dev/project-setup/) and Kotlin DSL dependency `compileOnly("io.papermc.paper:paper-api:26.4.1.build.+")`. Pin a specific build for reproducibility. Other client versions require compatible protocol plugins.

See [license notices](LICENSE.md) and [upstream licenses](licenses/). This repository distributes patches and RiftCore source. Minecraft assets and server binaries are excluded.

