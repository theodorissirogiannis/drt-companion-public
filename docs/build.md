# Build and test

Covers: `build.gradle`, `gradle/`, `scripts/audit/`, `src/` · Checked against: 3.2.3

Fabric client-only mod for Minecraft 26.3 (unobfuscated, no mappings), Java 25, Fabric Loader 0.19.5, Fabric API 0.164.0+26.3,
Gradle 9.7.1, Loom 1.18 (`net.fabricmc.fabric-loom`). The mod stays on the server's Minecraft version: no port or Loader / API bump
unless the owner asks.

## Commands

Carved modules: `carvedModules` in `gradle/modules.gradle` (applied by `build.gradle`, and mirrored: the public build applies it too) lists the modules that live in `src/<name>` as their own source set (today `channel`, `protection`, `refinery`, `dry`, `combat`, `death`, `wiki`, `event`, `debug`, `notifications`, `shopping`, `augment`, `orbing`, `hud`, `run`, `map`, `qol`, `ui_host` and the maintainer-only `maptools`). `optionalModules` (same file, today `maptools`) lists carved modules the default jar leaves out: `-Pdrt.modules=all` packs every carved module except them, `-Pdrt.modules=all,maptools` packs the default set plus `maptools` (and the map it requires) for the maintainer, `checkPackedJar` fails when a default jar holds an optional module, and `scripts/release/modrinth_publish.py check-jar|upload` refuse a jar that does. The tests always see the optional modules' lang (`mergeTestLang`). A module whose package under `feature` differs from its name (`ui_host` is in `feature.uihost`) is listed in `modulePackages` at the top of `gradle/modules.gradle`; the entrypoint checks use it. A partial selection (`-Pdrt.modules=a,b`) always packs `ui_host`, the host every contribution is drawn by. The list drives Loom's `mods { drtcompanion }`, the jar, the test classpath (their tests stay in `src/test`), Error Prone/NullAway on `compileChannelJava`, Spotless (`src/*/java`), PMD, SpotBugs, CPD, JaCoCo and `errorProneScan`; the reports stay one file per tool. `moduleDeps` (same file) declares which carved module sees which other's classes (today `dry: [run]`): the dependent's compile and runtime classpath get the dependency's output, a cycle or a non-carved name fails the configuration, and `ModuleDepsTest` fails when the map names a module its descriptor neither `requires` nor `uses`, when a carved `requires` is missing from the map, or on a cycle (a module may compile against one it only `uses`: it works without it at runtime; the module selection builds its closure from the same map, so the `uses` deps are packed with it). `moduleNeeds` (same file) lists each module's carved `parent` and `requires` (`refinery`, `event`, `channel` need `hud`; `dry`, `combat` need `run`); `ModuleDepsTest` fails when it differs from the descriptors, and the selection packs it too. A new carve adds its name to the list and a line under `drtcompanion:module` in `src/main/fabric.mod.json.template`, and to `src/test/.../app/TestModules`. `generateModJson` writes `build/generated/modjson/fabric.mod.json` from that template (version filled in, plus `custom."drtcompanion:build" = {modules, api}`); the template lives outside `resources`, so it is not packed. The `api` source set (`src/api`: `api.v0`, `api.DrtApi`, `api.Status`, `core.id`) comes first: main, the carved modules and the tests see it, it sees no other source set; its version is `drt_api_version` in `gradle.properties` (also `custom."drtcompanion:build".api`). `./gradlew apiDump` rewrites `api/drtcompanion-api.txt`; run it after an intended API change and commit the result; `apiCheck` (part of `check`, so `build`) fails with a diff when the file is stale. `mergeLang` (feeds `processResources`) merges main's `src/main/resources/assets/drtcompanion/lang/en_us.json` with every packed module's `src/<module>/lang/en_us.json` (outside the module's resources, so the fragment itself is not shipped) into the jar's one `lang/en_us.json`; a key in two files fails the build, and `-Pdrt.modules=none` holds main's keys alone. `checkNoDuplicateFiles` (part of `check`) fails when two source sets would put the same class or resource path in the jar (`META-INF` excluded).

Public `build.gradle`: it is derived from the private file at export time. A line ending in `// private`, and a block between `// private begin` and `// private end`, are dropped (quality plugins, test and Error Prone dependencies, the `test` block, `apply from: 'gradle/quality.gradle'`). `mirror_check.py` fails when the derived file still names a quality or test tool, so mark every new such line.

```
./gradlew build                  # compile, spotlessCheck, all tests → build/libs/drt-companion-<version>.jar
./gradlew test                   # JUnit tests
python3 -B -m unittest discover -s scripts/map     # the generator scripts' tests
python3 -B -m unittest discover -s scripts/wiki    # the wiki data generators' tests
python3 -B -m unittest discover -s scripts/stats   # the Statistics base-rate seeding script's tests
./gradlew runClient              # dev client with -Ddrt.selftest=true (loads every mixin target at startup)
./gradlew spotlessApply          # palantir-java-format, 120 columns; build runs spotlessCheck
./gradlew metrics                # PMD (+ NCSS), CPD, SpotBugs, JaCoCo, jdeps, dead-code pass; prints one table, fails nothing
./gradlew dumpPatterns         # writes build/patterns.json: the pattern registry (key, regex, flags, example counts)
./gradlew stateGuard             # SpotBugs MS_* / PA_* (see architecture.md)
python3 -I scripts/check_doc_links.py            # every relative link in every .md resolves
python3 -I scripts/audit/doc_refs.py --check     # the docs name only paths, classes, lines and settings that exist (docs/README.md)
```
The machine's default `java` is 8. Gradle's JDK 25 comes from `~/.gradle/gradle.properties` (`org.gradle.java.home`); without that file
prefix `JAVA_HOME=~/.gradle/jdks/jdk-25.0.4.1+1`. On NixOS the dev client needs the GL / X11 libraries on `LD_LIBRARY_PATH` (Prism
handles this for normal play). Run Gradle with `nice -n 19 ./gradlew --max-workers=1` when the machine is also running the game.

The reformat commit is listed in `.git-blame-ignore-revs` (`git config blame.ignoreRevsFile .git-blame-ignore-revs`).

### G1, G2, coreTest and the network scan

- **UI-host test kit** (for people who write their own UI host): `build` also makes `build/libs/drt-companion-api-testkit-<v>.jar` (task `testkitJar`: the classes and sources of `src/testkit`, i.e. `UiHostConformance` in package `com.drtheory.companion.api.v0.ui`). Put it on the host's test classpath next to the API and call `UiHostConformance.check(() -> myHost)`, which returns the list of failures (empty when the host conforms). It is never in the mod jar or a module jar: `checkNoTestkitInJar` (in `check`) fails otherwise. The kit's signatures are in `api/drtcompanion-api-testkit.txt` (`apiDump` writes it, `apiCheck` compares).

- **Separate module jars** (developers only, plan B12): `nice -n 19 ./gradlew --max-workers=1 moduleJars -Pversion=2.x.y-…` builds `build/libs/modules/drt-companion-core-<v>.jar` (api + main, the `-Pdrt.modules=none` shape: mod id `drtcompanion`, the mixins and the Mod Menu entrypoint, no module) and one `drt-companion-<module>-<v>.jar` per carved module (mod id `drtcompanion-<module>`, its classes, resources and lang fragment, one `drtcompanion:module` entrypoint, `depends` on `drtcompanion` and on the `drtcompanion-<dep>` of its `moduleDeps` and `moduleNeeds`, all `=<v>`). They reuse the source sets' outputs (no second compilation). Put the core plus any modules in `mods/`: Fabric enforces the `depends` (a module without its dependency, or without the core, refuses to start with a missing-dependency message), and every jar must have the same version. The default `build` does not make them. `checkModuleJars` (run by `moduleJars`) verifies each jar holds only its source set's classes, no class twice, `depends` equal to the maps, lang keys of all jars equal to the full jar's merged lang, and the `noNetwork` scan with the URL allowlist. They are never published: `modrinth_publish.py` refuses a jar whose id is `drtcompanion-*` or whose build block has `module`, and the core jar (no modules) as a partial build; the release skill builds only the default jar.
- **G1** (default, before every push): `nice -n 19 ./gradlew --max-workers=1 build`. **G2** (core only): `nice -n 19 ./gradlew --max-workers=1 build -Pdrt.modules=none`. Run both in a batch that touches `api`, `main`, the build or a module boundary; the build version of G2 is a throw-away jar, never copied anywhere.
- Maintainer jar with the map tools: `nice -n 19 ./gradlew --max-workers=1 build -Pdrt.modules=all,maptools -Pversion=2.x.y-maptools` (the whole default set plus [maptools](modules/maptools.md); never for a release).
- Maintainer jar with the orb tools: `nice -n 19 ./gradlew --max-workers=1 build -Pdrt.modules=all,orbtools -Pversion=2.x.y-orbtools` (the default set plus [orbtools](modules/orbtools.md), the Sample page of the orbing panel; never for a release). `-Pdrt.modules=all,maptools,orbtools` builds both. The drop-rate sampler is built in the same way: `-Pdrt.modules=all,droprates` ([droprates](modules/droprates.md)).
- `-Pdrt.modules=all|none|a,b` (default `all`: every module but the optional ones). `none` leaves the carved modules out of the jar, the Loom `mods` and the generated `fabric.mod.json` (no `drtcompanion:module` entrypoint, `custom."drtcompanion:build".modules = []`) and skips `src/test` (it needs the modules). A comma list of carved names (G4) builds the same shape plus those modules and their closure over `moduleDeps` and `moduleNeeds` (`-Pdrt.modules=refinery` packs refinery + hud; `dry` packs dry, run, map); the resolved set is logged (`-Pdrt.modules=dry resolves to: dry, run, map`) when it differs from the request. An unknown name fails the build with the list of valid ones. Partial builds skip `src/test` too. Checks: `coreTest`, `checkPackedJar` (the jar holds exactly the packed modules and their entrypoints; api + main only for `none`), `noNetwork`. A partial jar is for developers: `scripts/release/modrinth_publish.py upload` and `check-jar JAR` refuse a jar whose `custom."drtcompanion:build".modules` is not the whole `carvedModules` list.
- `src/coreTest` sees api + main (never a carved module or `src/test`); `coreTest` runs in `check` in both shapes. It holds the tests of `core`, `platform`, `ui`, `api` and `app/host` that need no feature fixture, `ZeroModuleSessionTest` (host with no module candidate runs ticks, a reset and a stop) and `AppWiring` with its JUnit extension registration (`src/test` shares the coreTest output). A test that needs a feature, `ReplaySupport` or `ItemFixtures` stays in `src/test`. Test counts are the sum of `test` and `coreTest`.
- `noNetwork` (part of `check`): walks the constant pool of every class in the built jar and in jars nested in it and fails on the network classes, packages and calls of the ArchUnit rule `onlyNetTalks` (`ArchitectureTest`; `java.net.URI` stays allowed). It also lists every web address in the jar (class constants and text resources) and compares it with `src/test/resources/net/allowed-urls.txt`: an address missing from the file fails, and the default build also fails on a stale line. To add or drop an address, review it (shown to the player or cited as a source, never fetched), edit the file and re-run `build`; `build/reports/network/urls.txt` lists what the jar holds.

- Mod Menu (compat island): `compileOnly com.terraformersmc:modmenu:21.0.3` from `https://maven.terraformersmc.com/releases/` (declares `minecraft >=26.3-`; 22.x needs 26.4). It is never shipped or needed at runtime: `fabric.mod.json` only `suggests` it and lists `app.compat.ModMenuEntry` under the `modmenu` entrypoint, which opens `GuiHudSettings`. `ModMenuIslandTest` checks that no other class references `com.terraformersmc`. `ModMenuEntry` sits in `app` (platform adapters may depend on core only), so no ArchUnit exception is needed.

## Metrics
`./gradlew metrics` tool config is in `gradle/quality.gradle` and `scripts/audit/` (`ruleset.xml`, `ncss.xml`, `metrics.py`,
`deadcode.py`). `pmdsum.py <build/reports/pmd/main.xml> [Rule...]` lists PMD findings by rule. The reports are written to `build/reports/`.

## Test jars
Test jars for the owner go in the main clone's `build/libs/`, each with its own `-Pversion` (2.x for test builds; 3.x only when the owner
asks).

