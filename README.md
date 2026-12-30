# FTMS Treadmill

An Android app for controlling a Bluetooth treadmill that supports the **Fitness Machine Service (FTMS)** standard. Connect your phone to the treadmill to see live stats, set speed and incline, and run interval workouts that change speed and incline for you. Finished workouts are saved to your history and can be sent to Health Connect.

<p align="center">
  <img src="docs/screenshots/control.png" width="240" alt="Treadmill control screen">
  <img src="docs/screenshots/workouts.png" width="240" alt="Workouts list">
  <img src="docs/screenshots/detail.png" width="240" alt="Workout detail">
</p>

## Requirements

- An Android phone running **Android 12 (API 31) or newer** with Bluetooth Low Energy.
- A treadmill that advertises the Bluetooth **FTMS** service. Many recent treadmills do. If yours only works with its maker's own app, it probably doesn't support FTMS.
- Optional: [Health Connect](https://play.google.com/store/apps/details?id=com.google.android.apps.healthdata), if you want to share workouts with apps like Google Fit or Samsung Health.

## Getting started

### 1. Grant Bluetooth permission

The first time you open the app, the **Treadmill** tab asks for permission to find and connect to nearby devices. Tap **Grant permission**. The app only uses this permission to talk to the treadmill. It doesn't use your location.

If you denied the permission earlier, tap **Open settings** and allow *Nearby devices* for FTMS Treadmill.

### 2. Connect to your treadmill

1. Turn the treadmill on. Make sure it isn't connected to another app or device, since most treadmills accept only one connection at a time.
2. Tap **Connect**. The **Nearby treadmills** sheet lists FTMS treadmills in range, with their signal strength.
3. Tap your treadmill. The status card shows **Connecting…**, then **Connected**.

The app remembers this treadmill and reconnects to it automatically next time. To turn that off, or to forget the treadmill so you can pick a different one, open **Settings** → **Treadmill**.

While you're connected, a notification shows the current speed and has **Stop belt** and **Disconnect** buttons, so you can control the treadmill without opening the app.

> **Connected (monitor only)** means the treadmill is sharing its data but hasn't let the app control it. You'll see live stats, but speed and incline commands may be rejected. Check whether the treadmill needs to be unlocked, or has a setting that allows remote control.

## Manual control

<img src="docs/screenshots/control.png" width="240" align="right" alt="Treadmill control screen">

The **Treadmill** tab shows live data from the treadmill:

- **Speed** (in blue) and **Incline** (in amber), in large numbers you can read from the belt
- **Distance**, **Time**, **Pace**, **Calories** and **Heart rate**, but only the ones your treadmill reports

Below the stats are the controls:

- **Speed**: tap **−** / **+** to adjust by 0.1 mph (or 0.1 km/h), or tap a shortcut to jump straight to that speed. The shortcut matching the current target is filled in.
- **Incline**: tap **−** / **+** to adjust, or tap a shortcut.
- **Just run** records a run without building a workout. Pick a time or distance goal, or none, and it starts at the current speed and incline. The run is saved to History like any workout.
- **Pause** / **Resume** pause the belt.
- **Stop belt** stops it. The button is only active while the belt is moving; otherwise it's outlined in gray with *The belt isn't moving* underneath.

Change the shortcuts in **Settings** → **Shortcuts**. Speed shortcuts are kept separately for mph and km/h, so switching units never gives you values like 3.1.

<br clear="right">

> ⚠️ **Safety:** The app is not a safety device. Keep the treadmill's safety key clipped on, and know where its own **STOP** button is. If the Bluetooth connection drops, the app shows a **Connection lost** warning, because the belt may still be running.

## Workouts

<img src="docs/screenshots/workouts.png" width="240" align="right" alt="Workouts list">

The **Workouts** tab has two lists:

- **Presets**: built-in workouts that are ready to run, including *Beginner Walk*, *12-3-30 Incline Walk*, *Rolling Hills*, *Pyramid* and *HIIT 30/30*.
- **My workouts**: workouts you've created or customized.

Each card shows the workout's length, number of intervals and approximate distance, plus a profile chart. Taller bars are faster and darker bars are steeper.

<br clear="right">

### Running a workout

<img src="docs/screenshots/detail.png" width="240" align="right" alt="Workout detail">

1. Tap a workout to see its segments: an optional warmup, the intervals (which can include repeat blocks), and an optional cooldown.
2. If the treadmill isn't connected, tap **Connect treadmill**.
3. Tap **Start workout**. After a short **Get ready** countdown, the app sets the treadmill's speed and incline at the start of each interval.

While the workout is running:

- The screen shows the current interval (**Interval 3 of 10**, **Round 2 of 5**), the time elapsed and left, and what's **Up next**.
- Adjusting speed or incline during an interval changes **that interval only**. Tap **Reset** to go back to the planned values.
- **Skip to next interval** moves on early.
- **Pause** stops the clock. Pausing on the treadmill itself also pauses the workout. If the connection drops, the workout pauses and waits for the treadmill to reconnect.
- **End workout** stops the treadmill and saves what you've done so far to History.

You can leave the workout screen while a workout runs. A bar at the bottom of the app and the notification both show its progress, and tapping either one brings you back.

<br clear="right">

### During a workout

- The workout profile scrolls under a marker as you go, like the belt under your feet. The ring counts down the current interval; for a distance interval it shows the distance left, and for a **When I skip** interval the time so far.
- The **Speed** and **Incline** tiles change targets for the current interval only, with the same shortcuts as the Treadmill tab. A changed value shows what was planned.
- Tap the **eye** icon for the glanceable view: time left, speed and incline in very large numbers and a full-width **Pause**. The app remembers which view you used last.
- Tap the **lock** to stop accidental taps. Everything except **Pause** is disabled; hold the lock for a second to unlock.
- Turn the phone sideways for a landscape layout. On tablets and unfolded phones, Workouts and History show the list and the details side by side.

### Creating and editing workouts

<img src="docs/screenshots/editor.png" width="240" align="right" alt="Workout editor">

- Tap **New workout** to build one from scratch.
- On a preset, tap **Customize** to start from a copy of it, or choose **Add to My workouts** from its **⋮** menu.
- On one of your own workouts, use the **⋮** menu to **Edit**, **Duplicate**, **Export** or **Delete** it.

In the editor:

- Give the workout a **name** and, if you like, a **description**.
- Turn the **Warmup** and **Cooldown** on or off, and tap them to change their duration, speed and incline.
- Tap **+ Interval** to add a single interval, or **Repeat block** to add a group of intervals that repeats. Use **−** / **+** on a block to set how many times it repeats.
- Tap an interval to expand it. Under **Ends after**, choose **Time**, **Distance** or **When I skip**, then set the length, speed and incline. A distance interval shows roughly how long it takes at that speed; a **When I skip** interval runs until you tap **Skip** on the run screen.
- Drag the **═** handle to reorder intervals, or to move one into or out of a repeat block. A block always keeps at least one interval.
- Swipe an interval left to delete it. **Undo** brings back deleted intervals one at a time, the latest first.
- The profile chart at the top updates as you edit.

Tap **Save** when you're done. If you close the editor without saving, the app asks before throwing away your changes.

<br clear="right">

### Settings

<img src="docs/screenshots/settings.png" width="240" align="right" alt="Settings">

Tap the ⚙ icon on any tab to set:

- **Treadmill**: the saved treadmill and the speed and incline range it reports, **Reconnect automatically**, and **Forget this treadmill**.
- **Units**: miles or kilometers.
- **Appearance**: light or dark mode and the app's colors. See [Themes](#themes).
- **Cues** during a workout:
  - **Beeps**: a 3–2–1 countdown before each interval change.
  - **Voice announcements**: reads out each interval's speed, incline and length.
  - **Vibration**: buzzes when the interval changes.
- **Warmup and cooldown**: the default duration, speed and incline for new workouts. You can still change them in each workout.
- **Health Connect**: turn on **Send workouts automatically** to export every finished workout.

<br clear="right">

## Themes

<p align="center">
  <img src="docs/screenshots/theme-ocean-light.png" width="240" alt="Workouts tab in the Ocean theme, light mode">
  <img src="docs/screenshots/theme-sunset-dark.png" width="240" alt="Workouts tab in the Sunset theme, dark mode">
</p>

You can change the app's colors in **Settings** → **Appearance**:

- **Light or dark**: **System** follows your phone's setting. **Light** and **Dark** always use that mode.
- **Colors**: each theme is a main color and an accent color. The app works out the rest of its colors from those two, in both light and dark mode.
  - **Deck** (the default) is the app's own graphite theme. Speed is always blue and incline always amber, in every theme.
  - **Wallpaper** uses colors from your phone's wallpaper.
  - **Ocean**, **Forest**, **Sunset**, **Grape**, **Graphite** and **Cherry** are ready-made themes.
  - **Custom** uses colors you choose.

Your choice applies right away and is remembered next time you open the app.

### Making your own theme

<img src="docs/screenshots/theme-custom.png" width="240" align="right" alt="Custom theme editor">

1. Tap **Custom** to switch to your custom colors.
2. Tap **Custom** again to open the **Custom theme** editor.
3. For **Main color** and **Accent color**, tap a color circle, or type a color code like `#1E88E5` in the **Hex** box.
4. Check the **Preview**, then tap **Save**.

There's one custom theme. Saving replaces the colors you had before.

<br clear="right">

## History

The **History** tab starts with how you're doing:

- **This week**: a ring showing workouts done against your weekly goal (set it in **Settings** → **Workouts**), your time and distance this week, and your streak of weeks with at least one workout.
- **Trends**: distance or time per week or per month. The current week or month is the solid bar.
- **Records**: your longest and farthest workouts, and your fastest mile and 3 miles (or fastest 1 km and 5 km in kilometers).

Below that are your workouts by month. Tap one to see:

- Time, distance, average pace and speed, calories, and **Climb** (worked out from your speed and incline).
- A chart of speed (blue line) and incline (amber area) over the workout.
- **Splits** per mile or per kilometer, following your units setting.
- A chart comparing the planned profile with your actual average speed in each segment, and which intervals you completed, adjusted or skipped.

From there you can **Run again**, **Send to Health Connect**, or delete the record. Deleting shows **Undo** for a few seconds. Deleting a record from History doesn't remove anything you've already sent to Health Connect.

## Health Connect

FTMS Treadmill can write finished workouts to Health Connect so other fitness apps can show them. It writes exercise sessions (with their intervals), distance, calories burned (when the treadmill reports them) and speed. It **never reads** any of your health data.

To export one workout, open it in History and tap **Send to Health Connect**. The first time you do this, Health Connect asks you to allow access. To export every workout automatically, turn on **Send workouts automatically** in Settings.

## Exporting and backing up

- **Export a workout from History**: open it and tap the **share** icon. Choose **TCX** (Strava, Garmin Connect and most apps), **FIT** (Garmin and Zwift) or **CSV** (spreadsheets; columns use your units), or **Share summary image** to send a picture of the workout.
- **Back up everything**: **Settings** → **Backup** → **Back up** saves your workouts and history to one file. **Restore** adds back anything that's missing; restoring the same file twice doesn't create duplicates.

## Importing and exporting workouts and programs

Workouts and programs are saved as plain JSON files, so you can back them up, share them, or write your own.

- **Export one workout** from its **⋮** menu, or **Export all workouts** from the **⋮** menu on the Workouts tab.
- **Export a program** from the **⋮** menu on the Programs tab. The file holds the plan, not your progress, and leaves out weeks you repeated.
- **Import** from the **⋮** menu on the Workouts or Programs tab, or by opening or sharing a `.json` workout or program file with FTMS Treadmill from your file manager, browser or messaging app. An imported program starts paused; choose **Make active** in its **⋮** menu to begin.

### Workout file format

```json
{
  "format": "ftms-workout",
  "version": 2,
  "name": "Rolling Hills",
  "description": "Alternate climbs and flats at a steady walking pace.",
  "units": "mph",
  "warmup": { "duration": "5:00", "speed": 2.0, "incline": 0 },
  "intervals": [
    {
      "repeat": 5,
      "intervals": [
        { "name": "Hill", "duration": "2:00", "speed": 3.2, "incline": 6 },
        { "name": "Flat", "distance": 0.1, "speed": 3.4, "incline": 1 }
      ]
    }
  ],
  "cooldown": { "duration": "5:00", "speed": 2.0, "incline": 0 }
}
```

| Field | Notes |
| --- | --- |
| `name` | Required. |
| `description` | Optional. |
| `units` | `"mph"` or `"km/h"`. Applies to every speed in the file. Defaults to `"mph"`. |
| `warmup`, `cooldown` | Optional single segments. |
| `intervals` | A list of segments and/or repeat blocks. A repeat block has a `repeat` count and its own `intervals` list. |
| `duration` | `"m:ss"` (for example `"2:30"`) or a whole number of seconds. |
| `distance` | Instead of `duration`: miles for `"mph"` files, kilometers for `"km/h"` files. A segment with neither runs until you tap **Skip**. |
| `speed`, `incline` | Speed in `units`. Incline is a percentage and defaults to `0`. |
| `name` (on a segment) | Optional label, such as `"Hill"`. |

A file can contain a single workout, a JSON array of workouts, or `{ "workouts": [ ... ] }`, which is what **Export all** writes. Comments and trailing commas are allowed. If a file can't be imported, the app explains what's wrong with it.

## Troubleshooting

| Problem | Try this |
| --- | --- |
| **No treadmills found** | Make sure the treadmill is on, close any other app that might be connected to it, then tap **Scan again**. Some treadmills only advertise over Bluetooth for a short time after they're switched on. |
| **Device is not an FTMS treadmill** | The device doesn't offer the FTMS service, so this app can't control it. |
| **Bluetooth is off** | Tap **Turn on Bluetooth** on the status card. |
| **Connected (monitor only)** or **The treadmill did not allow that command** | The treadmill hasn't granted control. Some treadmills only accept commands after the belt has been started from the console. |
| **Treadmill stopped by safety key** | Re-attach the safety key, then start again. |
| **Keeps reconnecting** | Move the phone closer to the treadmill's console, or turn off **Auto-reconnect** and connect manually. |

## Building from source

The project is a standard Gradle Android project written in Kotlin with Jetpack Compose.

- Android Studio (recent stable) or the Android SDK command-line tools
- JDK 17 or newer

```bash
./gradlew assembleDebug
```

To build and install on a connected device:

```bash
./gradlew installDebug
```
