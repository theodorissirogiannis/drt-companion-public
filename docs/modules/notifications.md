# Notifications

Covers: `src/notifications/` · Checked against: 3.2.3

Modular batch C6a1. Code: `src/notifications/java/.../feature/notifications` (its own source set, see [build.md](../build.md)):
`NotificationsDrtModule` and `ToastStack`. Texts in `src/notifications/lang/en_us.json`.

The short notices that slide in at a corner (toasts): the upgrade notice, the guard notices ("DRT: dps stopped after an error"),
a new warning or error issue of the health list, and the mythic proc. The module has no settings page: its switch is in Settings → Modules
(`drtcompanion:notifications`, on by default). Off or absent from the jar, a notice is dropped (the chat line of a mythic proc stays).

## How a notice reaches it

- The **core** publishes the `NoticePosted(text, tone)` fact (`api/v0/fact`, id `drtcompanion:core/notice`; tones `INFO`, `WARN`, `ERROR`,
  `GOLD`) through `GuardNotice.post`: `PlayerNotices` (a guard notice), the health list's new issues and `UpgradeWiring` (the newer-config
  notice). The core never draws a toast and never names this module.
- The **run module** may publish only its own ids, so its mythic proc is a `NamedFact` `drtcompanion:capture/notice` (values `text`, `tone`).
  The module subscribes by id and does not import run. An unknown tone reads as `INFO`.
- Facts reach the module on the game thread; the newest four toasts are kept and each lasts 3.5 seconds.

## Drawing and placement

One contribution, `notifications/toasts`, on the `TOAST` surface: a fixed canvas of the toasts' real size (width the panel's, height measured with `MeasurePainter`, times the scale; the host's `renderToasts` draws it), drawn through `Painter` with tokens only (`CoreTokens.HUD_PANEL_DARK`, `AMBER`, `RED`, `NEUTRAL_GREY`, `EXP_GOLD`, `WHITE`
with the fade as an alpha token). It draws nothing without a toast, while the DRT HUD switch is off or outside a world.

Its anchor is supplied at placement (`UiContribution.withAnchor`): while the run module is on, `UiAnchor.stacked` against `hud/stats` (the host picks below or above the panel from where the panel sits and aligns to its nearer edge, 4 px away; notifications read none of run's settings); with the run module off the toasts sit at the top right with the HUD margin. The toasts are a movable Move HUD element ("Notifications"): their scale and offset are their own, and they are drawn under every screen, containers too (`overContainers()`). They draw top-down, newest first. There is no fact and no polling.

## Setting kept

`ui.hudToasts` (the old "Mythic pop-ups" row of the Display tab) is no longer a setting. The 3.2.0 step `drtcompanion:core/notifications`
(`NotificationsStep`) turns it into `modules."drtcompanion:notifications".enabled: false` when it was off and no entry exists; the old key
stays in the file. The Display tab is gone (it held only that row).