## Public mirror check
`python3 -I scripts/release/mirror_check.py --ref <tag> [--build --version <x.y.z>] [--report FILE]` exports a release
through `public/mirror.json` (allowlist, `public/files/` overlay, generated `CHANGELOG.md`). It checks the export is ready
for the public mirror and exits 0 only when it is. What it checks and how to fix each failure: the `mirror-check` skill.
The public repo's own files (licence, NOTICE, README, contributing and conduct files, issue forms) are in `public/files/`; the public `build.gradle` is derived from the private one (see above: Loom and Spotless only, no tests); the public repo has no GitHub Actions.
Tests: `python3 -B -m unittest discover -s scripts/release`.

## Public map pack
`python3 -I scripts/release/build_map_pack.py EXPORT.zip OUT.jar [--format mod|resourcepack] [--version 0.1.0] [--license All-Rights-Reserved] [--icon ICON.png]`
builds the "DRT Companion Map" from a map export zip: a data-only Fabric mod jar (`--format mod`, id `drtcompanionmap`, depends on
`drtcompanion` `>=3.2.0` or `>=2.39.0-0 <3.0.0`; positive band folders are written `band_13`, as `+` is not a valid resource path character; the mod reads both spellings) or a resource pack zip, both holding `assets/drtcompanion/mappack/` (the layout of the pack zip). `--icon` adds the pack's icon (`assets/drtcompanionmap/icon.png`, named in `fabric.mod.json`, or `pack.png` in a resource pack); the jar's metadata names the author and the Modrinth and Issues links. It strips every
per-player field (`player`, `session`, `run`, `seq`, `server`, and the time `t` of a `regions.jsonl` row) from the observation files and
refuses to write when a text file still has a `"player"` key or a word of `mirror-denylist.txt`, or when the export holds anything
outside the pack layout. It prints worlds, tiles, observation files, fields stripped and the size. The jar goes to the Modrinth project
"DRT Companion Map" (plan R23) with the Modrinth upload below.

