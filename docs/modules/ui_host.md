# UI host (`drtcompanion:ui_host`)

Covers: `src/ui_host/` · Checked against: 3.2.3

Modular batches C2a and C2b. Code: `src/ui_host/java/.../feature/uihost` (its own source set, see [build.md](../build.md)): `UiHostDrtModule`,
`StandardUiHost`, `UiItem`, `HudLayoutStore`, `LayoutEditorModel`, `LayoutEditorScreen`, `HudHit`. Texts in `src/ui_host/lang/en_us.json`. The contract is in [architecture.md](../architecture.md) (UI host
contract); the core side is `app.host.UiSurfaces`.

## What it is

The standard implementation of `UiHost`: every module contributes `UiNode` trees, this host draws them. It offers itself with
`ctx.ui().host(...)`; the core binds it unless the config `ui.host` names another offered host. It is **required**
(`ModuleDescriptor.required`): the Modules tab has no switch or card for it, a stored `modules.drtcompanion:ui_host.enabled=false` is ignored, and
safe mode and the bisect never hold it off. It is replaced, not switched off: with two hosts offered the Modules tab "UI host" row becomes a
picker that writes `ui.host` ("applies at next launch").

## How it draws

- **Shared design** (`UiItem`): panel background `CoreTokens.BG` with a `SLATE_EDGE` outline, `ACCENT` titles, `MUTED` left and `VALUE` right
  texts, a `ROW` track with the node's own token as the bar fill, `FIELD` and `CHIP` for fields and buttons, `PanelDraw.PAD`/`ROW` metrics.
  A node is measured (`build`, which also resolves the suppliers once per frame), placed (`arrange`) and drawn (`draw`); a canvas draws through
  `Painter.region` and a throw leaves it blank.
- **Models** are cached per contribution and rebuilt every 50 ms or after `markDirty`; a throwing model draws nothing and is logged once.
- **Overlay** contributions draw after the HUD phase they name (`UiContribution.phase`, default `PANELS`). Contributions sharing an anchor edge stack in order (down from a top or middle edge,
  up from a bottom edge) with a 2 px gap, so none overlaps; the anchor offset moves a contribution inside its stack. The player's stored offset and scale (below) come on top: the contribution's default place is
  its place in the stack, its drawn place that plus the offset (kept on screen), scaled about its top-left through `Painter.pushScale`.
- **Side panels** dock left (anchor `*_LEFT`/`LEFT`) or right of the container with a 4 px gap and stack downward. A panel that does not fit
  beside the container collapses to a 12 px tab at the screen edge; clicking the tab expands it over the screen.
