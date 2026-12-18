# FTMS Treadmill: design, UX and feature improvements

## Context

The app (Kotlin, Compose Material 3, Navigation 3, Hilt, Room, DataStore, targetSdk 37) works well but its UI is
stock Material 3 (colors only: no custom type, shapes or motion), every screen is a single portrait column, and a
review turned up real gaps: notification permission is never requested, manual runs are never saved, settings are
split across two places, and stored speed samples go unused. This plan covers the 14 improvements the user accepted,
treadmill-only, following current Android guidance (Material 3 Expressive, adaptive layouts, Android 16 Live Updates).

**Rejected, do not build:** heart-rate strap support, gradual ramps between intervals.

## Rules that apply to every phase

- **US English everywhere**: strings, README, code comments, identifiers ("favorite", "color", "organize").
  `strings.xml` is already clean; 11 British spellings ("colour") remain in comments across 8 files and get fixed in phase 1.
- **One unit system at a time**: every displayed or spoken value goes through `ui/common/Units.kt` /
  `WorkoutFormat.kt` with the user's `useImperialUnits` setting. Imperial means mph, mi, min/mi, ft; metric means
  km/h, km, min/km, m. No screen, notification, voice cue or chart may mix them. Data stays metric in storage.
  Add `Units.formatElevation` and `Units.distanceFromDisplay` rather than converting inline.
- Reuse what exists: `ProfileChart`, `ProgressRing`, `Badge`, `RepeatButton`, `ValueStepper`, `Stat`,
  `NumberEditDialog`/`DurationEditDialog`, `segmentTitle`/`segmentSummary`, `SupportedRange.clampAndSnap`.
- Charts stay hand-drawn on Canvas like `ProfileChart` (no chart library).
- Each phase is its own branch and PR off `master`. Note `test/speed-and-countdown` has unmerged work
  (target-speed units, workout clock start) that phases 2 to 4 touch: merge it first or branch from it.

## Phase 1: Foundation (Expressive theme, unified Settings)

- `ui/theme/Theme.kt`: switch to `MaterialExpressiveTheme` with the expressive motion scheme; add `Type.kt`
  (type scale with tabular-figure numeral styles for metrics) and `Shapes.kt`. Keep `rememberColorScheme` and
  the theme presets as they are. Confirm the expressive APIs are stable in the BOM in use (2026.09.00) before
  relying on them; otherwise opt in per file.
- New `ui/common/Metric.kt`: one `MetricValue` composable (label, tabular value, unit) replacing the three
  near-duplicates `BigMetric`, `SmallMetric` (`ControlScreen.kt`) and `Stat` (`ActiveWorkoutScreen.kt`).
- Replace text glyphs (`⋮`, `−`, `+`) with `Icons` and add haptics to steppers and run controls
  (pattern already used in `WorkoutEditorScreen.kt`).
- Deletes: undo snackbar everywhere (as `WorkoutsScreen` does today); drop the confirm dialogs in
  `WorkoutDetailScreen.kt` and `SessionDetailScreen`.
- Unified Settings: rename `Route.WorkoutSettings` to `Route.Settings` (`ui/nav/Routes.kt`, `AppShell.kt`), add a
  settings action to the top bar of all three tabs, restyle `WorkoutSettingsScreen.kt` as M3 list sections, and add
  a **Treadmill** section (saved device, auto-reconnect, forget, supported speed/incline range read from
  `TreadmillState`). Remove `OverflowMenu` from `ControlScreen.kt`.
- EN-US comment sweep; README text updated to match moved settings.

Mock-ups are wireframes for layout and content, shown in imperial units; metric swaps every unit together.

**Settings** (one screen, gear icon on all three tabs)

