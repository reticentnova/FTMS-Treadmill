# FTMS Treadmill: Programs

## Context

A program is an ordered set of workouts, grouped into weeks, that builds toward a goal. Couch to 5k is the model:
nine weeks, three runs a week, ending with 30 minutes of nonstop running. The user approved the concept in
`docs/ui-prototype/programs.html` and chose **option B, "Today comes first"**:

- a **Today** card on the Treadmill tab that always shows the next run of the active program,
- a fourth **Programs** tab with the program, its progress wall and a month calendar,
- a builder where each week gets its workouts from a multi-select picker,
- run days with an optional reminder notification,
- a short celebration after each program run, before the regular summary.

Option A's multi-select on the Workouts tab and its "move out of My workouts" are **not** part of this. The
builder's picker is the only way to add several workouts at once. Each workout's ⋯ menu gets one new item,
**Add to program**.

The UI term is **Programs**. The code already uses `WorkoutPlan` and `PlannedSegment` for the expanded segments of
one workout, so new types use `Program` and never `Plan`.

## Decisions

1. **Programs hold copies of workouts, not links.** Each program item stores the workout JSON at the time it was
   added (the same `ftms-workout` format sessions already store) plus the library id it came from, if any. Editing
   or deleting a library workout never changes or breaks a program mid-way, and presets need no library entries.
   Editing a run inside a program edits only that copy.
2. **One active program.** Only the active program drives the Today card and reminders. Starting another program
   asks whether to pause the current one. A paused program keeps its progress and its calendar, with no reminders.
3. **Order beats dates.** The next run is always the first item not done, whatever its date. Later runs can't be
   started from the calendar until the earlier ones are done. They can still be opened and marked as done.
4. **Planned dates are stored, not recomputed on every read.** Each item has a `plannedDate`. One pure function,
   `ProgramScheduler.reflow`, assigns dates from the run days, and it runs only when something changes: the
   schedule is saved, a run is moved, a run is finished, a week is repeated, or the user accepts "Move the plan
   back". The calendar, the Today card and reminders all read the stored dates.
5. **Rest days are advice, not rules.** `reflow` places each run on the next run day at least one day after the
   previous one. Picking back-to-back run days shows a warning, but it is allowed.
6. **A run counts as done** when its session ends with `EndReason.COMPLETED`. If it ends early, the summary offers
   **Count it as done**. The user can also mark any run as done or not done by hand, for runs done without the app.
7. **Missing a run never resets anything.** When the next run's date has passed, the Today card and program screen
   say the run is waiting and offer **Move the plan back**. That reflows the remaining runs from today. Doing
   nothing is fine too: the next run stays the next run.
8. **Reminders use inexact alarms.** `AlarmManager.setWindow` with a 10-minute window needs no exact-alarm
   permission. Only the next reminder is ever scheduled. No WorkManager dependency.

## Rules that apply to every phase

- **US English and one unit system at a time.** These rules from `docs/improvement-plan.md` still apply.
  Notification text, the celebration and the calendar go through `Units.kt` and `WorkoutFormat.kt` like every
  other screen. Program data stays metric in storage, and workout JSON keeps its own `units`.
- **Dates use `java.time.LocalDate`**, stored as epoch days. A `Clock` is injected so tests can pick "today".
  Week starts follow the device locale (`WeekFields.of(Locale.getDefault())`) for the calendar and the week strip.
- **Reuse what exists:** `ProfileChart` (the belt profile) for wall cells and pickers, `SegmentedToggle`,
  `ValueStepper`, the undo snackbar, and the `ListDetailSceneStrategy` already used by Workouts and History.
- **The wall is hand-drawn on Canvas** like `ProfileChart`, with no chart library. Gray cells use `outlineVariant`,
  done cells use the palette's speed and incline colors, and the next cell gets a 2 dp speed-color outline.
- **Each phase is its own branch and PR off `master`.**

## Data model

New Room entities. The database goes to **version 3** with an `AutoMigration(2, 3)`: two new tables and one new
nullable column.

