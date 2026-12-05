# Design

The look of Ninja Grill as built (1.0, 2026-12-03). Code is the source of truth: `ui/theme/Theme.kt`, `ui/Sky.kt`, `ui/GrillStage.kt`.

## World
The grill is the interface. It stands on its stage at the top of the one screen and everything else answers to it: its lid, display, lights and fire follow the real ones, each of its sensors hangs off the part it measures, and the enlarged display under it is its own control panel. The page is one continuous sky, the same from the status bar to the navigation bar, and its weather is the grill's state. Everything on the sky is glass; the only dark things are the grill and its display.

## The sky (`SkyMood`, four stops each, light and dark)
DAY ready · DAWN lighting and warming · WARM cooking (sunset) · DONE meat resting or cook over (fresh green) · OFF grey. Stops cross-fade over 1.6 s. A soft sun stands behind the grill; at night a few stars. No cloud patches, no strip behind the status bar, no white half.

## Colour roles
Azure (`primary`) selects and informs. Orange (`heat*`, `ignite*`) is heat and the button that makes it. Red (`danger`) only stops. Green (`ok`) only means done or connected. `glass` / `glassSoft` / `glassEdge` are the surfaces on the sky; `surface` / `surfaceAlt` belong to sheets and dialogs. `lcd*` is the display. Text on glass and sky is `text` / `textSecondary`, never grey on colour.

## Type
Rubik (variable, OFL), Hebrew and Latin together. Changing numbers are tabular. `LiveNumeral` (58sp) is the lead number of a cook. The display's digits are drawn seven-segment (`Segments.kt`), the same on the grill model and on the big display.

## The stage (`GrillStage`)
Ninja's product photos of the OG901, cut out on one 720×715 canvas (credited in the README). Turns up to 9° with the phone's tilt or a horizontal drag (spring back); off when the phone's animations are off. Standing on a lit disc with a reflection. Fire: a glowing seam under the hood, or the plate lit when the lid is open, as bright as the grill is hot. Heat lines, or smoke puffs with Woodfire. Tags: grill (left, to the plate), air (right, to the vent), smoke box (Woodfire only); while nothing cooks the reading probes wait on the right. A tap anywhere opens all the sensors.

## Components
- **Top bar**: the wordmark, and one glass dock with three keys: the two links (Bluetooth, cloud; lit when live, breathing while the grill is still being looked for; a tap shows the details), settings, and the grill's power key, which wears the grill's state (grey off, green on, red cooking). Every other screen has the same bar: a round glass back key and its title, at the same height and margins.
- **Settings**: under the grill's own sky, starting with the devices. The grill card shows the picture (grey while it sleeps), what it is doing and its links, then the channel and the Bluetooth key. The thermometer card shows both probes live with their batteries, then swap colours / find / remove. Then the cook (alerts, a test alert, carry-over on the display's own digits, units in the program rail's tiles) and the look, picked from three little skies.
- **Headline**: two centred lines under the grill, what it is doing and the program with the time so far.
- **Program rail**: all seven modes in one row, never scrolled, with a line on what the chosen one is for.
- **Panel display**: dark glass, 2–3 fields (heat · what ends it · cap); tap one, like TEMP and TIME on the grill, and the control below turns it: level tiles for grill mode, a three-row wheel otherwise, doneness tiles under the target's wheel.
- **Ignite button → ignite sheet**: the plan, then live checks (lid, link, thermometer, pellets, alerts), then a button that is held 0.8 s. Screen readers get a plain action.
- **Journey rail**: light (Woodfire) · heat · food · cook · done.
- **Moment banner**: the one thing that needs a hand now (shut the lid, food in, flip, fault, lost thermometer or link). Nothing when nothing is asked.
- **Leads**: warming (grill reading, bar, skip), meat (reading, pull and target, track, when), time (countdown, end, five more minutes).
- **Change row → change sheet**: four still buttons (heat, target/time, smoke, program) open the same panel on that number; what will change is spelled out above Update, which is off until something did. A change of heat never rounds the running clock.
- **Curve**: meat on its own scale with pull, target and the estimate; the grill under it on the same clock. Time runs left to right.
- **Finished / resting**: the climb to the target, the peak, and an offer to adopt the measured carryover.
- **Sensors sheet**: every reading the app has, with trends, batteries and links.

## Notifications
Three channels: urgent (alarm volume: pull now, stop failed, thermometer lost, link lost while a thermometer's stop depends on it), moments, and the ongoing card (a live update on Android 16+, with a chip by the clock). The grill's picture is on every alert, lid up when the words are about the lid or food. A passed moment takes its alert down. Stopping from a notification opens the app and asks; skipping the warm-up acts directly.

## Motion
Sky 1.6 s, lid 420 ms, stage height 420 ms, content 260 ms, colours 180 ms, numbers roll. The journey's current step pulses. Press feedback is a spring.

## Layout
Hebrew, forced RTL (the stage and the curve lay out left to right). 16dp gutters, 10dp between pieces, 48dp minimum targets, 60–66dp for the main action. The grill stays put while what is under it scrolls and fades at its edges; on screens shorter than 620dp everything scrolls together. Checked at 360×640dp and at 1.3× text.