```
┌──────────────────────────────────────┐
│ ←  Settings                          │
├──────────────────────────────────────┤
│ TREADMILL                            │
│  NordicTrack T6.5        Connected   │
│  Speed 0.5–10.0 mph · Incline 0–12 % │
│  Auto-reconnect                 (●─) │
│  Forget treadmill                    │
│ UNITS                                │
│  [ Miles ✓ ][ Kilometers ]           │
│ APPEARANCE                           │
│  [ System ✓ ][ Light ][ Dark ]       │
│  ◉ Wallpaper  ○ Ocean  ○ Forest  …   │
│ SHORTCUTS                  (phase 2) │
│  Speed    2.0  3.0  4.0  6.0    Edit │
│  Incline  0    2    5    10     Edit │
│ CUES                                 │
│  Beeps                          (●─) │
│  Voice announcements            (●─) │
│  Vibration                      (●─) │
│ WARMUP AND COOLDOWN DEFAULTS       › │
│ WEEKLY GOAL   3 workouts   (phase 6) │
│ HEALTH CONNECT                       │
│  Send workouts automatically    (─○) │
│ BACKUP                     (phase 7) │
│  Back up history   Restore           │
└──────────────────────────────────────┘
```

## Phase 2: Treadmill tab, shortcuts, notifications

- `ControlScreen.kt` redesign: speed and incline hero using `MetricValue`; connection shown as a compact status
  row that expands only when action is needed; secondary metrics rendered only when the treadmill reports them
  (fields are already nullable in `TreadmillData`); controls as expressive button groups with STOP kept dominant.
- `DevicePickerSheet.kt`: signal-strength bars instead of dBm, MAC address demoted to supporting text,
  last-used device marked.
- Custom shortcuts: `SettingsRepository.kt` gains three lists (speed shortcuts for mph, speed shortcuts for km/h,
  incline shortcuts) with today's values as defaults, so switching units never produces values like 3.1.
  Editor lives in Settings. Chips are clamped with `speedRange`/`inclineRange.clampAndSnap` and shown on the
  Treadmill tab and in `ActiveWorkoutScreen.kt`'s target tiles (via `engine.setSpeed`/`setIncline`).
- Notification permission: request `POST_NOTIFICATIONS` on the first Connect after Bluetooth permission is
  granted, with an inline explanation card if denied (same pattern as `PermissionCard`).
- Live Updates in `TreadmillConnectionService.buildNotification`: `NotificationCompat.ProgressStyle` with one
  segment per planned interval, `setRequestPromotedOngoing(true)`, short critical text (time left) for the
  status-bar chip, plus the `POST_PROMOTED_NOTIFICATIONS` manifest permission. Falls back to the current
  notification below API 36. Check the current promotion requirements in the Android docs when implementing.

**Treadmill tab** (connected; "Just run" arrives in phase 3)

```
┌──────────────────────────────────────┐
│ Treadmill                         ⚙  │
│ ● NordicTrack T6.5 · Connected     ⌄ │  ← compact; expands for Disconnect /
├──────────────────────────────────────┤    Choose another, or when action needed
│      SPEED              INCLINE      │
│                                      │
│       3.4                 2.0        │  ← display-size tabular numerals
│       mph                  %         │
│                                      │
│  0.42 mi    12:30    17:38 /mi       │  ← only metrics the treadmill reports
│  Distance   Time     Pace            │    (calories / heart rate appear if sent)
├──────────────────────────────────────┤
│ Speed                                │
│ ( − )      Target 3.4 mph      ( + ) │
│ [ 2.0 ] [ 3.0 ] [ 4.0 ] [ 6.0 ]      │  ← user-editable shortcuts
│                                      │
│ Incline                              │
│ ( − )       Target 2.0 %       ( + ) │
│ [ 0 ] [ 2 ] [ 5 ] [ 10 ]             │
├──────────────────────────────────────┤
│ [ ▶ Just run       ⌄ ] [ ⏸ Pause ]   │  ← ⌄ = set a time or distance goal
│ ┌──────────────────────────────────┐ │
│ │               STOP               │ │  ← error color, 72dp tall
│ └──────────────────────────────────┘ │
├──────────────────────────────────────┤
│   Treadmill    Workouts    History   │
└──────────────────────────────────────┘
```

**Treadmill tab** (not connected: status row expands, controls collapse)

```
┌──────────────────────────────────────┐
│ Treadmill                         ⚙  │
│ ┌──────────────────────────────────┐ │
│ │ ○ Not connected                  │ │
│ │   Last used: NordicTrack T6.5    │ │
│ │ [ Connect ]  [ Choose another ]  │ │
│ └──────────────────────────────────┘ │
│ ┌──────────────────────────────────┐ │
│ │ 🔔 Allow notifications           │ │  ← shown once, if denied
│ │ Stop the belt from the lock      │ │
│ │ screen while a workout runs.     │ │
│ │ [ Allow ]   Not now              │ │
│ └──────────────────────────────────┘ │
│   Speed, incline and controls        │
│   appear once a treadmill connects.  │
└──────────────────────────────────────┘
```