```kotlin
@Entity(tableName = "programs")
data class ProgramEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val goal: String?,
    val presetId: String?,          // e.g. "couch_to_5k" when started from a bundled program
    val status: String,             // ACTIVE, PAUSED, FINISHED
    val runDays: Int,               // bitmask, bit 0 = Monday … bit 6 = Sunday (java.time DayOfWeek order)
    val reminderMinute: Int?,       // minutes after midnight; null = no reminder
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "program_items",
    foreignKeys = [ForeignKey(ProgramEntity::class, ["id"], ["programId"], onDelete = CASCADE)],
    indices = [Index("programId")])
data class ProgramItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val programId: Long,
    val week: Int,                  // 0-based week index; order within a week is `position`
    val position: Int,
    val displayWeek: Int,           // week number shown; a repeated week keeps its number
    val isRepeat: Boolean,          // shown as "Week 5 again" (from strings.xml, not stored text)
    val workoutJson: String,        // copy of the workout, ftms-workout format
    val sourceWorkoutId: Long?,     // library workout it was copied from, if any
    val plannedDate: Long?,         // epoch day; null when the program has no run days
    val doneAt: Long?,              // wall time it was marked done
    val sessionId: Long?,           // the run that completed it, if any
    val milestone: String?,         // line shown after this run, from the preset file
)
```

`SessionEntity` gains `programItemId: Long?` (default null), so History can label a run "Couch to 5k, week 5,
run 3", and deleting a session can offer to clear the item's done mark.

Domain types live in `workout/model/Program.kt`: `Program`, `ProgramItem`, `ProgramStatus`, `RunDays` (a value
class over the bitmask), and `ProgramProgress` (done count, total, next item, current week, `isBehind`).

**Program file format** (`ftms-program`, version 1), used for bundled presets and for Export in the program's menu:

```json
{
  "format": "ftms-program", "version": 1,
  "name": "Couch to 5k", "goal": "Run 30 minutes without stopping",
  "runDays": ["MONDAY", "WEDNESDAY", "FRIDAY"], "reminder": "6:30",
  "weeks": [
    { "runs": [ { ...ftms-workout... }, { ... }, { ... } ] },
    { "repeat": 3, "run": { ...ftms-workout... } }
  ]
}
```

`{"repeat": 3, "run": …}` covers the weeks where all three runs are the same, so the Couch to 5k file stays short.
`workout/io/ProgramJson.kt` reads, writes and validates the format, reusing `WorkoutJson.validate` for each run.

An exported file holds the plan only: no dates, progress or status. A repeated week is left out, because repeating
is one runner's pace and not part of the plan, unless its runs were changed; then it becomes a week of its own.
Opening a program file, or importing it on the Workouts or Programs tab, adds it as a new paused program, so the active program
and reminders stay as they are.

## Phase 1: Model, scheduler and the Couch to 5k preset

- `data/db/AppDatabase.kt`: the entities and `ProgramDao` above, version 3, auto-migration, and the exported schema
  `schemas/…/3.json`.
- `workout/model/Program.kt` and `workout/io/ProgramJson.kt` as above.
- **`workout/ProgramScheduler.kt`**, pure functions only:
  - `reflow(items, runDays, from: LocalDate, startWith: LocalDate?)` assigns dates to the items not yet done, in
    order, from `from`. Each one lands on the next run day at least one day after the previous run, or on
    `startWith` for the first. Done items keep their dates.
  - `move(items, item, to)`: the item gets `to`, and the items after it reflow from `to`.
  - `repeatWeek(items, week)`: inserts copies of that week's items right after it, marked as repeats ("Week n again"), then
    reflows.
  - `progress(items, today)` returns a `ProgramProgress`.
- **`data/ProgramRepository.kt`**: observe programs and items, create from a preset or from builder input,
  activate or pause (keeping one active), mark done or not done, move, repeat a week, save the schedule, delete
  with undo, and `nextReminder(now)` for phase 5. Every change that affects dates calls `ProgramScheduler` and
  writes the result in one transaction.
- **Preset**: `assets/programs/couch_to_5k.json`, built from the NHS plan exactly as in the concept's sample
  program. Every run has a 5-minute warm-up walk at 3.3 mph and a 5-minute cool-down walk at 3.0 mph. Runs are at
  4.8 mph and walk breaks at 3.3 mph, all at 1% incline, in mph units. Segment names are "Run" and "Walk", and each
  workout's description is the sample's one-liner.
  - Weeks 1–4 and 7–9 repeat one run three times.
  - Weeks 5 and 6 have three different runs.
  - Run times are 28:30, 29:00, 25:00, 31:30, 31:00/31:00/30:00, 34:00/33:00/35:00, 35:00, 38:00, 40:00.