## Public map repo
`github.com/theodorissirogiannis/drt-companion-map` holds the map pack unpacked (`pack/`) so anyone can rebuild and verify the Modrinth jar.
Its files are in `public/map/files/` (`build.py`, `verify.py`, README, NOTICE, LICENSE). `python3 -I scripts/release/map_mirror.py JAR CHECKOUT`
empties the checkout (keeping `.git`), copies those files, extracts the jar into `pack/`, scans the text for private patterns, then runs
`verify.py`: every entry must be identical to the jar's, with no code; it prints whether a rebuild is byte-identical too (it can differ
between zlib builds, the contents cannot). `build.py` holds the one jar writer that `build_map_pack.py` also uses. The owner commits
and tags (release skill 4d). The mod jar is reproducible too: `build.gradle` sets `preserveFileTimestamps = false` and `reproducibleFileOrder = true`.

## Modrinth upload
`python3 -I scripts/release/modrinth_publish.py --env-file <main clone>/modrinth.env {status|configure|upload} …` reads the two
Modrinth projects (`drt-companion`, `drt-companion-map`), applies `public/modrinth/<slug>.json` to them (`configure`), and uploads a
jar as a new version (`upload --jar … --version …`; notes from the jar's changelog entry or `--notes`). Without `--yes` it only checks
and prints. It refuses a jar whose mod id or version doesn't match, a version the project already has, or an unknown game version,
and checks the uploaded file's hash. The token is read from `MODRINTH_TOKEN` or the git-ignored `modrinth.env` and never printed.
Steps: the release skill's `modrinth.md`.

## Verified so far (no GPU)
- Compiles clean against Minecraft 26.3 + Fabric API 0.164.0 (every API checked against the unobfuscated game jar).
- Dev client (headless, Xvfb): mod initialises, config / keybinds / HUD element register, **every mixin applies**
  (packet listener, container-slot overlay, boss-bar hide + boss-bar / tab-list / text-display / item-display accessors; `[selftest] … loaded — mixin applied`). The headless display had no GPU, so the HUD and screens
  were not rendered and no world was joined — see the private testing docs.