**Device picker** and **Live Update notification**

```
┌──────────────────────────────────────┐   Status bar chip:  ┌──────────┐
│ Nearby treadmills              ◌     │                     │ 🏃 1:42  │
│                                      │                     └──────────┘
│ NordicTrack T6.5           ▂▄▆█      │   Notification / lock screen:
│ Last used · C4:7C:8D:…               │   ┌────────────────────────────────┐
│ ──────────────────────────────────── │   │ Rolling Hills                  │
│ FS-A1B2C3                  ▂▄▁▁      │   │ Interval 3 of 10 · Hill        │
│ E0:5A:1B:…                           │   │ 1:42 left · 3.2 mph            │
│                                      │   │ ▬▬ ▬▬ ▬▭ ▭▭ ▭▭ ▭▭ ▭▭ ▭▭ ▭▭ ▭▭   │
│ Don't see yours? Turn it on and      │   │ Pause    Stop belt  Disconnect │
│ close other apps connected to it.    │   └────────────────────────────────┘
└──────────────────────────────────────┘
```

## Phase 3: Segment types and Quick start

- Model (`workout/model/Workout.kt`): `Segment.durationSec` becomes optional and `distance` (in the workout's
  `units`: miles for mph files, km for km/h files) is added. Neither set means open-ended ("until I skip").
  `VERSION = 2`; the importer in `workout/io/` keeps accepting version 1. Extend `WorkoutJsonTest`.
- `WorkoutPlan.kt`: `PlannedSegment` gains `distanceMeters: Double?` and `open: Boolean` (defaulted, so stored
  session JSON still decodes); `durationSec` becomes an estimate for distance segments; plan exposes `hasOpenSegment`.
- `WorkoutEngine.kt` (`tick`, `enterSegment`, `closeSegment`) and `WorkoutRunState.Active`: segment completion by
  distance or by skip; `segmentProgress`/remaining expressed in distance where relevant; total remaining hidden
  when an open segment is ahead. Extend `WorkoutEngineTest`.
- Editor (`ui/editor/`): per-segment type selector (Time / Distance / Open). `ProfileChart`, `segmentSummary`,
  `WorkoutCues` voice text, the run screen ring and the notification all handle the new types in the user's units.
- Quick start: a **Just run** action on the Treadmill tab builds a transient one-segment workout (open-ended, or
  with a time or distance goal) at the current target speed and starts it through
  `WorkoutEngine.start(workoutId = null, ...)`. That reuses recording, History, the summary screen, the
  notification and Health Connect export unchanged. Speed changes in a free run are not flagged "adjusted".
  The Treadmill tab's Start/Pause/STOP then act on that run.

**Editor: segment type** (expanded interval) and **Just run goal sheet**

```
┌──────────────────────────────────────┐   ┌──────────────────────────────────┐
│ ═  Interval 2 · Hill               ⌃ │   │ Just run                         │
│ Ends after                           │   │                                  │
│ [ Time ][ Distance ✓ ][ When I skip ]│   │ Goal                             │
│                                      │   │ [ None ✓ ][ Time ][ Distance ]   │
│ Distance   ( − )   0.50 mi   ( + )   │   │                                  │
│ Speed      ( − )   3.2 mph   ( + )   │   │ (Time)      ( − )  30:00  ( + )  │
│ Incline    ( − )   6 %       ( + )   │   │ (Distance)  ( − )  2.00 mi ( + ) │
│ ≈ 9:23 at this speed                 │   │                                  │
└──────────────────────────────────────┘   │ Starts at 3.4 mph · 2.0 %        │
                                           │ [          ▶ Start           ]   │
                                           └──────────────────────────────────┘
```

## Phase 4: Run screen and adaptive layouts

- Glanceable mode in `ActiveWorkoutScreen.kt`: toggle in the top bar (remembered in settings) that shows only time
  left, speed, incline and next interval in display-size type at high contrast, with 72dp+ controls. Touch lock:
  hold to unlock; **Pause stays active while locked**.