- **Remove `assets/presets/06_couch_to_5k_w1.json`.** It is an older version of week 1 (8 repeats, different
  speeds) that the program replaces. Existing users keep any copy they saved to My workouts.
- `data/Backup.kt`: `BackupFile` version 2 adds `programs` (each with its items and done state). Version 1 files
  still restore.
- **Tests**:
  - `ProgramSchedulerTest`: Mon/Wed/Fri from a Friday, back-to-back run days, a single run day, moving a run
    forward and back, repeating a week, a missed run, and a reflow across a DST change and across a year boundary.
  - `ProgramJsonTest`: the bundled Couch to 5k decodes to 27 runs, and every run's total time matches the NHS
    table.
  - `BackupJsonTest`: round-trips version 2 and still reads version 1.

## Phase 2: Programs tab

- `ui/nav/Routes.kt`: add `Route.Programs` (top level) and `Route.ProgramBuilder(programId: Long? = null)`.
  `isTopLevel` includes `Programs`. `AppShell.kt` adds the tab between Workouts and History with a stairs icon,
  `Icons.Outlined.Stairs`, or a custom vector if that icon isn't in the extended set.
- **`ui/programs/ProgramsScreen.kt` and `ProgramsViewModel.kt`.** The tab opens on the active program, or on the
  most recently updated one when none is active. The top-bar title is a dropdown that lists all programs plus
  **New program** and **Start Couch to 5k** (shown while no program from that preset exists). Content, top to
  bottom:
  - Name, goal and a status chip: On track, 1 run behind, Paused, Not scheduled, or Finished.
  - The ruler: one tick per run, grouped by week.
  - "Missed" banner with **Move the plan back** and **Run it now**, when behind.
  - **Up next** tile with Start.
  - Schedule row (run days and reminder time) that opens the schedule sheet.
  - Month calendar with previous/next month. Run days are marked done, planned or missed, and today has an
    outline. Tapping a run day opens the run sheet.
  - **All runs**: the wall.
  - ⋯ menu: Edit program, Pause or Make active, Restart from week 1, Delete (with undo).
- **Wall** (`ui/programs/ProgramWall.kt`): one row per week with its label, then the runs as `ProfileChart` cells.
  More than three runs in a week wrap to another row. Tapping a cell opens the run sheet. Each cell has a content
  description such as "Week 5, run 3, up next, Friday, December 18".
- **Run sheet**: name, date, length and profile, then:
  - Start, only for the next run.
  - **Move to** chips for the next five days. Moving a run shifts the runs after it.
  - Mark as done / Mark as not done.
  - Repeat this week.
  - Edit this run, which opens the existing editor on the item's copy.
- **Schedule sheet**: weekday chips in locale order, the back-to-back warning, a Remind me switch with a time
  stepper in 15-minute steps, and a preview of the next four runs' dates. Save reflows from today.
- **Empty state** (no programs): a short explanation, **Start Couch to 5k** and **Build your own**.
- On wide windows the tab uses list-detail: programs on the left, the selected program on the right.

**As built.** Phase 2 also took the start path from phase 4, so Start on this tab counts: `programItemId` runs
through `Msg.Start`, `WorkoutRunState.Active` and `Session`, and `data/ProgramRunRecorder.kt` marks the run done
when a session with it ends `COMPLETED`. `ProgramRepository.restart` was added for Restart from week 1. These moved
to phase 3, because they need the builder: `Route.ProgramBuilder`, Edit program, Edit this run, New program in the
dropdown, and Build your own in the empty state. List-detail on wide windows is not built; the tab is one column.
The wall uses `BeltProfile` with a new `tint` parameter (gray for runs not reached yet) rather than `ProfileChart`.

## Phase 3: Builder and Add to program

- **`ui/programs/ProgramBuilderScreen.kt`** (new or edit), saved as a draft in its ViewModel:
  - Name and goal fields.
  - Week blocks, each with its runs as rows (handle, mini profile, name, remove), using the `reorderable` library
    already in use to drag within and between weeks. Up/down buttons move a run to the week before or after, for
    accessibility.
  - **Add workouts** in each week opens the picker. **Add a week** sits below the last week.
  - Run days and Remind me at the bottom. Saving with run days picks the start date: the first run day from today.
