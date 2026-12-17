# Prima Materia

[![Discord](https://img.shields.io/badge/Discord-Join-5865F2?logo=discord&logoColor=white)](https://discord.gg/awURvxU9xv)

A skyblock resource mod for Minecraft 26.2 and 26.3 on Forge and NeoForge. You start on a small island in the void and make everything from first matter: crush stone with a hammer, shake it through a sieve, soak and grow it in a barrel, melt and cast it in a crucible, and let wound-up and fired drives do the shaking for you.

By ItMeCasey Studios. Mod id `primamateria`. First release planned as `2026.11.1`.

**Status: 2026.11.1, feature complete, not released.** Sieve, hammers, barrels, crucible, drives and the Void Island start work; the four modules build and pass their tests. See [PROJECT_STATUS.md](PROJECT_STATUS.md) and [docs/known-gaps.md](docs/known-gaps.md).

## Design documents

- [docs/DESIGN.md](docs/DESIGN.md): the game. Loop, progression, every block, item, recipe family and drop table.
- [docs/SIFTING.md](docs/SIFTING.md): the sifting animation, rendering, sound and performance budget.
- [docs/ART.md](docs/ART.md): the 16x art direction, palette, models and textures to make, the icon.
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md): modules, data formats, ModJS and BEI, tests, the work split.

## Build

Each Forge or NeoForge folder is its own Gradle build (Java 25): `forge-26.2`, `neoforge-26.2`, `forge-26.3`, `neoforge-26.3`. Shared pure logic lives in `common/`; everything that touches the game lives in `version-26.2`, and `version-26.3` is generated from it by `scripts/sync_versions.py`. Developer notes are in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Clean-room rule

Prima Materia is an original design. Do not open, read, search or copy the code, textures, models, language files or data of any other sifting or skyblock resource mod while working on it, and do not download their jars. Ideas are free; their files are not ours. See "Originality" in the design document.

## License

MIT, see [LICENSE](LICENSE).