- Landscape/expanded run layout: ring and timer on one side, targets and controls on the other, chosen by window
  size class.
- Add `material3-adaptive` and `adaptive-navigation3`; use the list-detail scene strategy in `AppShell.kt`'s
  `NavDisplay` so Workouts + WorkoutDetail and History + SessionDetail show side by side on wide windows.
  Cap content width on Settings, the editor and the Treadmill tab.

**Run screen: standard** (existing layout, restyled; shortcuts added) and **glanceable mode**

```
┌──────────────────────────────────────┐   ┌──────────────────────────────────┐
│ ⌄  Rolling Hills              👁  🔒 │   │ ⌄  Rolling Hills          ▦  🔒  │
│ ▂▂▆▆▃▃▆▆▃▃▆▆▃▃▆▆▂▂   profile         │   │ ▬▬▬▬▬▬▬▬▬▭▭▭▭▭▭▭▭▭▭▭▭▭▭▭▭▭▭▭▭▭▭  │
│ Elapsed 12:30         Remaining 22:30│   │                                  │
│           ╭────────────╮             │   │ INTERVAL 3 OF 10 · HILL          │
│           │INTERVAL 3/10│            │   │                                  │
│           │    1:42    │             │   │           1:42                   │  ← largest
│           │    Hill    │             │   │                                  │    type on
│           ╰────────────╯             │   │    3.2            6.0            │    screen
│ ┌───────────────┐ ┌────────────────┐ │   │    mph             %             │
│ │ Speed         │ │ Incline        │ │   │                                  │
│ │ 3.2 mph       │ │ 6.0 %          │ │   │ Next: Flat · 2:00 · 3.4 mph · 1 %│
│ │ Target 3.2    │ │ Target 6       │ │   │                                  │
│ │ ( − )   ( + ) │ │ ( − )   ( + )  │ │   │ ┌──────────────────────────────┐ │
│ │ 2.0 3.0 4.0 … │ │ 0  2  5  10    │ │   │ │           ⏸  PAUSE           │ │  ← 96dp,
│ └───────────────┘ └────────────────┘ │   │ └──────────────────────────────┘ │    works
│ Up next: Flat · 2:00 · 3.4 mph · 1 % │   │   ( − ) speed ( + )   ⏭   ⏹     │    when
│ 0.71 mi   17:38 /mi   84 kcal        │   └──────────────────────────────────┘    locked
│ ──────────────────────────────────── │   👁 / ▦ switch views.  🔒 locks every
│    ( ⏹ )      (  ⏸  )      ( ⏭ )     │   control except Pause; hold 🔒 to unlock.
└──────────────────────────────────────┘
```

**Run screen: landscape** (phone on the console)

```
┌──────────────────────────────────────────────────────────────────────────┐
│ ⌄ Rolling Hills   ▬▬▬▬▬▬▬▬▬▭▭▭▭▭▭▭▭▭▭▭▭▭▭▭▭   12:30 / 35:00        👁  🔒 │
├───────────────────────────────┬──────────────────────────────────────────┤
│        ╭──────────────╮       │   SPEED                 INCLINE          │
│        │ INTERVAL 3/10│       │   3.2 mph               6.0 %            │
│        │     1:42     │       │   ( − )   ( + )         ( − )   ( + )    │
│        │     Hill     │       │   2.0  3.0  4.0  6.0    0   2   5   10   │
│        ╰──────────────╯       │                                          │
│ Next: Flat · 2:00 · 3.4 mph   │   ( ⏹ )        (   ⏸   )         ( ⏭ )   │
└───────────────────────────────┴──────────────────────────────────────────┘
```

**Tablet / unfolded: list-detail** (Workouts shown; History works the same way)