- From phase 2: `Route.ProgramBuilder`, Edit program in the ⋯ menu, Edit this run in the run sheet, New program
  in the title dropdown, and Build your own in the empty state.
- **Picker sheet**: search, then My workouts and Presets as sections. Each row has a checkbox, mini profile, name
  and length. Picks are numbered in tap order, and the button reads "Add 3 workouts".
- **Add to program** in each workout's ⋯ menu (`WorkoutsScreen.kt` and `WorkoutDetailScreen.kt`) opens a small
  sheet: choose a program and a week (the last week, or a new week), or **New program**, which opens the builder
  with that workout in week 1.
- Editing a program that has done runs keeps them. Removing a done run asks for confirmation, because it also
  removes it from progress. Its session stays in History.

**As built.** `Route.ProgramBuilder(programId, workoutId, presetId)` opens the builder to edit a program or to
build a new one, optionally starting with a workout in week 1. Week headers are drop targets, so a run can be
dragged into another week; each run's menu also has Move to the week before / after and Remove. Add workouts sits
in each week's header. Run days and Remind me share `ScheduleFields.kt` with the schedule sheet. A new program
becomes active only when no other program is; otherwise it is saved paused and the Programs tab opens on it.
Repeat weeks keep their "again" label in the builder, but the builder cannot create them. The draft lives in the
ViewModel and is lost if Android ends the process. Edit this run opens the workout editor on that run's copy
(`Route.Editor(programItemId)`). The repository gained `update`, `updateRunWorkout`, `addRuns` and `getItem`, with
the renumbering in the pure `workout/ProgramEdit.kt` (tested in `ProgramEditTest`).

## Phase 4: Running a program workout, Today card and celebration

- **Start path** (built in phase 2, see above): `WorkoutEngine.start` and `Msg.Start` gain `programItemId: Long?`. `WorkoutRunState.Active` and
  `Session` carry it, and `HistoryRepository.insert` stores it. After the session is saved with `COMPLETED`, the
  engine calls `ProgramRepository.complete(itemId, sessionId)`, which marks the item done and reflows. If the run
  was behind schedule, the reflow starts the next run on the next run day after today. `markUsed` is skipped for
  program runs, since they have no library id.
- **Today card** (`ui/control/TodayCard.kt` on `ControlScreen.kt`), shown only when a program is active:
  - Program name and "Week 5 of 9".
  - A headline: "Today", "Tomorrow", "Next run on Mon, Dec 21", or "Wednesday's run is waiting".
  - The run name and length, its description and profile.
  - A week strip in locale order showing done, planned, missed and rest days, with today outlined.
  - **Start** and **Not today**. Not today opens move chips for today plus the next three days, and moving shifts
    the runs after it. When the next run isn't until a later day, the button reads **Move to today**.
  - Start reconnects to the last treadmill if needed, as `WorkoutDetailViewModel.connect` does, and refuses
    while another workout is running.
  - When the program is finished, the card shows the finish once and then goes away.
- **Celebration** (`ui/run/ProgramMoment.kt`): when a finished session has a `programItemId`, the summary opens on
  this screen first:
  - Status chip, a headline and a lead line. The headline priority is: program finished, a milestone from the
    preset (week 5 run 3, week 9 run 3), week complete, then "Week 5, run 3 done".
  - Ruler and done count.
  - The wall with the new cell filling left to right over about 1 second, followed by its check mark. Reduced
    motion shows it filled at once.
  - Time, distance, and runs done this week.
  - The next run and its reminder.
  - **Summary** opens the regular `WorkoutSummary`, and **Done** closes.

  An early end shows **Count it as done** here instead of the fill. Finishing the whole program offers an optional
  graduation run: a 5-minute warm-up, then a run that ends at 3.1 mi or 5 km at any pace. It is added as one more
  week.
- **History**: session rows and session detail show "Couch to 5k: Week 5, run 3" under the name when
  `programItemId` is set.
- **Milestones** are optional preset data: the program file can give any run a `milestone` line. Couch to 5k marks
  week 5 run 3 ("That was your first run without a walk break.") and week 9 run 3.
- **Tests**:
  - `WorkoutEngineTest`: a completed program run marks its item done, and an early end does not.
  - `ControlViewModelTest`: the Today card state for on track, behind, and next run later.