- **Slots**: every visible SLOT contribution is composited in order into the 16x16 slot, by its anchor corner; no panel background.
- **Side panels (R9).** A `SCREEN_SIDE` panel taller than the room under its top (frame height minus the HUD margin) is wrapped in a `Scroll` (wheel, thin bar; the offset kept per contribution) and clipped to that room; buttons and choices draw a 1 px `SLATE_EDGE` edge. `VanillaPart.DIALOG_BODY` is the free area under a server dialog's action buttons (null for a container screen or under 60 px free); a side panel anchored to a vanilla part other than `SCREEN` is placed there instead of docked and capped to the part's height.
- **Relative anchors (modular C3b2a).** `UiAnchor.to(part, targetEdge, selfEdge, dx, dy)` places a contribution's `selfEdge` point on a point of a `VanillaPart`'s live bounds (`UiFrame.bounds(part)`, filled by the core's `GuiFrame`), `UiAnchor.after(id, side, gap)` on a side of another contribution. `StandardUiHost.Chain` resolves the chain in dependency order (a target of another phase or later in order is placed on demand); a cycle or a missing target falls back to the contribution's own screen edge and logs once; a hidden target (invisible, or its model gives nothing) collapses to a zero-size point at its own resolved anchor, recursively, like a CSS `display:none` sibling, so what follows it closes up (the armour column closes up to the trinket column's place while that is off). A relative contribution does not take part in the edge stacking. The player's Move HUD offset and scale (`HudLayoutStore`, same keys) come on top of the resolved place, and a moved target carries its followers. The conformance kit's `relative` check (part, contribution, cycle, missing target, and a contribution after a hidden one) runs against both the standard and the reference host. `VanillaPart.CROSSHAIR` (C3c3) is the screen's centre as a zero-size rectangle (`width / 2, height / 2`), for elements that hang on the crosshair; conformance `relative` checks it in both hosts.
- **Fixed contributions and frame-sized canvases (modular C3c4).** `UiContribution.asFixed()` marks a contribution the player never moves: the host places it at its anchor only, reports no bounds, keeps no offset or scale, and the layout editor does not list it (`LayoutEditorModelTest`). `UiNode.Canvas.FRAME` as a canvas width or height means the frame's own size (with `UiAnchor.fill()`). `Painter.project(x, y, z)` projects a world point into the painter's coordinates (null behind the camera or in a painter without a world); `UiFrame.project` answers through it.
- **Map render path (modular C6d1).** `Painter.blockSprite(sprite, x, y, w, h, tint)` draws a sprite of the block atlas (the map's close-zoom ground) multiplied by a tint token; it is a default no-op, implemented by `GuiPainter`. `MapTexture.drawRegion` goes through `Painter.texture`. The transitional `GuiPainter.withRaw` bridge was deleted in C6d3. Two more additive default no-ops arrived there: `Painter.entity(type, variant, cx, cy, size)` (an entity picture drawn by the game's renderer; `GuiPainter` knows `minecraft:tropical_fish`, the variant being the game's common variant index) and `Painter.playerFace(skin, x, y, size)` (a skin's face); implemented by `GuiPainter`, ignored by a measuring or recording painter.
- **Toasts** stack like overlay contributions (their anchor edge). **World**: a contribution whose anchor is `UiAnchor.world(...)` is drawn centred on `UiFrame.project(x, y, z)`; nothing while that is null (behind the camera).

## Input

**The canvas clip rule (R1b).** A canvas on a HUD surface (OVERLAY, WORLD, TOAST, SLOT) draws through `Painter.regionUnclipped`: it may draw beside its box (potion counts, a nameplate card above its head). A canvas inside a screen or the screen-side panels draws through `Painter.region` and is clipped to its box. 26.3's `enableScissor` transforms its rectangle by the current pose, so `GuiPainter` enables a region's scissor under the pose the region was made in (a captured `Matrix3x2f`), not under whatever a canvas pushed since; `pushClip` clips where the caller stands, in the pose of the call.

Hit-testing is by component key: a click on a `Button` reaches `UiInput.click(key, 0, 0, button)`, on a `Canvas` with canvas-local coordinates,
on a `Field` it focuses the field (typed characters and backspace edit `FieldState`, Escape leaves it; keys are swallowed while it is focused).
A click on a panel's background is **consumed** (so it never falls through to the container) and reaches no handler. A press a canvas handler used
starts a drag: `mouseDragged` reaches `UiInput.drag(key, x, y, button, dx, dy)` in canvas-local coordinates (dx, dy in the panel's unscaled pixels)
until `mouseReleased`, which calls `UiInput.release(key, x, y, button)` on that canvas (canvas-local, also when the pointer is outside it). `move(id, anchor)` keeps the anchor in memory and publishes `UiLayoutChanged`.

## Layout store and Move HUD (C2b)

`UiHost.layout()` returns the `UiLayout` SPI; the standard host's is `HudLayoutStore`, the one store of the player's offsets: config section
`hud_offsets`, keys `<id>.x`, `<id>.y`, `<id>.scale`, `<id>.chatOnly` (the visibility mode 0 Always, 1 Only chat, 2 Preview), the one-off
`<id>.settle` and `minimap.legacyAnchor` (unchanged from 3.1.x: no migration). The legacy-anchor step (config version 2) is the store's own: `HudLayoutStore.settleLegacyAnchor`, called once per overlay frame, converts the minimap's offset once both it and the stats panel have bounds (or after 180 calls with no stats panel) and clears the marker. An element is named by a string: a contribution's `Id.toString()`
or a legacy element's plain id (`stats`, `minimap`, ...). It persists through `core.config.CompanionConfig` (the one package besides api, `core.id`
and the toolkit that ArchUnit rule 2g allows the host).

The Move HUD editor is `LayoutEditorScreen` (model: `LayoutEditorModel`, hit-test `HudHit`): it lists every element the layout has bounds for, which
are the contributions the host drew (it reports each one's default rectangle every frame) and the chat elements that report with `ChatPlace.bounds`;
click selects, drag moves (clamped so the element stays on screen), the wheel or the -/+ buttons scale 50 to 200 %, right-click resets one, the
third button cycles the visibility, "Reset all". A release publishes `UiLayoutChanged` and a scale change `UiScaleChanged` through the registry
(only for contributions). The Move HUD row of Settings → HUD (`GuiHudSettings`) calls `UiHosts.layoutEditor(from)` (`UiHost.layoutEditor(parent)`); a host
with no editor returns null and the menu stays where it is.

**The core's chat elements** (vanilla chat, DRT / EXP / Damage / Guild sections) are what is left of the legacy HUD: `ChatPlace` poses them from the bound host's `UiLayout` (`HostLayout.bind`, set by `UiHosts.bind`; a module reads the same layout through `ModuleContext.Ui.layout()`, `HostLayout.view()`). With no host bound `ChatPlace.push` scales to zero, matching "no host, nothing drawn". They still draw with the game's graphics rather than as `Canvas` contributions (the chat mixin hooks the vanilla chat).

## Data palettes

Colours that come from game data are named `DataPalettes` entries, never raw ARGB: `rarity`, `tier`, `drText`, `health` and the keyed `effect(Id, gameDefault)` (`palette/effect/<namespace>/<path>`), `buff(kind, default)`, `element(rgb)`, `drop(rgb)` and `tint(rgb, alpha)`. Each thing has one stable token id with the game's colour as its default, so a theme can override it by id. `data(int)` no longer exists.

## Bottom tab

A collapsed tab anchored `UiAnchor.to(VanillaPart.INVENTORY_TABS, BOTTOM_LEFT, BOTTOM_LEFT, 0, 0)` is placed by `StandardUiHost.insideTabs`
after the other tabs and sticks to the bottom of the tabs area (just above the inventory's divider): `bottomTabY` = `max(y under the tabs above,
area bottom - tab height)`, so it sits right under the lowest tab when they reach it, never over one. The core's "» MENU" button
(`CoreContributions.registerInventoryButton`, setting `ui.inventoryMenuButton`, opens `GuiWelcome.openMenu`) is the one user; it
draws only in the restyled inventory. Expanded panels dock beside the screen, so they never cover it. Each tab's button grows to its box's whole inner width and height (`StandardUiHost.fillBox`), so all tabs are alike.

## Tests

`StandardUiHostTest` (conformance kit, which now also checks phases, drag, background and world projection, every node kind into a recording painter, stacking on every edge, tick-rate rebuild, input by key, fields,
side panels and the collapsed tab, slot order, move), `UiSurfacesTest` (the core calls the host per surface, input swallowed when used, a guarded
throw, no host: nothing drawn and the issue), `RequiredModuleTest` (not switchable), `UiHostModuleTest`, `UiHostRowTest` (the picker only with two
hosts), ArchUnit rule 2g.

C2b adds `LayoutStoreTest` (same keys, round trip, settle, legacy anchor), `LayoutEditorModelTest` (lists contributions plus legacy bounds,
smallest-box hit, drag clamp), `StandardUiHostLayoutTest` (offset, scale, publish, chat-only), `HostLayoutTest`, `ChatPlaceTest`, `LegacyHudGateTest`.

## Screens (SCREEN surface)

`StandardUiHost.session(c)` returns a `ScreenSession` (the `UiScreen` the conformance kit drives) and `screen(c, parent)` a
`HostScreen` around it. The session lays out the window (`PanelFrame` 600 wide at most, accent bar), the
module's tabs, the body and a right-aligned footer row, rebuilds the model each tick (or after `markDirty`) and keeps the
`ListView`/`Scroll` offsets by key. The two chrome pieces that are Minecraft widgets, the main tab strip (`MainTabs`, the model's
`menuTab` marked) and the module navigation buttons (`MenuButtons.addModule`), sit in `HostScreen`: they are core UI and know
no module, so the host draws them from the core instead of asking for a list. Escape closes when no field is focused (the first
Escape leaves a focused field); a footer button keyed `UiScreenModel.CLOSE` closes; another screen opened over it (Clean up)
does not call `closed()`.

A `UiNode.Choice` (a dropdown) is a button showing its label and the selected option. A click keeps the choice's key open in the
session; the option list is drawn last (below the button, or above it when that side has more room; it shows only the rows that fit
the larger side, with a scroll thumb, and opens with the selected option in view), takes the next click (an option calls
`UiInput.choose(key, index)`, anywhere else only closes the list), scrolls with the wheel and closes on Escape. Up and Down with no
field focused, when `UiInput.key` returned false, select the previous or next row of the body's first `ListView` by sending a click
on its row key, and scroll that row into view.
A click on content inside a `ListView` row (a canvas row, a line) that `UiInput.click` leaves unhandled (returns false) selects the row: the input gets the row's key (conformance `screen_list_canvas_rows`). The bar of a list or scroll region is hit before a row's content, so it drags over canvas rows. A `Line` wider than its box ends in an ellipsis (`FitText`), in every list. `UiNode.Grid.packed(columns, children)` keeps each child's natural width and packs the rows to the left (a filter row); `Field.withHint(text)` shows a faint hint while the field is empty and unfocused, and sizes the box to the hint. A `Choice` is as wide as its widest option, so the row does not shift when the selection changes.
With no field focused, typed characters reach `UiInput.typed(<contribution id>, codePoint)` (as keys reach `UiInput.key`), so a canvas screen reads
text; with a field focused they edit it and reach `typed(<field key>, …)`. A contribution made `asFullWindow()` gets a window of the whole screen
minus a 10 px margin (no 600 x 340 cap; `ScreenSession.layout`); the title, tabs and footer stay. `HostScreen.isPauseScreen` is false: a host
screen never pauses the game. Conformance checks `screen_release`, `screen_typed_unfocused` and `screen_full_window`.

C6d5c: a `Canvas` with height `Canvas.FILL` takes the height the body gives it (the map is the whole body); `ScreenSession.scroll` sends the wheel to the canvas under the pointer in local coordinates; `Painter.pushAlpha(alpha)` / `popAlpha()` (no-ops by default; `GuiPainter` draws through `FadedGraphics`) fade what follows (the small map).

## HUD margin and supplied anchors (modular C6d6a)

Colours (3.2.1 T1a, additive): `ThemeRole` (`api.v0.ui`) names the roles a theme colours; `ColourToken.of(owner, name, argb, role)` and `ModuleContext.Theme.colour(name, argb, role)` declare a token in a role (without one the token takes the nearest DRT Classic role), `ColourToken.fixed` a token only a theme's per-token override changes, `ColourToken.isDerived/isFixed/role/registered` describe tokens, and `installResolver`/`themeChanged` are the core's hooks. `argb()` returns the active theme's colour; derived tokens follow their sources. See `docs/architecture.md`, Colour tokens.

`UiFrame.hudMargin()` (default 4; the core supplies `ui.hudMargin`) is the distance the host keeps between an edge anchor of an OVERLAY or TOAST contribution and the screen edge, instead of a fixed 4 px (other surfaces keep 4). A relative anchor (`to`, `after`) is not given a margin. `UiContribution.withAnchor(Supplier<UiAnchor>)` supplies the anchor at every placement (a setting such as a corner); `currentAnchor()` reads it and falls back to the static `anchor()` if the supplier fails. A Move HUD offset still overrides it. A relative anchor may name a contribution of the OVERLAY surface from the TOAST surface. Conformance checks `margin` and `dynamic_anchor` cover both in `UiHostConformance`; `ReferenceUiHost` applies the margin from the top left.

## Screen rule, modes and stacked anchors (C6d6b)

- **One screen rule.** `renderOverlay` and `renderToasts` draw nothing while `frame.screen()` is a screen (the core now puts the open screen on the overlay frame), except under `ChatScreen`, while the layout editor is open (`UiFrame.editing()` or the host's own layout), or for a contribution whose `onScreens` predicate takes the screen (`UiContribution.underScreens()` is `onScreens` of every screen but an `AbstractContainerScreen`: the world HUD is not drawn behind a container; `overContainers()` is `onScreens(s -> true)`). Overlay contributions are also not hit-tested under a hidden screen. Placements are made first, so what follows a hidden contribution closes up as before.
- **Modes.** The layout's Only chat mode hides a movable contribution unless the chat is open or the editor is; Preview is the model's own sample data (the module reads the mode and `editing()` from `ctx.ui().layout()`; the hud module keeps it in `HudView`).
- **`UiFrame.editing()`** (default false; the core answers the layout editor's state).
- **`UiAnchor.stacked(target, gap)`**: below the target when its centre is in the top half of the frame, above it in the bottom half; its left edge on the target's when the centre is in the left half, else right edges aligned (`UiAnchor.stackedPlace`). A missing or hidden target falls back as for `after`.
- Conformance checks `stacked`, `hidden_under_screen`, `editing_flag` and `mode`; `ReferenceUiHost` applies them (it places a stacked contribution by the target's rectangle, its own size taken as zero).

## The top tab row scrolls (T15a)
`ui.MainTabs`: the title and tabs sit between the title and the Main menu / Settings buttons, laid out for a 600 px window on every module window. When the full labels fit (widest spacing first, then without the title, then short labels) the row is as before. When even short labels do not fit (every module on), the row keeps the title, uses the tightest spacing and scrolls: a "<" / ">" button at each edge, shown only on the side with hidden tabs; a click or the mouse wheel over the row moves one tab; a newly active tab is scrolled into view when its screen first draws. The pure layout is `MainTabs.view` / `scrolled` (`MainTabsTest`); `HostScreen.mouseScrolled` forwards the wheel.