```
┌────┬───────────────────────────┬──────────────────────────────────────────┐
│ 🏃 │ Workouts          🔍  ⚙   │ Rolling Hills                    ✎   ⋮  │
│Trd │ ┌───────────────────────┐ │ Alternate climbs and flats…             │
│    │ │ Rolling Hills      ★  │ │ 30 min · 10 intervals · ≈1.6 mi         │
│ ▣  │ │ ▂▆▃▆▃▆▃▆▃▆▂           │ │ ▂▂▆▆▃▃▆▆▃▃▆▆▃▃▆▆▃▃▆▆▂▂                  │
│Wrk │ └───────────────────────┘ │ Segments                                │
│    │ ┌───────────────────────┐ │ ▍Warmup · 5:00 · 2.0 mph · 0 %          │
│ ◷  │ │ HIIT 30/30            │ │ ⟳ Repeat 5×                             │
│Hst │ │ ▂█▂█▂█▂█▂█▂           │ │  ▍Hill · 2:00 · 3.2 mph · 6 %           │
│    │ └───────────────────────┘ │  ▍Flat · 2:00 · 3.4 mph · 1 %           │
│    │                           │ [            ▶ Start workout          ] │
└────┴───────────────────────────┴──────────────────────────────────────────┘
```

## Phase 5: Workout library

- Room migration 1 to 2 (`data/db/AppDatabase.kt`): `workouts.favorite INTEGER NOT NULL DEFAULT 0`. Use an
  auto-migration if `app/schemas/.../1.json` is checked in; otherwise a manual `Migration`.
- `WorkoutsScreen.kt` / `WorkoutsViewModel.kt`: search field, sort (recent, name, duration), favorite toggle on
  cards with favorites pinned first, and a "Recently used" row driven by the existing `lastUsedAt`.

**Workouts tab**

```
┌──────────────────────────────────────┐
│ Workouts                    📂    ⚙  │
│ ┌──────────────────────────────────┐ │
│ │ 🔍 Search workouts               │ │
│ └──────────────────────────────────┘ │
│ [ My workouts (7) ✓ ][ Presets ]     │
│ Sort: Recent ⌄                       │  ← Recent · Name · Duration
│                                      │
│ Recently used                        │
│ ┌────────────┐ ┌────────────┐ ┌───── │  ← horizontal row
│ │ Rolling Hi…│ │ HIIT 30/30 │ │ 12-3 │
│ │ ▂▆▃▆▃▆▂    │ │ ▂█▂█▂█▂    │ │ ▂▆▆▆ │
│ └────────────┘ └────────────┘ └───── │
│                                      │
│ ┌──────────────────────────────────┐ │
│ │ Rolling Hills              ★   ⋮ │ │  ← ★ favorites sort first
│ │ Alternate climbs and flats…      │ │
│ │ ▂▂▆▆▃▃▆▆▃▃▆▆▃▃▆▆▂▂               │ │
│ │ 30 min · 10 intervals · ≈1.6 mi  │ │
│ └──────────────────────────────────┘ │
│ ┌──────────────────────────────────┐ │
│ │ Tempo 5K                   ☆   ⋮ │ │
│ │ ▂▂▇▇▇▇▇▇▇▇▇▇▂▂                   │ │
│ │ 3.1 mi · 3 intervals · ≈38 min   │ │  ← distance-based workout
│ └──────────────────────────────────┘ │
│                      [ + New workout ]│
└──────────────────────────────────────┘
```

## Phase 6: History and insights

- New pure, unit-tested `data/HistoryStats.kt`: weekly/monthly totals, streak, elevation gain (from sample
  speed and incline), splits, and bests found with a sliding window over `Session.samples`.
- `SessionDetailScreen` and `WorkoutSummary.kt`: speed/incline-over-time chart from samples, average pace,
  elevation gain, and splits per mile **or** per km according to the setting.