**As built.** The Today card has its own `TodayViewModel` rather than growing `ControlViewModel`, and its rules
(headline, week strip, move days, celebration headline, graduation run) are pure functions in
`workout/ProgramToday.kt`, tested in `ProgramTodayTest` in place of the planned `ControlViewModelTest`. Not today
offers the three days after today. The card hides while a workout runs. The finished card shows until its Done is
tapped, tracked by the `program_finish_seen` setting. The celebration is `ui/run/ProgramMoment.kt` with
`ProgramMomentViewModel`; it waits for the recorder to mark the run done before it shows, and its headline is fixed
when the run is first seen done. The next-run tile shows the reminder time but makes no promise of a notification
until phase 5. The graduation run copies the last run's walk, run and cool-down speeds, ends at 3.1 mi or 5 km
following the units setting, and makes the program active again. Discard on the workout summary also undoes the
program run it counted. History shows the program line on session rows and session detail, in the primary color;
a session whose program was deleted shows no line.

## Phase 5: Reminders

- New channel **Program reminders** (default importance), created in `FtmsApp` next to the connection channel.
- **`service/ProgramReminders.kt`**:
  - `schedule()` asks `ProgramRepository.nextReminder(now)` for the active program's next undone run with a
    planned date and a reminder time, and sets one `setWindow` alarm. It cancels the alarm when there is none.
  - It runs after every program change, after each completed run, at app start, and from the receiver below.
- **`service/ProgramReminderReceiver.kt`** (exported = false), registered for:
  - the alarm, which posts the reminder if the run still isn't done and then schedules the next one,
  - `BOOT_COMPLETED` (adds the `RECEIVE_BOOT_COMPLETED` permission),
  - `TIME_SET` and `TIMEZONE_CHANGED`, which reschedule.
- **Notification**:
  - Title "Week 5, run 3 is today", body "30 minutes. 20 minutes without stopping."
  - Actions **Open** (Treadmill tab, Today card) and **Remind me in an hour**, which reposts once.
  - A run that is already done never triggers a reminder.
  - A missed run gets one notification at the reminder time the next day, "Wednesday's run is still waiting",
    then nothing more until the plan moves.
- **Permission**: turning on Remind me while notifications are denied requests `POST_NOTIFICATIONS`. Move the request
  `ControlScreen.kt` already makes into a shared helper in `ui/common` so both places use it. If it's refused, the switch turns off and a line explains how to enable it in
  Settings.
- **Settings**: a **Programs** section with "Program reminders", one switch that silences all reminders without
  changing each program's time.
- **Tests**: `ProgramRepository.nextReminder` with a fake clock. It finds no reminder for a done run, a paused
  program or a program without a reminder time, and it picks the right run the day after a missed one.

**As built.** The rule that picks the next reminder is the pure `workout/ProgramReminderPlan.kt`, tested in
`ProgramReminderPlanTest` in place of a `ProgramRepository.nextReminder` test. `ProgramReminders` keeps one alarm in
step by watching programs and settings for as long as the process lives, so every change, completed run and app
start reschedules without separate calls. Alarms use a 5-minute window. The receiver handles the alarm, the snooze
and the snoozed alarm (which reposts without a snooze action), plus boot, clock and time zone changes. A posted
reminder is cleared as soon as its run is done or stops being next. Open goes to the Treadmill tab. The permission
request is the shared `ui/common/NotificationPermission.kt`, used by the Treadmill tab and the Remind me switch; a
refused request leaves the switch off, and if notifications are turned off later, a note under the switch offers
Open Settings.

## Not in this plan

- More preset programs: a 10k bridge, a walking plan, an incline plan.
- Moving workouts out of My workouts, and multi-select on the Workouts tab (the user chose the builder picker).
- Wear OS, widgets, and calendar app sync.

## Verification

- Unit tests above, plus the Room migration from version 2 to 3 checked with `MigrationTestHelper` against the
  exported schemas.
- On the phone: start Couch to 5k, run week 1 run 1 on the real treadmill to completion, and check that the wall,
  the Today card, History's label and the next reminder all update. Then:
  - miss a day by setting the device date forward, and check the waiting state and Move the plan back,
  - turn reminders on and confirm one notification arrives at the set time,
  - reboot and confirm the reminder still arrives.
- Switch units and theme on every new screen. No screen, notification or celebration may mix units.
