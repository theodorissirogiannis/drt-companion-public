# Map tools (maintainer only)

Covers: `src/maptools/` · Checked against: 3.2.3

Modular batch C8a. Code: `src/maptools/java/.../feature/maptools` (its own source set; texts in `src/maptools/lang/en_us.json`). **Not part of the
shipped jar.** The player's jar has no paint mode, no tool buttons and no Dev view of the regions; the map screen works the same otherwise.

## What it holds

- The **paint mode** of the fullscreen map (`view/MapRegionPaint`, `PaintPanelView`, `PaintMapView`, `PaintButton`, `PaintButtonLayout`,
  `PaintClick`, `LivePaintStores`; models in `model/Paint*`): the Paint regions button above the Waypoints panel, the side panel with the area
  and sub-region lists, brush, fill, pick, undo and redo, the review list and the Dev view target. Setting `map.advanced.paint_tool`
  (a fresh install has it off).
- The **map tools row** (`view/MapTools`, `PackVersionScreen`): EXPORT (builds the map pack, asks for the pack version first in a SCREEN contribution drawn by the UI host, `maptools:pack_version`), RESCAN 5x5 and
  SOURCES (colours each map pixel by where it came from). Setting `map.advanced.map_tools` (off by default).
- The two settings are a group of the Map tab (`MaptoolsSettings`); the config keys and the enum (`AdvancedMapSettings`, in the core) are unchanged.

## How the map reaches it

The map owns the extension point and never names this module: `feature/map/view/MapToolsHook` (static answers: paint allowed, Sources on, the
Dev view's filters, the menu row's buttons, the waypoints panel's offset) and `MapScreenTools` (one instance per map screen: the paint mode's
input; drawing goes through `Painter`: `drawMap`, `drawPanel` and `drawButton`; a click on the button toggles the mode). `MaptoolsDrtModule.register` installs `view/MapToolsImpl` into the hook. Without the module the hook
answers "no tools" and `MapScreenTools.NONE` is a screen that is never on. The Dev view of the Regions button needs the paint tool, so it is
unavailable too.

## Export and the Dev view's editor (C8b)

- **Export** (`export/PackExport`, `export/MapPackExporter`): the Export button's orchestration (flush the live tiles and observation files, choose
  the worlds, start the exporter thread, keep its progress) and the pack writer. The module ticks `PackExport.reportExport` (`maptools.export-report`)
  to tell the chat when it is done. Data file `drt-map-pack-<date>.zip` is owned by this module (`docs/data-files.md`).
  The module also reads `config/drt-map-pack.zip` (C5): `packs/ZipPackSources` registers the zip as a map pack source at order 100 and its watcher (run from the `maptools.export-report` tick) reloads the pack when the file changes; the player jar does not read the zip.
- **Dev view editor** (`model/RegionDevOps`, `model/PaintHistory`): clear the Dev view as one undo step, add a name, the undo stack.
- Stays in the map, with the reason that they edit the map's own data: the painted-region and Dev
  data model and its files (`RegionPaint`, `RegionDev`, `RegionDevStore`, `RegionDevHover`; the range feed, overlay and readout read them and an
  empty Dev view falls back to the baked data), the selection filter `RegionSelection`.
  The capture-session classes (`Captures`, `Capture*`) are gone (C8c): no code could start a capture.

## Building it

`nice -n 19 ./gradlew --max-workers=1 build -Pdrt.modules=all,maptools -Pversion=2.x.y-maptools` builds the default jar plus this module. A
module jar alone (`maptoolsModuleJar`, `moduleJars`) needs the core and the map jar of the same version (`depends`). `checkPackedJar` fails
when the default jar holds this module's classes and `modrinth_publish.py` refuses a jar that lists it.

## Tests

`MaptoolsModuleTest` (the map without the module has no tools; with it the hook is filled; the module requires map), `PaintModelsTest`,
`PaintStoresTest`, `RegionDevCanvasTest`, `MapPackExporterTest` (moved), `PaintClickTest`, `PaintViewsPainterTest` (panel, map view, button and the pack-version dialog on a recording painter), `PaintButtonLayoutTest` (moved), `DisableEachModuleTest` (the `maptools` case), `ArchitectureTest` (the one
edge `maptools -> map`).