- `HistoryScreen.kt`: trends card (weekly/monthly bar chart with a time/distance switch) and streak.
- Goals: weekly goal (workouts, time or distance; stored metric, edited in the user's units) in
  `SettingsRepository.kt`, shown as a `ProgressRing` on the week card.
- Records: longest, farthest, and fastest 1 mi / 3 mi (imperial) or 1 km / 5 km (metric); never both sets.

**History tab** and **session detail** (Export / Share arrive in phase 7)

```
┌──────────────────────────────────────┐   ┌──────────────────────────────────┐
│ History                           ⚙  │   │ ←  Rolling Hills        ⤴   🗑   │
│ ┌──────────────────────────────────┐ │   │ Nov 9, 2026, 7:12 AM  [Completed]│
│ │ This week            🔥 4 weeks  │ │   │ ┌──────────────────────────────┐ │
│ │  ╭───╮   2 of 3 workouts         │ │   │ │ 30:02   1.62 mi  18:32 /mi   │ │
│ │  │ ◔ │   1:04 h · 3.4 mi         │ │   │ │ Time    Distance Avg pace    │ │
│ │  ╰───╯   Goal: 3 workouts        │ │   │ │ 3.2 mph 212 kcal 148 ft      │ │
│ └──────────────────────────────────┘ │   │ │ Avg spd Calories Elev. gain  │ │
│ ┌──────────────────────────────────┐ │   │ └──────────────────────────────┘ │
│ │ Trends   [ Distance ✓ ][ Time ]  │ │   │ Speed and incline                │
│ │          [ Weeks ✓ ][ Months ]   │ │   │ mph ┌────────────────────────┐ % │
│ │ mi                               │ │   │  4  │   ╭─╮  ╭─╮  ╭─╮  ╭─╮   │ 6 │
│ │ 6│         █                     │ │   │  3  │╭──╯ ╰──╯ ╰──╯ ╰──╯ ╰─╮ │ 3 │
│ │ 4│   █     █  █     ▓            │ │   │  2  │╯ ░░   ░░   ░░   ░░   ╰│ 0 │
│ │ 2│█  █  █  █  █  █  ▓            │ │   │     └────────────────────────┘   │
│ │  └─────────────────────          │ │   │      0    10    20    30 min     │
│ │   Sep 28 … Nov 2  This wk        │ │   │      ── speed   ░░ incline       │
│ └──────────────────────────────────┘ │   │ Splits                           │
│ ┌──────────────────────────────────┐ │   │  Mile 1        18:40    3.2 mph  │
│ │ Records                          │ │   │  Mile 2 (0.62) 11:22    3.3 mph  │
│ │ Longest      45:10    Oct 12     │ │   │ [ ▶ Run again ] [ Health Connect]│
│ │ Farthest     3.10 mi  Oct 12     │ │   │ Segments                         │
│ │ Fastest 1 mi 14:52    Nov 2      │ │   │  Warmup            5:00  2.0 mph │
│ │ Fastest 3 mi 47:30    Oct 12     │ │   │  Hill   [Adjusted] 2:00  3.1 mph │
│ └──────────────────────────────────┘ │   │  …                               │
│ November 2026                        │   └──────────────────────────────────┘
│ ┌──────────────────────────────────┐ │   ⤴ opens: Export (TCX · CSV · FIT)
│ │ Rolling Hills        [Completed] │ │             Share image
│ │ Nov 9, 7:12 AM                   │ │
│ │ 30:02 · 1.62 mi · 212 kcal       │ │
│ └──────────────────────────────────┘ │
└──────────────────────────────────────┘
```

## Phase 7: Export, share, backup

- `data/export/`: TCX and CSV writers first (CSV column headers in the user's units; TCX is metric by spec),
  then a small hand-written FIT encoder (file_id, record, lap, session, activity messages + CRC). FIT is the
  riskiest piece: validate output against Strava/Garmin import before shipping it.
- Session detail: Export (via `CreateDocument`, as workouts do) and Share (summary image rendered from a
  composable through a graphics layer, shared with a `FileProvider` added to the manifest).
- Settings: back up and restore all sessions and workouts as one JSON file, reusing the `kotlinx.serialization`
  models and the import flow in `AppViewModel`.

## Verification

- After every phase: `./gradlew testDebugUnitTest` (existing engine, parser, repository, settings and view-model
  tests stay green; new logic gets tests next to them in `app/src/test`) and `./gradlew assembleDebug`.
- On device with the real treadmill: connect, manual control, a preset workout end to end, Quick start (open,
  timed, distance), pause on the treadmill, connection drop mid-run, notification actions and the Live Update chip.
- Units check for every changed screen: switch the setting and confirm no screen, notification, voice cue, chart
  axis, split, record or CSV header shows the other system.
- Design check: light and dark, wallpaper theme and one preset, 200% font scale, TalkBack labels on new controls,
  portrait and landscape, and a tablet/foldable emulator for the list-detail panes.
- Data check: upgrade an install with existing workouts and sessions through the Room migration; import a
  version 1 workout file; open old sessions in the new detail screen.
- Text check: search the diff for British spellings before each PR.
