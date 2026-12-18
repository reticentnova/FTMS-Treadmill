# Design audit, November 25, 2026

How this was checked:
- On the phone: Treadmill (not connected), Workouts, workout detail, editor, History and a past session, in the
  Wallpaper, Forest, Cherry and Deck colors.
- In the code: the rest of the app.

Not checked:
- the run screen and live readouts, which need the treadmill connected
- 200% font size on the phone
- light mode on the phone

## Fix first: accessibility and correctness

1. **The editor's Warmup and Cooldown switches have no name for TalkBack.**
   - Problem: the switch is a separate focus stop with no label, so TalkBack only says "switch, off".
   - Fix: make the whole row the toggle and give the switch no click handler of its own. That's how Settings
     already does it.
   - Where: `ui/editor/WorkoutEditorScreen.kt:516`
2. **Fixed-height buttons will cut off text at large font sizes.**
   - Problem: these buttons have a fixed height, so text that wraps or grows at 200% font size gets clipped:
     - Add interval and Add repeat (48 dp)
     - the workout's Start button (56 dp)
     - Done on the summary (52 dp)
     - one run-screen button (76 dp)
   - Fix: use a minimum height instead of a fixed one.
   - Where: `WorkoutEditorScreen.kt:286,290`, `WorkoutDetailScreen.kt:236`, `WorkoutSummary.kt:94`,
     `ActiveWorkoutScreen.kt:273`
3. **The profile chart's TalkBack description is out of date.**
   - Problem: it says "Taller bars are faster; darker bars are steeper", but the redesigned chart stacks a speed
     block on an incline base.
   - Fix: "Workout profile. Each block is one interval: its width is the time, the upper part's height is the
     speed and the base's height is the incline."
   - Where: `profile_chart_description`
4. **A past session records its last segment twice, and every segment says "Adjusted".**
   - Problem: the Nov 10 Incline Walk lists "5% 8:00" twice. Every row is marked Adjusted, even the ones that ran
     as planned. The duplicate is what caused today's crash.
   - Fix: check whether the current recorder still does this, using a test that runs a workout to the end.
   - Status: a recording bug, not a design issue, and not fixed yet.
5. **The chart legend promises lines that might not be drawn.**
   - Problem: "Bars: planned · Lines: your average speed" stays even when the lines are skipped because the
     segments don't line up.
   - Fix: show the legend only when the lines are drawn.

## Visual consistency

6. **Presets tint the whole app.**
   - Problem: a preset generates every background and button from its two colors. That gave Forest a
     yellow-green Run again button that competes with the data.
   - Proposal: every preset uses Deck's neutral graphite backgrounds and chalk buttons, and only colors speed and
     incline. Deck already works this way. Wallpaper would stay fully dynamic.
7. **The Wallpaper swatch shows the wrong second color.**
   - Problem: the swatch shows the wallpaper's secondary color, but incline uses its tertiary color.
   - Fix: show tertiary.
   - Where: `AppearanceSettings.kt`
8. **The custom theme's color names no longer say what they control.**
   - Problem: "Main color" and "Accent color" now set the speed and incline colors.
   - Fix: rename them "Speed color" and "Incline color".
9. **The editor's interval dots turn muddy gray.**
   - Problem: each dot blends speed into incline by steepness, so the middle of the range becomes gray. The 8%
     dot in Deck is an example.
   - Fix: remove the dots. The profile strip at the top already shows each interval.
10. **Editor cards use drop shadows.**
    - Problem: the interval cards are raised cards with a shadow. Everywhere else in the app uses flat tiles.
    - Fix: use flat tiles in the editor too.
11. **Percent signs are spaced two ways.**
    - Problem: titles and summaries say "3%", while lists and readouts say "3 %". US style is "3%" in running
      text.
    - Fix: use "3%" in text. Keep the separate unit label in the big readouts.
12. **Some summaries are joined with middle dots.**
    - Problem: 10 strings join parts with " · ", for example "2:00 · 3.0 mph · 3%". That's fine in notifications,
      where space is short.
    - Fix: on screens, use commas or separate lines, for example "2:00, 3.0 mph, 3%".
13. **The Workouts top bar is crowded.**
    - Problem: Import, Settings and More options sit above a row that also has Sort.
    - Fix: move Import into More options.

## Already good
- Every other icon button has a label.
- Text contrast passes 4.5:1 on Deck in both modes.
- US spelling throughout.
- One unit system per screen.
- The segmented controls and their slide respect the system's animation setting.
