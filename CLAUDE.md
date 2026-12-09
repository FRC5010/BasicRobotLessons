# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this repo is

A teaching repo whose product is the ordered markdown lessons under [docs/lessons/v3/](docs/lessons/v3/): **the OpMode track** (SystemCore, the WPILib 2027 alpha, coroutine-style Commands V3). Students apply the lessons to a project of their own, so the `./gradlew` commands in [README.md](README.md) describe *the student's* project — they are not the way to build this repo.

**The earlier classic track (roboRIO, WPILib 2026, Commands V2) is parked under [2026/](2026/)** (lessons, reference code, its verify script, plan docs, and its own [2026/CLAUDE.md](2026/CLAUDE.md)). It was moved there on 2026-11-12, is not on the website, and is no longer maintained: **don't edit anything under `2026/` unless the user asks.** Where a note below says "the classic track", it means that folder.

There is Java here, in two forms under `code/`:

- **`code/v3/lesson-N/`** — a per-lesson reference snapshot holding *only the files that lesson changes*, mirroring the `first/robot` package layout. These are reference copies, not a buildable project; the notes below say how they are rolled forward.
- **`code/OpModeV3Robot/`** — a real, buildable GradleRIO project: **the students' starting point** (the pristine WPILib 2027 alpha OpMode template with the `CommandsV3` vendordep; see the alpha-8 block below for its GradleRIO pin). Students pull it out of this repo in the setup aside and work forward from Lesson 0. **Keep it at baseline** — do not roll lesson work into it.

## Verifying lesson code

**`./tools/verify-lessons-v3.sh [N] [test] [--base PATH] [--sandbox PATH]`** compile-checks the lessons for real. It copies `code/OpModeV3Robot` to a scratch sandbox (never touching the repo copy), fetches pinned vendordeps, rolls `code/v3/lesson-0` … `code/v3/lesson-N` forward in order, replays the deletions the lessons instruct, and runs Gradle. `--base` swaps the project the snapshots roll onto (a student's own repo, say), `-1` rolls no snapshots, and `--sandbox` keeps the result as a real project; the sandbox is `rm -rf`'d every run, so the script refuses one that names the base or anything inside this repo. First run takes a few minutes to fill the Gradle cache; later runs are seconds. (The classic track's script, `2026/tools/verify-lessons.sh`, is parked with it and is no longer kept in sync with this one.)

**The v3 (OpMode) track's roll-forward rules live in one place,
[`tools/lib/v3-lessons.sh`](tools/lib/v3-lessons.sh)** — the alpha-7
cut-off `V3_ALPHA7_THROUGH`, the pinned vendordeps, the deletion list, and
the functions that apply snapshots — sourced by both `verify-lessons-v3.sh`
and **`tools/update-lesson-v3.sh LESSON PROJECT_DIR [--force]`**, the
student-facing script. The second applies snapshots 0..LESSON-1 (the
lesson's *starting* point) **in place** to a student's own project, installs
the vendordeps, and builds nothing. It refuses a directory that isn't a clean
git repo (unless `--force`), anything inside this repo, lesson 0, and
anything past the cut-off. A deletion that the lesson does as a **rename**
takes a third field (`"7|subsystems/DriveModule.java|subsystems/SwerveModule.java"`);
the scripts still just delete, but the marker checker diffs the old file
against its new name.

**`update-lesson-v3.sh` merges `Constants.java` instead of overwriting it**,
through [`tools/lib/merge_constants.py`](tools/lib/merge_constants.py): each
`static final` field is matched by class and name, and the student's value
survives when it isn't a value the lessons have *ever* given that constant
(the history is every `code/v3/lesson-*/Constants.java`), so a value a lesson
changes on purpose still reaches a student who never touched it. Student-only
constants and classes are kept; constants the lessons dropped are reported if
customized; a type change takes the reference and warns. It pre-checks that
the file parses and stops with nothing changed if not (`--force` falls back
to the reference). Measured when it landed: across 0–15, none of 47
constants ever changes type or value after its introducing lesson — lessons
only add, rename, or remove. **That stopped on 2026-10-30** (Kraken X60
figures, below), so **`RETIRED_VALUES` in `merge_constants.py` lists values a
snapshot used to give a constant and doesn't now** (`DriveConstants.kMaxSpeed`,
`kElevatorKG`/`KV`, `kArmKV`/`KA`, `kFlywheelKV`/`KA`, `kFreeSpeed`), and
`history_from_texts` adds them to the history. Without it, once the old value
was gone from every snapshot, a student who updated before the change and
never touched a gain would look customized and keep the old one for good. A
retired value only joins a constant the given texts already contain, so a
rollback's `applied` history still treats later-lesson constants as later.
**Add a line there whenever a lesson constant changes on purpose.** Tests:
`RetiredValues` (an updater on the old values gets the new ones in lessons
11/21/29/33; a customized value beside a retired one is kept; a rollback to
Lesson 12 drops the old-valued later constants quietly; every key names a real
constant and no retired value is a current one). Emptying the list fails six
of them. **Tests:** `python3 -m unittest discover -s
tools/tests` (the rules, parser traps like `;`/`{` inside strings and
comments, CRLF, and a sweep proving every `Constants.java` in both tracks
merges into itself unchanged); a sabotaged merge fails them. **This only
works if robot-specific values live in `Constants.java`**, so the v3
snapshots keep them there: the gyro's CAN ID is `DriveConstants.kGyroPort`
from Lesson 8 on (Lesson 8's Try It #4, applied in the reference like Lesson
7's per-corner IDs), and steering direction is
`SteerConstants.kSteerInverted` (`InvertedValue`, default
`CounterClockwise_Positive`) from Lesson 7 on — applied by a small steering
`TalonFXConfiguration` above priming, which **Lesson 12 extends rather than
replaces** (a fresh config applied after it would reset `Inverted`;
measured in Phoenix sim). Snapshots 16–34 carry both constants too. The classic track keeps its Lesson 7 checklist's "only if"
inversion snippet — it has no update script to preserve values for.

**Rolling back works too.** Asked for an earlier lesson, the script deletes
every file that only later snapshots add. That's `v3_later_files` in the lib:
in some snapshot above the target, but not in the target's state after its
deletions. Files in no snapshot are the student's and stay. `Constants.java`
always stays, which only matters when rolling back to Lesson 1. The set logic
is in `awk`, not an associative array, because macOS's `/bin/bash` is 3.2.
The merge gets `--applied` (the Constants of lessons 0..target) and
`--upcoming` (the lesson about to be done). A constant that's in the history
but not in `--applied` is from a later lesson. It's kept if customized and
dropped quietly if not, where it used to be dropped and reported. Anything a
kept value is written with comes along too, even when uncustomized: a later
constant, or a whole class such as the `Mode` enum. A later class comes back
holding only kept values, with its NEXT LESSON markers stripped. Student
imports are carried over only when the merged file uses them.

This was measured before the change. Rolling back from Lesson 15 to Lesson 6
dropped four customized values: a CAN ID, the gyro ID, a gain and the
steering inversion. They didn't return on rolling forward. It also left
fifteen later files, so the project no longer compiled.

After the change:

- Rollbacks from 15 to each of 1, 3, 6, 8, 10, 12, 13 and 14 all compile
  cleanly.
- 15 → 7 → 15 reproduces the original project byte for byte, except that the
  student's own constant moves to the end of its class.
- Tests cover this at both levels: `RollingBack` and `RoundTrip` in the merge
  tests, and two real rollbacks in the app tests, compared file-by-file with
  a fresh update.
- Vendordeps from later lessons are deliberately left installed: an unused
  one costs nothing, and removing it could break an import.

**Every update deletes the project's `ctre_sim/` (2026-11-21).** Phoenix's
simulation saves each simulated device's settings there, one `.dat` per device
(`Talon FX vers. C - 01 - 0 - ext.dat`), and loads them on the next run; the
template's `.gitignore` ignores it ("CTRE Phoenix Sim device config storage").
Code that never applies a configuration inherits whatever was saved, and the
course's drive motors get none until Lesson 12 (steering motors from Lesson 7).
A student rolled back from about Lesson 16 to Lesson 4 saw `PositionRotations`
and `VelocityRotPerSec` stuck at 0 while SimGUI's Rotor Sensor climbed: their
CAN ID 1 had been a *steering* motor in later lessons. Reproduced: Lesson 16
booted with the front-left steer on ID 1, then the Lesson 4 code on that
`ctre_sim` read 0.0 throughout a half-stick drive, status `OK` on all 250
readings, with the device reporting `FeedbackSensorSource` `RemoteCANcoder` 9
and `Fault_RemoteSensorDataInvalid` true (live and sticky). Lesson 16's own
state (ID 1 a drive motor) made the Lesson 4 readings 6.75 times too small
(Lesson 12's `SensorToMechanismRatio`). A fresh folder: rotor sensor, no fault,
45 rot/s. A real Talon FX keeps its settings the same way, so changing CAN IDs
in code that doesn't apply a full configuration does this on a robot too. Test:
`RealUpdate.test_the_simulated_motors_start_fresh` (disabling the `rm` fails it).

**From Lesson 13 on, both v3 scripts edit `build.gradle`** the way that
lesson has the student do it, through
[`tools/lib/patch_build_gradle.py`](tools/lib/patch_build_gradle.py)
(`v3_patch_build_gradle` in the lib, gated on `V3_AKIT_FROM=13`): it appends
AdvantageKit's `replayWatch` task and `akit-autolog` annotation processor,
and rewrites the template's `wpi.sim.addGui().defaultEnabled = true` to
`= System.getenv("AKIT_LOG_PATH") == null`. Each edit is made once (a file
that already has `akit-autolog`, or a GUI line that isn't the template's, is
left alone), line endings are kept, and a rollback leaves the edits in
place, like a vendordep. Tests: `tools/tests/test_patch_build_gradle.py`,
including a check that the template still has the exact line the patch
edits; removing the "already there" guard fails three of them.

**A Tkinter app wraps `update-lesson-v3.sh`** so students never type the
command: [`tools/update_lesson_app.py`](tools/update_lesson_app.py), started
by double-clicking `Update Lesson.cmd` (Windows) or `Update Lesson.command`
(macOS) at the repo root. It offers the lessons from 1 to the cut-off, with
their titles read from `docs/lessons/v3/README.md`. It checks the folder
first, offers to commit uncommitted work, then streams the script's output
into a log. Everything except the window is plain functions, tested by
`tools/tests/test_update_lesson_app.py`. That includes a real update to
Lesson 8, which needs the network. `tkinter` is imported only in `main()`,
so the tests don't need Tk.

The Windows-specific parts are:

- Bash comes from Git for Windows. `find_bash` skips anything under
  `System32`, because that `bash.exe` is WSL's.
- Paths passed to bash use forward slashes.
- The child process runs with `CREATE_NO_WINDOW`.
- The app passes its own interpreter as `PYTHON`. The scripts' `v3_python`
  (in the lib) tries `$PYTHON`, `python3`, `python`, then `py`, because on
  Windows `python3` is usually the Microsoft Store stub.

`.gitattributes` forces CRLF on `*.cmd`. **Only Linux has been exercised**
(under `xvfb-run`). The `.cmd`/`.command` launchers, Git Bash discovery and
the Store-stub fallback are untested on real Windows and macOS. In this
container only `/usr/bin/python3.12` has Tk; the `python3` on PATH (3.11)
doesn't. The v3 setup aside's §4 is where students install Python 3 with Tk
— the course never asked for it before, though the scripts always needed
it.

**v3 snapshots carry NEXT LESSON markers, through the alpha-7 cut-off.** The
code at the end of Lesson N-1 has a comment at every spot where Lesson N
adds to or changes an *existing* file:

```java
    /**
     * ====== NEXT LESSON: ADD CODE HERE ======
     * One or two sentences of what the code is for, summarised from the lesson.
     */
```

`ADD CODE HERE` marks an insertion point; `CHANGE THE CODE BELOW` marks code
that gets rewritten (put it right above the statement or member that
changes, not above its neighbours). Rules: describe intent only — **never
reference a section, a slide, a "Try It", or a lesson number**; no marker for
imports, comment-only edits, pure deletions (mention a deletion inside a
nearby marker instead), or new files. Markers in method bodies are fine:
javac, even `-Xlint:all`, doesn't warn about a doc comment there. **A
snapshot may carry an unchanged copy of an earlier lesson's file purely to
hold markers**; stale markers can't leak forward, because a marker in
lesson-k/X implies lesson-(k+1)/X exists and replaces it. **Enforce it with
`./tools/check-lesson-markers-v3.py [N] [--show]`**, which rebuilds each
lesson's before/after state through the shared lib, diffs them, and reports
`MISSING` (a change with no marker announcing it) and `ORPHAN` (a marker
that announces nothing). It's currently clean for 1–33. When Phase 1b
migrates a lesson, raise the cut-off and add its markers in the same change.
The checker's coverage rules are in its docstring. They absorb
diff-alignment noise (blank lines, a shared `}`), and that absorption can
hide a missing marker. A diff can fold a rewritten line into the same hunk
as an insertion just below it, and the insertion's marker then covered
both. Lesson 13's rename of the `addPeriodic` line slipped through exactly
that way. Since then, a line *edited* above a marker partway down a hunk
needs its own marker (`edited()`: resembles a new line, isn't just a
deletion or a brace change). Measured by removing each of the 117 markers
in 0–14 one at a time: the old rules caught 96, the current ones catch 102.
The 15 uncaught are changes another marker also covers under the rules,
mostly a later marker inside a block an earlier marker already announces.

The v3 builds need **JDK 25**: this container's `JAVA_HOME` pointed at 21,
which fails every lesson with `invalid source release: 25` — set
`JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64`. Snapshots 8–11's
`Drivetrain` briefly went back to literal CAN IDs in the module array while
Lesson 7 and 13+ used the per-corner `DriveConstants`; they now all use the
constants (same values), so no lesson's diff "undoes" another's.
**The module's sim steps stay the way the lessons have the student write
them** (user, 2026-11-20: "don't interleave once written"): snapshots 4–6 run
the drive motor's four steps with Lesson 4's `appliedVolts` local, then the
steer motor's, and 7–12 keep that local (they had folded it into one line,
which Lesson 7 never asks for). Lesson 13's `ModuleIOSim` is a new file and
uses the folded form, as its block shows. A probe driving both motors at once
differed before and after no more than two runs of the old code did.

**v3 `Drivetrain`'s once-a-tick method is `periodic()` from Lesson 13 on.**
It's `logTelemetry()` in Lessons 3–12, while it only logs. Lesson 13 renames
it at the point where it starts reading every sensor, matching
`SwerveModule.periodic()` from the same lesson and every later class
(`Localizer`, `Elevator`, …).

**Lesson 16's `ChassisSimulation` follows the wheels, not the command.** A
separate `simulateChassis` periodic feeds it
`m_kinematics.toChassisVelocities(...)` of the *measured* module states, and
the grip limit then caps how fast that can change. Following the command
(the 2026-08-13 design) let the truth outrun its own wheels, measured with
vision off:

- Gentle driving drifted 13 cm in 3 s.
- A full-stick start left the estimate 10 cm *behind* the truth, the
  opposite of what the lesson says.

Following the wheels gives 1.7 cm, and 27 cm *ahead* on a hard start, held
there. (alpha-8, vision off, a different drive: quarter stick for 3 s ends
0.0 cm off, a full-stick start from a stop 8 cm ahead, held, 34 cm at the
worst; see the Lessons 7–22 block below.) It also advances the truth under every command, `driveDistance`
included.

Facts from the alpha-7 jars:

- Commands V3's `Scheduler.run()` runs every `addPeriodic` callback, in
  registration order, before any command (read from bytecode).
- `HAL.initialize()` takes no arguments in alpha-7, so Lesson 31's test needs
  that fix when it's migrated.
- **`Telemetry.log(widget)` writes a snapshot.** It isn't a live
  registration. `Field2d`/`Mechanism2d` implement `TelemetryLoggable`, whose
  `logTo` copies the widget's current state; `setRobotPose`/`setLength`
  only change fields, and nothing is pushed afterwards.
  - Measured: after `setRobotPose(4, 5)`, `/Telemetry/Field/Robot` still
    read (1, 1) until the widget was logged again.
  - So a widget is logged every tick, right after it's changed, like every
    number. `SmartDashboard.putData`'s "publish once, mutate forever" is gone
    with `SmartDashboard`. Phase 1a had ported Lesson 11's one-time `putData`
    into a one-time `Telemetry.log`, which froze the field view in Lessons
    11–16; that's fixed, and Lesson 19's headline concept is now "a drawing
    is logged like a number".
  - Widgets publish under `/Telemetry/<key>`; the `Mechanism2d` layout
    (`.type = Mechanism2d`, `dims`, roots, ligaments) is unchanged from the
    SmartDashboard days.

**The OpMode track's order differs from the classic track's from Lesson 27
on** (user decision, 2026-10-20). Object detection waits on an alpha-7
PhotonLib, so it moved to the end of this track, and the lessons after it moved
down one:

| OpMode | Classic | Lesson |
|---|---|---|
| 27 | 28 | Aim at tag |
| 28 | 29 | Flywheel |
| 29 | 30 | Current limits |
| 30 | 31 | Alerts |
| 31 | 32 | Testing |
| 32 | 33 | Reading a log |
| 33 | 34 | SysId |
| 34 | 27 | Object detection |

- **The lessons don't mention the difference** (the user asked for that).
  Don't add a note comparing the two tracks' order to any lesson or README.
- When a classic lesson is the design reference for an OpMode one, look it up
  by the classic number (`2026/lessons/NN-*.md`). `docs/lesson-plan-opmode-restructure.md`'s table and
  every record dated before 2026-10-20 use the old OpMode numbers, which
  matched the classic ones. Those records say so where it matters.
- Snapshots 31–33 carried object detection's pieces (its `VisionConstants`
  constants, `Robot.pieceDetector`, `fetchPiece` and its right-bumper
  binding) until they were migrated; each migration dropped them, since those
  lessons now come first. Lesson 34 re-adds what it needs when it's migrated.

**The tooling understands gaps.** A lesson with no `code/v3/lesson-N` is a
gap. There are none today: 25 was the last, and was written on 2026-10-19.

- The marker checker skips it, and checks the markers before it against the
  lesson after it.
- `update-lesson-v3.sh` refuses a gap lesson and names the next real one.
  Its test builds a gap in a copy of the tools, since none is at or below
  the cut-off right now.
- The app lists only lessons the README table links, so a `| N | — |` gap
  row never appears.

**v3 snapshots can ship `deploy/` files.** `code/v3/lesson-N/deploy/**` maps
to `src/main/deploy/**`, the same as the classic track. `v3-lessons.sh` copies
them, lists them, and deletes them on a rollback along with any folder the
deletion empties (stopping at `src/main/deploy`, so the template's
`example.txt` stays). The marker checker only reads `.java`, so a path file
never needs a marker, and can't carry one (JSON has no comments).

**v3 Lesson 17 runs on BLine `v2027.0.0-beta.1`.** Read from its source at
that tag and measured in sim with the real `Robot`:

- **It's pinned by commit** (`d996781`, what the release tag names), like
  Limelight: it isn't in the marketplace, and its own vendordep URL follows
  the `wpilib-2027` branch. The file is `BLine-Lib-2027.json`; the 2026
  build's `BLine-Lib.json` is a different file for Commands V2.
- **The API differs from the classic track's v0.9.1.** Packages are
  `frc.robot.lib.BLine.{commands,path,following,field}`. The builder takes
  nine arguments (`DriveType.SWERVE`, the drivetrain `Mechanism`, pose,
  `resetPose`, measured velocities, output, then three distinct
  `PIDController`s — the same object twice throws). `withPoseReset()` is per
  command, with no argument. `registerEventTrigger` has a `Runnable` overload
  (Lesson 17 uses it), and events dispatch on the next default-event-loop
  poll, not inside the follower. `withTelemetry(Telemetry.getTable())` logs
  its `FollowPath/...` signals.
- **A rotation target is aimed at immediately unless it says
  `"profiled_rotation": true`** — the default is false in v0.9.1 too, so the
  classic lesson's description of its own path is off. The v3 paths set it.
- **BLine plans nothing ahead**, so the constraints decide whether the robot
  can stop. The robot stops in time when `max speed² ÷ (2 × max accel)` fits
  inside `max speed ÷ kTranslationP`. The classic's 3 m/s / 3 m/s² overshot
  the corner by 1.5 m and the end by 0.7 m here; v3 ships 2 m/s / 6 m/s² with
  a 0.5 m handoff, which lands 5–12 cm past the corner and finishes Two
  Corners in ≈4 s. (alpha-8: 14–16 cm past the corner, 4.13–4.23 s, under
  the batch-1 probe, which gives the same on an alpha-7 build; see the
  Lessons 7–22 re-measure block below.)
- **An opmode is constructed when it's selected** (`OpModeRobot`'s source),
  so `Autos.followPath(...)` in an auto opmode's constructor reads the path
  file while disabled — what the classic lesson built a chooser and
  `onChange` for. A misspelled path name throws `IllegalArgumentException`
  right then.
- **In sim, selecting an auto sets the simulated robot down at its start**
  (`Drivetrain.placeSimulatedRobot`, a no-op on a real robot, called from each
  auto opmode's constructor with `Autos.startPose(path)`, which flips for red
  like BLine does). `withPoseReset()` resets only the estimate, so without it
  the estimate is told a pose the robot isn't at: the cameras fix the
  position within about a second but never the heading, and the robot drives
  off in odd directions. Two ways that happened, both reproduced by driving the
  real `OpModeRobot` loop through `DriverStationSim`:
  - **SimGUI starts every launch on Red 1.** Its `DSSimModel` constructor sets
    `HAL_ALLIANCE_STATION_RED_1` and pushes it to the HAL on the first mode
    click (read in alpha-7's `DriverStationGui.cpp`; the DS window's Alliance
    Station is editable only while Disconnected). So `withDefaultShouldFlip()`
    flipped the path while the robot sat at the blue start. Later runs only
    *looked* right: the truth had driven off the field where no tag is visible,
    so the estimate traced the path unopposed.
  - **Re-running in one session.** Disabling after an auto rebuilds the opmode
    (`OpModeRobot` forces a re-create), and the robot used to stay where the
    last run ended. Now the rebuild sets it back down at the start.
- **Alpha-7 framework quirk, measured:** a re-created opmode's trigger
  bindings don't replace the old instance's. `BindingScope.ForOpmode` checks
  only the opmode *ID*, so on run N, N `FollowPath`s are scheduled and the
  newest cancels the rest in the same tick. The result is correct; it's
  recorded, not worked around.

**Tunables are the v3 track's way of tuning (2026-11-25/26, user decisions: every value in the
plan's inventory, firmware and code alike; code-side tunables not recorded, explained instead).**
The plan, rules and per-lesson record are [docs/lesson-plan-v3-tunables.md](docs/lesson-plan-v3-tunables.md);
the guide page is `docs/study-guide/frc-logging/03-tunables.md`. WPILib alpha-8's
`org.wpilib.tunable`, measured (`TunablesApiTest`, claims `wpilib.tunables-*`):

- Published under `/Tunables/<name>` by the backend `RobotBase` registers; SimGUI edits them in
  **NetworkTables View → Transitory Values → Tunables** (double-click, type, Enter).
  `TunableRegistry.update()` applies writes once a tick, after `robotPeriodic()`; `onTune` runs once
  per applied write. A duplicate name raises a "Tunables" alert and the second tunable is dead, so
  **tunables live only in things built once** (mechanisms, `Drivetrain`, `Robot`, `static` fields),
  never in an opmode. A static tunable appears only when its class is first used (`Aim`, Lesson 27).
- `withMutable(false)` ignores writes (no `onTune`, no setter). `Tunable.createConfig(measure, cfg)`
  would publish a measure in its **base unit** (radians, rad/s), so (user decision 2026-11-26:
  "degrees would be better") **`Tuning.value(name, initial, unit)` publishes a `number` in the
  given unit and returns a `Supplier<M>`** that converts back on each `get()`, through the
  course's one cast (`measureOf`, `@SuppressWarnings("unchecked")`, because `Unit.of` returns
  `Measure<?>`). Each tunable uses its constant's unit: cm for tolerances written in cm, degrees
  and deg/s for angles (Lesson 26's turn limits too), rot/s for the flywheel, A and V (claim
  `l18.tuning-value-display-unit`). Fields are `Supplier<Angle>` etc., not `Tunable<…>`. In a test with no `RobotBase`, publishing prints "no backend" warnings with a stack
  trace (Lesson 31 says so).
- **Code shape:** Lessons 5–11 use `Tunables.addDouble`; from Lesson 12 everything goes through
  `first.robot.Tuning` (`number`, `number(..., onTune)`, `property(getter, setter)`, and from
  Lesson 18 the generic `value` for measures, all starting from `config()` =
  `withMutable(Constants.kTuningMode)`). Constants stay the truth; code reads `get()` where it's
  used. Firmware values go to the motor through `onTune` and an IO `default` method that applies one
  config group (`Slot0Configs` with the gravity type, `MotionMagicConfigs`, `CurrentLimitsConfigs`),
  since a group apply sets every field in it and leaves other groups alone (claims
  `phoenix6.slot0-apply-keeps-other-config`, `l29.budget-tunables-reach-motors`). The power budget is
  in `Robot` (`Power/…`) because the stator cap is shared. Lesson 26 removed the three
  `TrapezoidProfile.Constraints` constants: the stages build limits from tunables as they start.
  `kCrossTrackP` in Lesson 26 stays a constant (its tunable is B-Line's controller).
- **Lesson text:** Lesson 5 introduces them (Figure 5.3); Lesson 18 builds the elevator, then makes
  it tunable in section 10 (graph section now 11) with the replay callout; Lessons 20, 27 and 28
  build with tunables from the start; Lessons 26 and 29 add them in place / in a new section 8.
  Tuning-type Try Its use SimGUI instead of editing constants.

**v3 Lesson 13 records with AdvantageKit and replays (user decisions,
2026-10-28: `Logger.recordOutput` for outputs, Lesson 13 first and later
lessons one at a time, replay taught with a PowerShell `AKIT_LOG_PATH` line
and `replayWatch`/VS Code given as other options). The conversion is
complete through Lesson 33 (2026-10-29): every lesson 13–33 records its
readings with `processInputs` and its decisions with `recordOutput`, and
replays; the per-lesson notes follow this block. Lesson 34, migrated on
2026-12-09, was written with it from the start.** AdvantageKit
`v27.0.0-alpha-7` (tag 2026-10-23, built against WPILib 2027.0.0-alpha-7)
is the first with `LoggedOpModeRobot` (added 2026-09-30); its vendordep is
in the marketplace's `2027_alpha7` folder, pinned from Lesson 13 in
`V3_VENDORDEPS`. Read from its source and measured with the real `Robot`
loop:

- **What Lesson 13 changes:** `@AutoLog` on `ModuleIOInputs`/`GyroIOInputs`
  (the processor generates `…InputsAutoLogged`); `SwerveModule` and
  `Drivetrain` call `Logger.processInputs` (key `Drivetrain/Module0`…,
  `Drivetrain/Gyro`); the outputs Lesson 13 owns (`Drivetrain/ModuleStates`,
  `DesiredModuleStates`, `HeadingDegrees`, `Heading`, `Pose`, and
  `<mechanism>/CurrentCommand` in `Robot`) use `Logger.recordOutput`. The
  `Field2d` widget stays on `Telemetry.log`. `Robot extends
  LoggedOpModeRobot`, starts logging from an **instance initializer block
  at the top of the class**, and `startLogging()` holds the REAL/SIM/REPLAY
  switch from the classic track. `DataLogManager.start()` moved into its
  non-replay branch and stays, so what's still published outside
  AdvantageKit is saved too, in `WPILIB_*.wpilog` beside AdvantageKit's
  `akit_*.wpilog`: the `Field2d` widget, B-Line's `FollowPath/` values,
  Lesson 33's SysId signals, and (through NetworkTables) a copy of
  AdvantageKit's own outputs.
- **Why the initializer block:** `Logger.start()` exits unless a
  `LoggedOpModeRobot` subclass is on the stack (it scans the stack), and
  AdvantageKit's docs call a subsystem built in a field initializer, before
  `Logger.start()`, non-deterministic (it can read the clock or the DS
  unrecorded). The block runs first, in textual order with the field
  initializers, so every later lesson's `public final X x = new X();` lines
  stay as they are. A dummy `boolean` field did the same but VS Code would
  flag it unused. **Keep the block above every field.** It and the class-line
  marker in lesson-12 both trigger javac's `dangling-doc-comments` lint, but
  only under `-Xlint:all`, like the existing ADD markers; the default build
  has zero warnings.
- **Replay refuses any HAL sim extension** (it reads `HALSIM_EXTENSIONS`
  and exits), and the template turns SimGUI on. Hence the `build.gradle`
  edit above. `./gradlew run` then replays with `AKIT_LOG_PATH` set (a
  relative `logs\…` path works; `run` starts in the project folder).
  Without the variable, `LogFileUtil.findReplayLog()` reads the log
  AdvantageScope has open (`<java.io.tmpdir>/akit-log-path.txt`), else
  prompts on stdin. `./gradlew replayWatch` (AdvantageKit's `ReplayWatch`)
  launches `./gradlew run -x test` with `AKIT_LOG_PATH` set itself, so the
  GUI stays off: tested by writing that hand-off file by hand, since
  AdvantageScope isn't installed here. At the end of a replay AdvantageKit
  writes the `_sim` file's path to `<tmpdir>/ascope-log-path.txt` ("Log sent
  to AdvantageScope."). VS Code's Simulate Robot Code popup was not tested.
- **The selected opmode replays** (`/DriverStation/OpModeId`, applied with
  `DriverStationSim.setOpMode`), and `LoggedOpModeRobot` registers annotated
  opmodes alphabetically so IDs match across runs. NT4Publisher publishes
  under `/AdvantageKit` (SimGUI: NetworkTables → AdvantageKit).
- **Measured replay** (scripted Teleop drive with a turn, then `./gradlew
  run` in REPLAY): `Drivetrain/Pose`, `Heading`, `HeadingDegrees`,
  `ModuleStates`, `DesiredModuleStates` and `CurrentCommand` matched
  bit-for-bit on every tick, when the probe changed the sticks *between*
  cycles. When it changed them from the test thread mid-cycle, the replayed
  commands reacted one tick early once (the log captured the new axes on the
  tick the live code missed them); pose still exact. Whether SimGUI or a real
  DS can do the same wasn't tested; the lesson mentions it and passes on
  AdvantageKit's advice to check replays. A ~7 s drive replays in ~5 s
  wall, mostly Gradle.
- **Lesson demos, measured:** ×1.1 in `SwerveModule.getPosition` during a
  replay of a clean run puts the replayed pose exactly 1.1× as far from the
  start (odometry starts at the origin). Recorded *with* that bug and
  replayed without it: (5.358, 4.193) → (4.871, 3.812), 0.618 m (alpha-8:
  0.660 and 0.657 m on the current probe's longer drive). The same
  ×1.1 in `ModuleIOTalonFX.updateInputs` (Try It #1, which Lessons 14 and 16
  refer back to): replay without it moves the pose 0.000 m, because the bug
  is in the recorded readings. `HeadingConstants.kP` ÷ 4 in replay:
  `DesiredModuleStates` differs on 38 ticks, `Pose` on none (alpha-8: 37
  ticks in all three runs, `Pose` none).
- **Ripple, all compiled (12–33, zero warnings; 33's tests pass):** the
  lesson-13 changes were carried into every later whole-file copy (`Robot`
  14–30, `Drivetrain` 14–17/25/26/29/30, `GyroIO` 16/29/30, `ModuleIO` and
  `SwerveModule` 29/30), converting only the lines Lesson 13 introduced.
  Each later lesson then had its own pass (14–17, 18–22, 23–27, 28–30,
  31–33, notes below), which converted its own lines the same way.
  Snapshot 34 (unmigrated) was not touched. The Lesson 33 state runs Two
  Corners in sim ((3, 3, 0°) → (5.98, 6.01, 178.9°)) and replays it with
  no differing sample.
- **`Telemetry.log` is not captured by AdvantageKit.** WPILib alpha-7's
  `TelemetryRegistry.registerBackend(prefix, backend)` would let a bridge
  record every `Telemetry.log` too (prototyped and working; `RobotBase`'s
  constructor registers `NetworkTablesTelemetryBackend` at `""` under
  `/Telemetry`), but the user chose `Logger.recordOutput`.

**v3 Lessons 14–17 record with AdvantageKit (2026-10-28), one lesson at a
time on Lesson 13's rules.** Each was checked by recording a SIM run with a
JUnit probe driving the real `Robot` (sticks, buttons and DS changes made on
the robot thread between cycles), replaying it with `AKIT_LOG_PATH=… ./gradlew
run` in `REPLAY`, and comparing every `/RealOutputs/…` key with its
`/ReplayOutputs/…` twin in the `_sim` file:

- **Lesson 14:** `Localizer/Pose` and the fake camera's `Localizer/VisionPose`
  are outputs (`Logger.recordOutput`); the `Field2d` widget stays on
  `Telemetry.log`. The fake sighting is an output because the Start button and
  the clock are replayed. Replay matched every output on every tick, the pose
  through three sightings included.
- **Lesson 15:** `@AutoLog` on `VisionIOInputs`, `Logger.processInputs(m_logKey,
  …)` in `LimelightPoseProvider` in place of the `Pose2d[]` `Telemetry.log`; the
  key is unchanged (`Localizer/<camera>/PoseObservations`, now the whole record
  array). **A `Vector<N3>` record field can't be logged** (measured):
  AdvantageKit's `RecordStruct` looks for a static `struct` field, `Vector` has
  only `getStruct(Nat)`, so it prints `NoSuchFieldException: struct` and
  "Failed to load nested struct", logs nothing for the trust, and the replay
  dies with a `NullPointerException` in `addVisionMeasurement` on the first
  frame. The record now holds `xStdDevMeters`, `yStdDevMeters`,
  `headingStdDevRadians` and a `stdDevs()` method that rebuilds the
  `Vector<N3>` with `VecBuilder.fill`; `VisionIOLimelight` fills them with
  `estimate.stdDevs.get(0..2)`. LimelightLib's MT2 heading trust measured
  ~1e7 (ignore). Replay matched on every tick. In SimGUI the input is under
  **NetworkTables → AdvantageKit → Localizer → <camera>**, shown as `[]` when
  empty and `[...]` with frames, the same as a WPILib struct array
  (`RealOutputs/Drivetrain/ModuleStates` shows `[...]` too); a single struct
  (`Pose2d`) decodes. Try It #5, measured on one recording: +0.5 m in X inside
  `VisionIOLimelight` moves the replayed pose 0.0000 m (the IO isn't built in
  replay); the same in `LimelightPoseProvider` ends it 0.5000 m along X.
- **Lesson 16:** `Drivetrain/SimulatedPose` is an output, recorded only
  `if (m_chassisSim != null)`, so a replay's file has it under `RealOutputs`
  with no `ReplayOutputs` twin. **Where the robot was set down at boot is a
  recorded input** (user decision, 2026-10-28): `first.robot.StartingPlacement`
  is a two-field `@AutoLog` class (`known`, `pose`); `Robot`'s constructor
  fills it only in `SIM` (`kSimStartingPose`), calls
  `Logger.processInputs("StartingPlacement", …)` and resets the estimate only
  `if (placement.known)`. A real robot records "not known"; a replay reads
  whichever the run recorded, so neither needs a hand-edited condition. It
  works from the constructor because `Logger.start()` (in the initializer
  block) ends with `periodicBeforeUser()`, which in replay loads the log's
  first entry, the init cycle that `LoggedOpModeRobot.startCompetition` saves
  with `periodicAfterUser` after the constructor (read in AdvantageKit's
  source). Measured: a SIM run (`Known` true, (3, 3, 0)) and a run recorded
  with the SIM branch disabled (`Known` false, a stand-in for a real robot's
  log) both replayed with `Localizer/Pose` matching on every tick, starting at
  (3, 3) and (0, 0). History: a plain `== SIM` condition made a sim replay
  start 4.24 m off (within 1 mm after 0.98 s, never bit-exact); an interim
  `!= REAL` fixed that but would have reset a real robot's replay. Carried
  into `Robot` 16–30 and Lesson 25's context snippet; `placeSimulatedRobot`
  and `withPoseReset` (Lessons 17, 25) are untouched by it.
- **Lesson 17:** no code change. B-Line's `withTelemetry(Telemetry.getTable())`
  stays: its values are at `/Telemetry/FollowPath/…`, saved in the `WPILIB_`
  log, not in the `akit_` one. Two Corners replayed with every output matching
  on every tick (`Localizer/Pose` 399 changes, `DesiredModuleStates` 201), and
  `Event: shoot!` printed again in the replay. B-Line's clock replays because
  `Timer.getTimestamp()` is `RobotController.getTime()` (bytecode) and
  `Logger.start()` calls `RobotController.setTimeSource(Logger::getTimestamp)`
  (source); the pose estimator's `MathSharedStore.getTimestamp()` goes through
  `Timer.getTimestamp()` too. Live run: (3, 3, 0°) → (5.97, 6.01, 178.8°),
  following for ≈4.0 s.
- **Opmode selection can replay one tick early.** In two Lesson 16 runs (DS
  changed from the test thread, then from the robot thread) the replay built
  `RobotTeleop` one tick before the live robot had, so `Drivetrain/CurrentCommand`
  and the first `DesiredModuleStates` came a tick sooner (same values, pose
  unaffected). `LoggedDriverStation` captures `OpModeId` through `ConduitApi`
  before `loopFunc` reads `DriverStationBackend`'s cache; in the live runs the
  cache saw the change a tick later. The Lesson 14, 15 and 17 runs didn't
  show it; every teleop run in Lessons 18–22 did (DS changed on the robot
  thread), the Lesson 33 auto runs didn't. Recorded, not worked around.
- **Where things are:** NT4Publisher puts inputs at `/AdvantageKit/<key>` and
  outputs at `/AdvantageKit/RealOutputs/<key>`; DataLogManager's `WPILIB_` log
  saves those NT topics too. Lesson 30's text now tells students to import
  `Telemetry` for its `…/Connected` lines, since `Drivetrain`,
  `SwerveModule` and `LimelightPoseProvider` no longer import it by then.

**v3 Lessons 18–22 record with AdvantageKit (2026-10-28), same rules and
method as 14–17:**

- **Lesson 18:** `@AutoLog` on `ElevatorIOInputs`; `processInputs("Elevator",
  …)` replaces four `Telemetry.log` lines with the same keys (AdvantageKit
  names each value after its field, capitalized). The profile setpoint
  (`getClosedLoopReference()`) stays an input: the profile runs in the
  motor controller. `Elevator/GoalMeters` is an output. Peak lag stowed →
  `kMaxHeight` in the real `Robot` loop with AdvantageKit running, read
  from the `akit_` log: 10.6–19.7 mm with the model over ten moves (the old
  `Telemetry` code under the same probe: 11.0–21.0 mm, read from the
  `WPILIB_` log), 82–112 mm with `kV` zeroed. Moves cluster near 11 mm or
  near 20 mm run to run. The lesson's "1.5–2 cm" was left alone; single
  moves at ~1.1 cm sit below it.
- **Lesson 19:** **the drawing is AdvantageKit's `LoggedMechanism2d` /
  `LoggedMechanismRoot2d` / `LoggedMechanismLigament2d`, recorded every tick
  with `Logger.recordOutput("Elevator/Mechanism", …)`** (user decision,
  2026-10-28, after first keeping WPILib's `Mechanism2d` on `Telemetry.log`).
  It replays like any output: a recorded run's `Elevator/Mechanism/...` keys
  (carriage length 318 changes, color 8) matched their replayed twins. SimGUI
  lists it in the **NetworkTables** menu under **AdvantageKit → RealOutputs →
  Elevator** and draws it live (checked under Xvfb with an animated
  `LoggedMechanism2d` probe); AdvantageScope's live source is
  `/AdvantageKit/RealOutputs/Elevator/Mechanism`. Alpha-7's AdvantageKit
  classes take measures everywhere, `getRoot(String, Distance, Distance)`
  included, so the v3 code passes `Distance`/`Angle` straight in (the old
  "this corner of WPILib only takes doubles" callout is gone); the classes
  also implement `TelemetryLoggable`. `Field2d` stays on `Telemetry.log`
  (AdvantageKit has no equivalent, and the pose is recorded).
- **Lesson 20:** `@AutoLog` on `ArmIOInputs`, `processInputs("Arm", …)`;
  `Arm/GoalDegrees` and `Arm/AtGoal` are outputs. The arm's ligament is a
  `LoggedMechanismLigament2d` on the carriage (`setAngle(Angle)`), recorded
  with the elevator's drawing. **The drawing is still a tick behind for the
  arm**, measured from the recorded drawing: on 670 of 671 ticks its arm
  angle equals the previous tick's `Arm/AngleDegrees` (minus the carriage's
  90°), the gap to the current tick peaking at 3.69° mid-swing (20° once at
  boot, when the first reading jumps to the −20° stop).
- **Lesson 21:** the switch and stator current are fields of the bundle, so
  they're recorded without the two `Telemetry.log` lines Lesson 21 used to
  add (removed from 21 on, with Lesson 20's marker). A homing run replayed
  the `Home` command, the switch, the −0.34 → 0.01 snap (one tick after the
  switch, in the recording) and every goal after it on the same ticks;
  `setVoltage`/`setPositionMeters` do nothing in replay, and needn't.
- **Lesson 22:** `hasGamePiece` likewise needs no log line (removed from 22,
  28–30, with Lesson 21's marker). `Sim/GamePieces` is sim-only truth,
  `Logger.recordOutput` from `ArmIOSim`, so only under `RealOutputs` in a
  replay. A capture run (home, arm down, drive onto (4.5, 3.2) with the
  roller in, capture stows the arm and raises the elevator to 0.75 m, score
  with the right trigger) replayed with the beam break, the `Capture`
  group's commands, both goals, the roller commands and the pose matching.
- **The Lesson 33 state now replays its path autos** (Blue 1): Two Corners
  (≈4.2 s getting ready, ≈4.1 s following, ends (5.97, 6.01, 178.7°)) and
  Pick Up (ends (6.00, 0.96, −90.0°)) replayed with every arm, elevator,
  drivetrain and localizer output matching on every tick. The one
  difference: `Alerts/errors` keeps "Flywheel motor is not on the CAN bus"
  after the boot flicker in replay, because the flywheel's inputs aren't
  recorded until Lesson 28's pass. AdvantageKit records the WPILib alert
  group as `RealOutputs/Alerts/…` on its own.
- **D-pad in `GamepadSim` is buttons** (`setDpadUpButton` etc.), not
  `setPOV`; a probe that set the POV moved nothing.

**v3 Lessons 23–27 record with AdvantageKit (2026-10-28), same rules and
method as 14–22:**

- **Lesson 23:** `Leds/Showing` and `Elevator/Homed` are outputs
  (`Logger.recordOutput`); `Leds` still has no IO layer. **The driver
  station replays**: `LoggedDriverStation.replayFromLog` sets
  `AllianceStation`, `Enabled`, the robot mode, `OpModeId` and the joysticks
  through `DriverStationSim`, and `RobotState.isDisabled()` and
  `MatchState.getAlliance()` read `DriverStationBackend` (AdvantageKit's
  source and `javap`). Measured: a run on Red 2 (alliance color logged by a
  probe-only output) replayed `#FF0000`. **The disable edge replays a tick
  early, like opmode selection:** the log has `/DriverStation/Enabled` false
  on the tick before the live loop saw it, so the replay's `Leds/Showing`
  says "Disabled" one tick sooner (four runs, the DS changed on the robot
  thread or the test thread). Every other output matched.
- **Lesson 24:** `Superstructure/State` (kept as `m_state.name()`, so the
  value is the same string) and `Superstructure/Rejected` are outputs.
  **The `Debouncer` replays:** `org.wpilib.math.filter.Debouncer` reads
  `MathSharedStore.getTimestamp()`, which `RobotBase`'s `MathShared` answers
  with `Timer.getTimestamp()` (bytecode), the clock `Logger.start()`
  replaces. Measured, a run with a refused intake while disabled and
  unhomed, homing, intake, a capture, a refused intake in `HOLDING`, a
  score and a refused score in `IDLE`: every state change and all three
  refusals on the same ticks in the replay; `HANDOFF` five ticks after the
  beam break, `HOLDING` 56 ticks after `HANDOFF`. A refusal made while
  disabled is recorded (the request coroutine runs disabled).
- **Lesson 25:** no new log lines. **`addOpMode` IDs are stable**: the seven
  opmode IDs printed in the recording and in the replay were identical
  (`Pick Up` 72057595124488954, `RobotTeleop` 216172781968692725, …). Pick
  Up then Aim While Driving in one session replayed with every output
  matching on every tick, the event-driven `INTAKING`/`HANDOFF`/`HOLDING`/
  `SCORING` included; the replay built each `PathAuto` one tick sooner (the
  known skew), invisibly. Pick Up ended (6.00, 0.96, −90.0°), Aim While
  Driving (8.01, 7.02, −1.2°). The text now says B-Line's `FollowPath/` keys
  are under **Telemetry** and the rest under **AdvantageKit**.
- **Lesson 26:** no new log lines; Try It #6 says the plan is an output.
  Drive To Pose from the boot pose (3, 3, 0°) replayed exactly: `Travel
  Toward`, `Approach` 1.075 s later, ending bit-identical at (5.007, 4.002,
  89.99°) about 2.5 s after enable.
- **Lesson 27:** `Aim/ErrorDegrees`, `Aim/FeedforwardRadPerSec` and
  `Aim/IsAimed` are outputs, recorded only while something asks `Aim` for a
  spin rate. Aim While Driving and teleop aiming (left trigger, strafing)
  replayed with all three matching (388 changes). The teleop leg starts at
  the auto's start pose, because disabling rebuilds the auto opmode.
  Lesson 32's "the `Aim/` keys are absent with tag 220" was measured on
  `Telemetry` and still needs re-measuring on AdvantageKit.

**v3 Lessons 28–30 record with AdvantageKit (2026-10-29), same rules and
method as 14–27:**

- **Lesson 28:** `@AutoLog` on `FlywheelIOInputs`, `processInputs("Flywheel",
  …)` (same keys); `GoalRps` and `AtSpeed` are outputs. The speedometer is
  `LoggedMechanism2d`/`LoggedMechanismRoot2d`/`LoggedMechanismLigament2d`,
  recorded with `Logger.recordOutput("Flywheel/Dial", …)`, measures passed
  straight in (`kDialSize.div(2)`, `setAngle(Angle)`). SimGUI draws it live
  under **NetworkTables → AdvantageKit → RealOutputs → Flywheel → Dial**
  (Xvfb, needles at the 30 rot/s idle). A teleop spin-up replayed with every
  flywheel key matching; idle to `AtSpeed` at 60 took 1.21 s. The text's
  `FlywheelIOTalonFX` had built its motor on `CANBus.systemcore(0)`, which
  the snapshot never used; fixed.
- **Lesson 29: the battery voltage is a recorded reading.** AdvantageKit
  doesn't replay it: `LoggedSystemStats` only saves `SystemStats/BatteryVoltage`
  (no replay path), and nothing feeds `RobotController.getBatteryVoltage()`
  from a log. `simulationPeriodic()` does run in `REPLAY`
  (`LoggedOpModeRobot` calls it whenever `isSimulation()`), so the battery
  model works out a voltage of its own from the replayed currents. Lesson
  16's `StartingPlacement` principle, smallest form: `first.robot.PowerReadings`
  (`@AutoLog`, one field `batteryVolts`), a local in `robotPeriodic()` filled
  from `RobotController` and passed through `processInputs("Power", …)`, so
  the key stays `Power/BatteryVolts`. `TotalCurrentAmps` and `BrownedOut` are
  outputs and read `power.batteryVolts`; so does Lesson 30's low-battery
  alert. The model stays in `simulationPeriodic()`. Measured: a run recorded
  on the tired battery (low 8.17 V) and replayed with the default battery
  line, a stand-in for a real robot's log, matched on every `Power` key; the
  same run with the voltage as a `recordOutput` differed on 456 of 457
  samples, by up to 2.45 V. The four supply-current `Telemetry.log` lines
  went (recorded with the bundles). New Try It #6 replays a tired-battery
  log.
- **Lesson 29's tables, re-measured (user decision, 2026-10-29: every row,
  about ten runs each).** Real `Robot` loop at its 20 ms rate, the same moves
  every run (Back to home, then D-pad up, left trigger held and the left
  face button together), ten runs per configuration; peak total draw,
  battery low point, `BrownedOut`, and the elevator's and flywheel's state
  when the trigger is released 3 s later.
  - **Fresh battery** (text rewritten): no limits 199.5–202.4 A /
    7.95–8.01 V; defaults 96.8–143.7 A / 9.13–10.06 V; budget 58.4–87.4 A /
    10.25–10.83 V. No brownout in 30 runs; elevator at 1.450 m and flywheel
    at 60.4 rot/s every time. (Alpha-8: 197–275 A / 6.50–8.05 V, 84–126 A /
    9.48–10.33 V and 61–110 A / 9.80–10.77 V; the text says those now.)
  - **Tired battery** (11 V, 40 mΩ; **text rewritten to report how often,
    user decision 2026-10-29, option A**): budget 67.4–87.5 A / 7.50–8.31 V, no brownout, everything
    finishes. **Defaults browned out in 2 of 10 runs** (153 A / 4.87 V, four
    samples under 6.3 V spread over 0.4–0.8 s; the mechanisms still
    finished); the other eight 83.8–110.9 A / 6.56–7.65 V. **No limits
    browned out in 10 of 10**, starting at enable (the flywheel's idle
    spin-up, before the moves); in 7 runs it collapsed to 0.00 V (peaks
    368–619 A, elevator reaching 0.13–0.52 m, flywheel peaking 39–51 rot/s
    and ending at 0), in 3 it dipped to 1.0–2.9 V and the mechanisms
    finished anyway (flywheel 60.4 or 25 rot/s at release). The old story,
    "defaults survive", held in only 8 of 10. The table now has a "Browned
    out" column (10, 2 and 0 of 10), and the text calls the defaults a
    gamble and the budget the only configuration safe every time (worst run
    1.2 V above 6.3 V). The two default brownouts were the two runs that
    peaked at 153 A; the other eight stayed at or under 111 A. At the first
    no-limits brownout (0.22–0.24 s after enable) the flywheel is the only
    motor drawing (126–132 A). Try It #4 now says to run each setting a few
    times. (**Superseded 2026-10-31:** over thirty alpha-8 runs the budget
    browned out in 1 and the defaults in 4, and on alpha-7 too, so the text
    no longer says the budget is safe every time and the table is the
    thirty-run one; see the Lessons 28–32 block.)
  - Why peaks vary: they're spikes a few ticks long that 20 ms samples
    catch or miss (the elevator's own supply peak was 6.8 A in one run and
    32.4 A in another, on the same climb). The fresh table says so.
- **Lesson 30:** the duplicate `…Connected` log lines went (recorded with
  the bundles). **AdvantageKit records the alerts itself**: `AlertLogger`
  (source) writes each WPILib alert group as outputs every tick, the default
  group as `Alerts` with `.type = "Alerts"` and `errors`/`warnings`/`infos`,
  most recent first; AdvantageKit's own group is `AlertGroups/AdvantageKit`.
  A group appears once any `Alert` exists. In SimGUI, **AdvantageKit →
  RealOutputs → Alerts** drew the same panel as the old `/Telemetry/Alerts`,
  side by side, and both cleared together, so `showAlerts()` and its imports
  are gone and §4 points at AdvantageKit's copy. **The "raised once" demo is
  now the student's own:** §7 has them write `if (!m_gyroInputs.connected) {
  m_gyroDisconnected.set(true); }`, flip **Unplug Gyro** true then false
  (measured: up within a tick, still up at the end), and restore the
  one-line `set`. Try It #8 is a sticky "browned out since boot" alert:
  measured on the tired battery with every limit off, `BrownedOut` changed
  119 times and read false at the end at 11.0 V, while the sticky alert
  stayed up.
- **Lesson 30 measurements, real `Robot` loop:** boot flicker on 10 of 10
  fresh launches (elevator, arm and flywheel motors, both cameras and the
  CANcoders on modules 1–3, all clear the next tick, 0.15–0.27 s later;
  the flywheel one tick more in 2 of 10; alpha-8: the motors' alerts last 2–7 ticks,
  see the Lessons 28–32 block). Each unplug switch (gyro,
  CANcoder 9, limelight-front) raised and cleared its alert on the first
  tick that read it. Fresh battery: no low-battery warning while enabled;
  the recorded rail was below 11.5 V for 0.72 s (to 11.26 V) on enable and
  1.64 s (to 11.19 V) on a shot. Tired battery: warning on the second tick
  after boot, cleared on enable, back on disable. **Alerts replay:** all
  five runs (switches, tired battery, raised-once gyro, sticky brownout)
  replayed with every `Alerts` error and warning on the same ticks.
- **The Lesson 33 state's Two Corners replays with 0 differing samples**
  since Lesson 28's pass; the flywheel's disconnected alert clears in the
  replay as it did live.

**v3 Lessons 31–33 record with AdvantageKit (2026-10-29), the last pass:**

- **Lesson 31:** every `Logger.processInputs` and `recordOutput` overload
  starts with `if (running)`, and only `Logger.start()` sets it (source). A
  test never builds `Robot`, so in a test those calls do nothing:
  `updateInputs` still fills the inputs object, `processInputs` leaves it
  alone, and no output exists anywhere a test could read back. A callout in
  §5 says so and points at getters and the inputs. The snapshot's two test
  files now match the lesson's blocks (comments only had differed).
- **Lesson 32 replays its fix.** `Elevator/AtGoal` and
  `HeightErrorMeters` became outputs (the last `Telemetry.log` lines in
  31–33). Recorded in the real `Robot` loop with the typo (Back, then D-pad
  right twice): `RealOutputs/Elevator/AtGoal` false all session. The same
  log replayed through `Centimeters.of(0.1)`: `ReplayOutputs` true 1.20 s
  after each goal step to 0.75, false for one or two ticks while the
  carriage overshoots (1.29 mm in the loop), true for good from 1.26 s (two
  recordings, both presses). Replayed through the typo code it matches the
  recording. The lesson uses Lesson 13's method and mentions `replayWatch`;
  every "empty doorway" sentence and the README row are gone. **The v3
  second example is the `kAimTagId = 220` typo, not the classic's `lib_key`
  case mismatch** (that one was never in this track); kept, with a note that
  B-Line's `FollowPath/` values are only in the `WPILIB_` log, which also
  carries AdvantageKit's outputs via NetworkTables.
- **Lesson 33:** the SysId signals are in `WPILIB_*.wpilog`, not
  `akit_*.wpilog`; the lesson now says to open the `WPILIB_` file. Under
  replay, `RobotUtility`'s own `EventLoop` fired on the replayed buttons and
  every output matched (`Flywheel/CurrentCommand`'s SysId commands
  included). (Alpha-8, 2026-10-31: the `EventLoop` and the hand-built routine
  are gone; a replay of all four tests through the real `SysIdRoutine`
  matched too, see the batch 3 block below.) The replay also writes a second `WPILIB_` file, because
  `SysIdRoutineLog` starts `DataLogManager` on first use; its SysId values
  matched the recording's, with different timestamps.

**The v3 track builds on WPILib 2027 alpha-8 (2026-10-30).** `code/OpModeV3Robot`
pins GradleRIO `2027.0.0-alpha-8`; nothing else in the template changed
(the OpMode template and `CommandsV3.json` are identical to alpha-8's).
**Alpha-8 keeps the vendordep year `2027_alpha7`** (GradleRIO's
`wpilibYear` default, native-utils' exact-match year check), so every
pinned alpha-7 vendordep loads, and a vendordep declaring `2027_alpha8`
would be refused. The marketplace has no `2027_alpha8` folder; alpha-8
builds publish under `2027_alpha7`. Measured on alpha-8: Lessons 0–33
compile with zero warnings, Lesson 33's tests pass, `./gradlew run` starts
SimGUI, the Lesson 33 Two Corners auto ends where it did, and record/replay
works (AdvantageKit has no alpha-8 build; its alpha-7 jar runs). What
alpha-8 changed that the lessons meet, read from source at the tags and
measured where it matters:

- **Mechanism commands are cancelled on disable** (#9417):
  `Mechanism.controllableDuringDisabled()` defaults to false, the scheduler
  cancels any command requiring such a mechanism when the robot disables,
  and queues no default commands while disabled. Default commands come back
  on enable. **`inState(X).whileTrue(...)` did not**: disabled mid-`INTAKING`
  and re-enabled, the intake motion never restarted (state stuck
  `INTAKING`, roller 0 rps for 8 s); on alpha-7 it finished. User decision
  2026-10-30: rebind so the motion resumes. **Done the same day:** Lesson
  24's four bindings are `inState(X).and(RobotState::isEnabled).whileTrue(
  motion)`, in `Robot` 24–30; `retryWhileTrue` and `ifTrue` were measured
  and rejected (see the Lesson 24 notes).
- **The Trigger-cache bug Lesson 33's opmode-owned `EventLoop` worked around
  is fixed** (`unbindStaleTriggers` no longer unbinds cached triggers):
  plain `driverController.back()` triggers in `RobotUtility` ramped on every
  selection (alpha-7: the first Utility selection after Teleop did nothing).
  User decision 2026-10-30: remove the workaround. **Done 2026-10-31:**
  `RobotUtility` uses plain triggers and an empty `periodic()`; the lesson
  text about the bug is gone (batch 3 block below).
- **Commands V3 has a real `SysIdRoutine`**
  (`org.wpilib.command3.sysid.SysIdRoutine`, #8304): `new
  SysIdRoutine(Config, SysIdMechanism)`, `Config.defaults()` (1 V/s, 7 V,
  10 s), `Direction.FORWARD/REVERSE`, `quasistatic`/`dynamic` built with
  `whenExited`. User decision 2026-10-30: Lesson 33 uses it. **Done
  2026-10-31:** the hand-built `commands/SysIdRoutine` is deleted and the
  lesson wires up WPILib's (batch 3 block below).
- **`DCMotor.getKrakenX60` changed** (#9378): 7.09 → 7.157 N·m stall,
  366 → 374.4 A, 6000 → 6065 RPM (FOC 9.37/5800 → 9.362/5785). Lesson 28,
  bare scheduler, five runs each: rest → 60 rot/s 2.30–2.32 s → 2.24–2.26 s;
  idle → 60 1.24 → 1.20 s; held 60.44 rot/s on 7.21 V → 60.62 on 7.16 V;
  `kV`/`kA` zeroed 43.27 → 43.40 rot/s. Teleop end Y moved about 4 cm.
  User decision 2026-10-30: re-measure every motor-dependent number and
  redo the spec-sheet arithmetic with the new figures. **The arithmetic is
  done (2026-10-30, OpMode track only; the classic track keeps 6000 RPM and
  7.09 N·m, the rule in the Lesson 18 notes below). The re-measure is done
  for Lessons 7–32** (the three "re-measured on alpha-8" blocks below: 7–22,
  24–27 and 28–32) **and Lesson 33 (2026-10-31, the batch 3 block below)**;
  `kraken-remeasure-inventory.md` in the working files lists them.
  - **Where 7.157 N·m and 6065 RPM come from:** allwpilib #9378, commit
    `39599a7a9`, "Update the Kraken X60 DCMotor factories to use values from
    the CTRE Motor Testing Lab". Its message says it "commonizes Kraken X60 to
    use the dyno data in the CTRE Motor Testing Lab, which is the same source
    used for the Kraken X44 and Minion"; the source comment cites
    `motors.ctr-electronics.com/dyno/dynometer-testing/` (the old one cited
    CTR's launch announcement). Confirmed in the alpha-8 source and by `javap
    -c` on `wpimath-java-2027.0.0-alpha-8.jar`: `new DCMotor(12, 7.157, 374.4,
    2, rpm(6065), n)`. Free current is 2 A, unchanged. The lessons say "WPILib's
    motor model, from CTRE's dynamometer data" (Lessons 10, 18, 28, 33) and
    don't call the numbers a spec sheet any more; Lesson 33 still uses
    "spec sheet" for the general idea of published numbers.
  - **The OpMode rule now:** 6065 RPM on 12 V = 101.08 rot/s ⇒ **0.1187 V per
    rotor rotation/sec**, and 7.157 N·m stalled on 12 V ⇒ **1.677 V per N·m
    at the rotor**. Same walk as before (mechanism → ÷ gear ratio → × the
    factor). Still don't use the kT/R/Kv form.
  - **Constants** (rounded the way each lesson rounded; old → new):
    `kElevatorKV` 1.44 → **1.42** (12 × 0.1187), `kElevatorKG` 0.18 →
    **0.17** (0.104 × 1.677 = 0.174), `kElevatorKA` 0.003 (0.00169 × 1.677
    = 0.00283), `kArmKV` 6.0 → **5.94** (50 × 0.1187), `kArmKG` 0.25 (0.149 ×
    1.677 = 0.2499), `kArmKA` 0.055 → **0.054** (0.032 × 1.677 = 0.0537),
    `kFlywheelKV` 0.12 → **0.119** (a judgement call, flagged in the report: three
    digits, like `kA`; at two it would stay 0.12 and keep a 1% error in
    §3's 7.2 V), `kFlywheelKA` 0.106 → **0.105** (0.01 × 2π × 1.677 =
    0.1054), `kDriveKV` 0.8 (6.75 × 0.1187 = 0.801, text only),
    `DriveConstants.kMaxSpeed` `100.0` → **`101.08`** rot/s (4.73 → 4.78 m/s,
    "about 4.8"), and `FlywheelConstants.kFreeSpeed` `100` → **`101.08`**
    (the dial's full scale is the motor's free speed; 60 rot/s is now 59.4%,
    "about 60%"). `kFlywheelKS` 0.15 and `kFlywheelKP` 0.3 are not motor
    arithmetic and stay.
  - **Derived figures in the text:** Lesson 18's "1.42 × 6.3 ≈ 9 V" and 7 cm
    (0.45 drum rotations) hold at the digits quoted; Lesson 20's cruise
    needs 2.97 V ("about 3") and the 18° holds; Lesson 21's homing push is
    0.7 + 0.17 = 0.87 V over 1.42 V per drum rot/s (about 10 cm/s) and the
    unpowered sink 0.17 ÷ 1.42 × 0.16 m = 1.9 cm/s ("just under 2");
    Lesson 28's headroom 12 − 7.14 = 4.9 V, `kV` times 60 = 7.1 V, and the
    kV-less fixed point 18 ÷ 0.419 = 42.96 rot/s (was 42.86). Lesson 12 now
    shows the 101.08 ÷ 6.75 = 14.97 wheel rps arithmetic behind `kDriveKV =
    0.8`.
  - **Snapshots:** `Constants.java` in `code/v3/lesson-10…32` and `34` (34
    carries the drive, elevator and arm values; only those lines and their
    comments changed). The `kMaxSpeed` comment now says 6065 RPM / 101.08
    rotations/sec / about 4.8 m/s.
  - **Kept as they were until the re-measure jobs** (the lesson text quoted
    the old simulation): every `Measured`/`about` value in the Kraken-
    dependent lessons, for instance Lesson 28's "43.27", "60.44 rot/s",
    "7.22 V" (the last sits next to `kV × 60 = 7.2 V`, which is now 7.1 V),
    and Lesson 18's sag and lag figures. They were not wrong by much, since
    the true physics moved about 1%. Lessons 7–33 are re-run now (the blocks
    below).
  - **`merge_constants.py` and retired values:** see `RETIRED_VALUES` in
    the merge notes at the top.
- **New Commands V3 API:** `Command.onExit()`/builder `whenExited(Runnable)`
  runs on finish, cancel and interrupt (the `finallyDo` the lessons used to
  work around with `whenCanceled`). **Adopted 2026-11-12 (user decision:
  only the workarounds)** wherever cleanup was written twice, once after the
  loop/`await` and once in `whenCanceled`: Lesson 6 `DriveModule.driveDistance`
  (where `whenExited` is taught, with the choice between it and
  `whenCanceled`), Lessons 8/9 `turnToHeading`/`driveDistance` and their
  copies in the `Drivetrain` of 10–17, 25, 26, 29, 30, Lesson 25
  `handingRotationBack` (Autos 25–27), Lesson 26 `approach` (and its
  copies). **Probe of the hooks, real scheduler, alpha-8 (builder-made
  commands with both hooks printing):** natural finish runs `EXIT` only;
  `.until(...)` ends the inner command by cancelling it, `EXIT` then
  `CANCEL`; a button-release cancel, a conflicting-command interruption and
  a disable-cancel are each `EXIT` then `CANCEL`; a cancelled parent runs its
  own `EXIT`, `CANCEL`, then the awaited child's `EXIT`, `CANCEL`. So
  **`whenCanceled` is *not* a workaround on `.until(...)` chains, or on
  commands that never finish by themselves** (Lessons 1, 2, 5, 11, 14, 20, 21,
  23, ...); those stay. **Lesson 26 `travelToward` keeps `whenCanceled` on
  purpose**: it finishes while still moving, so stopping on exit would break
  the handoff to `approach`. Runtime checks after the switch: Lesson 6 and
  8/9 commands leave the drive duty at 0.0 both finished and cancelled;
  `handingRotationBack` clears BLine's static `Follower.rotationOverrideSupplier`
  on a finish and a cancel (wrapper called by reflection on a dummy command),
  and a real Aim While Driving disabled mid-override ends with it cleared;
  Pick Up still ends (6.00, 0.95, -90.0), Two Corners (5.98, 6.02, 178.8);
  Drive To Pose ends (5.01, 4.00, 89.96) and disabling in `Travel Toward` or
  `Approach` leaves the chassis at 0 (weak evidence for `Approach`: the
  chassis reading is taken 0.8 s after the disable, when the wheels may have
  stopped anyway; the hook table is the stronger proof). Probes are
  not in the repo. Lesson 20's `runRoller` is unchanged.
  `Trigger.ifTrue(Command)` (#9403) and `retryWhileTrue`/`retryWhileFalse`
  (all in alpha-8's `Trigger.java`; not used, see the Lesson 24 notes);
  robot-mode binding scopes (#9271).
  `Trigger.unbind()` is gone (unused here).
- **SimGUI has a native Alerts window, DS → Alerts** (#9353, hidden by
  default), reading `WPI_GetAlerts()`; on a fresh Lesson 30 launch it lists
  "Elevator has never been homed", and **Unplug Gyro** adds the gyro error.
  Lesson 30 §4 mentions it. Other Devices is now a nested tree.
- **SystemCore has six SmartIO ports, 0 to 5** (`PortsJNI.getNumSmartIo()`
  is 6, measured in sim 2026-11-20): an `AddressableLED` on 6 or above throws
  `AllocationException` "Invalid Index for AddressableLED … Maximum: 5", and
  an LED strip can't take a channel a `DigitalInput` holds. `DigitalInput`
  still allocates on 6–9 in sim (hardware not checked). Lesson 23's channel
  callout says the numbers stop at 5; the course uses 0, 1 and 5.
- **`./gradlew simulateJava` now fails** ("The simulateJava task has been
  removed. Use run instead."); `simulateExternalJava` still writes VS Code's
  `java.json`. GradleRIO no longer bundles cscore/cameraserver/opencv/
  apriltag (nothing in 0–33 used them).
- **Unchanged and still relied on:** no `MathUtil.clamp` (the JDK's
  `Math.clamp` exists); `Units.radiansToRotations` exists (in alpha-7 too;
  Lesson 12's "no shortcut" sentence was wrong and is fixed); sim
  `isBrownedOut()` is always false; `DriverStation` still small;
  `OpModeRobot` still needs the second `publishOpModes()`;
  `Scheduler.runCommands` still reverse order; `RobotState.getOpModeId()` is
  0 until the program starts, so `Robot`-constructor bindings stay Global
  (now documented); `BindingScope.ForOpmode` still compares only the ID;
  SimGUI still starts on Red 1; `Telemetry.log` snapshot semantics,
  `HAL.initialize()`, `Translation2d.getAngle()` optional, `Alert` ids,
  `SimDevice.create` null on duplicates, `debounce` RISING, `GamepadSim`
  bitmasks, `Field.loadField`, `SequentialGroup` requirements, and no
  `onlyIf`, all as before. `DataLogManager` adds its own alert group
  (`lowSpace` under 400 MB free), so a low-disk machine can show an extra
  `AlertGroups/DataLogManager`. Replays showed the one-tick skew on a few
  more keys than on alpha-7 (Flywheel commands in 4 of 8 recordings).

**v3 Lessons 7–22 re-measured on alpha-8 with the committed Kraken constants
(2026-10-30, batch 1 of the user's "re-measure them all").** Gains in the
snapshots: elevator `kV` 1.42 / `kG` 0.17, arm `kV` 5.94 / `kA` 0.054,
`kMaxSpeed` 101.08 rot/s. Every figure is "(alpha-8)". Method: **RIG** for
the steering, elevator and arm (the real class and IO built after
`HAL.initialize()`, `DriverStationSim` enabled, `Scheduler.run()` on a fixed
20 ms deadline schedule, a 2 s warm-up, each move repeated, a fresh JVM per
configuration); **LOOP** for Lessons 15–17, 21 and 22 (the real `Robot` on
its own thread, `GamepadSim`, Blue 1); **record and replay** for Lesson 13.
Wherever a number surprised, the same probe was run on a build of the commit
before the alpha-8 switch (`76dd0f9`, via `git worktree`). The probes are
listed at the end of the working inventory, not kept in the repo.

- **Lesson 7, one `SwerveModule`, 90° at 20 ms:** `kP = 0.0005` comes
  within 1° at 6.3 s (alpha-7 build: 6.4 s), within 0.3° at 9.0 s, and
  stops 0.24° short from 10 s on, no overshoot. The lesson said "about 9
  simulated seconds to close the last degree", which matched the 0.3° point,
  not the 1° one; it now gives both (about 6 s to within a degree, about 9
  to within a third of one). `kP = 0.005`: within 1° at
  0.5 s, within 0.1° at 0.76 s, overshoot 0.000°.
- **Lesson 13, record then replay (three drives each):** `* 1.1` in
  `SwerveModule.getPosition` recorded and replayed without it: the pose
  moves 0.660 and 0.657 m (the lesson says 0.66 m; the 0.618 m in the
  alpha-7 note came from a shorter drive). The same replayed over a clean
  recording ends 1.0999 times as far. In `ModuleIOTalonFX`: 0.000 m.
  `HeadingConstants.kP` ÷ 4: `DesiredModuleStates` differs on 37 ticks in
  all three, `Pose` on none (lesson says 37). A clean record and replay:
  no differing step on `Pose` or `DesiredModuleStates`.
- **Lesson 15, Try It #3 (a parked robot, the camera scattered by
  `0.015 × distance ÷ √tags`):** 0.51, 0.26 and 0.38 m of drift in 60 s
  (the lesson now says 25 to 50 cm; it said "about 60 cm in one run").
  Random, nothing to do with the motors.
- **Lesson 16, vision off:** quarter stick for 3 s ends 0.0 cm off (0.7 cm at
  the worst); a full-stick start from a stop 1.5 s long ends the estimate
  8 cm ahead of the truth, held (34 cm at the worst); a full forward-then-
  reverse leaves it 74 cm ahead, held, 98 cm at the worst. With vision on it
  is pulled back to 0.0 cm at rest (worst 31 cm). The lesson only says
  "creeps ahead and stays there", unchanged.
- **Lesson 17, Two Corners (six runs, plus the same probe on alpha-7):**
  following lasts 4.13–4.23 s (alpha-7 4.16–4.27); the robot reaches 14–16 cm
  past the corner's x of 6.0 (alpha-7 13.9–15.3), 6 cm past the end's y;
  the cross-track error peaks at 0.46–0.49 m; `Event: shoot!` fires 82%
  up the second leg (a handler registered after the `Robot` is built; stdout
  capture doesn't work under Gradle); the estimate and the truth stay within
  0.9–2.1 cm. The lesson's "5–12 cm" was wrong on alpha-7 too (now 14–16).
  Try It #2: handoff radius 0.05 → 50–52 cm past the corner, 4.56–4.69 s
  (+0.4–0.5 s); 3 m/s → 69–74 cm past the corner, 36–37 cm past the end
  (lesson now 70 and 35; it said 60 and 30). **Try It #3 didn't
  reproduce, on alpha-7 or alpha-8:** `kCrossTrackP`
  0 gives 13 cm past the corner and a 0.47 m cross-track peak, the same as
  the default, so no "half a meter wide"; 15 swings ±0.2–0.26 m about once a
  second on the second leg but **finishes at 4.6–4.8 s**; 30, 60 and 120 do
  swing ±0.42, ±0.45 and ±2 m and never finish (still following at 40 s).
  User decision 2026-10-30: drop the `0.0` half and demonstrate only a
  gain that's too high, at 30 (one alpha-8 run: cross-track and the
  simulated x swing ±0.41 m, 6 zero crossings in the last 5 s, so a full
  swing about every 1.7 s; still following at 40 s). §10's sentence that the
  cross-track loop pulls the robot back onto the second leg now says only
  that it settles there, since the error shrinks the same way at 0; why
  wasn't checked in B-Line's source.
- **Lesson 18, RIG at Lesson 18:** zeroing `kElevatorKG` sags the hold
  1.5576 mm (same to four digits on alpha-7, where `kG` was 0.18); the settled
  gap with the model is **0.194 mm** short (alpha-7 0.116 mm; the lesson's
  "under a quarter of a millimeter" holds); `kElevatorKV` zeroed: peak lag
  90.96–90.98 mm in five moves (lesson "about 9 cm"). With the model:
  11.3 mm in 26 of 30 moves, 20.0–20.2 mm in 4 (a late tick; alpha-7 build
  11.0–11.1 and 19.7), so the lesson says **1–2 cm** (was 1.5–2).
  **Unexplained:** WPILib's `ElevatorSim` alone holds at 0.174 V (confirmed:
  0.174 V drifts 0.11 mm in 10 s), but the Phoenix-driven sim needs about
  0.194 V commanded (`kG + kP × gap`, both ways), on alpha-7 as well. The
  Kraken job's note that the true hold is 0.174 and the floor would shift
  0.03 mm doesn't hold for the integrated sim.
  **The logged gap is bigger than the controller's error while moving
  (2026-11-18, Figure 18.2's probe plus a second `TalonFX` handle on ID 20
  reading `getClosedLoopError()`):** through the cruise the firmware's own
  error is −0.05 mm with the model (median of two runs; one run showed
  −4 to +10 mm on 8 of 36 ticks) and 70.7 mm with `kV` zeroed, while
  `SetpointMeters − HeightMeters` reads 10 or 20 mm and 81 or 91 mm. The
  extra is 10 or 20 mm in every run, which is 1 m/s × half a tick or a
  whole one; that is the 11/21 mm bimodality. The applied voltage agrees
  with the firmware (9.05 V = 20 × 0.444 drum rotations + 0.17), so the
  "about 7 cm" prediction was right and the old "plus the transient" was
  wrong: the 91 mm is flat through the cruise. All three signals carry
  the same timestamp, so the cause isn't established (the 20 ms physics
  step against the firmware's own clock is a guess). Lesson 18 §10 now
  says this, and that `kP` has almost nothing to do at cruise with the
  model. Lesson 20's bimodal arm lag (2.2° / 3.9°) probably has the same
  extra; not checked. **`kP` alone** (`kG`, `kV`, `kA` zeroed, stowed →
  `kScoreMid`, Figure 18.1): 82 mm behind at the widest while moving; the
  hold reads 1.52 or 1.56 mm below the goal (it toggles by the height
  reading's 0.039 mm step), mean 1.54, so the lesson says **about 1.5 mm**
  where it said 1.6 (the `kG`-only 1.5576 rounded). The model holds 0.194
  mm low, as above.
- **Lesson 20, RIG at Lesson 20:** the hold table is unchanged
  (+0.24 at −20°, +0.25 / +0.18 / 0.00 / −0.18 / −0.25), as is the 0.09° gap
  at 0°. Peak lag intake to stow is **bimodal with the sampling phase**:
  2.2° in 4 of 5 runs, 3.9° in 1 (alpha-7 build: 2.2 and 3.65), the lesson
  now says two to four; `kArmKV` zeroed 19.6–19.9° (alpha-7 build
  20.4–20.7; lesson "about 20"); negative `kG` 5.1° in 3 of 4 runs, 6.9° in
  one (lesson "5° to 7° instead of 2° to 4°"), held at 0° it sags 3.08°.
  Roller 60.94 rot/s at 0.6, under 1 rot/s 0.40–0.42 s after release (the
  lesson's "around 60" and "about half a second" stand). Try It #3: with
  the clamp bypassed the setpoint stops at 180 and the voltage at −0.25 V;
  with `ForwardSoftLimitEnable` off too it runs to 270 at +3.0000 V and
  119.02 A. The drawing's one-tick lag is 3.69° per tick at cruise (3.87 once),
  against the lesson's "about 3.5°", kept.
- **Lesson 21, LOOP at Lessons 21 and 22:** the unpowered sink 1.958 cm/s;
  `AtBottomLimit` flips true 17.9, 18.1 and 18.4 s after launch with the
  snap −0.3400 → 0.0100; D-pad up before homing reads 1.1499 m at 3.000 V
  and 119.0 A; homing descends at 9.719 cm/s and lands 15.35 s after Back;
  −3 V against the bottom stop draws 118.98 A at 0.00000 m/s. All the lesson's
  figures stand.
- **Lesson 22:** the roller at 0.6 holds 60.94 rot/s in open field with
  `HasGamePiece` false throughout; the 18 s callback is the Lesson 21 figure.

**v3 Lessons 24–27 re-measured on alpha-8 with the committed Kraken constants
(2026-10-30, batch 2a of the user's "re-measure them all").** Every figure is
"(alpha-8)" unless it says alpha-7 (a `git worktree` of `76dd0f9`, same probe).
Method: **LOOP, scripted by tick.** The real `Robot` on its own thread after
`HAL.initialize()`, Blue 1, `DriverStationSim`, and a script that runs from an
`addPeriodic` registered after every robot periodic, so it sees the state after
that tick's subsystem periodics and every stick, button and DS change it makes
lands between cycles. Times are tick counts × 0.02 s (the loop ran at
20.0–20.2 ms per tick over each run); speeds and accelerations come from
`Drivetrain.getSimulatedPose()` differences at dt = 0.02. The boot sequence is
the same in every probe: Teleop (or the auto) selected at tick 75, enabled at
tick 105–110, so **"enable" is 2.2 s after the first robot cycle** and the
carriage has been sinking for 2.2 s. The probes are listed at the end of the
working inventory, not kept in the repo.

- **Lesson 24 (Lesson 24 state, 12 fresh launches, 3 more on alpha-7):**
  - Homing, Back to `IDLE`: pressed 5 ticks after enable (2.2 s after launch)
    154 ticks (3.08 s) in 3 of 3; 30 ticks after, 149 in 3 of 3; 60, 143 in
    2 of 2; 100, 135 in 2 of 2; 150, 125; 300 (8.1 s after launch), 95. Alpha-7:
    156 (5 ticks, 2 of 2) and 145 (60 ticks). So the lesson's "150 to 170 ticks
    (3 to 3.4 s)" was never reachable by a press after enabling, on either
    alpha; it now says **125 to 155 ticks (2.5 to 3.1 s)**, and "the later you
    press it, the quicker" holds (the carriage sinks 1.96 cm/s).
  - `HANDOFF` 33 ticks after the quarter-stick drive starts in 5 of 12 runs, 34
    in 7 (alpha-7: 34 in 3 of 3); the lesson now says 34 (was 35). `HOLDING` 56
    ticks (1.12 s) after `HANDOFF` in 12 of 12 (alpha-7 3 of 3), elevator
    0.7317–0.7344 m, arm 90.2°, both `atGoal`; the lesson now says 56 (was 55).
    `SCORING` one tick after the trigger, `IDLE` one tick later.
- **Lesson 25 (Lesson 25 state; 7 Pick Up, 3 Two Corners, 5 Aim While Driving
  launches; alpha-7: 2 Pick Up, 2 Aim While Driving):**
  - Fresh launch, from the first enabled tick: `IDLE` 3.06 s (153 ticks;
    alpha-7 3.10 s), the superstructure settled 4.10 s (4.14), the follow
    command starts 4.12 s (4.16), identical for all three autos. **These depend
    on how long you wait before enabling**: the carriage keeps sinking, so the
    red time is (0.34 − 0.0196 × d) ÷ 0.0972 s for d seconds between launch and
    enable. d = 1 gives 3.3 s, the old figure; d = 2.2 (this probe) gives 3.06;
    d = 5 gives 2.5. The lesson now says 3.1 s and 4.1 s, "another second" for
    the stow held (1.04 s). A student who waits ten seconds in SimGUI sees
    about 1.5 s of red.
  - Pick Up, from the drive start: marker one loop before `INTAKING`, which
    comes 0.60 s in at y 6.69–6.70; the arm below horizontal 1.40–1.42 s (y
    5.0–5.05), 0.80–0.82 s after the request; the roller's first non-zero
    reading 1.66–1.68 s (1.06–1.08 s after the request; alpha-7 the same) at
    y 4.48–4.53 (alpha-7 4.52–4.56); the raw beam break 1.72–1.74 s at y
    4.37–4.40; `HANDOFF` 4–5 ticks later (1.80–1.84 s); `HOLDING` 2.92–2.96 s
    with 0.96–1.04 m of path left and the elevator at 0.732–0.734 m (alpha-7
    2.94 s, 1.057 m); `SCORING` 3.20 s with 0.477–0.483 m left at y 1.435–1.442
    (alpha-7 3.24 s, 0.462 m), `IDLE` the next tick; the path ends 3.44 s in
    (alpha-7 3.48 s) at (6.00, 1.02). The lesson's table was off by 0.1–0.2 s
    from this on both alphas (the enable-delay basis again, and 3.5 s vs 3.44);
    it now reads 0.6 / 1.4 / 1.7 (y ≈ 4.5) / 1.7 (y ≈ 4.37) / 2.9 / 3.2 / 3.4.
  - Marker 0.2 (2 runs): `INTAKING` 0.92 s at y 6.05, arm below horizontal 1.74
    s, roller 2.00 s at **y 3.84** (50 rps at y 3.44), the piece never caught,
    the path ends 3.44 s; the lesson now says y ≈ 3.8 (was 3.9). Marker 0.15
    (1 run): roller 1.82 s at y 4.21, caught at y 4.25 (0.45 m ahead of
    center), `HOLDING` 3.02 s. `default_max_velocity_meters_per_sec` 1.0 (2
    runs): `INTAKING` 0.84 s, piece in 3.14 s, `HOLDING` 4.34 s, `SCORING`
    6.06–6.08 s at y 1.479 / 1.461, path ends 6.54 s (lesson: 1.48, 6.1 s, held).
  - Aim While Driving (aim at (8, 4)): the override goes on 0.58 s into the
    drive and off at **4.22 s** in all 5 runs (alpha-7 4.26 s), the path ends
    **5.32 s** in (alpha-7 5.38 s) at (8.006–8.012, 7.021–7.024, −1.6°); the
    lesson now says 4.2 and 5.3. Aim lag, estimate heading against the bearing
    to (8, 4): after the first second of override mean 6.55°, worst 8.45°
    (alpha-7 6.51° / 8.40°); over the whole window mean 6.2° with a 14° first
    swing. The old note's "5.7° mean, 7.7° worst" was some other window; the
    lesson's "about 6°, and a little more at worst" stands. Without `release`
    (1 run, 17.9 s watched): never finishes, ends at (8.031, 6.982, −90.8°).
  - Override with the target at (0, 2), directly behind the robot's start at
    (2, 2): the one-argument (`BYPASS_CONSTRAINTS`) form peaks at **11.638
    rad/s** (4 × 2.91 rad, a 166° worst error), `RESPECT_CONSTRAINTS` at 6.283
    exactly. The lesson's 11.7 was the old note's 11.65 rounded up; it now says
    11.6. Placement-dependent, no motor in it.
- **Lesson 26 (sketch rows on the Lesson 25 state, the rest on the Lesson 26
  state; 9 two-stage runs, alpha-7 6):**
  - The Lesson 11 sketch, (1, 1, 0°) → (5, 4, 90°): declares success at
    3.18–3.20 s with 45.6–46.8 mm left (3 runs); acceleration on the first
    ticks 11.76–11.85 m/s², which is `kWheelCoF` × 9.81 = 11.77 exactly. The
    lesson said 11.7 in §1 and its table and 11.8 in Try It #2; both now say
    **11.8**. On the target facing backwards it finishes on the second tick
    (0.04 s), 179.4–180° out.
  - The replaced design, rebuilt from the code at `a2b3576` (sketch to 5 cm,
    then three `PIDController`s, kP 3.0, θ 4.0, 2 cm / 1°): 3.46–3.48 s
    (alpha-7 3.52–3.54), 15.7–16.5 mm when it declares arrival and 12.3–12.8
    mm half a second later (alpha-7 12.3–13.2), handing over at 0.08 m/s. The
    lesson's "14 mm" sits between the two readings; left.
  - P then P, handoff within 1 m (stage one the sketch's P at 1.5, stage two
    plain P at 3.0): the request goes 1.51–1.52 → 2.92–2.94 m/s on consecutive
    ticks while the robot moves 1.66–1.67 m/s; deceleration afterwards peaks
    at 6.5–8.6 m/s² over the next 1.2 s (9 m/s² by another window). The lesson
    now says "from 1.5 to 2.9 m/s" (was 1.55 → 3.0); "about 7" held.
  - Two stages, (1, 1, 0°) → (5, 4, 90°): 3.36–3.38 s (alpha-7 the same), 7.9–9.2
    mm when it declares arrival and 6.6–8.2 mm half a second later (alpha-7
    6.7–7.6), ≤ 0.01°; top speed 3.24–3.26 m/s; launch mean 4.06–4.07 m/s²
    (standing to 90% of top speed) with a per-tick peak of 6.2–8.3; handoff at
    1.78 s doing 1.43–1.47 m/s (alpha-7 1.47–1.48); rolls **37–38 mm** past
    (alpha-7 35–37, so +1 mm is the faster motor; lesson now 37). The bow
    off the line while turning: 262–269 mm in 7 of 9 runs, 284 and 292 in the
    other two (alpha-7 263–265); the lesson's "about 26 cm" held. The same
    trip with no turn: 3.36–3.38 s, off the line **10–12 mm** (alpha-7 10–11;
    the old CSV from the design iteration shows 5.1 mm, so "about 7 mm" was
    stale on alpha-7 too); lesson now 11 mm. 0.6 m out: 1.66 s, 11.2–11.8 mm /
    9.7–10.2 mm half a second later. On the target facing backwards: 2.16 s,
    0.0–0.1 mm, 0.43–0.45° when it declares arrival and 0.23–0.26° half a
    second later.
  - "Slowing into the target, about 1.4 m/s² on average": no definition tried
    gives 1.4 (v at handoff ÷ time to arrival 0.9; ÷ time until the speed first
    falls under 0.05 m/s 1.25–1.28; mean per-tick deceleration 1.17–1.32). The
    identical analysis of the old `l26final.csv` (alpha-7 era) and of the new
    runs gives the same numbers (1.26–1.29 old, 1.25–1.28 new; bow 263–276 old,
    262–269 new), so the figure is unchanged by alpha-8; left as it was, but
    its definition is lost.
  - **The drive lag figures were derived, not measured.** Plan speed
    (`m_alongController.getSetpoint().velocity`, read by reflection) against
    the real along-line speed: real minus plan peaks at **+0.28–0.29 m/s**
    while the plan slows (alpha-7 0.29–0.30), at 1.48–1.50 s; at launch the
    real speed is 0.05–0.09 below it. The best-fit shift between the two is 1–2
    ticks. A field-relative +2 m/s step on a bare `driveFieldRelative`: first
    motion 3 ticks (0.06 s) after the request, 63% at 0.16 s, 90% at 0.20 s (the
    11.77 m/s² grip ramp); a step to 0 stops in 0.30 s. 0.28 m/s ÷ 4 m/s² =
    0.07 s, so the lesson (and the `kHandoffDistance` comment in the Lesson
    26–32 snapshots' `Constants.java`) now says **0.07 s** and **0.3 m/s**; they
    said 0.1 s and 0.4 m/s, which is 0.1 × 4. Same on both alphas.
  - Try Its: handoff planned at 1.73 → arrives at 1.94 m/s, overshoots
    456–464 mm, 4.52–4.54 s (lesson 1.95 / 46 cm / 4.5 s, held); both `reset`s
    from 0 → braking peak 11.77 m/s², 3.80 s (11.8 / 3.8, held);
    `kSpeedTolerance` 1000 → 14.1–14.5 mm when it declares arrival, **11.8–12.0
    mm** half a second later, 3.24 s; lesson now "12 mm" (was 12–13).
- **Lesson 27 (Lesson 27 state; orbit 6 runs per configuration, 2 on
  alpha-7):**
  - Tag 20 is at (5.229, 4.035). Orbit 3 m out: `driveFieldRelative` with a
    tangent speed plus a radial P (2.0) on the estimate, spin from `Aim`
    (`error × kAimP` for P only, `omegaTowardTag` for P + feedforward), error
    read as `Aim.error` on the estimate and on the truth, worst over the last
    6 s of a 9 s run; the radius held 2.96–2.99 m. **P only:** 3 m/s
    14.61–14.62° (alpha-7 14.61, once 14.83), truth 13.47–13.49°; 2 m/s
    9.66–9.85° (alpha-7 9.83°), truth 8.91–8.94°. The lesson now says 14.6° and
    9.7° (were 14.8 and 9.8) and "adds about a third of a degree" (the lag over
    the 14.32° arithmetic is 0.29°). Truth with feedforward 1.16–1.20° at 3 m/s
    (alpha-7 1.03), 0.80–0.84° at 2 m/s (alpha-7 0.73): lesson now 1.2°.
  - **Not changed, awaiting a decision (the P + feedforward row):** the
    estimate's own error is typically 0.04–0.13° with feedforward, but 4 of the
    12 alpha-8 runs spiked to 0.19–1.19° (1.19°, 0.79°, 0.31°, 0.19°) at some
    tick; alpha-7 showed 0.07–0.18° in its 4 runs. With the cameras removed
    from `Robot` (`localizer.addProvider` lines commented out), all 12
    feedforward runs read 0.04–0.13° with no spikes, so the spikes are most
    likely camera corrections moving the position, hence the bearing (a 5 cm
    fix at 3 m is about 1°; not measured further). The lesson's table says 0.3° /
    0.4° "(the worst of repeated runs)" and "better than thirty times over".
    Neither the worst (0.8° / 1.2°, about 12 times over) nor the typical
    (0.1°, over a hundred times over) matched. User decision 2026-10-30: the
    table gives the typical run (0.1° / 0.1°, "over a hundred times", also in
    the closing section), and a sentence says a camera correction can push
    the error to about a degree for a moment.
  - Standing 34° off with the left trigger held: within 2° after 23–25 ticks
    (0.46–0.50 s), holds 0.084–0.091°; strafing at half stick perpendicular to
    the bearing: worst 2.6° in the first 0.2 s, 0.63–0.66° after the first
    second, back under 0.1° 0.48–0.50 s after the stick returns to center and
    stays there (alpha-7 0.50 s). The lesson said "a second after"; it now says
    "half a second after".
  - Aim While Driving at tag 20 (5 runs): override on 0.58 s, off 4.24–4.28 s,
    within 2° of the bearing 0.44 s after it goes on and never out again (alpha-7
    0.44 s), within 1° from 0.48 s but back out until 2.38 s, within 0.5° from
    2.98 s; mean error after the first second 0.76–0.90°; finishes 5.52–5.58 s
    in at (8.006–8.007, 7.021–7.022, −1.6°). The lesson's "swings round in
    about 0.8 s" is now "about 0.4 s" (0.8 s is about the time to get within
    1° at kP 4, ln 26.6 ÷ 4, which may be where it came from); the 0.8° average,
    4.3 s and (8.01, 7.02) held.

**v3 Lessons 28–32 re-measured on alpha-8 with the committed Kraken constants
(2026-10-31, batch 2b of the user's "re-measure them all").** Every figure is
"(alpha-8)" unless it says alpha-7 (a `git worktree` of `76dd0f9`, same
probe). Methods: **RIG** (the real `Flywheel` or `Elevator` through the
scheduler on a fixed 20 ms schedule) for Lessons 28 and 32; **LOOP** (the
real `Robot` on its own thread, `GamepadSim`, `DriverStationSim`, Blue 1) for
the rest of 28 and for 29, 30 and the Lesson 32 aim, read from the `akit_`
log; **BARE** (`TalonFX` + `FlywheelSim`, no `Robot`) for Lesson 29's two
tables; a fresh JVM per Lesson 31 run. The probes are listed at the end of the
working inventory, not kept in the repo.

- **Lesson 28 (Lesson 28 state; RIG five runs, LOOP five runs):**
  - Both gains zeroed: **43.400 rot/s** in all seven runs (alpha-7 43.269),
    0.44 from the 42.96 prediction, so "within half a rotation" holds. The
    lesson says 43.40 now.
  - With the model: **60.468 rot/s on 7.141 V** (alpha-7 60.437 on 7.213 V).
    The lesson says 60.47, 7.14 V, `kV × 60 = 7.1 V`, and "60.5 rot/s" and
    "0.5 rot/s off" where it said 60.4 and 0.4.
  - Time to `AtSpeed` (within 1.5 rot/s) from idle 0 / 15 / 30 / 45 rot/s:
    **2.26 / 1.72 / 1.22 / 0.70 s** in five of five (to 60.0 itself 2.60–2.62
    / 2.08 / 1.56 / 1.04 s; alpha-7 2.32 / 1.76 / 1.24 / 0.70). The table says
    1.72 and 1.22; its "2.3 s" and 0.70 stand. "Roughly half the wait" holds
    (1.22 ÷ 2.26 = 54%), and a dozen shots × 1.04 s is 12.5 s ("more than ten
    seconds").
  - LOOP, left trigger from idle: `AtSpeed` **1.20 s** after the press (60
    ticks, five of five). On the first tick the applied volts jump from
    3.59 V to 6.79–6.81 V, peak **9.05 V at tick 45** and settle at 7.141 V
    ("about 7 V, towards 9 V, around 7.1"). After the release the wheel is at
    31.2 rot/s 75 ticks later and at idle (30.4) by 150.
- **Lesson 29, the supply/stator table (BARE):** one default-config Kraken on
  a `FlywheelSim` (J = 0.01), 12 V requested, the battery fixed at 12 V, 20
  ms, **reading before stepping the model** after five pre-roll ticks at
  rotor velocity 0, so the 0.00 s row is a true standstill; three runs per
  alpha. Alpha-7 reproduces the old table to the digit (0.60 s 17.0 rot/s,
  119.0 A, 50.7 A, 5.11 V; 25.7 / 61.4 / 6.20; 34.5 / 115.3 / 69.2 / 7.20).
  Alpha-8: **0.00 s 0.0 rot/s 119.0 A 29.8 A 3.00 V; 0.60 s 17.2 / 119.4 /
  51.3 / 5.15; 0.90 s 26.1 / 119.6 / 62.4 / 6.26; 1.20 s 35.0 / 114.7 / 69.3
  / 7.25** (runs agree within 0.2 A). The wheel climbs about 1% faster
  because the WPILib motor model got stronger. The old 0.00 s row (116.3 A /
  29.1 A) was a single early sample; it shows up as a one-tick transient at
  0.02 s in one of three alpha-8 runs, and a standstill reads 119.0 A / 29.8 A
  on both alphas. The lesson's table and its two arithmetic checks
  (119.0 × 3.00/12 = 29.8, 114.7 × 7.25/12 = 69.3) say these now. **Probe
  trap:** stepping the model before reading shifts the whole table by one
  tick (17.7 rot/s at 0.60 s, 0.6 rot/s in the first row), and one alpha-7
  launch in four started 0.3 s late (5.2 rot/s at 0.60 s).
- **Lesson 29, the motor-count table (BARE):** N default-config Krakens held
  at rotor velocity 0 on 12 V, battery through
  `BatterySim.calculateDefaultBatteryLoadedVoltage` one tick behind, mean over
  1.0–2.0 s, three runs per N and alpha. **3 → 109.0 A / 9.82 V and 6 →
  325.8 A / 5.48 V on both alphas, every run, as the lesson says** (they use
  only Phoenix's firmware sim, not WPILib's motor model). **9 and 12 are
  chaotic** (the rail collapses to 0–2 V on some first-second ticks): alpha-8
  9 → 383–384 A / 4.31–4.33 V, 12 → 412–426 A / 3.56–4.30 V; alpha-7 9 →
  367–384 A / 4.31–4.65 V, 12 → 411–422 A / 3.55–4.30 V. **The lesson's 9 →
  346 A / 5.08 V and 12 → 336 A / 5.32 V were not reproduced on either alpha**
  with a rig rebuilt from the notes (the original probe wasn't kept), and "the
  total stops growing past six" is weaker than this rig shows (326 → ~384 →
  ~420 A). **User decision 2026-10-31, done:** the 9 and 12 rows say
  **384 A / 4.3 V** (383.4, 384.3 and 384.3 A, mean 384.0; 4.31–4.33 V) and
  **412–426 A / 3.6–4.3 V** (411.9 / 4.30, 422.1 / 3.56, 425.7 / 3.57), the
  3 and 6 rows are kept, an italic note under the table says three runs each,
  that 3 and 6 came out the same every time and that past six some runs have
  ticks where the rail collapses to 0 V or close to it (the probe's minimum
  after 0.2 s was 1.70 V for 9 motors in one run and 0.00 V for 12 motors in
  two; it covers the whole 3 s, so the lesson doesn't say *when*), and the
  lead-in says the draw "mostly" settles after the first second. The
  "stops growing" sentence became "grows far more slowly past six": +217 A
  from 3 to 6 motors, +58 A from 6 to 9, +36 A from 9 to 12 (means), written
  as "over 200 A", "about 60" and "about 35". The death-spiral explanation is
  kept, with "the total creeps up ever more slowly" where it said "stops
  climbing". The rig is the rebuilt one (`Bare29Probe`, `MODE=stall`), not the
  original, so the old 346 A / 336 A are unexplained rather than disproved.
- **Lesson 29, the fresh battery (LOOP, ten runs per configuration, the
  Back / D-pad up / left trigger + left face button recipe; thirty for no
  limits).** Alpha-7 with the same probe reproduces the 2026-10-29 ranges (no
  limits 199.4–200.8 A / 7.98–8.01 V; defaults 98.6–153.0 A / 8.94–10.03 V;
  budget 57.8–90.3 A / 10.19–10.84 V), so the alpha-8 shifts are real: no
  limits **197.4–275.0 A / 6.50–8.05 V** (6 of 30 runs spike above 205 A in
  the elevator or the roller; none browned out, lowest 6.50 V), defaults
  **83.7–126.1 A / 9.48–10.33 V**, budget **61.4–109.9 A / 9.80–10.77 V**
  (two runs above 90 A, at 92.1 and 109.9). Elevator 1.450 m and flywheel
  60.5 rot/s every run. The lesson's prose and table say these now. The
  cause of the alpha-8 shift isn't established.
- **Lesson 29, the tired battery (user decision 2026-10-31, done: the table
  reports thirty runs, and the text no longer says the budget is safe).**
  Same recipe with `calculateLoadedBatteryVoltage(11.0, 0.04, total)`.
  Alpha-8, no limits ten runs and the defaults and the budget thirty each:
  no limits **226–642 A / 0.00–1.94 V, 10 of 10 browned out** (8 collapsed to
  0.00 V, peaks 510–642 A, the elevator reaching 0.12–0.53 m and the flywheel
  peaking 38.5–48.3 rot/s then falling to 0; 2 dipped to 1.87 and 1.94 V,
  peaks 226 and 228 A, and finished with the elevator at 1.450 m and the
  flywheel at 60.5 rot/s); defaults **85–129 A / 5.82–7.62 V, 4 of 30**;
  budget **65–121 A / 6.17–8.42 V, 1 of 30**. The first ten runs had shown
  defaults 0 of 10 and budget 1 of 10, so ten was too few for the rare rows.
  Alpha-7, same probe: defaults 2 of 20 (the first ten 2 of 10, the next ten
  0 of 10), budget **1 of 20** (6.14 V at 121.5 A, in the first ten) and no
  limits 10 of 10 (9 collapsed, 1 dipped to 1.06 V). Over both alphas the
  defaults browned out in 6 of 50 runs (12%) and the budget in 2 of 50 (4%),
  so the 2026-10-29 "0 of 10" for the budget was luck on alpha-7 too.
  - **The arithmetic that makes the rows readable:** the rail is 11 V − 40 mΩ
    × the current, so the 6.3 V line is **117.5 A** (checked: 117.8 A → 6.29 V,
    120.7 A → 6.17 V, 129.4 A → 5.82 V). The voltage a tick reads comes from
    the previous tick's current, so a brownout is a tick whose total reached
    117.5 A. The text says so.
  - **Defaults, thirty runs** (read from the `akit_` logs, `Power/*`,
    `Elevator/SupplyCurrentAmps` and the other supply-current keys; the
    recordings and analysis scripts are in the working files, not the repo):
    the four brownouts peaked at 117.8, 119.3, 124.6 and 129.4 A (lows 6.29,
    6.23, 6.02, 5.82 V) and lasted one tick each (run 19 had two single ticks
    60 ms apart); the other 26 peaked at or under 115.4 A (lowest low
    6.38 V). Median low
    **6.61 V**, 21 of 30 lows under 7 V. All 30 finished: elevator 1.450 m,
    flywheel 60.5 rot/s. So "the brownouts were the high-peak runs" is
    supported, and is just the 117.5 A line seen from the other side.
  - **Budget, thirty runs:** median low **7.87 V**, median peak 78.1 A, only 2
    of 30 lows under 7 V (6.17 and 6.43 V), all 30 finished. The one
    brownout is run 8, a single tick at **120.7 A** about 6.1 s after enable:
    elevator supply 83.4 A (limit 40 A), flywheel 37.8 A, arm pivot −0.5 A,
    roller 0, then 6.17 V on the next tick and back above the line 20 ms
    later. The elevator's supply reading swings between about −60 and +83 A
    over those ticks, so the single high reading is part of an oscillation,
    **not** explained here; the lesson reports only the reading. The
    next-worst budget run was 114.2 A / 6.43 V (0.13 V clear).
  - **No limits, ten runs:** the first brownout comes **0.31–0.39 s** after
    enable (alpha-7 0.22–0.24 s), before the probe's Back press at 0.5 s, with
    the flywheel the only motor drawing, 119.0–129.5 A in the tick that
    caused it; the text says "about a third of a second" and "119–130 A".
    Elevator at the top and flywheel at 60.5 rot/s in the two runs that didn't
    collapse; the collapsed runs end with the flywheel at 0 and a garbage
    elevator height (−1742 m, not quoted).
  - **Lesson 30 Try It #8** says `BrownedOut` "switched between true and
    false over a hundred times"; in these ten no-limits runs it changed about
    110–140 times in the eight that collapsed and about 25 in the two that
    dipped and finished. Reworded 2026-10-31 to "dozens of times in a few
    seconds (more than a hundred in most runs)".
  - **What the lesson says now:** the table above; "No limits browned out in
    every one of its ten runs. The other two got thirty each, because in them
    a brownout comes and goes from run to run, and a handful of runs can
    miss it"; the 117.5 A line; the defaults a gamble (26 of 30 got through,
    typical low 6.6 V, 0.3 V clear; the four were the runs that passed
    117.5 A, 118–129 A, one or two ticks each, and finished); "The budget is
    much safer, and it still isn't safe" (typical low 7.9 V, 1.6 V clear, 2
    of 30 under 7 V against 21 of 30; the one-tick 120.7 A run; "A budget
    lowers the odds; it doesn't make them zero"); the "can't know beforehand
    which kind of run you'll get" sentence and the "one thing to carry away"
    callout stay. Try It #4 now asks for the resistance at which even the
    budget browns out *most of the time*, over *many* runs. The recap had
    no echo of the old claim, and Lesson 30 quotes none of the table. 1 of 30
    against 4 of 30 is a small difference on its own (not tested for
    significance); "much safer" rests on the margins as well as the counts.
- **Lesson 30 (Lesson 30 state; LOOP):**
  - Boot flicker, ten fresh launches twice: on the first tick the elevator,
    arm and flywheel motors read disconnected in 20 of 20 and both cameras
    in 20 of 20 (CANcoders on modules 1–3 in most). **The cameras clear on
    the second tick and the CANcoders by it; the motors' alerts last 2–7
    ticks in all, the last one showing 0.08–0.16 s after the first tick.** The lesson
    said "by the next tick, about a fifth of a second later": that was
    alpha-7, where the first loop lasts 0.19–0.37 s (ten launches, same
    probe), so everything cleared on tick 2. Alpha-8's first loop lasts
    0.065–0.09 s. The lesson now says "a few ticks later, within about a
    sixth of a second", and "flickered on for a few ticks" in the recap.
  - Fresh battery, five runs: below 11.5 V for 34 ticks (**0.68 s**) to
    11.26–11.27 V on enable, and for 77–78 ticks (**1.54–1.56 s**) to
    11.18–11.19 V on a shot; the rail rests at 12.0 V. Unchanged ("about 0.7
    s, 11.3 V; 1.6 s, 11.2 V").
  - Camera "unplugged" 3 m in front of tag 20 (three runs): observations on
    **50 of 50 ticks**, `connected=false`, the alert up two ticks after the
    switch. Unchanged.
  - Tired battery (three runs): the rail reads 11.0 V from tick 2, the alert
    is up on tick 3 ("the second tick after boot"), clear one tick after
    enable and back one tick after disable. Unchanged.
- **Lesson 31 (Lesson 31 state, the lesson's own `ElevatorHomingTest` with
  the sleep varied, a fresh JVM per run, eight runs per setting):** 20 ms
  **0.0090 m** in 8 of 8; 4 ms **0.0075–0.0094 m** (0.0090 five times,
  0.0075 twice, 0.0094 once; alpha-7 0.0075–0.0100); 0 ms **−0.34 m in 7 of
  8** (−0.3396 to −0.3415) and 0.0094 m in the eighth (alpha-7, same probe: 5
  of 8 failed, 0.0081–0.0100 m in the others). The trap is intermittent on
  both alphas. Arrange assertions hold in every run (encoder −0.0004 to
  −0.0012 m, switch false). The lesson's table says these ("eight runs at
  each setting").
- **Lesson 32 (Lesson 32 state):**
  - The settled error at `kScoreMid` is **0.1549 or 0.1939 mm** short, not
    the 0.1159 mm of alpha-7 (the same steps: the three readings are 0.0390
    mm apart, 1/4096 of a drum rotation × 160 mm, so the height reading
    looks quantized; inferred, not checked in Phoenix). A run sits on one
    reading and can step to the other after seconds (−0.1939 for 150–600
    ticks, then −0.1549). The 0.116 → 0.194 shift is the `kG` change:
    0.01 V ÷ (20 V per drum rotation ÷ 0.16 m) = 0.08 mm. Overshoot **1.21–1.25
    mm** (once 1.29, once 0.90), where alpha-7 had 1.36; the lesson says 1.2
    mm and "0.15–0.19 mm", and "a fifth of a millimetre" where it said a
    tenth.
  - `Centimeters.of(0.1)` (the fix): `atGoal()` first true at **1.26 s** (1.24
    once) in 10 of 10, false again for a tick or two, true for good from 1.32
    s in this RIG run (one run had a one-tick dropout at 10.36 s);
    `goToHeight` ends at 1.26 s. The 1 mm margin is **5.2
    times the larger floor and 6.5 times the smaller**; the lesson says "roughly
    five times the 0.19 mm floor".
  - **The tighter tolerances pass by luck in about one run in ten:** a
    run either crosses the goal within **0.00094 mm** on tick 71 (1.42 s) or
    never nearer than 0.038 mm (tick 72); 8 of 50 runs did the first (a
    ninth came that close once, at 10.48 s). At
    `Centimeters.of(0.002)` 1 of 12 runs ended (at **1.42 s**; alpha-7 1.44–1.46
    s), at `0.0002` 1 of 16 (also 1.42 s), at the typo `0.00002` **0 of 16**
    (the nearest tick is 0.94 µm away, not 0.2). The callout says so.
  - Replay (RealOutputs typo, ReplayOutputs through `0.1`, two recordings, two
    goal steps each): `RealOutputs/Elevator/AtGoal` false all session;
    `ReplayOutputs` flips true **1.20 s** after each step, false for one tick
    (1.22 or 1.24 s), true for good from **1.26 s**; peak height over the goal
    1.13–1.17 mm; error over the last second −0.173 to −0.176 mm. The lesson's
    timings stand; "about 1.3 mm" became "about 1.2 mm".
  - Aim While Driving on the Lesson 32 state: tag 20 override on **0.58 s**,
    off 4.24 s (**3.66 s**), truth heading at release **−124.3 / −124.4°**,
    ends (8.006, 7.020, −1.6°); tag 220 on 0.58 s, off 4.22 s (**3.64 s**),
    `outputOmega` exactly 0.000, heading **0.0°** at release, ends (7.98–7.99,
    7.00, 0.0°) after 4.64–4.66 s. "About 3.7 s" for both is within 0.06 s
    and stays; the 0.6 s and −124° stand.

**v3 Lesson 33 rebuilt on WPILib's `SysIdRoutine` and re-measured on alpha-8
(2026-10-31, batch 3 of the user's "re-measure them all", with the two Lesson
33 decisions of 2026-10-30).** Every figure is "(alpha-8)" unless it says
alpha-7 (a `git worktree` of `76dd0f9`, same probe, removed afterwards).
Methods: **LOOP** (the real `Robot` on its own thread, `GamepadSim`, Blue 1,
tick-scripted from a periodic registered after every robot periodic, read from
`m_inputs` and the `WPILIB_*.wpilog`); **RIG** (the real `FlywheelIOSim` or
`ElevatorIOSim` driven through the real `SysIdRoutine`, no default command, a
fixed 20 ms schedule, `updateInputs` from an `addPeriodic` registered before
the command, the wheel braked to under 0.02 rot/s between scenarios, the
elevator one scenario per JVM because its `DigitalInput` holds DIO 0).

- **The real API, read from the alpha-8 source and `javap` of the jar.**
  `org.wpilib.command3.sysid.SysIdRoutine extends SysIdRoutineLog`; `new
  SysIdRoutine(Config, SysIdMechanism)`. `Config` is a class, not a record,
  with no no-argument constructor: `Config.defaults()` (1 V/s, 7 V, 10 s),
  `Config.useDataLog(rampRate, stepVoltage, timeout)`, and a four-argument
  constructor whose last argument is a `Consumer<State> recordState` (null
  means WPILib's log). `SysIdRoutine.SysIdMechanism(Consumer<Voltage> drive,
  Consumer<SysIdRoutineLog> log, Mechanism, String name)`, the name optional
  (defaults to the mechanism's `getName()`); `drive` receives a `Voltage`, not
  a double. `Direction.FORWARD`/`REVERSE` (the hand-built one had
  `kForward`/`kReverse`). `quasistatic`/`dynamic` are `mechanism.run(co ->
  ...)` loops on `Timer.createStarted()`, ended by `.whenExited(stopRoutine)`
  (0 V, state `none`), and named `sysid-quasistatic-forward-flywheel` and so
  on (the hand-built ones were `SysId Quasistatic kForward`). The log keys are
  the same as before and only in the `WPILIB_` file: six runs, state entries =
  iterations + one `none` per test (3502 = 3498 + 4), voltage and velocity
  3498 each. A test runs to its timeout even with the buttons held (1500 ticks
  of a 30 s timeout, 500 of 10 s); letting go cancels it, and both endings log
  `none`. The SysId tool itself was never run here, so "readable by the tool"
  is the format's purpose, not something checked.
- **What changed in the snapshot:** `commands/SysIdRoutine.java` deleted; no
  other snapshot, `V3_DELETIONS` entry or tool refers to it (snapshot 34 has
  no SysId code), and no entry was added: no lesson creates the file any more,
  and a project that updated to Lesson 34 under the old snapshot keeps an
  unused copy that compiles and clashes with nothing (`Flywheel` imports the
  WPILib class by name). `Flywheel`'s field was `Config.useDataLog(Volts.of(
  0.25).per(Second), Volts.of(7), Seconds.of(30))` (**reverted to
  `Config.defaults()` on 2026-10-31, see the next block**) around a
  `SysIdMechanism(volts -> m_io.setVoltage(volts.in(Volts)), log ->
  log.motor("flywheel")..., this, "flywheel")`; `RobotUtility` has plain
  `driverController.back().and(faceUp())` triggers and an empty `periodic()`
  (abstract, so it can't be dropped). The Lesson 32 `Flywheel` marker now says
  "WPILib's own". The lesson's "New Java concepts" shrank to `Trigger.and(...)`
  (`EventLoop` went; the hand-built class had added nothing listed there).
- **Plain triggers on the final code, LOOP, three runs at each config
  (0.25 V/s and `Config.defaults()`), six selections each (T,U,T,U,U,T):** every
  Utility selection ramped (`sysid-quasistatic-forward-flywheel`; 0.74 V at 3.00
  s at 0.25 V/s, 2.97–2.98 V at 1 V/s), including the second Utility in a row.
  With Back + faceUp held and the opmode switched to Teleop, the wheel was at
  3.59 V / 30.40 rot/s with only `Spin Up` running, 6 of 6 runs (alpha-7: 3.63
  V). The speed at 3 s depends on how far the idle spin-up has got when the
  button goes down (4.8–5.1 rot/s at 0.25 V/s, 18.3–18.5 at 1 V/s, with the
  press 0.5 s after enable), so the lesson doesn't quote it.
- **The "wheel doesn't start from rest" callout was quoting the wrong config.**
  Its "5.6 rot/s over 2.5 s, ramp at 0.6 V" is the 0.25 V/s run, but the callout
  sits in §6, where the student still has `Config.defaults()`. Press after the
  wheel has settled at idle (3.5 s after enable): at 1 V/s it dips to 13.1 rot/s
  at 1.56 s (1.53 V) and is back at 30.4 at 4.50 s; at 0.25 V/s it dips to 5.63
  at 2.68 s (0.66 V) and is back at 30.4 at 15.3 s. A reverse run starts at +30
  and crosses zero at 1.72 s (1 V/s) or 2.32 s (0.25 V/s). The lesson's callout
  now gives the 1 V/s figures.
- **Percent of steady state** (RIG, true standstill, real routine; three reps
  per ramp, they agree within a point and mostly to a tenth; the exceptions are
  a 77.0 against 77.5 at 4 V and 1 V/s, a 37.6 against 38.5 at 1 V, and a 78.6
  against 84.7 at 3 V and 0.5 V/s, all one-tick sampling jumps): steady is
  **8.457 / 8.462 / 8.464 / 8.465 / 8.465 rot/s per volt** at 1–5 V (mean 8.46;
  alpha-7 8.373, the 1% motor change); 63% of final in 0.92–1.40 s. Speed when
  the *commanded* ramp passes 1–5 V as a percent of steady: **1 V/s 38.5 / 59.2
  / 70.6 / 77.5 / 81.8, 0.5 V/s 58.8 / 77.2 / 84.7 / 88.5 / 90.8, 0.25 V/s
  77.0 / 88.4 / 92.2 / 94.2 / 95.4**; keyed to the *logged applied* voltage
  instead they read 1–1.5 points higher at 1 V/s (38.9–39.8 at 1 V). The old
  36.1 / 58.0 / 69.8 / 76.8 / 81.3 and 75.7–95.3 are not an alpha-8 effect: the
  same new probe on an alpha-7 build (the hand-built class) gives 38.6 / 59.3
  / 70.7 / 77.5 / 81.9 and 77.0 / 88.4 / 92.3 / 94.2 / 95.4, so the old probe
  sampled about two ticks early. The lesson quotes whole percents (38–82,
  77–95) because the convention moves a point.
- **My own least-squares fits** (not SysId-tool output; `numpy`, `V = kS·sign(v)
  + kV·v + kA·a`, acceleration a central difference at 0.02 s, |v| above 0.2
  rot/s; the forward tests from the speed minimum onward and the reverse tests
  once moving the test's way, the coast-down trimmed; three runs per config,
  each from the `WPILIB_` log of all four tests). **Joint three-term fit over
  all four tests: kS 0.0034–0.0051, kV 0.1180, kA 0.1060–0.1063 at either ramp
  rate.** **Quasistatic-only two-term fit (no acceleration term): kS 0.898 /
  0.901 / 0.905 at 1 V/s, 0.234 / 0.235 / 0.234 at 0.25 V/s, kV 0.1179–0.1180.**
  Untrimmed, the same two-term fit gives kS −0.06 to −0.19 and kV 0.124–0.136,
  which is the coast-down, hence the callout. Dynamic-only three-term: kA 0.1065,
  kV 0.1179. The two-term numbers are `kA × ramp rate ÷ kV` (0.106 ÷ 0.118 =
  0.90 at 1 V/s, 0.22 at 0.25; the extra 0.01 is the trimmed window), and they
  reproduce the classic Lesson 34's "0.89 V, then 0.23 V" almost to the digit,
  so that number was a two-term ramp-only fit. kV 0.118 against the shipped
  0.119 and kA 0.106 against 0.105. **Resolved the same day** (the next
  block): the tool's source is in the allwpilib clone at the alpha-8 tag, and it
  fits all four tests together with an acceleration term, so it very likely
  reports kS ≈ 0 at either ramp rate; the 0.90 V is a two-term ramp-only fit
  that the tool doesn't make. The lesson's slow-ramp fix was reverted.
- **Elevator rows** (RIG through the real routine, `ElevatorIOSim` widened to
  ±20 m, started at 0 by `kSimStartHeight`, held at 0.194 V during warm-up so
  the carriage doesn't sink 3.9 cm first; two reps each, they agree to the
  digit): 6 V for 4 s ends at **2.599 m** without the forward soft limit
  (alpha-7 2.569) and **1.503 m** with it (peaks 1.511, applied 0.000 V). Ramp
  to 6 V travels **1.885 / 3.794 / 7.605 m** at 1.0 / 0.5 / 0.25 V/s
  (alpha-7 1.864 at 1 V/s). A 1.5 s step travels **1.076–1.100 / 0.623–0.632 /
  0.304 m** at 7 / 4 / 2 V (the routine's timeout is wall-clock, so the last
  tick moves the 7 V figure by 2 cm; alpha-7 1.102). Homing from the 0.35 m
  boot height: **3.52 s at 9.72 cm/s** without a reverse soft limit (alpha-7
  3.54 s; the old 3.68 s did not reproduce on either), **17.32 s at 1.96 cm/s**
  with one at `kMinHeight` (the unpowered sink rate).
- **0.05 V open loop from a standstill** (RIG): 0.176 / 0.277 / 0.336 / 0.371
  / 0.400 / 0.414 rot/s at 0.5 / 1 / 1.5 / 2 / 3 / 5 s, then flat at 0.414
  (0.05 × 8.46 = 0.42). The old "0.37 rot/s" is the 2 s reading. It came from
  the classic Lesson 29; v3 Lesson 28 never quoted it, so Lesson 33 does the
  check itself through `setVoltage` instead of crediting Lesson 28 (it is §7's
  `kS` check since 2026-10-31, run through `Flywheel.holdVoltage`).
- **Replay:** a recorded Utility session (all four tests, 0.25 V/s config) was
  replayed with `AKIT_LOG_PATH`: every `RealOutputs` key with a `ReplayOutputs`
  twin matched except AdvantageKit's own `Logger/…` and `LoggedOpModeRobot/…`
  timing keys, `Console`, and `AlertGroups/DataLogManager/*` (the same ones
  as in earlier replay notes); `Flywheel/CurrentCommand` replayed `Spin Up`,
  `sysid-quasistatic-forward-flywheel`, `…-reverse-…`, `sysid-dynamic-…` in the
  same order. `Drivetrain/SimulatedPose`, `Sim/GamePieces` and the NT4 timing
  key are real-only, as before.
- **Checks:** Lessons 32 and 33 compile with zero warnings, Lesson 33's tests
  pass, the marker checker is clean for 1–33, `tools/tests` pass. The lesson's
  "type this" blocks match the snapshot, except §5's first field (the
  `Config.defaults()` stage, compiled separately in the sandbox) and its import
  block (two groups in one block).
- **Probe traps:** `pkill -f gradlew` also kills the shell that typed it (the
  pattern is in the command line); a killed batch leaves the sandbox's edited
  files until its `rp2.sh` finishes, so wait for it before restarting. A bare
  `ElevatorIOSim` sinks at 1.96 cm/s from the first tick, so a RIG that
  warms up for 2 s starts 3.9 cm low unless it holds 0.194 V.

**v3 Lesson 33 §6–§7 rewritten as checking a characterization result, and the
flywheel back on `Config.defaults()` (2026-10-31, after reading the SysId
tool's source; two user decisions).** Commit `95d7023`; probes under
`scratchpad/c33/`, built on the batch 3 ones.

- **What the tool fits, from allwpilib's `tools/sysid/src/main/native/cpp/
  analysis/FeedforwardAnalysis.cpp` at `v2027.0.0-alpha-8`** (history since
  November 2025 is moves, formatting, `std::format` and a constant rename).
  `CalculateFeedforwardGains` concatenates `slowForward`, `slowBackward`,
  `fastForward` and `fastBackward` into one OLS: acceleration `(xₖ₊₁ − xₖ)/τ` on
  `[velocity, voltage, sgn(velocity)]` (plus a gravity or cos/sin column for
  elevators and arms), then `Ks = −γ/β`, `Kv = −α/β`, `Ka = 1/β`
  (`tools/sysid/docs/ols-derivations.md`). That is `V = kS·sgn(v) + kV·v +
  kA·a` rearranged, so it has an acceleration term and the 0.90 V (a two-term
  fit of the ramps alone) is **not** what it computes. `CheckOLSDataQuality`
  throws "Insufficient samples" unless the data has "at least 2 steady-state
  velocity events to separate Ks from Kv" and "at least 1 acceleration event to
  find Ka". Its data prep (`FilteringUtils.cpp`) also trims quasistatic points
  with zero voltage or speed under a noise-floor threshold, applies a median
  filter, trims the dynamic test to a step window, and drops points with zero
  acceleration, which this repo's hand fits don't replicate, so digits can
  differ. **The tool itself has still never been run here.** Every sentence
  about its output says "the same model, fit by hand".
- **Hand fits in the tool's own regression form** (acceleration on `[v, V,
  sgn v]`, central difference at 0.02 s, `scratchpad/c33/toolform.py`, six logs
  from the batch 3 runs): kS +0.004 to +0.009 V, kV 0.1179–0.1180, kA
  0.1063–0.1073 at both 1 V/s and 0.25 V/s, raw or with the tool-like
  quasistatic trim. The batch 3 forms (`V` on `[sgn v, v, a]`) gave kS
  0.003–0.006, kV 0.1180, kA 0.1060–0.1063. The lesson says "kS under 0.01 V,
  kV 0.118, kA 0.106".
- **User decision 1: §6–§7 are a lesson in checking a result for common
  sense,** one quick check per gain. kV: 12 V ÷ kV = 101.7 against the free
  speed 101.08, and 1 ÷ kV = 8.47 against the dynamic plateau ÷ 7 V. kA:
  `J × 2π × 1.677` = 0.105 (Lesson 28), the fit 0.106. kS: hold 0.05 V and the
  wheel turns, and ≈ 0 is right for a sim with no friction (on hardware: creep
  the voltage up until it just turns, which Try It #7's ramp from rest is). The
  test: the percent-of-steady-state yardstick (38–82% at 1 V/s, table kept),
  which the default ramp fails, and the fit's acceleration term absorbs it. The
  0.90 V is the worked example of a plausible number that fails the kS check.
  The message: a characterization result is a claim, so check each number
  against something you know before it goes into `Constants`.
- **User decision 2: the flywheel is back on `Config.defaults()`.** The
  `Second`/`Seconds` imports and the 0.25 V/s field and its comment are gone from
  `code/v3/lesson-33/subsystems/Flywheel.java`; the lesson's "replace the
  `m_sysId` field" step is gone. The 0.25 V/s ramp is Try It #2 ("predict whether
  slowing the ramp changes what the tool reports, then check": 77–95%, hand fit
  still ≈ 0, ramp-only hand fit 0.23 V). Lesson 32's two `Flywheel` markers lost
  "its ramp rate has to suit how fast this wheel responds".
- **New code, for the kS check:** `Flywheel.holdVoltage(Voltage)`
  (`runRepeatedly(() -> m_io.setVoltage(raw)).named("Hold Voltage")`) and a
  single-button `driverController.rightBumper()` binding for `Volts.of(0.05)` in
  `RobotUtility`. Lesson 32's second `Flywheel` marker mentions it. §5's
  whole-file `RobotUtility` block still matches the snapshot minus the §7
  additions (checked by diff).
- **Measured (real `Robot` loop, `Run33Probe`/`Hold33Probe`, three runs each,
  identical to the digit):**
  - **Dynamic plateau** at 7 V from the idle start, 500 ticks: forward
    **59.271–59.277 rot/s** (8.468 rot/s per volt; 1 ÷ 0.118 = 8.47), reverse
    −59.12 to −59.26 (8.459). Within 5% of the plateau at 2.20 s forward and
    5.42 s reverse, within 1% at **3.64 s and 6.76–6.78 s** (the reverse run has
    to turn around). Alpha-7's 58.5 was the old motor.
  - **The 63% idea was dropped.** From the idle start the time to 63% of the way
    to the plateau is 1.00–1.02 s forward (kA ÷ kV = 0.90) and 3.02–3.04 s in
    reverse, so it doesn't hold up cleanly. In the first 60 ticks the applied
    voltage is 5.7–7.0 V forward and −0.76 to 1.8 V in reverse, not the commanded
    ±7: the Lesson 29 stator limit (80 A) bites while the wheel is turning, since
    7 V against the back-EMF at 30 rot/s would want about 107 A (inferred from
    the arithmetic, not isolated). It also explains why a standstill-start 63%
    time grows with voltage (0.92 s at 1 V to 1.40 s at 5 V in the batch 3 STEADY
    run).
  - **0.05 V held from the idle start** (right bumper): applied voltage reads 1.55
    V on the first tick, 0.75 V at 0.5 s and 0.05 V from 1 s (the same limit,
    braking); speed 13.45 rot/s at 1 s, 4.66 at 2 s, 1.80 at 3 s, 0.561 at 5 s,
    0.420 at 8 s, **0.414 from 9 s on**. Released, the idle spin-up is back at once.
  - **Elevator ramp at 1 V/s** (the batch 3 rig, two reps): the carriage has
    covered **0.437–0.438 m** when the commanded voltage reaches 3 V and
    **1.036 m** at 4.5 V (1.888 m at 6 V). The lesson's older table says 1.885 /
    3.794 / 7.605 m; the raw probe lines read 1.888 / 3.795–3.797 / 7.608, 3 mm
    higher (probably the 3.3 mm start height taken off twice; not traced). Left
    as it was, since it rounds the same at two digits; the new text rounds its
    own figures.
- **Other lesson edits:** §8's "awkward part" now says even the default ramp
  needs more than the elevator's 1.5 m and a slower one more still, so the fix is
  a smaller voltage range and a smaller step (let go of the buttons early); it
  also says a short step may never reach the plateau §7 reads. §9 uses the
  `kS` check instead of its own 0.05 V paragraph. §2's pointer to the
  finite-travel section said "Section 7" and now says 8 (an old numbering slip).
- **Checks:** Lessons 32 and 33 compile with zero warnings, `verify-lessons-v3.sh
  33 test` passes, the marker checker is clean for 1–33, `tools/tests` pass, and
  every "type this" block matches the snapshot (the §5 `RobotUtility` file and
  its import line aside, as before).

**v3 Lesson 34 (object detection) migrated on 2026-12-09, on a PhotonLib dev
build (user request: "a dev build can be used").** Rebuilt on the Lesson 33
state, like Lesson 29 was; the old pre-alpha-7 snapshot and text were replaced.
User decisions the same day: **PhotonVision's moving JSON** (not a pinned copy),
**the camera sees the arm sim's pieces** (one shared world), **filtering in the
detector** (the IO records every detection). Probes `Fetch34Probe` and
`Sweep34Probe`, not kept.

- **PhotonLib dev builds:** no 2027 release past `v2027.0.0-alpha-2` (declares
  `2027_alpha5`, refused). Dev builds since `4b8d9b50` (2026-11-01, "alpha 8")
  build against `2027.0.0-alpha-8` with `wpilibYear` `2027_alpha7`; versions
  are `dev-v2027.0.0-alpha-2-NN-gHASH` in `maven.photonvision.org/snapshots`.
  The only dev JSON is `snapshots/org/photonvision/photonlib-json/1.0/photonlib-json-1.0.json`,
  **overwritten on every build** (the vendorjson publication's version is fixed
  at `1.0`). `V3_PHOTONLIB_DEV` in the lib fetches it, a deliberate exception to
  "pin to the marketplace"; checked on `dev-v2027.0.0-alpha-2-106-gaa1e0778`
  (2026-12-07). Its own `jsonUrl` (`/repository/internal/...`) 404s; the
  `/repository/snapshots/` path redirects (302) to `/snapshots/`, which the lib
  uses. To pin later, fill `photon-lib/src/generate/photonlib.json.in` with a
  version (identical to the served file apart from line endings).
- **It requires WPILib's `CameraServer` and `AprilTag` vendordeps** (alpha-8
  split them out of GradleRIO). The lib pins both to `allwpilib` at the
  `v2027.0.0-alpha-8` tag (raw GitHub). Missing one, the build stops at
  `WPIPlugin`: "You need to install the CameraServer vendordep from WPILib!".
  Whether VS Code offers them offline wasn't checked; the lesson installs them
  by URL.
- **Code shape:** `ObjectDetectionIO` (`@AutoLog`: `cameraConnected`,
  `newFrame`, `Detection[]` records of class ID, confidence, yaw, pitch; the
  newest unread frame only); `ObjectDetectionIOPhotonVision`;
  `ObjectDetectionIOPhotonVisionSim` (`VisionSystemSim`, targets rebuilt every
  tick from the shared list under the type `"pieces"`, `setMaxSightRange(4 m)`);
  `GamePieceDetector(Supplier<Pose2d> estimate, SimulatedField)` filters by class
  and a tunable `ObjectDetection/MinConfidence`, keeps a sighting for a tunable
  `ObjectDetection/ShelfLife` (0.25 s) of no new frames, records `Pieces` and
  `HasTarget`, and raises a `Disconnected` alert. **`SimulatedField`** (new, built
  in `Robot` from `drivetrain::getSimulatedPose`) holds the pieces list
  (`piecesOnBothHalves()` moved there from `ArmIOSim`) and the true pose;
  `getPieces()` returns the live list, so `ArmIOSim` keeps its
  `m_piecesOnField`/`m_robotPose` fields and only its constructor changes
  (`Arm(Elevator, SimulatedField)`). `Autos.fetchPiece` is
  `Command.requiring(drivetrain).executing(...)`: `bestPiece()` at start,
  `requestIntake()`, then Lesson 26's `travelToward` and `approach` to a pose
  `kHalfLength + PathConstants.kPickupStandoff` (15 cm) short of the piece,
  facing it. Bound to the right bumper in `RobotTeleop`. Snapshot 33 carries
  copies of `Constants`, `Robot`, `Autos`, `RobotTeleop`, `Arm` and `ArmIOSim`
  to hold the markers.
- **Driving the robot's centre onto the piece missed it**: the piece ends up
  under the frame, out of the intake's reach box (measured: parked on it, never
  caught). Hence the standoff.
- **The field-position maths is a line of sight followed down to the piece's
  height** (`Translation3d(1,0,0).rotateBy(Rotation3d(0, -pitch, -yaw))`, turned
  by the mount rotation, scaled by drop / -z). The old `PhotonUtils` triangle
  (tilt added to pitch) is right only straight ahead; measured off to the side:
  7 cm (2 m ahead, 0.5 m side), 27 cm (2 m, 1 m), 39 cm (3 m, 1.5 m).
- **PhotonVision's simulator and its real pipeline disagree on pitch** (read at
  `aa1e0778`): `PhotonCameraSim` uses `SimCameraProperties.getPixelRot`, the
  "naive" `atan(y / fy)`; `TargetCalculations.calculateYawPitch` uses
  `atan(y / (fy / cos yaw))`. The sim IO converts (`tan real = tan sim × cos
  yaw`). Without it the line-of-sight maths is 14 cm off at 2 m / 1 m and 66 cm
  at 3 m / 1.5 m; with it, ≤ 1.03 cm everywhere measured, 1.48 cm worst straight
  ahead at 4 m. Nothing past 4.0 m is reported (4.5 m: 0 of 150 ticks).
- **Measured, real `Robot` loop (Blue 1, Teleop, home, then hold the right
  bumper from the boot pose (3, 3, 0°)):** a new frame on 101–102 of 251 ticks
  (60–61 of 150 in the sweep); `HasTarget` steady (251 of 251) with the shelf
  life, 60 of 150 with it at 0; the beam break 71–73 ticks (1.42–1.46 s) after
  the press, four runs, robot at about (3.91, 3.12). The camera is connected
  from the first tick in sim. **Replay:** every robot output, `ObjectDetection/`
  included, matched its replayed twin (only AdvantageKit's timing and `Console`
  keys differ); the same recording replayed with `kMinConfidence` 0.95 has
  `ReplayOutputs/ObjectDetection/Pieces` empty throughout.
- `PhotonCameraSim` needs nothing extra in this container: the dev build's
  natives load on linux x86-64 under `./gradlew test`.

**v3 Lesson 26 (drive to pose) was redesigned on 2026-10-26 at the user's
request: two motion-profiled stages, handing over while moving.** The old
design ran the Lesson 11 sketch to 5 cm, then three `PIDController`s; the user
asked what happens if the handover is a metre out. User decisions: OpMode
track only; each stage follows a fixed line from where it started (profile on
progress along it, cross-track P with Lesson 17's `kCrossTrackP`); the sketch
stays as section 1's opener and is deleted in the lesson; the drive lag is
taught and planned around, with drive-motor `kA` left as Try It #5.

- **`Drivetrain` now has `travelToward` and `approach`** (no `driveToPose`,
  `alignToPose` or `atPose` from Lesson 26 on). Two `ProfiledPIDController`
  fields, `m_alongController` (progress along the line) and
  `m_headingController` (continuous input). `startStage` seeds both with
  `reset(position, measured velocity)` from `getChassisVelocities()` in the
  line's frame, and swaps the along controller's constraints per stage.
  `followLine` sends the setpoint's velocity plus the P trim. **Call
  `calculate` before `getSetpoint()`**: it steps the plan. Stage one's goal is
  `State(length − kHandoffDistance, kHandoffSpeed)` and it finishes when
  progress passes that, without stopping; stage two is a `do`/`while` (the
  track's first) until `arrived()`: along `atGoal()` (2 cm and 0.05 m/s),
  off the line under 2 cm, heading `atGoal()` (1°).
- **A `TrapezoidProfile` uses one acceleration for speeding up and slowing
  down**, which is why two stages: travel 3 m/s / 4 m/s², approach
  ≤ 1.2 m/s / 1.5 m/s², turning π rad/s / 4 rad/s².
- **The drive lags a speed request by about 0.1 s** (Lesson 12's drive config
  has `kV` and `kP`, no `kA`; that the missing `kA` is the cause is a guess,
  not measured). Slowing at 4 m/s² the real speed runs ≈0.4 m/s above the
  plan, so the handoff is planned at 1.2 m/s, not the √(2 × 1.5 × 1.0) =
  1.73 m/s limit; the robot really hands over at 1.44–1.47 m/s. (Alpha-8
  re-measure: the 0.1 s and 0.4 m/s were derived, 0.1 × 4; measured, the real
  speed peaks 0.28–0.29 m/s above the plan, so the lesson says 0.07 s and
  0.3 m/s; see the Lessons 24–27 block.)
- **Measured** (real `Robot` loop, 20 ms fixed rate, three runs each, error
  against the simulated truth), (1, 1, 0°) → (5, 4, 90°): 3.38–3.40 s,
  7.2–7.6 mm, ≤ 0.01°; top speed 3.23–3.25 m/s; launch mean 4.1 m/s², peak
  6.3–7.6; handoff at 1.80 s; approach deceleration mean 1.4 m/s², peak 2.4;
  rolls 36 mm past the target and comes back (alpha-8: 37–38 mm). From 0.6 m out at (4.52, 3.64,
  45°) stage one finishes at once: 1.62–1.68 s, 10–11 mm. On the target facing
  −90°: 2.14–2.22 s, 0.0–0.1 mm, 0.22–0.29°.
- **The old design, re-measured the same way:** 3.5 s, 14 mm, launch at the
  grip limit (11.6–11.7 m/s²; it is 11.77 exactly), handing over nearly stopped
  (0.08 m/s). P stages handing over at 1 m: the request jumped 1.55 → 3.0 m/s
  in one tick while moving 1.7, then ≈7 m/s² braking (alpha-8 rebuild: 1.51 →
  2.92 m/s, 6.5–8.6 m/s²). The sketch alone (2026-10-20): 3.2 s,
  45–47 mm; facing backwards on the target it finishes on tick 1, 180° out.
- **Try It numbers:** handoff planned at 1.73 → arrives moving 1.95 m/s,
  overshoots 460–466 mm, 4.54–4.56 s. Both `reset`s from speed 0 → brakes at
  the grip limit (11.77 m/s²), 3.84 s (alpha-8: 3.80 s). `kSpeedTolerance` 1000 → 3.26–3.32 s,
  11.9–13.3 mm (alpha-8: 3.24 s, 11.8–12.0 mm).
- **The path bows 263–276 mm off the line while turning 90°.** The same trip
  with no turn stays within 5–7 mm (alpha-8 and alpha-7, same probe: 10–12 mm;
  the bow itself 262–292 mm), so it's turning while translating;
  `ChassisVelocities.discretize` didn't fix it, and the old design bowed too
  (38–49 cm). The exact cause isn't established; the lesson says only that
  turning does it.
- **A line, not re-aiming at the target:** a re-aimed (radial) version
  reversed its whole command in one tick when the robot rolled past.
- **`RobotAutoDriveToPose` is unannotated** and registered with `addOpMode`
  (`"Drive To Pose"`, group `"Poses"`). It skips `getReadyThen` (no
  superstructure) and doesn't place the simulated robot, so a second run
  starts on the pose.
- **Probe traps:** `placeSimulatedRobot` and `localizer.resetPose` in the same
  tick leave the estimate offset by the stale gyro reading; put them a few
  ticks apart. `Scheduler.isRunning(outer)` read false at the handoff tick
  while `Approach` was still running, which ended a probe's scenario early;
  also check the drivetrain's running command names and wait for two idle
  polls. Use a fixed dt of 0.02 s for accelerations, not the wall clock.

**v3 Lesson 30 (alerts) on alpha-7, rebuilt on Lesson 29 on 2026-10-22,
measured with the real `Robot` loop (probe recipe below) and by hand in a
real SimGUI under `Xvfb`:**

- **`Alert` moved again: `org.wpilib.util.Alert(String id, String text,
  Level)`**, in wpiutil, with `Level.HIGH/MEDIUM/LOW`. The old snapshot's
  `org.wpilib.driverstation.Alert(text, level)` is alpha-6. A second alert
  with the same id *and* level throws `AlertException: Alert already
  allocated` at construction; same id at another level is allowed
  (measured). Every id in the lesson is log-key shaped
  (`Elevator/Disconnected`, `Drivetrain/Module0/SteerEncoderDisconnected`).
- **Nothing in the simulator reads alerts.** Only `libwpiutiljni` imports
  `WPI_GetAlerts`; SimGUI's only alerts model is the NetworkTables one. So
  `Robot.showAlerts()`, called at the end of `simulationPeriodic()`, copies
  `AlertSim.getActive()` into `Telemetry.getTable("Alerts")` with
  `setType("Alerts")` and `errors`/`warnings`/`infos` string arrays. SimGUI
  then lists it under **NetworkTables → Telemetry → Alerts** and draws a real
  panel, errors first with a red mark (seen in screenshots). A plain
  `String[]` was tried first; it works but SimGUI truncates it.
  **Superseded 2026-10-29:** AdvantageKit records the same table on its own
  (`RealOutputs/Alerts`), and SimGUI draws it the same way, so
  `showAlerts()` is gone; see the Lessons 28–30 AdvantageKit notes.
- **`OpModeRobot`'s `Loop time of "0.02"s overrun` (id
  `opmode-loop-overrun`, `MEDIUM`) is only ever `set(true)`** (its watchdog
  callback, read in the alpha-7 source), and the first loop always overran in
  every run (one SimGUI run: `robotPeriodic()` 0.465 s). So it's up for the
  whole session; the lesson uses it as the "raised once" contrast.
  **Since Lesson 13 moved `Robot` to AdvantageKit's `LoggedOpModeRobot`
  (2026-10-28), that alert no longer exists**: `LoggedOpModeRobot`'s
  watchdog only prints a warning, after 4 × the period (80 ms). Measured on
  the Lesson 33 state after a Two Corners run: `AlertSim.getActive()` is
  empty. **Replaced 2026-10-29** by a "raised once" version the student
  writes on purpose (see the Lessons 28–30 AdvantageKit notes).
- **The unplug switch (user decision, 2026-10-22: both cameras, the four
  CANcoders and the gyro; "only flip the reading"; a SimGUI switch).**
  `subsystems/UnplugSwitch` makes `SimDevice.create("Unplug " + name)` with
  one `INPUT` boolean, `Unplugged`. The sim IOs AND it into the real reading
  (`ModuleIOSim`, `VisionIOLimelightSim`, after `super.updateInputs`);
  `GyroIOSim` has no device, so the switch is its whole answer. Motor
  switches are Try It #1.
  - **SimGUI draws an `INPUT` boolean as a false/true drop-down, not a
    checkbox** (`DeviceTree.cpp`'s `DeviceBooleanImpl`; read-only only for
    `OUTPUT`). Clicked by hand: true raised the alert in the panel.
  - **Phoenix 6's sim devices are in Other Devices too** (`Talon FX
    (v6)[1]`, `…/Rotor Sensor`, `CANcoder (v6)[9]`), so the switches carry
    the visible word "Unplug": a `Type:` prefix would be hidden by SimGUI.
  - `SimDevice.create` returns null for a duplicate name (measured), hence
    the null guard. Tests reach a switch with `new SimDeviceSim("Unplug
    Gyro").getBoolean("Unplugged")`.
- **Measured:** an alert follows its switch within one tick both ways. On
  the first tick the elevator, arm and flywheel motors and both cameras read
  disconnected, sometimes some CANcoders too, and all clear by the second
  tick (cameras: no frame yet, since the sim publishes one loop late). The
  camera "unplugged" at 3 m in front of tag 20 still delivered a pose on
  50 of 50 ticks. (Alpha-8: the first loop lasts 0.07 s instead of
  0.2–0.4 s, so the motors' alerts last 2–7 ticks; still 50 of 50.)
- **The battery alert is gated on `RobotState.isDisabled()`.** Ungated on
  the fresh sim battery (rests at 12.0 V): enabling sagged the rail to
  11.49 V for 0.72 s (the flywheel's idle spin-up), and a shot spin-up to
  11.18 V for 1.64 s. Gated: no false alarm in either. With Lesson 29's tired
  battery (`calculateLoadedBatteryVoltage(11.0, 0.04, …)`) it's up two ticks
  after boot while disabled, and clears on enable. The old lesson's "drag the
  RoboRIO voltage in SimGUI" can't work: `simulationPeriodic` sets it every
  tick.
- **A plain JUnit test can unplug a device.** `HAL.initialize()`, `new
  Drivetrain()`, `Scheduler.getDefault().run()`, flip `Unplug Gyro`, run
  again, and the gyro alert is in `AlertSim.getActive()`; cleared after
  unflipping. Removing the alert's `set` line fails it by name. In a bare
  test the four CANcoder alerts are up on the first tick (boot flicker), so
  a CANcoder test must wait that out. Lesson 31 can use this when migrated.
- **`./gradlew simulateJava` doesn't start a simulation on alpha-7
  GradleRIO** (on alpha-8 it fails outright: "removed, use run"). There's no such task; Gradle's abbreviation matching runs
  `:simulateExternalJava`, which only writes `build/sim/java.json` for VS
  Code. `./gradlew run` launches the robot with SimGUI (re-checked on the
  Lesson 0 state, 2026-10-29: `libhalsim_gui` loads and the robot program
  starts). **User decision, 2026-10-29, OpMode track only: no lesson names a
  sim command any more.** Lesson 0 §3 teaches two ways (VS Code's **WPILib:
  Simulate Robot Code**, or `./gradlew run` in a terminal) and says every
  later lesson just says "run the robot in simulation"; the setup aside's
  build check uses `./gradlew run`. Replay steps (Lessons 13, 15, 17, 32)
  keep `./gradlew run`, because they need `$env:AKIT_LOG_PATH` set in that
  terminal. The classic track keeps `./gradlew simulateJava`, which works on
  WPILib 2026. VS Code's button is still unverified on alpha-7.
- **SimGUI in this container:** `Xvfb :99 -screen 0 1600x1000x24`, then
  `DISPLAY=:99 ./gradlew run`, screenshots with `import -window root`, and
  clicks with `xdotool` (`apt-get install -y xdotool`). The sim window is
  "Robot Simulation Window".

**v3 Lesson 29 (current limits) on alpha-7, measured with bare `TalonFX`
rigs and with the real `Robot` loop and `GamepadSim` (home with Back, then
D-pad up, left trigger held and the left face button together; 20 ms fixed
rate, `DriverStationSim` enabled):**

- **Rebuilt on Lesson 28.** The old snapshot predated Lessons 17–28, so it
  was replaced with 28's `Constants`/`Robot`/mechanism files plus only the
  lesson's additions. The port was `Telemetry.log` for `SmartDashboard.put*`,
  `new CANBus(CANPort.CAN_S0)`, and `implements Mechanism`. `Robot` logs
  `Power/*` in `robotPeriodic()`; keys were under `/Telemetry/Power/` (since
  2026-10-29, the voltage is an AdvantageKit input and the rest outputs).
- **Unchanged:** a fresh `TalonFXConfiguration` has stator 120 A, supply 70 A,
  both enabled, `SupplyCurrentLowerLimit` 40 A after 1.0 s.
  `RobotController.isBrownedOut()` stays false at 4.0 V held for 2.5 s.
  `supply ≈ stator × applied/battery` holds (116.3 × 3.00/12 = 29.1 A;
  115.3 × 7.20/12 = 69.2 A).
- **Six-motor rig** (every motor stalled at 12 V on defaults, battery closed
  through `BatterySim.calculateDefaultBatteryLoadedVoltage`, mean of the
  second after the first): 3 → 109 A / 9.82 V, 6 → 326 A / 5.48 V,
  9 → 346 A / 5.08 V, 12 → 336 A / 5.32 V. Peaks in the first second are
  higher and collapse the rail to 0 V at 9 and 12. (Alpha-8: 3 and 6 reproduce
  to the digit on both alphas; 9 and 12 reproduce on neither, and the lesson
  now says 384 A / 4.3 V and 412–426 A / 3.6–4.3 V, 2026-10-31; see the
  Lessons 28–32 block.)
- **The lesson's old in-robot brownout did not reproduce.** The three
  mechanisms, even unlimited, peak at 201 A and sag a fresh battery only to
  7.97 V; defaults 139 A / 9.23 V; the budget 87–94 A / 10.1–10.3 V (re-
  measured 2026-10-29 over ten runs each: 200–202 A, 97–144 A and 58–87 A;
  see the Lessons 28–30 notes; alpha-8: 197–275 A, 84–126 A and 61–110 A, see
  the Lessons 28–32 block). Nothing stalls and `Power/BrownedOut` stays
  false. The old 366 A / 4.7 V is gone.
  Not homing first makes no difference (the elevator stalls on the frame at
  1.15 m, peak 199 A unlimited).
- **A tired battery makes the demo.** With
  `BatterySim.calculateLoadedBatteryVoltage(11.0, 0.04, total)` in
  `simulationPeriodic`: no limits 645 A / 0.00 V, browned out, elevator stuck
  near 0.24 m, flywheel peaks 41.6 rot/s and ends at 0; defaults 105–110 A /
  6.6–6.8 V (survives by 0.3–0.5 V); budget 68–83 A / 7.7–8.3 V. Peaks vary a
  few amps run to run, so the lesson gives ranges. After a collapse to 0 V the
  elevator's logged height is garbage (−1742 m); don't quote it. Re-measured
  2026-10-29 over ten runs each: defaults browned out twice in ten, so the
  lesson now reports how often (user decision, option A); see the Lessons
  28–30 notes. (Alpha-8, thirty runs each: defaults 4 of 30, the budget 1 of
  30, so the lesson stopped saying the budget is safe every time and reports
  the thirty-run table, 2026-10-31; see the Lessons 28–32 block.)
- **Probe traps:** Maven 429s ("Too Many Requests") on a cold Gradle cache —
  retry after 30 s. `GamepadSim` here has `setDpadUpButton`,
  `setFaceLeftButton`, `setBackButton` and `setLeftTriggerAxis`.

**v3 Lesson 28 (flywheel) on alpha-7, measured with the real `Flywheel`
through the scheduler and with the real `Robot` loop and `GamepadSim`
(left trigger), 20 ms fixed rate, `DriverStationSim` enabled:**

- **`Mechanism` is an interface in alpha-7, so nothing installs `idle()`
  as the default command.** The alpha-6 abstract class's constructor did; now
  `getDefaultCommand()` is null until you call `setDefaultCommand`. `Flywheel`'s
  constructor calls `setDefaultCommand(idle())` (overridden to
  `spinUp(kIdleSpeed)`), so it idles in every opmode. Measured through the
  real loop: 30.4 rot/s within 1.5 s of enabling.
- **Reproduced:** rest to 60 rot/s 2.30–2.40 s (old 2.32); idle 15/30/45 to
  60 rot/s 1.76/1.24/0.70 s; holds 60.44 rot/s on 7.21–7.22 V; with `kV` and
  `kA` zeroed it sits at 43.27 rot/s after 5 s (predicted 42.86). (Alpha-8:
  2.26 s, 1.72 / 1.22 / 0.70 s, 60.468 rot/s on 7.141 V and 43.40 rot/s; see
  the Lessons 28–32 block.)
- **Did not reproduce:** "pins near 12 V during the climb". From idle (30 to
  60) the applied volts jump to ≈7 V and rise to ≈9 V as the wheel speeds up.
  The lesson says that now.
- **The dial is recorded every tick** (a `LoggedMechanism2d` since
  2026-10-29, `Logger.recordOutput("Flywheel/Dial", ...)` at the end of
  `updateDial`), under `/RealOutputs/Flywheel/Dial/Hub/{Speed,Goal}/angle`.
  At 60 rot/s the goal needle reads −198.0° and the speed needle −198.78°
  (−198.79° re-measured after the switch) with colour `#32CD32`, matching
  `−90° − 180° × 0.6`.
- Release of the trigger falls back to idle in ≈1.5 s (56.4 → 30.4 rot/s).
- `Models.flywheelFromPhysicalConstants`, `FlywheelSim` and `CANBus(CANPort.CAN_S0)` are unchanged
  in alpha-7; the port was `implements Mechanism`, `Telemetry.log`, and the
  `CANBus` line.

**v3 Lesson 27 (aim at tag) on alpha-7, measured with the real `Robot` loop
through the scheduler (probe recipe above, plus `GamepadSim`):**

- **`Field.getTagPose(int)` exists** (`Optional<Pose3d>`, read with `javap`), so
  `Aim.tagPosition` keeps its classic shape. Tag 20 is at (5.23, 4.03); an ID
  not on the field is empty. `Translation2d.getAngle()` is an `Optional`, so
  `headingToward` falls back to the robot's own heading (error 0) on the target.
- **There is no new opmode and no `Drivetrain` change.** "Aim While Driving" is
  Lesson 25's `addOpMode` line; only its `aim` marker changed, to
  `Aim.omegaTowardTag(...)`. `kAimTarget` and `aimOmega` are gone;
  `registerEventTriggers(Superstructure, Drivetrain, Localizer)`. The classic
  `driveWhileAiming` and the old `RobotAutoAimWhileDriving` don't exist here.
  `getChassisVelocities()` is Lesson 17's.
- **Orbit around tag 20, 3 m out, driven through the real `Drivetrain`** and read
  off the estimate (`Aim/ErrorDegrees`): P only 14.7–14.8° at 3 m/s (prediction
  14.32°; ideal wheels in a script give 14.32° at both 1 ms and 20 ms) and
  9.7–9.8° at 2 m/s (prediction 9.55°); P + feedforward 0.2–0.4° and
  0.1–0.3°. Against the simulated truth: 13.5°/1.1° at 3 m/s. The old "13.2° →
  1.1° at 50 Hz" did not reproduce. (Alpha-8: 14.6° and 9.7° P only, truth
  13.5° and 1.2°; with feedforward typically 0.04–0.13°, spiking to about a
  degree when a camera correction lands, and the lesson says so; see the
  Lessons 24–27 block.)
- Standing 34° off, left trigger held: within 2° in 0.5 s, holds 0.06–0.1°.
  Strafing at half stick: under 1° after the first second. (Alpha-8: back under
  0.1° 0.5 s after the stick centres, not a second.)
- **Aim While Driving:** the override swings the nose from 32° off to within 2°
  in 0.8 s, then holds 0.8° mean until `release` at about (7.6, 7.0), 4.3 s in;
  the robot ends at (8.01, 7.02, −1.1°). (Alpha-8: within 2° after 0.44 s;
  release at (7.16, 6.96), 4.24–4.28 s; ends −1.6°.)
- **Probe trap:** a run that follows the stick-driven phase starts with the
  estimate's heading ~9° off the truth (−170° vs −179.6°) even with the
  `placeSimulatedRobot`/`resetPose` gap; throw the first run away.
- The unmigrated snapshots 31–34 still carry `kAimTarget`, the old `Autos` and
  the `Robot` call `registerEventTriggers(superstructure, localizer)`; whoever
  rolls them forward on top of 28 must take 28's versions.

**Lesson 18's lag numbers were remeasured on alpha-7** with the documented
move (stowed to `kMaxHeight`) at full 20 ms ticks. The peak lag varies from
run to run, so the lesson gives ranges, not a single figure:

- `kV` zeroed: about 9 cm. Two runs of five moves each gave medians of
  88.1 and 91.7 mm; single moves ranged from 82 to 102 mm.
- Full model: 1.5–2 cm. Medians of 15.7 to 19.8 mm; single moves ranged
  from 12 to 30 mm. (alpha-8: 11.3 mm for 26 of 30 moves, 20.0–20.2 for the
  other 4, so the lesson says 1–2 cm; see the Lessons 7–22 block below.)

Measure on a fixed-rate schedule (sleep until the next 20 ms deadline, not
20 ms after the work), after a couple of seconds of warm-up, and repeat each
move. A probe that sleeps 20 ms after its work and measures the first move
after startup read 21–31 and 87–112 mm across three runs. These numbers
replace the lesson's old ≈145/≈34 mm. They match the lesson's arithmetic:
9 V needed from `kP = 20` means ≈0.45 drum rotations ≈ 7 cm at cruise, plus
the transient. (2026-11-18: there's no transient; the extra 2 cm is in the
logged gap, not the controller's error. See the Lesson 18 bullet in the
Lessons 7–22 block.) The classic track measured 94.5/~23 mm independently. The
`kG`-zeroed sag (1.56 mm) and settled gap (0.117 mm) repeat exactly on every
run. (alpha-8: the sag is 1.5576 mm again, to four digits, but the settled
gap with the model is 0.194 mm, because `kElevatorKG` went 0.18 → 0.17.)

**v3 Lesson 20 (intake arm) on alpha-7, measured with the real `Elevator`
and `Arm` through the scheduler:**

- The holding table reproduces exactly: +0.25 / +0.18 / 0.00 / −0.18 /
  −0.25 V at 0° / 45° / 90° / 135° / 180°.
- Peak lag from intake to stow is ≈4.0° with the model and ≈20.7° with
  `kV` zeroed (the lesson's 18°, plus the ramp). (alpha-8: 2.2° in 4 of 5
  runs and 3.9° in the fifth, 19.6–19.9° with `kV` zeroed.)
- A negative `kG` costs ≈3° of sag held horizontal and ≈6.9° of peak lag.
  (alpha-8: 3.08° of sag, 5.1° in 3 of 4 runs and 6.9° in one.)
- The roller reaches 60.3 rot/s at 0.6 and stops ≈0.5 s after release.
  (alpha-8: 60.94 rot/s; under 1 rot/s 0.40–0.42 s after release.)
  A pivot command interrupting it does run `whenCanceled`.
- **The soft limit can't be seen in the angle.** `SingleJointedArmSim` has
  its own hard stops at `kMinAngle`/`kMaxAngle`, the same as the soft-limit
  thresholds, so a 270° request settles at 179.82° with the limits on *or*
  off. What differs is that with them on, Motion Magic's setpoint stops at
  180.00 and the output is just `kG` (−0.25 V, ≈10 A). With them off, the
  setpoint runs to 270 and the motor holds +3.00 V at 119 A, which is the
  default 120 A stator limit on a stalled Kraken. The forward-soft-limit
  fault never sets. Try It #3 is written around the setpoint and the volts.
  The restructure plan's R24 once read 179.8° as proof of the soft limit;
  that's corrected there.
- **The drawing is one tick behind for the arm.** `Elevator` logs it in its
  periodic, which runs before `Arm`'s (registration order), so the arm's
  ligament is published a tick late: ≈3.5° mid-swing, measured from the
  real `Robot` loop. The lesson says so in a callout.
- **`getValueAsDouble()` exists on alpha-7's Phoenix.** It's on
  `BaseStatusSignal` in 26.70.0-alpha-2; R7's "it's gone" was true of the
  alpha-6 Phoenix. The course keeps `.getValue().in(...)` by design, but no
  lesson may claim the shortcut is missing; Lessons 18 and 20 no longer do.

**v3 Lesson 21 (homing) on alpha-7, measured with the real `Elevator`
through the scheduler, and with the real `Robot` loop launched like
SimGUI:**

- **An unpowered carriage sinks at 2.0 cm/s.** That's `kG` ÷ `kV` × the
  drum's circumference: 0.18 ÷ 1.44 × 0.16 m (0.17 ÷ 1.42 × 0.16 m = 1.9
  cm/s with the alpha-8 gains). Nothing in the sim holds it.
- Launched with the elevator un-homed at `kSimStartHeight` (0.35 m), the
  carriage lands on the switch 18.0 s after launch, while still disabled
  (alpha-8: 17.9, 18.1 and, in the Lesson 22 state, 18.4 s; the sink 1.958
  cm/s; the top stall 119.0 A at 3.000 V and 1.1499 m).
  The `Trigger` re-zeroes it then (−0.34 → 0.01), or at the moment
  Teleoperated is selected, if that comes later.
- **User decision: Lesson 21 teaches the sink** rather than hiding it.
  Section 8 watches it happen, then restarts the sim to show `home()`.
- Homing descends at 9.7 cm/s. That's −0.7 V plus gravity's 0.18 V, over
  1.44 V per rotation/s. From the top stall it takes 15.5 s to trip the
  switch, and the encoder snaps from −0.34 to 0.01. (alpha-8: 9.72 cm/s,
  15.35 and 15.36 s, −0.3387 → 0.0100 snap.)
- D-pad up before homing stalls at the 1.5 m frame top: the encoder reads
  1.15, and the motor holds 3.00 V at 119 A. `ElevatorSim`'s own travel
  limit stops it; the old "really 1.80 m" was impossible.
- Holding at −3 V against the bottom draws 119.0 A at 0.000 m/s. (alpha-8:
  118.98 A, 0.00000 m/s.)
- Stowed (2 cm) sits 1 cm above the switch, so `AtBottomLimit` stays false.

**v3 Lesson 22 (beam breaks) is hand-built, like Lesson 16.** It was
written on alpha-7 on 2026-10-17, so it was never a gap to port.

- **The simulated beam break must never follow the roller.** `ArmIOSim`
  keeps the field's game pieces (`ArmConstants.kSimGamePiecePositions`).
  It catches one only when the roller is told to pull in, the arm is below
  horizontal, and a piece is in the box past the front bumper. The box is
  checked against `drivetrain::getSimulatedPose`, the truth.
- **`Arm(Elevator, Supplier<Pose2d>)`.** The mode `switch` moved into the
  constructor, because a field initializer can't see a constructor
  parameter. Every snapshot from 23 on says `new Arm(elevator,
  drivetrain::getSimulatedPose)`; the unmigrated 34 only has that line
  fixed.
- **Commands V3's `Trigger.debounce(Time)` takes the measure directly** and
  defaults to `RISING`, read from the bytecode.
- **Verified through the real loop with `GamepadSim`.** Build it *after*
  `HAL.initialize()`; as a field initializer it crashes the JVM in
  `SetJoystickAxesAvailable`.
  - Caught when the piece is 0.59 m ahead of the robot's center.
  - Capture stows the arm and raises the elevator, and the roller stops
    with the bumper still held.
  - Open field and arm-up both read `false`.
  - Pressing the arm button while the roller runs cancels the roller,
    because both are the arm's mechanism. Arm down first, then the bumper.
  - A sensor flickering every other tick never passes the 0.1 s debounce.
- **User decisions for Phase 1b, made the same day:**
  - Lesson 23 restores the "has a game piece" LED.
  - Lesson 24 restores the classic six states (`HANDOFF`/`HOLDING` from the
    beam break).
  - Object detection (Lesson 34 since the renumbering below) stays on
    PhotonVision and waits for an alpha-7 PhotonLib.
    GradleRIO alpha-7 rejects the only 2027 release, alpha-2, for declaring
    `2027_alpha5`; measured.

**v3 Lesson 23 (LEDs) on alpha-7, built on the Lesson 22 state and measured
with the real `Elevator`, `Arm` and `Leds` through the scheduler, reading the
strip from `AddressableLEDSim(kPwmPort).getData()`** (RGB bytes, 3 per LED):

- **Four indications, as the user decided:** not homed (blinking red) >
  has a game piece (solid `Color.LIME_GREEN`, which is (50, 205, 50)) >
  disabled (breathing) > idle (alliance color at 25%, a blue byte of 63).
  `LedConstants.kHasGamePiece` is back; `Leds(Elevator, Arm)`.
- **Priority holds in both collisions.** Holding a piece and unhomed, 20
  ticks show red 11 times and green never. Once homed, the same held piece
  reads (50, 205, 50) enabled *and* disabled; ejecting it drops to (0, 0, 63),
  and disabling then breathes (4 to 43 over the samples taken).
- **Homing from `kSimStartHeight` sets `isHomed()` after 148 ticks** (2.96 s).
- **Snapshot 22 now carries `Elevator.java`** unchanged from 21, to hold
  Lesson 23's markers (`m_homed`, its log line, setting it in `home()`'s
  `whenCanceled`, `isHomed()`); `LedConstants` and the `leds` field have
  markers in 22's `Constants`/`Robot`.
- **A bare JUnit probe can't read `Telemetry.log` values back from
  NetworkTables** (no `Leds/Showing` topic appeared under any name), so the
  probe checks the strip's pixels, which is the real output anyway.
- **`tools/verify-lessons-v3.sh` deletes its sandbox on every run**, so a
  probe dropped in `src/test/java` is gone after a `test` run; run
  `./gradlew test --info` inside the sandbox directly instead.
- **This container shipped without JDK 25**; `apt-get install -y
  openjdk-25-jdk-headless` works through the proxy.

**v3 Lesson 24 (superstructure) on alpha-7, the classic six states as the user
decided, measured with the real `Robot` + `RobotTeleop` loop (20 ms fixed
rate, `GamepadSim`, `DriverStationSim` enabled, the strip read from
`AddressableLEDSim`):**

- **`UNHOMED`/`IDLE`/`INTAKING`/`HANDOFF`/`HOLDING`/`SCORING`.** `periodic()`
  (an `addPeriodic` callback on a plain class, not a `Mechanism`) owns
  `UNHOMED→IDLE`, `INTAKING→HANDOFF` (debounced beam break),
  `HANDOFF→HOLDING` (elevator *and* arm `atGoal`), and any of
  `HANDOFF`/`HOLDING`/`SCORING`→`IDLE` when the piece is gone. It never
  consults `canGoTo`. Requests are a hand-built `Command.noRequirements`
  guard (there is no `onlyIf`); each state's motion is bound with
  `inState(...).and(RobotState::isEnabled).whileTrue(...)` (since alpha-8,
  see below), and `HOLDING` has none.
- **No premature `HOLDING`.** At the moment of `HANDOFF` the elevator is at
  0.02 m and not `atGoal`, because the registration-order periodics refresh
  inputs before `Superstructure` reads them. Measured: `HOLDING` arrives 55–56
  ticks (1.1 s) after `HANDOFF`, elevator 0.7318–0.7345 m (inside 2 cm of
  0.75). (Alpha-8: 56 ticks in 12 of 12 runs; see the Lessons 24–27 block.)
- **`SCORING` lasts one or two ticks.** The sim drops the piece the instant
  the roller reverses, so the log shows a flicker and `IDLE`'s stow follows.
  The lesson says so rather than promising a blinking strip.
- **The four state-motion bindings live in `Robot`'s constructor**, not
  `RobotTeleop` (user decision, 2026-10-19, so autonomous gets the same
  motion). `Trigger` bindings take the narrowest scope at bind time, and
  `RobotState.getOpModeId()` returns 0 until the user program has started
  (read in `DriverStationBackend`), so bindings made in `Robot`'s
  constructor are `Global`. Measured: `Intake Motion` keeps running when
  another opmode is selected, where an opmode-scoped binding would be torn
  down. Button requests stay in `RobotTeleop`. The lesson states the rule:
  bind a driver's control in its opmode, what the robot means in `Robot`.
- **Alpha-8: the bindings are `inState(X).and(RobotState::isEnabled)
  .whileTrue(motion)`** (2026-10-30, user decision: rebind so the motion
  resumes after a disable). Why plain `whileTrue` fails, read from
  `Scheduler.run()`/`Trigger.poll()` at the alpha-8 tag: `run()` cancels
  every command that requires a mechanism that isn't
  `controllableDuringDisabled()` *before* it polls triggers, `whileTrue`
  (`RUN_WHILE_HIGH`) schedules only on a rising edge, and a state that
  didn't change gives it none. A schedule attempted while disabled is also
  refused (`RequiresUnsafeMechanisms`), so a state *entered* while disabled
  never got its motion either (read from source, not run).
  `Trigger.and(RobotState::isEnabled)` makes the enable itself the edge. The
  trigger and `Scheduler.isSchedulable` both read `DriverStationBackend`'s `m_controlWord`, swapped once per
  `refreshData()`, so the schedule at the enable edge isn't refused. Two
  built-in calls, no helper; `.and(...)` is Lesson 22's. `RobotState` is
  imported in `Robot` from Lesson 24 on (Lesson 30's text no longer adds
  it). Lesson 23's marker says the motion must start again on enable.
  - **The candidates, from alpha-8's `Trigger.java`:** `onTrue` (rising
    edge, never cancels), `ifTrue` (`SCHEDULE_WHILE_HIGH`: every true poll,
    never cancels), `whileTrue` (rising edge, cancels on false),
    `retryWhileTrue` (`CONTINUOUSLY_SCHEDULE_WHILE_HIGH`: every true poll,
    cancels on false). Scheduling a running command is a no-op, and a new
    command preempts a conflicting running one of equal priority.
    `retryWhileTrue` meets "restart after re-enable, don't restart a
    running motion, cancel on a state change" and **fails in IDLE**:
    `idleMotion` and `handoffMotion` end on `atGoal` (their children are
    `.until(atGoal)`), so a finished one is rescheduled on the next poll.
    Measured, Lesson 24 state, 250 steady ticks in `IDLE`: 251 `Idle Motion`
    and 2761 total `Scheduled` events (1506 `Go To` children), against 0
    with `whileTrue` or the shipped binding; and a D-pad up press in `IDLE`
    was cancelled every tick, so the elevator sat at 0.020 m for 4 s (828
    cancelled `Go To` commands), against 1.450 m with the shipped binding.
    That breaks Lesson 24 Try It #4's premise (a manual override survives)
    and would hold off anything else that wants the arm or elevator while
    the state is `IDLE` (the latter inferred from the priority rule, not
    run). `ifTrue` measured the same in IDLE (2761 / 251, D-pad dead). Both
    do restart the intake after a disable. Making the motions never finish
    was not tried: it changes Lesson 24's `Superstructure`, and it would
    still hold off the manual override (inferred from the priority rule).
  - **Disable/re-enable, Lesson 24 state, shipped binding** (probe
    `Check24Probe`, real `Robot` loop, 20 ms; ticks are `Superstructure`
    periodic runs): disabled 15 ticks after the left face button (arm at
    81° and going down; it sagged to 63° while disabled), enabled a second
    later: `Intake Motion` back 1 tick after, the arm at −19.95° and the
    roller past 55 rps 61 ticks (1.2 s) after enable (71 on the Lesson 33
    state), then the quarter-stick drive from (3.5, 3.2) trips `HANDOFF` 35
    ticks later and `HOLDING` 56 after that. The
    unfixed binding on the same run: state `INTAKING`, arm commands `[]`
    and roller 0 rps for 8 s, and driving on to x = 9.7 m, 5 m past the
    piece, never caught it.
  - **Disabled mid-`HANDOFF`**, 1 s: `HOLDING` 112 ticks after `HANDOFF`
    (50 of them disabled), the same with and without the fix. Nothing was
    broken there: **in the Phoenix sim a TalonFX resumes its last control
    request on enable**, so goals already sent (arm stowed, elevator 0.75 m)
    come back by themselves. What dies is a motion that hadn't reached its next step,
    like the intake's roller after its arm swing, and `runRoller`'s
    `whenCanceled` zeroes the duty cycle. **Disabled in `HOLDING`**, 1 s:
    elevator 0.733 m limp, 0.750 m 3 s after enable, arm at 90°, no motion
    scheduled, so `HOLDING`'s "no motion" stands.
  - **`IDLE` with the fix:** 0 `Scheduled` events in 250 steady ticks; after
    a 1 s disable and enable, `Idle Motion` is scheduled once (12 `Scheduled`
    events in the next 150 ticks counting its children and the drive and
    flywheel default commands; 1–2 without the fix, defaults only) and the
    elevator is back at 0.020 m within 15 ticks; D-pad up in `IDLE` reaches
    1.450 m and stays, same as before.
  - **The notes' timings hold on alpha-8** (Lesson 24 state, 3 cycles with
    the old binding and 3 with the new one, plus one each in the disable
    runs): Back to `IDLE` 153–157 ticks; `HANDOFF` 33–35 ticks after the
    drive starts; `HOLDING` **56 ticks** after `HANDOFF` in every run, the
    elevator 0.732–0.735 m at that tick; `SCORING` 1 tick, then `IDLE`. At
    the Lesson 33 state `HOLDING` comes **60–61 ticks** after `HANDOFF`, with
    the old binding and the new, on alpha-8 and (61, two runs) on
    alpha-7: Lesson 29's current limits slow the climb, so the 55–56 above
    is the Lesson 24 state's number.
  - **The Lesson 25 Pick Up auto, fresh launch on Blue 1, with the fix**
    (Lesson 25 state and Lesson 33 state agree within 4 ticks): `IDLE`
    157–158 ticks after enable, the drive starts 4.2 s after enable,
    `INTAKING` 30 ticks into the drive, `HANDOFF` +91 (1.8 s), `HOLDING`
    +147 to +151 (2.9–3.0 s), `SCORING` +160, `IDLE` the next tick, the path
    done at +172 (3.44 s), ending (6.00, 0.95, −90°). **Replays** (the
    alpha-7 AdvantageKit jar on alpha-8): both runs replayed with every
    robot output matching on every step, `Superstructure/State` included,
    and no one-tick skew; only AdvantageKit's own `Logger/…`,
    `LoggedOpModeRobot/…` timing keys and `Console` differ. A teleop run
    (intake, disable, enable, capture, score) replayed the same way, once the
    probe's out-of-band `placeSimulatedRobot` and `localizer.resetPose`
    were left out; with them `Localizer/Pose` differs by up to 0.18 m,
    because a replay doesn't re-run the probe's calls.
- **`GamepadSim`'s `set*Available` take bitmasks, not counts**
  (`setButtonsAvailable(-1L)`, `setAxesAvailable(0x3F)`). A count of 64
  marks only button 6 available, and every press reads false.
- **Timings:** homing reaches `IDLE` 150–170 ticks (3–3.4 s) after Back,
  quicker the later it's pressed, since the carriage sinks meanwhile (151
  when re-measured 2026-10-19); with the arm down and a quarter-stick
  drive from (3.5, 3.2), the beam break trips `HANDOFF` 35 ticks after the
  drive starts. (Alpha-8: homing 125–155 ticks depending on when Back is
  pressed, `HANDOFF` 33–34 ticks; see the Lessons 24–27 block.) Strip bytes (RGB): `UNHOMED` 255,0,0 on the blink's on-phase,
  `IDLE` 0,0,63, `INTAKING` 255,255,0, `HOLDING` 50,205,50, disabled `IDLE`
  breathing (54 sampled).
- **Refusals** log to `Superstructure/Rejected`, and `Superstructure/State`
  is the state's `name()`; both were under `/Telemetry/` when measured, and
  have been AdvantageKit outputs (`/AdvantageKit/RealOutputs/...`) since
  2026-10-28. A probe *can*
  read these back with `NetworkTableInstance.getDefault().getStringTopic(...)`
  subscribed after the `Robot` is built (Lesson 23's note that it can't was
  about a different attempt; both are recorded). `Gamepad.Axis` constants are
  `LEFT_Y` etc., not `kLeftY`.
- **Face buttons keep Lesson 22's:** `faceLeft` intake, `faceUp` idle,
  `rightTrigger` score. Lesson 24 deletes the arm buttons, the roller
  bumpers, the capture `Trigger` and the guarded score binding. The D-pad
  stays outside the state machine (Try It #4).
- `Debouncer` is `org.wpilib.math.filter.Debouncer` and takes seconds as a
  `double` (`kBeamDebounce.in(Seconds)`), unlike `Trigger.debounce(Time)`.
- **Snapshot 23 carries `RobotTeleop.java`** (copied unchanged from 22) to hold
  Lesson 24's markers. Lesson 31's `SuperstructureStateTest` follows the six
  states (`scoringRequiresSomethingToScore`); mutated `IDLE→SCORING` and it
  fails by name. The unmigrated snapshot 34 still names the four-state
  design.
- **Maven Central throws intermittent 429s through the proxy.** A failed
  run still fills the Gradle cache, so rerun with a short sleep until it
  passes.

**v3 Lesson 25 (path events) was written on alpha-7 on 2026-10-19, from the
classic design, so it was never a port, and redesigned the same day at the
user's request** (autos home first and use the superstructure; `addOpMode`
replaces a class per auto). It was measured with the real `Robot` loop: autos
picked through `DriverStationSim` on Blue 1, and every tick sampled by a
periodic registered on `Scheduler.getDefault()`. BLine behavior is read from its
source at the pinned commit.

- **One opmode class, many autos.** `opmode/PathAuto` is unannotated (the scan
  skips it) and takes `(Robot, String pathName, Function<Path, Command> recipe)`.
  `Robot`'s constructor ends with one `addOpMode(RobotMode.AUTONOMOUS, name,
  "Paths", () -> new PathAuto(this, ...))` per auto, then `publishOpModes()`:
  `OpModeRobot`'s constructor scans and publishes *before* the subclass body
  runs, and without the second publish none of the path autos appear
  (measured). The factory runs at selection, like an annotated class. Leaving
  an annotated class with the same name throws `IllegalArgumentException:
  OpMode Two Corners already exists for mode AUTONOMOUS` at boot.
  `RobotAutoTwoCorners`/`RobotAutoFarSide` are in `V3_DELETIONS` at 25.
- **Every path auto gets ready first.** `Autos.getReadyThen(elevator,
  superstructure, auto)` is a no-requirements coroutine: await `home()` (done
  at once on the switch), `waitUntil(superstructure::isSettled)` (`IDLE` and
  both mechanisms `atGoal`, new in 25), then await the auto. **Not
  `Command.sequence`**: a `SequentialGroup`'s requirements are the union of its
  steps' (source), so it holds the elevator, and the `IDLE` motion scheduled on
  the tick the state turns `IDLE` evicts the whole auto. Measured: it never
  drives. Without the settle wait a fresh launch misses the piece: the sim arm
  boots at its −20° stop, the `IDLE` stow is still rising when the intake
  request comes, and reversing costs 1.3 s. Fresh launch: homing 3.3 s, stow
  ≈1.0 s, drive starts ≈4.4 s after enable; a second run starts at once.
  (Alpha-8: 3.06 s, 1.04 s, 4.12 s with enable 2.2 s after launch; the numbers
  depend on that delay, see the Lessons 24–27 block.)
- **Event markers.** A `Command` event goes to `Scheduler.getDefault().schedule(...)`
  on the next default-event-loop poll, so it starts one loop after the marker,
  outside the path. `FollowPath.onCancel` drops the run's unreached events. A
  finished `Command` object can be scheduled again, so registering one instance
  in `Robot`'s constructor is fine. The `intake` event is
  `superstructure.requestIntake()`, which requires nothing; Lesson 24's motion
  bindings (in `Robot`) do the rest. An event that requires the drivetrain
  cancels the path on the next loop (Pick Up: stops ≈(6.0, 6.5),
  `Drivetrain/CurrentCommand` = `Turn To Heading`). A missed pickup leaves the
  state `INTAKING` into teleop (Try It #5).
- **Pick Up** is (6.0, 7.4) → (6.0, 1.0) at −90°, `intake` at `t_ratio` 0.1,
  because a run along y = 3.8 at the piece at (6.0, 3.8) crosses the blue hub
  (x 4.02–5.23, y 3.43–4.64 from the alpha-7 2026 field's tag poses; the sim
  has no obstacles, the drawing does). From drive start: marker 0.6 s at
  y ≈ 6.7; arm below horizontal 1.4 s; roller 1.7 s; caught 1.8 s at
  y ≈ 4.37, 0.57 m ahead of center; `HANDOFF` +0.1 s; `HOLDING` 3.0 s with
  1.0 m left (elevator 0.73 m); `SCORING` at 0.48 m left, `IDLE` next tick;
  done 3.5 s. Marker 0.15 still catches (0.50 m); 0.2 misses. From stowed the
  arm needs 0.80 s to clear horizontal and 1.04 s until the roller runs.
  (Alpha-8: 0.80–0.82 s and 1.06–1.08 s; the whole timeline is re-measured in
  the Lessons 24–27 block.) A
  second run in one session has no piece: score refused `INTAKING -> SCORING`,
  then the running intake catches the piece the first run dropped 0.8 m ahead.
- **`getRemainingPathDistanceMeters()` is 0.0 before the path's first run, even
  inside `Command.parallel`.** `Scheduler.runCommands` runs the running set in
  reverse insertion order (there's a TODO about it), so the trigger's first check
  beats the path. Unguarded, the score request went out on the drive's first
  tick, was refused `IDLE -> SCORING`, and the robot ended `HOLDING`. The
  shipped `followPathAndScore` waits for `> 0` first, then `< kScoreDistance`
  (0.5 m). At 1 m/s it scores at y ≈ 1.48 vs 1.44, 6.1 s into the drive vs 3.2 s.
  `kScoreDistance` 2 m: refused `HANDOFF -> SCORING` while the elevator rises.
  With 0, the path stops 0.04 m short (5 cm tolerance), so the group never ends.
- **Rotation override.** It's an angular velocity (rad/s). The one-argument
  `overrideRotation` is `BYPASS_CONSTRAINTS`. With the target behind the robot
  it sent 11.65 rad/s (alpha-8: 11.638 with the target at (0, 2)); `RESPECT_CONSTRAINTS` held 6.28 (`config.json`'s
  360°/s), which is what the lesson uses. On Aim While Driving the two modes
  are indistinguishable: about 5.7° mean lag and 7.7° worst, P only (alpha-8 and
  alpha-7, same probe: 6.5° and 8.4° after the first second of override), which
  is Lesson 27's subject. The override goes on and off one loop after
  `aim`/`release` (0.6 s, 4.3 s into the drive), and the path finishes at
  5.4 s at (8.01, 7.02, −1.6°). (Alpha-8: 0.58 s, 4.22 s, 5.32 s.) Without `release` it never finishes, and sits
  at (8.03, 6.98) pointing at (8, 4).
- **There was no `finallyDo` on alpha-7; alpha-8's `whenExited` is it
  (adopted 2026-11-12).** On alpha-7, on an independent scheduler: a finishing
  coroutine runs its trailing code and `finally`, but not `whenCanceled`. A
  canceled one runs `whenCanceled` only, never its `finally`, because it simply
  isn't resumed. Canceling a parent cancels the child it awaits. Canceling the
  child from outside resumes the parent after `await`. So `handingRotationBack`
  cleared the override in both places; it now has one
  `.whenExited(FollowPath::clearRotationOverride)` and no line after the
  `await` (probe in the alpha-8 notes). Without it, an interrupted no-release
  auto leaked the static override, and the next Two Corners parked at
  (6.01, 6.05) pointing at (8, 4), never finishing.
- **`Translation2d.getAngle()` returns `Optional<Rotation2d>`** in alpha-7,
  empty for a zero vector. `Rotation2d.minus` wraps (170° − (−170°) = −20°).
- **Probe recipe.**
  - Build `Robot` on its own thread after `HAL.initialize()`, register the
    sampler with `Scheduler.getDefault().addPeriodic`, then call
    `startCompetition()`.
  - Find the opmode in `DriverStationSim.getOpModeOptions()`, call
    `setRobotMode(option.getMode())` and `setOpMode(option.id)`, then
    `notifyNewData()` and `setEnabled(true)`.
  - Read telemetry as `NetworkTableInstance.getDefault().getEntry("/Telemetry/<key>")`.
  - Time is `org.wpilib.system.Timer.getTimestamp()`; `getFPGATime` is gone.
  - Gradle calls `test` up to date when only a deploy JSON changed, so run
    `cleanTest test`.
  - A fresh container may lack JDK 25: `apt-get install
    openjdk-25-jdk-headless` (Ubuntu 24.04 has it).
  - A probe's change test must use `Double.compare` for doubles: `fired`
    reads NaN before the first path, and `NaN != NaN` prints every tick.

**v3 Lesson 31 (testing) on alpha-7:** only `HAL.initialize()` changed (no
arguments). Measured with the real `Elevator` homing test: Thread.sleep 20 ms
→ 0.0090 m, 4 ms → 0.0094 m, 0 ms → −0.31 to −0.34 m in 4 of 5 runs and
0.0100 m in the fifth, so the real-time trap is intermittent, not just a
cliff. Re-measured 2026-10-29 (each run its own JVM): 20 ms 0.0090 m twice,
4 ms 0.0090 and 0.0094 m, 0 ms −0.340 m in 4 of 5 and 0.0094 m in the
fifth; the lesson's table says that now. (Alpha-8, eight runs each: 0.0090 m,
0.0075–0.0094 m and −0.34 m in 7 of 8; the table says that now.) With
`setEnabled(true)` removed the
test dies at its own `isDisabled()` assertion; with that removed too, at
`assertTrue(isHomed())` (re-measured, same).
Making `canGoTo` let IDLE reach SCORING fails `scoringRequiresSomethingToScore`.

**v3 Lesson 32 (reading a log) on alpha-7, measured with the real `Elevator` homed and ticked at 20 ms, and the real `Robot` loop on Blue 1:**

- The settled error at `kScoreMid` is a flat 0.1159 mm (after a 1.3 mm overshoot); `atGoal()` goes true at 1.24 s with `Centimeters.of(0.1)`. Re-measured 2026-10-29 on the AdvantageKit code, fixed 20 ms rate: −0.1159 mm (short of the goal), overshoot 1.36 mm, `goToHeight` ends at 1.26 s. (Alpha-8: 0.1549 or 0.1939 mm, overshoot 1.2 mm; see the Lessons 28–32 block.)
- **A slightly-too-tight tolerance can pass by luck.** At `Centimeters.of(0.002)` and even `0.0002`, one tick (1.44 s; 1.46 s re-measured, within 0.00094 mm) lands within 0.001 mm of the goal as the carriage comes back through it, so `goToHeight` ends. At `0.00002` it never ends (15 s). The lesson's typo is the latter. (Alpha-8: the lucky tick is at 1.42 s and only about one run in ten has it; the typo never ended in 16 of 16.)
- **Aim While Driving with `kAimTagId = 220`:** override active ≈3.7 s as normal, heading stays 0.0° (fixed: ≈ −100°), finish (8.04, 7.00) vs (8.01, 7.02); `Aim/ErrorDegrees`, `FeedforwardRadPerSec` and `IsAimed` are never published (150 `/Telemetry/` topics vs 153). Re-measured on AdvantageKit (2026-10-29): with tag 20 the three keys are in the `akit_` log and (via NetworkTables) the `WPILIB_` log, with 220 in neither; override 3.72 / 3.70 s, on 0.58 s into the drive; with tag 20 the heading follows the bearing to about −124° by `release`. `Localizer/Pose` is a struct, so read the pose from `robot.localizer`, not NT.
- **Probe trap:** a sandbox `kTolerance` left at the broken value makes `Superstructure.isSettled()` never true, so every path auto waits forever at `IDLE` and the robot never drives. Reset it before probing autos.

**v3 Lesson 33 (SysId) on alpha-7, measured with the real `Flywheel`, the real `ElevatorIOTalonFX` and the real `Robot` loop (20 ms ticks):**

- **(Alpha-7 history. Fixed in alpha-8, and Lesson 33 no longer has the workaround; see the batch 3 block.) A button `Trigger` belongs to the first opmode that asks for it.** `CommandGenericHID` caches one `Trigger` per (button, `EventLoop`), and a cached trigger keeps the creation scope it got. `RobotTeleop` binds Back, faceUp, faceDown and so on, so a `@Utility` opmode asking `back()` gets Teleop's trigger, and its bindings never fire. Measured: Teleop selected first, then `RobotUtility`, Back + faceUp held 3 s: wheel stayed at the 30 rot/s idle speed, command `Spin Up`. Even buttons Teleop never touched (Start, right bumper, stick clicks) died on a second selection of the same opmode (Utility → Teleop → Utility). **The fix is an opmode-owned `EventLoop`**: every button is `driverController.back(m_loop)` etc., and `periodic()` calls `m_loop.poll()`. Each instance gets fresh triggers and a loop nothing else polls. Measured through every order: T,U,T,U,U,T all ramp (0.73 V, 5.6 rot/s after 3 s), and holding the buttons while switching to Teleop leaves 3.63 V / idle. Any opmode that rebinds a button another opmode uses needs this, not just `RobotUtility`.
- **A SysId run starts with the wheel at idle speed**, because `idle()` is the default command: the quasistatic ramp opens with the wheel coasting down 30 → 5.6 rot/s over 2.5 s (ramp at 0.6 V) before it climbs. The lesson says so and offers starting from rest as Try It #7. (Alpha-8: that was the 0.25 V/s config; at the default 1 V/s, which is what the student has when they first read it, the dip is to 13 rot/s at 1.6 s, see the batch 3 block.) The percent-of-steady-state figures were measured from a true standstill with a probe driving a second `TalonFX` handle on the same CAN ID.
- **Percent of steady state** (steady = 8.4 rot/s per volt, measured 1–5 V): 1 V/s ramp 36.1 / 58.0 / 69.8 / 76.8 / 81.3 % at 1–5 V; 0.5 V/s 57.3–90.7 %; 0.25 V/s 75.7 / 88.3 / 92.2 / 94.1 / 95.3 %. Dynamic 7 V reaches 58.5 rot/s (58.6 predicted). (Alpha-8, through the real routine: steady 8.46 rot/s per volt, 1 V/s 38.5 / 59.2 / 70.6 / 77.5 / 81.8 %, 0.25 V/s 77.0 / 88.4 / 92.2 / 94.2 / 95.4 %; the old probe sampled about two ticks early, see the batch 3 block.)
- **Open-loop elevator limits** (real `ElevatorIOTalonFX`, physics widened to ±20 m, started at 0): 6 V for 4 s ends at 2.565 m without the forward soft limit and 1.502 m with it, applied 0.000 V. Ramp to 6 V travels 1.880 / 3.768 / 7.537 m at 1.0 / 0.5 / 0.25 V/s. A 1.5 s step travels 1.101 / 0.623 / 0.300 m at 7 / 4 / 2 V. (Alpha-8: 2.599 m and 1.503 m; 1.885 / 3.794 / 7.605 m; 1.08–1.10 / 0.62–0.63 / 0.30 m.)
- **A reverse soft limit at `kMinHeight` still fights homing**: normal homing from the 0.35 m boot height finishes in 3.68 s, with the limit 17.34 s (2 cm/s against 9). It completes, so it looks like a weak motor. (Alpha-8: 3.52 s against 17.32 s, 9.72 against 1.96 cm/s.)
- `SysIdRoutineLog` still writes through `DataLogManager.getLog()` (bytecode). A real run's `.wpilog` holds `sysid-test-state-flywheel`, `voltage-flywheel-flywheel` and `velocity-flywheel-flywheel`. Since Lesson 13's AdvantageKit that's the `WPILIB_*.wpilog`, never the `akit_*.wpilog` beside it (measured 2026-10-29), and the lesson says to open the `WPILIB_` file. Alpha-7 had no `SysIdRoutine` in `commandsv3` or `wpilibj` (only `org.wpilib.sysid.SysIdRoutineLog`), so the lesson built `commands/SysIdRoutine` itself; alpha-8 has one and that class was deleted 2026-10-31. `Flywheel` is `implements Mechanism` now, and the routine takes the `Mechanism` interface.
- **Probe trap:** `verify-lessons-v3.sh` `rm -rf`s its sandbox every run, probe files included. Copy probes in after it, then run `./gradlew cleanTest test --tests '*Probe'` in the sandbox. Maven Central returned 429 once while resolving `junit-jupiter-params`; a retry fixed it.

**Use it instead of reasoning about whether a snippet compiles.** Current state: lessons 0–34 all compile, at every intermediate stopping point, with zero warnings. A regression is therefore a real result, not noise. Run the specific lesson you touched plus the highest one.

For anything with runtime behavior — a JSON schema, a replacement for a deprecated API, a config with validation — drop a throwaway JUnit test into the sandbox's `src/test/java/` and re-run with `test`. That has caught things compiling never would.

Hard-won details worth not rediscovering:

- **Pin vendordeps to WPILib's marketplace**, `.../vendor-json-repo/main/<YEAR>/<name>-<version>.json` — one immutable file per version, with `<YEAR>_metadata.json` as the index. Do **not** cite a vendor's own "latest" link in a lesson. Two of the three third-party libraries here were actively broken through theirs at the same time: PhotonVision's served a next-season alpha whose manifest GradleRIO rejects outright, and maple-sim's advertised a version that was never uploaded to their Maven repo.
- A vendordep must be saved under the `fileName` declared **inside** the JSON, not the URL's basename — Lesson 13's `build.gradle` block reads `vendordeps/AdvantageKit.json` by that exact name.
- Reading a library's **sources jar** beats reading its docs. BLine's docs described an `EventTrigger` class you construct; it's actually a `FollowPath` static. Its sources/javadoc jars are on JitPack next to the main jar.

Target platform (assumed by every lesson): **WPILib 2027 alpha**, **Phoenix 6**, **TalonFX** drive/steer motors, **Pigeon 2** gyro, Xbox controller, **AdvantageKit** logging (from Lesson 13 on; Lessons 3–12 use WPILib's `Telemetry`). The classic track's own hard-won details (script deletions, `deploy/` and `tests/` mapping, maple-sim hosting) are in [2026/CLAUDE.md](2026/CLAUDE.md).

## Lesson claims and the pre-commit check

Claims the lessons make about how a library behaves, and the numbers they quote from the
simulation, are listed in `tools/claims/registry/*.toml`. A lesson points at one with a hidden
comment at the end of the sentence that relies on it: `<!-- claim: l18.kv-zeroed-lag -->`. The
format, the marker rules and how a number's range is set are in
[tools/claims/README.md](tools/claims/README.md); the plan is
[docs/lesson-plan-v3-claims-tests.md](docs/lesson-plan-v3-claims-tests.md). **Phase 0, the
inventory, finished on 2026-11-19:** 604 claims and 995 markers across Lessons 0–33 and the setup
and debugger asides (Lesson 34 joined on 2026-12-09, with its own claims). The plan's §5a lists what it found:
the contradictions were fixed the same day, and the wordings tighter than the runs are left for
the user.

- **Every agent commit runs `tools/githooks/pre-commit`**, which checks the staged registry and
  markers with `tools/claims/check_claims.py --strict` (a claim no lesson marks is an error).
  `.claude/settings.json`'s SessionStart hook turns it on (`git config core.hooksPath
  tools/githooks`). **Never commit with `--no-verify`**; fix what it
  reports.
- **The hook also runs `tools/check-lesson-code-v3.py`** (Phase 1a, 2026-11-19) on every lesson
  the commit can affect: a staged lesson file; a staged `code/v3/lesson-K` file means K up to the
  cut-off; the template, `tools/lib/v3-lessons.sh`, either checker or the exceptions file mean all
  of them (about 20 s). It checks that every "type this" Java block (bold lead-in) appears in the
  code after its lesson, by Java tokens, so comments and whitespace don't matter; a "Delete" block
  must be gone. Italic illustrations and Try It blocks aren't checked. **Changing a snapshot means
  changing the lesson's block too, and the other way round.** A block that differs on purpose (a
  stage the same lesson replaces, an experiment it undoes, a conditional step) goes in
  `tools/lesson-code-exceptions-v3.toml` with its reason; an exception that matches no block, two
  blocks, or a block that now passes is an error, so remove it when it stops being needed. Run it
  by hand with `./tools/check-lesson-code-v3.py [N ...] [--from K] [--show]`; tests in
  `tools/tests/test_check_lesson_code.py`.
- **Claims that compiling can't prove have JUnit tests** in `tools/claims/java/claims/` (Phase
  1b, 2026-11-19): absences (no `MathUtil.clamp`, no `onlyIf`, no `Mechanism.periodic()`, …) and
  API claims no snapshot uses. Each test's `@DisplayName` is its claim id, and the claim's `test`
  field names the file. `tools/claims/run-java-tests.sh [--sandbox DIR [--reuse]] [--lesson N]`
  builds the code after the cut-off lesson and runs them; the hook runs it when the tests, the
  runner, the pins in `tools/lib/v3-lessons.sh` or the template change. A `FAIL` line names the
  claim a library change broke: fix the lessons that mark it, then the claim. Write a new test
  the same way, and break it on purpose once to see it fail by name.
- **Editing a marked sentence:** re-read the claim it names, and update the claim (or the
  sentence) if they no longer agree.
- **Writing a sentence that relies on library behaviour or a measured number:** mark it, and add a
  claim if none fits. A changed number gets its claim's `measured`, `measured_on` and range updated
  in the same commit.
- Markers go inline, or on their own line with a blank line after them, and never inside a code
  block: an own-line marker directly above a table turns the table into a paragraph (measured with
  the site's kramdown).

## Lessons are strictly sequential

Lessons 0–34 form a single build. Each one:
- Introduces the **smallest possible** set of new Java and robot concepts.
- Ends with a runnable result the student can see (sim, plots, or hardware).
- Assumes every earlier lesson has already been done.
- Ends with `Next: [Lesson N+1 — Title](0N+1-slug.md)`.

Consequences when editing:
- Changing a class name, field name, method signature, CAN ID convention, or constant introduced early ripples through every later lesson. Search the whole [docs/lessons/v3/](docs/lessons/v3/) tree before renaming anything.
- Do not forward-reference a concept that hasn't been introduced yet. If a lesson needs `Translation2d`, kinematics, etc., check the lesson where it's first taught (see the table in [docs/lessons/v3/README.md](docs/lessons/v3/README.md)) and stay within what the student has seen.
- The `SwerveModule` / `Drivetrain` refactor happens in [Lesson 7](docs/lessons/v3/07-four-modules.md) — before that the single-module class is called `DriveModule` and is itself a mechanism. Match whichever name the current lesson is at.
- Simulation is introduced in [Lesson 4](docs/lessons/v3/04-simulation.md); lessons 1–3 must not depend on sim plumbing.
- The detailed per-lesson conventions for the classic track (its Lesson 3 AdvantageKit logging, `RobotContainer` wiring, the Lessons 5–34 design notes) are in [2026/CLAUDE.md](2026/CLAUDE.md). The OpMode track's equivalents are the v3 notes above, not those.

## Asides (out-of-sequence lessons)

Alongside the numbered sequence, `docs/lessons/v3/aside-*.md` files hold
supplementary lessons that aren't part of the linear build (e.g.
[aside-debugger.md](docs/lessons/v3/aside-debugger.md)). They follow the same
voice and template as numbered lessons but:

- Do **not** have a `Next:` link at the bottom (they're not in a chain).
- **May reference numbered lessons for examples** — treat those as "you can
  read this any time after Lesson N," not "this must come before Lesson N+1."
- Are linked from the **Asides** section in
  [docs/lessons/v3/README.md](docs/lessons/v3/README.md), not the main lessons
  table.
- **The shared asides (git-branching, debugger) now live in `docs/lessons/v3/`** and
  are this track's own. They had been shared between the two tracks, so a few
  sentences still describe both; the classic track keeps a plain copy of each in
  `2026/lessons/` (parked, not kept in sync). The setup aside is the OpMode
  track's own, `docs/lessons/v3/aside-setup.md`. The classic setup and
  odometry-thread asides are in `2026/lessons/`; porting the odometry thread
  is still open (the v3 README says so).

When adding a new aside, use the `aside-<slug>.md` prefix, put it in
`docs/lessons/v3/`, and link it from the Asides list in
[docs/lessons/v3/README.md](docs/lessons/v3/README.md). Link anything outside
`docs/` with a full GitHub URL (see the website notes below).

**An aside may ship code**, in `code/aside-<slug>/`, applied on top of a named
lesson rather than rolled through in order. None exists for the OpMode track yet.
The classic track's mechanism for this is described in [2026/CLAUDE.md](2026/CLAUDE.md).

[aside-git-branching.md](docs/lessons/v3/aside-git-branching.md) extends
[aside-setup.md](docs/lessons/v3/aside-setup.md) (which teaches install / `init` /
`add` / `commit` / `push` / `pull` and has **no branching at all**) with
one-branch-per-lesson workflow: `git switch -c`, fast-forward vs. merge commit,
merge conflicts, pull requests, and `rebase`. **Every command's output in it was
captured from real scratch repos, not written from memory** — including the
fast-forward text, the `UU` short status, both sets of conflict markers, the
diamond `--graph` output, and the rebase hint block. Two teaching points carry
the page and must survive edits: **most conflicts in this course are two
*additions* landing near each other, so the resolution is "keep both", not "pick
a side"** (aside-setup's §7 says "decide which version wins", which is true of
its `git pull` case but is the misconception this aside exists to correct); and
**during a rebase conflict `HEAD` is the *other* branch**, because rebase has
already moved you onto the new base and is replaying your commit as the incoming
change — the aside says to read the labels, not the positions. The rule stated
for `rebase` is *rebase to update your branch, merge to deliver it*, plus the
never-rebase-shared-history rule justified by the commit hash visibly changing
(`5adaa87` → `c7a003a`). It ships **no `code/` snapshot** and needs no
`verify-lessons-v3.sh` entry, same as aside-setup and aside-debugger.

## Voice, structure, and style

Every lesson follows the same shape — keep it when editing or adding one:

1. `# Lesson N — Title`
2. `**Goal:**` one sentence.
3. `**New Java concepts**` and `**New robot concepts**` bullet lists — keep these short; a lesson that adds too many new ideas is a smell.
4. Numbered `## 1. …`, `## 2. …` walkthrough sections with fenced code blocks (`` ```java ``, `` ```powershell ``).
5. `## Try it` challenge — the point of the challenge is that the student writes code the walkthrough didn't hand them.
6. `## What you learned` recap bullets.
7. `Next: [Lesson N+1 …](…)` link.

Prose conventions used consistently across lessons:
- Second person ("you'll add…", "type it yourself"), conversational, unafraid of humor.
- **Bold** on first introduction of a term.
- Code style in examples: private fields prefixed `m_` (e.g. `m_driveMotor`), constants under nested `public static class XxxConstants` inside [Constants.java](../src/main/java/frc/robot/Constants.java) (student's file), CAN IDs as placeholder integers with an inline `// change to yours` comment.
- Commands (WPILib `Command`) are produced by factory methods on the subsystem (e.g. `run(() -> …).finallyDo(…)`), not by subclassing `CommandBase`.
- PowerShell is the assumed shell, matching a Windows dev environment. The lessons name no sim command: they say "run the robot in simulation" (VS Code's button or `./gradlew run`, both taught in its Lesson 0).
- When a walkthrough adds code to an **existing** file, never hand the student a bare snippet. Show it inside its surroundings (the enclosing method or class line, with `// ...` anchor comments standing in for neighboring code) and say in prose where it goes **and why it belongs there** — students don't yet know Java file anatomy, and placement reasoning ("fields hold data the object keeps for life, so they go at the top of the class") is part of the lesson. When a lesson introduces a whole new file with several new concepts, build it in labeled pieces top-to-bottom rather than presenting one large block, then show the assembled file for checking.
- Every code snippet that instructs a change gets a **bold action lead-in** naming the file and where the code goes, on its own line right before the fenced block — e.g. **Edit `Drivetrain.java`:**, **Add to `SwerveModule`, below the fields:**, **Replace `setDesiredState` with:**, **Delete from `Drivetrain`:**. This is the scannable "what to type" header; the surrounding prose still carries the "why".
- **Mark illustration blocks so they can't be mistaken for instructions.** A snippet that only demonstrates semantics — an API's shape, code the student already has, or a deliberately-wrong version being set up for rejection — gets an *italic* lead-in on its own line saying there's nothing to add, e.g. *Nothing to add — this is just how the class is used:*, *Nothing to add — this is code you already have:*, *Nothing to add — this is the version we're about to reject:*. Italic is the visual opposite of the bold "type this" lead-in, so a skimmer can tell them apart at a glance. Every fenced block should carry one or the other.
- **The real hazard is an instruction buried in a paragraph.** Any *actionable* code step hiding in a wall of explanation — a deletion, a rename, an added import, a re-binding ("bind this instead of that"), a "update every caller" — must be lifted onto its own bold line (or short blockquote), never left mid-sentence where a skimming student sails past it. The test: someone who reads **only** the bold lines and the code blocks, skipping every explanatory paragraph, should still perform every required edit and end up with compiling code. If skipping the prose would make them miss a step, that step is in the wrong place.
- Blockquote callouts and code comments render gray, but they are still teaching text: write them **to the student**, never about the lesson from the outside. "Watch out: motors don't stop on their own" — not "this is the misconception of the lesson" or other narration about the material.
- **WPILib Units** (`edu.wpi.first.units`) get peppered in from [Lesson 10](docs/lessons/v3/10-kinematics.md) on — *after* the by-hand math has been taught, never before (Lessons 1–9 keep bare `double`s with unit-suffixed names like `kMaxSpeedMps`, which is the teaching version). Scope is **constants + signatures**: named physical constants (`Distance kWheelDiameter = Inches.of(4)`, `LinearVelocity kMaxSpeed = MetersPerSecond.of(...)`, chassis `Distance`s) and human-authored command parameters (`driveDistance(Distance distance)`, `turnToHeading(Angle target)`). **WPILib's own APIs speak Units — prefer passing measures directly over unpacking.** `ChassisSpeeds(LinearVelocity, LinearVelocity, AngularVelocity)`, `SwerveModuleState(LinearVelocity, Rotation2d)`, `SwerveDriveKinematics.desaturateWheelSpeeds(states, LinearVelocity)`, the geometry/kinematics/estimator classes, and `Rotation2d`/`Angle` interop all take measures, so let a `LinearVelocity`/`Angle` flow straight through them; scale with measure arithmetic (`kMaxSpeed.times(fraction)`, `.plus`, `.div`) rather than converting to a double and back. Only unpack with `.in(Meters)` / `.in(Degrees)` / `.in(MetersPerSecond)` at a *genuine* double-only boundary — chiefly Phoenix `motor.set`/`setControl` (which want a −1..1 fraction or a plain number) and any hand-rolled arithmetic that must stay double for readability. Dimensionless values (gear ratios, `kP`/`kV` gains) stay `double`. **Unpack only when necessary, and convert once:** if you *do* need a bare `double` more than once in a scope (or inside a per-tick lambda), pull it into a local once and reuse it rather than calling `.in(...)` repeatedly in a hot path. But first prefer not unpacking at all — scaling the measure with `.times(fraction)` (as the joystick suppliers do) keeps the unit and sidesteps the conversion entirely. Migrate the unitless constants gradually: a `double` from an earlier lesson becomes typed only when a lesson has reason to touch it, not in a sweep. Imports: `import static edu.wpi.first.units.Units.*;` for the unit singletons, plus the measure types from `edu.wpi.first.units.measure` (`Distance`, `Angle`, `LinearVelocity`, …). Introduce the library with a teaching beat that builds on the unit-in-the-name habit ("you've been writing `Mps` in the name; the type can carry the unit for you").
- From [Lesson 10](docs/lessons/v3/10-kinematics.md) on, the hand-written angle-wrap `while` loops (`while (error > 180) { error -= 360; } …`) become one call: `MathUtil.inputModulus(error, -180, 180)`. Lessons 5–9 keep the explicit loop as the teaching version, then Lesson 10 swaps to the library call ("now that you know what it does by hand, here's the one-liner"). `clamp` gets no such swap: this alpha's WPILib has no `MathUtil.clamp`, so Lesson 5's private helper stays, and Lessons 7, 8, 11, 18, 20 and 28 say so (the classic track, on WPILib 2026, did swap to `MathUtil.clamp` in its Lesson 7). By [Lesson 12](docs/lessons/v3/12-model-based-control.md) the steering wrap moves into firmware (`ContinuousWrap`) and the software wrap retires entirely.

## Figures in lessons

Conventions for pictures in the lessons, agreed 2026-11-18. The figure-by-figure
plan is [docs/lesson-plan-v3-figures.md](docs/lesson-plan-v3-figures.md).

**Files:**
- **Where they live:** in `docs/lessons/v3/images/`. Only `docs/` is published, so an
  image anywhere else shows on GitHub but breaks on the website.
- **Names:** `NN-short-name.png` or `.svg`, where `NN` is the two-digit lesson
  number, e.g. `18-height-setpoint-goal.png`.
- **One home per figure:** a figure belongs to the lesson that first shows it.
  Later lessons link to it rather than copying the file.

**Numbering:**
- Figures are **Figure N.k**: N is the lesson number (no leading zero) and k
  counts from 1 in order of first appearance in that lesson.
- An aside uses a letter for N: `S` for the setup aside, `D` for the
  debugger aside, `G` for git-branching, `R` for the track's README
  (`docs/lessons/v3/README.md`; files `readme-<name>.png`). So the first debugger figure is
  Figure D.1, its anchor `figure-d-1`, and its file
  `aside-debugger-<name>.png`.
- Inserting a figure renumbers the later ones in that lesson. When you do it,
  fix every reference to them, including other lessons' links: grep the whole
  tree for `Figure N\.` and `#figure-N-`.

**Markup** (each form checked in a local site build on 2026-11-18):

*Nothing to add — this is the pattern for a figure in a lesson file:*

```markdown
<a id="figure-18-2"></a>
![Height, setpoint and goal during one move from stowed to the top: the setpoint ramps up, the height trails it by about a centimetre, the goal is a step](images/18-height-setpoint-goal.png)

*Figure 18.2 — Height, setpoint and goal during one move.*
```

- The anchor is always `figure-N-k`.
- Leave a blank line before the caption. Without it, the caption joins the
  image's paragraph and sits beside the image.
- The image path is relative to the lesson file. The site build rewrites it
  to the right address, and GitHub renders it as is.
- To set a size, use `<img src="images/…" alt="…" width="600">`, which works
  on both. Don't use kramdown's `{: width=…}`: GitHub shows the braces as text
  (not checked here).
- The theme sets `max-width: 100%` on images, so a large image shrinks to fit
  a phone.

**Writing about a figure:**
- **The alt text says what the reader would see and learn**, not "graph of"
  or "image". The caption names the figure, and the prose says what to notice
  in it.
- **The prose refers to a figure by its number** ("Figure 18.2 shows…"), never
  "the image below". Every figure is referred to at least once, at the point
  where the student needs it.
- **Walk the reader through a graph** (user, 2026-11-18): what each line
  is, which panel to read first, what shape to notice, and what it means.
  A paragraph or two per graph is right. Graphs of control behaviour (P,
  feedforward, profiles) carry the course's control teaching and get the
  most room. A side explanation, such as a simulator quirk, stays to a
  sentence or three.
- **There's no cap on figures per lesson.** Add one wherever it fills in
  detail the prose can't (user, 2026-11-18, lifting the plan's three).
- **Link a figure from another lesson** like this:
  `[Figure 18.2](18-elevator.md#figure-18-2)`. The anchor works on the site
  (checked). On GitHub's own view it relies on GitHub's `user-content-`
  anchor handling, which hasn't been checked.
- **Never name a figure that doesn't exist yet.** The image, its caption and
  the text that refers to it go in the same commit; otherwise the website
  shows a broken image.

**Making a figure:**
- **Dark mode:** give every image an opaque background, plots on white and
  SVG diagrams with a filled background rectangle, and look at it in both of
  the site's themes.
- **Size:** keep PNGs at 1600 px wide or less and compress them (aim for
  under about 200 KB). Use SVG for line diagrams.
- **A graph is a measurement.** It follows the same rule as every number in
  the course:
  - Plot it from data measured in the course's simulation, at that lesson's
    state.
  - Use a generator kept in `tools/figures/`: one script per figure, named
    `NN-name.py`, with its data in `tools/figures/data/`. Then the figure can
    be rebuilt when a re-measure changes the numbers.
  - The numbers a figure shows must match the lesson text.
  - **Re-measuring a lesson's numbers means regenerating its figures.**
- **Diagrams** are drawn from the lesson's own constants (geometry, angles,
  IDs).
- **Screenshots:**
  - SimGUI screenshots can be made here with the `Xvfb` recipe in the Lesson
    30 notes.
  - AdvantageScope and real-hardware pictures can't be made in this
    container. The plan lists them for the user to supply.

**The tooling** (first used for Figures 18.1 and 18.2, 2026-11-18; details in
[tools/figures/README.md](tools/figures/README.md)):
- `tools/figures/measure.sh LESSON PROBE.java OUT.csv [--replace FILE OLD
  NEW]...` builds the lesson through `verify-lessons-v3.sh`, makes the
  one-off constant changes a figure compares (`kElevatorKV = 0.0`, say),
  and runs one JUnit probe from `tools/figures/probes/`.
- `figstyle.py` holds the shared look: white background, 1200 px wide, no
  title, Okabe-Ito colours by role (goal black and dashed, setpoint blue,
  measured orange, a changed setting green, guides grey).
- The generators need `matplotlib` and `numpy` at the versions in
  `tools/figures/requirements.txt`, in a venv.
- **Look at the figure before writing it into a lesson.** Plotting a
  series the text only summarised can show the text is wrong. Figure
  18.2's flat 91 mm plateau contradicted Lesson 18's "plus a little extra
  while the profile is still speeding up".
- On 2026-11-18, Maven Central through this container's proxy returned
  intermittent 404s, about one request in six, a different artifact each
  time. Gradle caches the misses. With the user's approval, a
  container-only `~/.gradle/init.d` script pointed Central at Google's
  mirror (`maven-central.storage-download.googleapis.com/maven2/`) for the
  run, and was deleted afterwards. It isn't in the repo.

**Batch 1 found (2026-11-18/19; 39 figures, alpha-8; the status and the
ID-to-number map are in the plan's section 9).** Probes are in
`tools/figures/probes/`, data in `tools/figures/data/`. Each item was run
at least twice.
- **Open, for the user:**
  - **Fixed 2026-11-19: Lessons 1 and 2 crashed at boot on alpha-8.**
    `Robot.logRunningCommand()` called `running.get(0)` on an empty list,
    because alpha-8 queues no default commands while disabled. A boot test
    (the real `Robot` loop on its own thread: disabled, then `MyTeleop`
    enabled, then the bottom face button held and released) died with
    `ArrayIndexOutOfBoundsException` on both snapshots. Both now wrap it in
    `if (running.isEmpty()) { log "none" } else { … }`, and the test reads
    Lesson 1 `[none, none, Drive At Speed, none]` and Lesson 2 `[none, Drive
    With Joystick, Drive At Speed, Drive With Joystick]`. So **no idle
    command ever runs** in Lesson 1: the old "`DriveModule[IDLE]` at rest" was
    wrong; Lesson 1 §8 now says `"none"`, introduces `if`/`else` and
    `isEmpty()` (with no `return`, which Lesson 2 still introduces; Lesson 2's
    `if` sentence now calls it Lesson 1's). Lesson 3's "flips between
    `DriveModule[IDLE]`…" now says `Drive With Joystick`, and Lesson 7's
    `Drivetrain[IDLE]` aside is gone. `verify-lessons-v3.sh` only compiles, so
    it can't catch a boot crash; the test isn't kept in the repo.
  - **User decision 2026-11-19: Lesson 5 keeps `kP = 0.0005` and teaches
    the ringing.** On the lesson's own 1:1 steering plant, a 90° tap:

    | `kP` | Result |
    |---|---|
    | 1e-5 | stalls at 78.6° (applied volts quantize to 0) |
    | 3e-5 | within 1° at 2.72 s, no overshoot |
    | 5e-5 | overshoots 8.6° |
    | 1e-4 | overshoots 23.7° |
    | 5e-4 | peaks at 158°, within 1° only from 6.9 s |
    | 2e-3 | unstable |

    Figures 5.1 and 5.2 show it; §5's recipe now works from either side
    (double while it crawls, halve while it rings), says the shipped value is
    on the ringing side, and asks the student to put `0.0005` back for
    Lesson 7.
  - **Fixed 2026-11-19: the SimGUI wording.** SimGUI's **Robot State** panel
    is a mode list, an OpMode drop-down (listing only that mode's opmodes,
    by class name: `MyTeleop`) and Disable/Enable; there's no "Disabled to
    Enabled" toggle. Lessons 2, 3, 4, 7, 8, 9, 17, 33 and the debugger aside
    now say "pick **Teleoperated** and **MyTeleop**, then **Enable**" (or the
    Autonomous/Utility equivalent).
  - **Lesson 12 §5 says "immediately applies 8 volts".** The first one to
    three ticks of a step read 3.0 V, from the default 120 A stator limit
    (about 4.6 V with it disabled, measured). A note beside Figure 12.2 says
    so; §5 and Try It #1 are unchanged.
- **Measured** (each figure's generator has the method):
  - **Lesson 1:** a 0.3 request with the wheel held reads `dutyCycle`
    0.250 (3.0 V, 119 A). It looks like the stator limit; inferred.
    Keyboard 0's bottom face button is the Z key, and the Joysticks
    panel's button squares are indicators only.
  - **Lesson 8:** `turnToHeading(90)` exits at 0.70 s at 88.2°, and the
    ±0.5 clamp lets go at about 0.38 s. The gyro reads 0 for the first
    0.12 s, then jumps 25°; not investigated.
  - **Lesson 12, a 2 m/s step on one module:** the full model gives 5.01 V
    and 2.006 m/s; `kV` 0.4 gives 1.113 m/s; `kP` alone gives 0.219 m/s on
    0.55 V.
  - **Lesson 16, Figure 16.1:** plots distance travelled by the estimate
    minus by the truth (both unsigned). A full-stick start holds 7.9 cm
    ahead (31.7 cm worst); forward then reverse holds 78 cm (102 cm worst).
    A plain x difference reads 65 cm *behind* for forward then reverse.
  - **Lesson 17, Two Corners:** following ends 3.74–3.80 s after enable;
    `shoot` fires at 82% of the second leg (the handler a tick later, at
    83%). The cross-track error jumps to 0.47 m on the tick the robot
    enters the 0.5 m radius, crosses zero 0.28 s later, reaches −0.16 m and
    settles near +0.03 m.
  - **Lesson 21:** the re-zero `Trigger` lives in `RobotTeleop`, so the
    snap needs Teleoperated picked. The lesson says so now. After the snap
    the carriage sinks about 1 cm more to its hard stop, which isn't in the
    text.
  - **Lesson 26 old design rebuilt:** 11.8 m/s² launch, top speed
    4.07 m/s, hands over at 0.077 m/s at 3.15 s.
  - **Lesson 29, tired battery, the `Fig29` probe:** the first tick under
    6.3 V comes 0.18 s after enable in 6 of 6 runs (the batch 2b probe gave
    0.31–0.39 s; cause unknown). The lesson now says "within half a second".
  - **Lesson 33:** a two-term fit of the standstill ramp over 4–6 V gives
    0.88 V (1 V/s) and 0.23 V (0.25 V/s); over 1–6 V it gives 0.74. The
    lesson says the digit depends on the stretch fitted.
- **Probe traps:**
  - Playwright hangs screenshotting a bare `file://….svg`; wrap it in an
    HTML `<img>` page.
  - `measure.sh` rebuilds on every call, so for repeat runs reuse the
    sandbox with `./gradlew cleanTest test --tests …`.
  - `--replace` paths are relative to `src/main/java/first/robot/`
    (`subsystems/SwerveModule.java`).
  - Run probes and SimGUI sessions under one `flock`: parallel robot
    programs fight over network ports.
  - Five parallel Sonnet agents used up a 5-hour usage window in about an
    hour (300–430k tokens each); run two or three at a time.

**Batch 2 found (2026-11-19, alpha-8; status in the plan's section 9).**
- **Every Disable throws the opmode away and builds a new one.** Measured on
  the real Lesson 1 robot (LOOP; `--replace` edits bumped a counter in
  `MyTeleop`'s constructor, `start()`, `end()` and `close()`): picking
  `MyTeleop` constructs it on the next tick. Enable runs `start()`. Disable
  runs `end()` and `close()` on the same tick, and a fresh `MyTeleop` is
  constructed on the next tick. Over three enable cycles the counts were:
  constructor 4, `start()` 3, `end()` 3, `close()` 3. One press of the bottom
  face button ran `driveAtSpeed`'s body once in every cycle. The bytecode
  agrees: `OpModeRobot.loopFunc`, on enabled → disabled, calls
  `endCurrentOpMode()` (`end()` if it was started, then `close()`) and sets
  `m_lastModeId = -1`, which forces a re-create. The template's `close()`
  comment ("de-selected") leaves this out.
  - Lesson 0's new paragraph and Figure 0.1 now say so.
  - **Lesson 1 §6 rewritten (user, 2026-11-19).** It used to say bindings go
    in the constructor because it "only runs once" while `start()` runs on
    every enable. Now: the constructor says what the opmode *is* and runs
    while disabled, so the wiring is ready before Enable, and an error in it
    shows at selection. `start()` is for the moment of enabling. A second
    paragraph says the opmode is rebuilt on every Disable (linking Figure
    0.1), and that's why the `DriveModule` lives in `Robot`. The recap and
    Lesson 9 §4's "Lesson 1's exact warning" paragraph changed to match.
- **Through Lesson 12 at least, the simulated gyro integrates the
  *commanded* turn rate** (`m_simHeadingDegrees += m_lastCommandedOmega × 360
  × 0.02`), not the wheels. So in sim a turn finishes on schedule wherever
  the wheels point.
  - Lesson 9 RIG, `turnToHeading(90)` after `driveDistance(1.0)`: module 0's
    target is 135°. The command ends at 0.70 s, with the wheel at 54°.
    - Without the cosine line, the throttle sits at 0.5 for 0.38 s, then
      tapers.
    - With it, the throttle goes to −0.30, then shrinks toward 0.
  - §5's "the wheels settle before the drive effort ramps in" now says what
    the module arrows show.
- **Lesson 6 RIG, `driveDistance(1.0, 0.4)`:** `waitUntil` returns at 0.62 s
  at 1.013 m, and the wheel coasts on to 1.145 m. The first ticks apply 3 V
  (most likely the stator limit; not checked here). The recap no longer says
  "exactly 1.0".
- **Lesson 4 rig, `driveAtSpeed(0.3)`:** steady 30.47 rot/s on 3.598 V.
  - J = 0.001: 63% at 0.16 s after the press.
  - J = 0.05: 5.7 rot/s after a 1 s hold; held, 63% at 4.55 s.
  - The TalonFX velocity reading stays 0 for about 0.12–0.14 s after the
    press, while the model is already moving. That the cause is status-signal
    latency is a guess.
- **SimGUI's NetworkTables *menu* lists only widgets** (`Field`, `Mechanism`,
  `Alerts`, AdvantageKit's `RealOutputs` ones). Plain values and AdvantageKit
  inputs are in the **NetworkTables View** window's tree (opened from that
  menu), under **Transitory Values**. Lessons 1 and 15 now say so; the
  "NetworkTables → AdvantageKit → …" paths in Lessons 18, 20 and 21 are
  AdvantageScope's sidebar.
- **AdvantageScope's sidebar has no NetworkTables folder** (the user's
  screenshot, 2026-11-21, live NT4 on the Lesson 4 state; Figure 3.1). It
  lists **Robot**, **Telemetry** and **DriverStation** at the top, and a Line
  Graph's **Left Axis** / **Right Axis** lists name fields
  `NT:/Telemetry/DriveModule/…`. Lesson 3's step 2 now says **Telemetry →
  DriveModule** (claim `wpilib-tools.advantagescope-sidebar`). A second
  screenshot (the File menu) showed there's no "NetworkTables 4" to choose:
  **Connect to Simulator** opens a submenu headed **Default: NetworkTables**
  (Ctrl+Shift+K), then NetworkTables, **NetworkTables (AdvantageKit)**,
  Systemcore Diagnostics, Phoenix Diagnostics, RLOG Server and FTC
  Dashboard (claim `wpilib-tools.advantagescope-file-menu`); step 1 says so
  and Figure 3.1's top panel shows it. So the
  "NetworkTables → AdvantageKit → …" paths in Lessons 18, 20 and 21 are
  probably wrong the same way; not changed, because the screenshot doesn't
  show AdvantageKit's tree. AdvantageScope can't run here, and
  docs.advantagescope.org doesn't resolve through this container's proxy.
  **The Swerve tab has a Sources list, not a States slot** (the user's
  screenshots, Lesson 7 state, Figure 7.2): `ModuleStates` dragged there
  reads **Module Velocities**; the tab opens from **Tabs → New Tab →
  Swerve** (Alt+D) and has Max Speed (m/s), Frame Size and Orientation
  (claim `wpilib-tools.advantagescope-swerve-tab`). Lesson 8's `Heading`
  goes into the same Sources list and reads **Rotation** (Figure 8.2), so
  there's no Rotation slot either. **AdvantageKit's tree** (Lesson 18 state,
  Default: NetworkTables, Figure 18.3) is **AdvantageKit → Elevator** for
  inputs and **AdvantageKit → RealOutputs → Elevator** for outputs, beside
  Telemetry at the top; Lessons 18, 20 and 21 fixed (claim
  `wpilib-tools.advantagescope-advantagekit-tree`). **VS Code's WPILib
  Desktop Debug launch works on the alpha OpMode project** (Figure D.1, the
  user's Lesson 5 project; the old stack-trace figure is D.2). Crop the
  user's screenshots clear of their account and folder names (VS Code's
  terminal and status bar). **AdvantageScope's field tabs are 2D Field and
  3D Field** (Tabs → New Tab, Alt+2/Alt+3; Figures 11.1 and 11.2, Lesson 11
  state): a `Pose2d` dragged into **Poses** reads **Robot** (2D) or **2026
  KitBot** (3D), and the **Field** drop-down picks the field. There's no
  "Odometry" tab; Lessons 11, 16, 17 and 22 fixed (claim
  `wpilib-tools.advantagescope-field-tabs`). **Replaying from VS Code works**
  (Figure 13.5, the user's Lesson 13 project): recording opened in
  AdvantageScope, `kSimMode = Mode.REPLAY`, Simulate Robot Code with **Sim
  GUI** unticked (the prompt lists Sim GUI and Use Real DriverStation); it
  wrote the `_sim.wpilog` in Figure 13.3. In a file AdvantageScope names
  fields `/RealOutputs/...` without `NT:`, and crosses out a tab source that
  named a live key. The ×1.1 replay figure is now 13.4. Lesson 16's
  truth-and-estimate screenshot is Figure 16.2 (the user coloured the
  estimate blue; how isn't recorded), so the wiring and grip-limit figures
  are 16.3 and 16.4. Figure 16.2's second panel is the menu from the icon
  beside a Poses entry (colour; Robot, Ghost, Heatmap, Arrow); its swatches
  need `compose(..., method=Image.Quantize.FASTOCTREE)`, since the default
  median cut turned Green grey. Figure R.1 (the README) is VS Code's **Java:
  Clean Java Language Server Workspace** → **Reload and delete**, which the
  user runs after every lesson update. The poses' default red is the
  alliance colour (user, red because SimGUI starts on Red 1). Figure 17.6
  is Try It #6's red run. **AdvantageScope's 2D Field draws +X left and
  +Y down** (the user: origin at the blue corner, the field drawn
  upside-down from it, its standard view; a future release moves the
  origin to the centre, so keep orientation statements general or expect
  to update them). Lesson 11 says so after Figure 11.2, and Lesson 17's
  Try It #6 points there (claim `wpilib-tools.advantagescope-field-orientation`). **The user's AdvantageScope is 27.0.0-alpha-6**
  (WPILib distribution, About box, 2026-11-21). **Its Mechanism tab draws
  nothing from a 2027 `LoggedMechanism2d`** ("0 segments", every value in
  the tree): AdvantageKit's and WPILib alpha-8's roots publish one
  `position` array (javap), and that AdvantageScope wants the old `x`/`y` is
  a guess. Lessons 19, 20 and 28 still send students there; user decision:
  re-check on a newer AdvantageScope, SimGUI's Mechanism window works.
  Figure 25.4 (Pick Up, field and Line Graph, two Blue 1 runs) shows
  `Superstructure/State` in the graph's **Discrete Fields** strip; Figure
  25.5 is one run with the Line Graph popped out into its own window beside
  the field (the overlapping-squares button at the top right, the user said). Figures
  made from the
  user's screenshots share `tools/figures/screenshots.py`, which crops,
  numbers and stacks panels like Figure 17.3.
  The figure's generator, `tools/figures/03-advantagescope-tree-graph.py`,
  only crops, numbers and stacks the two screenshots (`/usr/bin/python3.12`, which has
  Pillow; the `python3` on PATH has a broken one).
- **Lesson 15 Try It #3, re-run** (LOOP, the Try It's scatter applied with
  `--replace`, three 60 s parked runs): ended 17, 39 and 39 cm from the park
  point, and the farthest each got was 25, 52 and 50 cm. The text says "15 to
  50 cm".
- **Lesson 14, five fake sightings, robot parked at the origin** (LOOP, Start
  pressed once a second): at default trust each press closes exactly a tenth
  of the gap to (2, 5) (5.385 → 4.847 → … → 3.180 m), along the straight
  line, and the heading turns a tenth of the way to 90° each time. With
  `setVisionMeasurementStdDevs(0.5, 0.5, 999999)` it's a sixth per press
  (→ 2.164 m), and the heading never moves.
- **Lesson 13, Figure 13.3's drive** (quarter stick: forward 3 s, left 3 s,
  forward and right 3 s): the recording ends 4.78 m from the start. The clean
  replay matches it on all 470 poses, and the `* 1.1` replay ends 5.26 m out
  (×1.1000, 0.48 m beyond the recording). The gap grows with distance; a
  half-stick drive gave 1.25 m. Try It's "0.66 m" is CLAUDE.md's earlier
  drive.
- **SimGUI Field pane:** only the field's outline, no image, because its
  image was **Custom** on that launch. Right-click the field (the user) or
  click the title bar's menu button (checked here; the right-click didn't
  open under Xvfb), expand **Field**, and pick from **Image** (2026 FRC
  Rebuilt Welded first); Figure 11.4 shows it. The user says the latest
  field is usually there by default. **SimGUI orients the field by the
  alliance** (the user): SimGUI starts on Red 1, so Figure 11.4 shows the
  field from red's side, with the robot at (0, 0) in the bottom-left corner
  and the red hub nearest it, though the tag poses put the blue hub 4.6 m
  from the origin. Not checked on Blue 1 here, and Lesson 11 (before
  alliances are taught) doesn't mention it. The default
  **Robot State** window covers the field's bottom-left corner, where the
  robot starts; Lesson 11 now says to drag it aside.
- **Lesson 16, the grip limit** (Figure 16.3, from batch 1's full-stick-start
  data): the true chassis speed ramps at 11.77 m/s² both ways. It tops out at
  4.793 m/s against `kMaxSpeed`'s 4.780 (the 0.3% wasn't looked into) and
  reaches 90% at 0.42 s.
- **Lesson 17, Two Corners at 3 m/s** (Figure 17.1, six runs with
  `Fig17TwoCorners` and the config edited):
  - Five runs went 36–37 cm past the end and 70–72 cm past the corner. They
    peaked at 2.87 m/s (the last leg is only 3 m) and crossed the end at
    about 1.9 m/s.
  - The first run went only 27 cm past the corner and 0 past the end; the
    cause isn't known. The lesson says so.
  - At 2 m/s the robot crosses the end at about 0.8 m/s and rolls 6–7 cm
    past (5 cm tolerance), settling about 2 cm past.
  - Lesson 17's batch 1 figures are now 17.2–17.4.
- **Lesson 24, one capture cycle** (Figure 24.2; four fresh LOOP runs,
  quarter stick from (3.5, 3.2)):
  - The raw beam break comes 29 ticks after the drive starts, and the 0.1 s
    debounce adds 5, so `HANDOFF` is at 34 ticks (33 in one run).
  - `HOLDING` follows 56 ticks later, with the elevator at 0.734 m.
  - `SCORING` lasts one tick.
- **Lesson 25 markers, one run each:**
  - Marker 0.1: fires at y 6.69, roller at 4.49, beam break at 4.37.
  - Marker 0.15: fires at 6.37, roller at 4.16, beam break at 4.20.
  - Marker 0.2: fires at 6.05, roller at 3.88, never caught.
  - The sim catches whenever the roller has been *told* to pull in, so at
    0.15 the beam break comes before the roller's first non-zero reading.
  - The piece is within reach from y 4.4 to 4.1, under the bumper below
    that, so §4 now gives the window, not "by y ≈ 4.4". The 0.2 text says
    y ≈ 3.9 (was 3.8).
  - Lesson 25's Pick Up timeline is now Figure 25.3, and the marker map 25.2
    (batch 3's sequence diagram is 25.1).
- **Lesson 29, fresh battery, four runs per configuration** (Figure 29.1,
  `Fig29TiredBattery` unchanged; the defaults run is
  `tools/figures/29-fresh-battery-defaults.sh`):
  - no limits peaked at 219 / 200 / 199 / 200 A, lows 7.62–8.01 V;
  - defaults peaked at 130 / 111 / 141 / 124 A, lows 9.17–9.78 V;
  - the budget peaked at 54 / 96 / 78 / 87 A, lows 10.08–10.93 V.
  The defaults' 141 A and the budget's 54 A / 10.93 V fall outside the
  lesson's ranges (from 10–30 runs); taken as spread, the text unchanged. The
  idle spin-up in the first 1.3 s peaked at 158 A / 8.85 V (no limits), 64 A
  (defaults) and 36 A (budget). The total goes negative and the rail above
  12 V when the mechanisms coast down (the battery model's accounting).
- **Lesson 28's dial at 60 rot/s is −197°**, not the −198° in the Lesson 28
  notes below: that was measured with `kFreeSpeed` 100. With 101.08 the
  formula gives −196.9° for the goal and about −197.7° for the speed needle
  at 60.47 rot/s. The lesson never quoted −198.
- Renumbered in round 4: Lessons 26, 27 and 29's batch 1 figures moved up
  one, and Lesson 28's two moved to 28.2 and 28.3. Lesson 28's callout link
  follows the aim-error plot to 27.2.
- **Lesson 30, the ungated low-battery dips** (Figure 30.3; LOOP, five
  runs, identical): 34 ticks (0.68 s) below 11.5 V to 11.26–11.27 V after
  enable, and 78 ticks (1.56 s) to 11.19 V on a shot. The rail jumps to
  12.78 V when the trigger is released, which the lesson doesn't discuss.
- **SimGUI Unplug switches** (Figure 30.2) are at the bottom of **Other
  Devices**, below every expanded Talon FX node, so scroll there (xdotool
  click 5). `simgui.json` can open a widget window at startup:
  `"NTProvider": {"/AdvantageKit/RealOutputs/Alerts": {"window": {"visible":
  true}}}`.
- **Lesson 32, Aim While Driving with tag 20 and 220** (Figure 32.3, LOOP,
  one run each): the override is on from 0.56 s to 4.22 s into the drive.
  With tag 20 the estimate's heading is −123.8° at release (truth −124.3°),
  after first swinging to about +14° (not looked into). `Aim/ErrorDegrees`
  falls from 27° to about 0 over 183 samples. With 220 the heading is 0.00°
  throughout and the key never exists.
- **Lesson 33, elevator room** (Figure 33.3, RIG through the real
  `SysIdRoutine`, `Fig33ElevatorRoom`):
  - Ramps to 6 V reach 1.884 / 3.787 / 7.597 m.
  - At 1 V/s the carriage is at 0.436 m by 3 V and 1.033 m by 4.5 V, and
    crosses 1.5 m at about 5.4 V. At 0.25 V/s it crosses 1.5 m before 3 V.
  - Steps reach 1.102 / 0.625 / 0.302 m.
  - Probe trap: the rig's clock leads the routine's own timer by about one
    tick, so the generator draws the commanded voltage at rate × (t − 0.02 s).
    Unshifted, the 6 V figure reads 0.5% lower.
- **Asides:** the debugger aside's stack-trace figure is D.1 for now; the
  user's planned screenshot (working ID D.1) will push it to D.2. The git
  aside's new fast-forward/diamond figure is G.2, so the rebase figure is G.3.
  No other lesson links into either aside.
- **Batch 3 (2026-11-19):**
  - **Lesson 20 hold sweep** (Figure 20.2, RIG, alpha-8): 23 goals from
    −20° to 180°, swept up and back down, each held 5 s with the mean of the
    last 0.5 s. Every reading lies on `kArmKG × cos θ` (0.25) within about
    0.002 V, mostly 0.001–0.002 V above it (not looked into). Up and down
    agree. The table's five points read +0.251 / +0.178 / −0.000 / −0.178 /
    −0.250, and the −20° stop reads +0.237. The arm settles 0.05–0.25°
    short of its goal.
  - **Lesson 26's no-turn trip is about 5 mm off the line, not 11**
    (Figure 26.3; `Fig26TwoStage` unchanged, `kScoringPose`'s heading set to
    0 with `--replace`, the simulated truth, four runs): 5.3–5.6 mm at most,
    early in the launch (0.16 m along). The turning trip bows 264–275 mm,
    widest about 1.93 m along. The lesson said "about 11 mm" from the
    2026-10-30 re-measure (10–12 mm, its probe not kept). The original
    design's log also showed 5.1 mm, so the lesson now says about 5 mm. Why
    that re-measure read double is unexplained.
  - **Lesson 31's trap, drawn** (Figure 31.2; `Fig31HomingHeight`, the
    lesson's own test with `SLEEP_MS` from the environment, a fresh JVM per
    run): with no sleep the height reading is a staircase of stale firmware
    readings. Five of six no-sleep runs never read the re-zero and end at
    −0.3415 m; one passed at 0.0061 m. With the 20 ms sleep the reading
    slides smoothly and snaps to +0.009 m on tick 181. The whole test takes
    4.1 s of wall clock with the sleep and 0.23 s without.
  - **Lesson 33's 0.05 V hold** (Figure 33.2, `Fig33HoldVoltage`, two
    runs): the speeds match the notes (13.45 / 4.67 / 1.80 / 0.56, 0.414
    from 9 s). The applied voltage drops from 3.59 V to about 1.5–1.6 V,
    ramps down, and first reads 0.05 V at 0.82 s. The lesson says "about
    0.8 s".
  - **Renumbered by batch 3:** Lesson 10: 10.2 → 10.3. Lesson 12: 12.1 →
    12.2 and 12.2 → 12.3. Lesson 17: 17.1–17.4 → 17.2–17.5. Lesson 25:
    25.1 → 25.2 and 25.2 → 25.3. Lesson 33: 33.2 → 33.3 and 33.3 → 33.4.
    Links from Lessons 11, 18, 25 and 26 follow them.
- **SimGUI's addressable LED strip** is under **Hardware → Addressable
  LEDs** ("LEDs[5]", 40 pixels). It opens as 10 columns × 4 rows, and Lesson
  23 tells the student to set Columns to 40.
- **The D-pad on SimGUI's keyboard:** the `Gamepad` D-pad is buttons 11–14
  (`DPAD_UP` 11, `DPAD_RIGHT` 14). Keyboard 0 has only 4 buttons and a POV,
  so it can't press the D-pad. b2g6 edited `simgui-ds.json`'s
  `keyboardJoysticks[0]` to `buttonCount` 15, with `buttonKeys`
  `[571,569,548,567]` plus `551..561` (the keys F..P). Then M is D-pad up, P
  is D-pad right and F is Back. **SimGUI can do the same from its own
  window** (checked 2026-11-19): **DS → Keyboard 0 Settings → Buttons**, `+`
  to raise Count, then click a button's **(None)** box and press a key.
  SimGUI's keyboard Button N is `Gamepad` button N (`Gamepad$Button` in the
  alpha-8 jar: Back 4, D-pad up/down/left/right 11–14). **Since 2026-11-20
  Lesson 6 maps every control the course uses, in one visit** (user
  decisions: bottom-row keys in number order, all at once in Lesson 6):
  Back **B** (4), Start **N** (6), left bumper **M** (9), right bumper
  **comma** (10), D-pad **I/K/J/L** (11–14), and under **Axes** (Count 6) the
  left trigger **period** (axis 4) and right trigger **slash** (axis 5), as
  Increase keys. SimGUI shows them as Comma, Period, Slash. Lesson 2's Try It
  #1 maps just the right bumper early; later lessons name the key at the
  first press of each control. Checked under Xvfb with a logger of the
  robot's own readings: the buttons read true while held, and a trigger key
  ramps its axis past 0.5 in 0.10–0.14 s and back under it 0.12–0.14 s after
  release (Key Rate and Decay Rate are 0.05 per GUI frame and Xvfb drew about
  150 frames a second, so a 60 Hz screen is probably slower; not measured).
  **The robot reads nothing from the keyboard while Robot State shows
  Disconnected**, even though SimGUI's own Joystick[0] squares light; picking
  **Teleoperated** fixes it. Lessons 20, 22 and 23 had written face buttons
  with Xbox letters, "(X)", and the keyboard's X key is the right face button
  (button 1); they now give both.
- SimGUI tips (b2g6):
  - Seed `simgui-window.json` (`userScaling` "200"), `simgui.json` and
    `simgui-ds.json` before the first run.
  - ImGui misses a click unless the mouse moves, pauses, moves a little, then
    presses.
  - Open menus by hovering along the row.
  - A Mechanism window opens small; drag its title, then its corner, to
    enlarge it.
- SimGUI tips (b2g3): keyboard 0 drives with W/S (left Y), A/D (left X) and
  E/R (right X). The axes ramp at about 1.2/s and decay slowly, so tap for
  0.3–1 s; longer holds run the robot off the field.
- SimGUI tips (b2g4):
  - Keyboard 0 shows only Axis[0..2], and W holds Axis[1] at −1.0.
  - Drag a keyboard onto the Joystick[N] header, and wiggle the mouse for
    about 2 s before releasing (the drop lags the cursor).
- Lesson 25's concepts line said `Command.parallel` was "from Lesson 24";
  Lesson 9 introduced it.
- **Usage:** the window reset at 03:40 UTC on 2026-11-19. Two Sonnet agents
  used about 230k and 260k tokens for four and five figures.

**Alliance flipping, checked 2026-11-21 (Lesson 33 state, LOOP probe
`scratchpad/flip/AllianceCheck.java`, not kept; each auto on Blue 1, Red 1
and Red 3).** B-Line's `FlippingUtil` is `kRotational` on 16.54 × 8.07 m by
default, and the 2026 field is rotational (32/32 tags land on a twin under
rotation, 20/32 under a mirror; WPILib's size 16.541 × 8.069, 1.3 mm worst).
B-Line decides in `Follower.initialize` (enable), `Autos.startPose` at
selection; both use `MatchState.getAlliance()` with unknown as blue.
- **The path autos flip exactly.** Red ends are the blue ends rotated:
  Two Corners (5.976, 6.016, 178.8°) → (10.563, 2.055, −1.2°), Pick Up
  (6.000, 0.952, −90°) → (10.540, 7.119, 90°), Aim While Driving
  (8.010, 7.025, −1.1°) → (8.526, 1.044, 178.8°); Red 3 the same as Red 1;
  estimate and truth agree to the millimetre at every end.
- **Drive To Pose ignores the alliance:** it drives to the blue-side
  `kScoringPose` (5.007, 4.002, 90°) on every station. The aim tag (20)
  and Lesson 25's aim point (8, 4) aren't flipped either, and the sim's
  game pieces are blue-side only, so Pick Up on red catches nothing.
- **Teleop stick-forward is always field +X** (dx +1.87 m in 1 s at half
  stick on every station). `driveFieldRelative` converts with
  `getHeadingDegrees()`, the raw gyro yaw. From Lesson 16 the sim gyro
  reports the chassis's true (field) heading, so in sim a red driver's
  controls are reversed; in Lessons 13–15 it counts from 0 at boot. A real
  Pigeon zeroes at boot, so on a real robot "forward" is the boot facing,
  which is already right for a red driver who boots the robot facing
  away: a plain red flip on the gyro frame would break a real robot.
  B-Line and Lesson 26 use the estimate (`localizer::getPose`), not the
  gyro, so the autos are unaffected.
- **Fixed the same day (user decision: option A, and flip the targets).**
  - **Lesson 17 §11 "Drive from either end":** `driveFieldRelative` takes a
    fourth `Supplier<Rotation2d> heading` (Drivetrain 17, 25, 26, 29, 30).
    `RobotTeleop` 17–28 passes `this::headingFromDriver`: the estimate's
    heading, minus 180° on red. That's deliberately not
    `FlippingUtil.flipFieldRotation`, because driver stations face each
    other on any field and a mirrored flip would give π − θ. Start
    (`resetHeading()`, keyboard N) sets the estimate's heading to 0° on
    blue or 180° on red and keeps its position. Lesson 27's aim drive gets
    the same fourth argument.
  - **`Autos.onRedAlliance()`** holds the `MatchState…orElse(BLUE) == RED`
    test, used by `startPose` (Autos 17, 24–27), teleop and the targets.
  - **Snapshot 16 carries a `RobotTeleop` copy**, unchanged from 15, to hold
    Lesson 17's markers.
  - **The targets flip with `FlippingUtil`:**
    - Lesson 25's `kAimTarget`, in `aimOmega`.
    - Lesson 26's `kScoringPose`, a local `target` in `driveToScoringPose`.
    - Lesson 27's aim tag: `omegaTowardTag` maps tag 20's position to its
      red twin. `tagPosition` still returns the tag's real place, so the
      typo-220 lesson still reads empty.
    - Lesson 22's `ArmIOSim` builds `piecesOnBothHalves()`, each constant
      plus its flipped twin, so `Sim/GamePieces` now lists six pieces.
  - **Measured** (AllianceCheck, Lesson 33 state, Blue 1 / Red 1 / Red 3):
    - Blue ends are unchanged to the millimetre: Two Corners (5.976, 6.015),
      Pick Up (6.000, 0.952), Aim While Driving (8.009, 7.022), Drive To Pose
      (5.007, 4.003, 90°).
    - Red Drive To Pose ends (11.547, 4.071, −90°).
    - Pick Up on red catches its piece.
    - Teleop half stick for 1 s moves −1.87 m in X on red and +1.87 m on
      blue. The one exception, 1.62 m after Drive To Pose on Red 3, isn't
      explained.
    - Teleop aiming points at tag 20 on blue and at its twin on red.
    - Start sets 0° or 180°.
  - **Left alone, on purpose:** `turnToHeading` (the face buttons) still
    steers by the gyro in field degrees, so after a Start press on a real
    robot those buttons and the estimate can disagree. User decision
    2026-11-22: it's Lesson 17's Try It #8 ("Decide what 'face 90°'
    means"), since field angles and driver angles suit different buttons;
    the snapshots keep the gyro version.

## Rewriting lessons in a teacher's voice

The lessons started in a slightly "AI voice" — clinical, evenly-weighted, with
lots of "X is Y — Z" glossary definitions. There's an in-progress pass to
rewrite them so they read more like a teacher talking to a student.
**[Lesson 0](docs/lessons/v3/00-orientation.md) is the calibration reference —
read it before rewriting any other lesson to lock in the target level.**
Every other numbered lesson and the two asides are still in the original
voice as of this note.

Do lessons **one at a time** when the user explicitly asks. Do not bulk-rewrite
and do not preemptively touch a lesson the user hasn't picked. The user
reviews each pass and steers the intensity.

### What to preserve exactly

- Every technical claim: code snippets, WPILib method names, numbers,
  constant values, CAN ID conventions.
- The structural template: `Goal` / `New concepts` / numbered walkthrough
  sections / `Try it` / `What you learned` / `Next:` link (or `Ready to
  start?` for asides).
- Section headers.
- The imperative voice in *instructions* — "Open `Robot.java`", "Run
  `./gradlew build`". Teachers give clear directions. Don't soften commands
  into suggestions.
- Length follows clarity, not a quota. A section may grow substantially when
  it is genuinely unpacking a new concept — placement reasoning, a short
  worked example, a wrong-model-vs-right-model contrast all earn their space.
  What to cut is fluff: cheerleading, repeated teacher beats, and prose that
  restates what the code already says.

### The moves that make it work

These are the specific things the Lesson 0 rewrite does. Reach for them —
but don't force every one into every lesson.

1. **Anticipate student anxiety.** "That's totally normal." "You don't need
   to memorize anything yet." "If half of this still feels fuzzy, that's
   fine — it'll click in Lesson N."
2. **Name what matters.** "If you take one thing from this lesson, take
   that picture." "That last idea is worth stopping to internalize." Every
   lesson has priorities; make them visible.
3. **Pair the right mental model with the wrong one the student is
   bringing in.** For the biggest conceptual shifts, don't just state the
   correct picture — call out the wrong one too. Example from Lesson 0:
   "You're not writing a program that runs top-to-bottom. You're filling in
   blanks that the framework will visit on its own schedule."
4. **Point to rhythms the student will notice.** "That's the pattern for
   basically every file you'll open in this course." Connect the current
   lesson to the shape of what's coming.
5. **Swap abstract examples for vivid concrete ones.** "If two vendors both
   shipped a `Timer` class…" beats "if two libraries had a class with the
   same name…".
6. **Small honest asides.** "Well, not move, but boot." "Grab a drink."
   Only observations that are actually true; never forced humor.
7. **State concrete rules-of-thumb boldly.** "**The package at the top of
   a file has to match its folder path.**" Students remember bolded rules.
8. **Softer transitions.** "Alright —", "Which brings us to…", "Peek at
   any…". Beats "In this section we will…" or "Every .java file…".
9. **State a pedagogical belief plainly when it's earned.** From Lesson 0's
   Try it: "Most of the actual learning happens when you have to think,
   not when you're copying code out of the walkthrough."
10. **Dissolve glossary bullet lists into prose** when the bullets are just
    definitions strung together. Bullets belong on parallel action steps or
    reference material, not on teaching-by-defining.
11. **Rewrite `What you learned` as a warm sign-off**, not a clinical
    bullet recap. Acknowledge pace ("If X still feels fuzzy…"), name what
    mattered most, close with a beat ("That's plenty for one sitting.").

### What to avoid

- **No "I".** Stay in "you" and "we". A first-person narrator changes the
  voice more than the improvement is worth.
- **No forced humor and no cheerleading.** "You've got this!" is worse
  than saying nothing. If a joke isn't actually funny, cut it.
- **No apologizing** for the pace or content ("Sorry this is dry, but…").
  Just teach it.
- **No repetitive teacher-tics.** Don't reach for the same move ("worth
  naming X", "worth pausing on Y") more than a couple of times per lesson.
- **Don't over-caveat.** "You might want to consider…" is bad; "Do this"
  is good. Warmth doesn't mean hedging.
- **Don't invent new metaphors** where the original already has a good one
  — the goal is to warm up the delivery, not to redesign the pedagogy.

### Calibration

The rhythm in the current [Lesson 0](docs/lessons/v3/00-orientation.md) is
roughly one moment of teacher voice every 10–15 lines — noticeable, not
overwhelming. If you count more than one warm beat per short paragraph,
dial back. If a whole section reads as pure imperative, dial up.

## The plan for upcoming lessons

The working plans live in `docs/`, beside `lessons/` — per-lesson outlines, open
decisions that are still the user's call, discovered repo conventions, and a
verified API appendix for the third-party libraries involved. **Read the relevant
one before drafting any lesson in its range**, and update its status table and
housekeeping checklist as lessons land. They are contributor documents: they live
beside `docs/lessons/`, never inside it, and nothing in them should be pasted into
a lesson as-is. (The two classic plan docs, `lesson-plan-16-22.md` and
`lesson-plan-23-34.md`, moved to `2026/` with that track.)

- [docs/lesson-plan-opmode-restructure.md](docs/lesson-plan-opmode-restructure.md) —
  not a numbered-lesson plan like the two above. A separate, optional
  restructure of the whole course onto `code/OpModeV3Robot` (WPILib's 2027
  alpha "OpModeRobot" template, on SystemCore instead of the roboRIO), using
  the OpMode framework and coroutine-style Commands V3. `code/OpModeV3Robot`
  now ships the `CommandsV3` vendordep (swapped from V2). Planning stage for
  the lessons themselves — none have been written yet — and one blocking
  unknown remains: AdvantageKit's 2027 alpha confirms it does not support
  `OpModeRobot` yet, which gates Lesson 3 of the new track onward. (That was
  true when written. AdvantageKit `v27.0.0-alpha-7`, tagged 2026-10-23,
  added `LoggedOpModeRobot`, and v3 Lesson 13 uses it from 2026-10-28; see
  the v3 Lesson 13 notes above.) Read this before touching
  `code/OpModeV3Robot`.
- [docs/lesson-plan-v3-0-3.md](docs/lesson-plan-v3-0-3.md) — continues the
  doc above with a detailed plan for that track's first four lessons
  (Orientation, first motor, joystick control, telemetry). Lessons 0–2 are
  ready to write; Lesson 3 is blocked on the AdvantageKit gap above and the
  doc explains why a workaround wasn't taken instead of waiting. When these
  lessons are actually written, their prose goes under `docs/lessons/v3/`,
  a sibling of `docs/lessons/`'s numbered files, not mixed into them.
- [docs/lesson-plan-v3-reference.md](docs/lesson-plan-v3-reference.md) — the
  plan for the **Concepts Study Guide** (`docs/study-guide/`, user request
  2026-11-22): topic pages summarising the course's Java, FRC and tools ideas,
  in group folders, with code examples copied from the snapshots, pop-up
  quizzes that remember scores in the browser, claim markers, and source tags
  checked against the code. Pages teach the final form without assuming every
  lesson is done. **Published on 2026-11-23** with the whole Java group (six
  pages) and *Commands and triggers*; the other FRC groups and Tools are empty
  group pages saying they're being written. What to know before touching it:
  - **`StudyGuide::PUBLISHED` in `docs/_plugins/study_guide.rb` is `true`.**
    Setting it to `false` takes the whole section off the site (pages only
    show with `STUDY_GUIDE_PREVIEW=1`). The quiz tests' first check fails if a
    normal build lacks the guide or contains a fixture page.
  - **The sidebar** is `GUIDE`/`GUIDE_GROUPS` in `lesson_nav.rb` (three levels,
    `grand_parent`); pages are `<group>/NN-slug.md`.
  - **Quizzes** are `<details class="quiz">` blocks (markup in the plan's
    section 5) that `docs/assets/js/quiz.js` turns into pop-ups. Browser
    tests: `NODE_PATH=$(npm root -g) ./tools/site-tests/run-quiz-tests.sh`
    (33 checks on fixture pages in `tools/site-tests/fixtures/`).
  - **`tools/check-study-guide.py`** checks every quiz's shape and every java
    example's `<!-- source: lesson-N path -->` tag against that lesson's code
    (or `<!-- source: wrong -->`); `check_claims.py` scans the guide's
    markers. The pre-commit hook runs both.
- [docs/lesson-plan-alpha7-upgrade.md](docs/lesson-plan-alpha7-upgrade.md) —
  the impact assessment and phased plan for upgrading the v3 track (only —
  the classic track targets stable 2026 and is unaffected) to WPILib 2027
  alpha-7, a large breaking-change release. **Lessons 0–33 are migrated (or,
  for 22 and 25, written) and verified on alpha-7**: Phoenix 6 cleared the marketplace (Track A, 1–14,
  2026-09-18), and on 2026-09-24 the v3 track switched vision from
  PhotonVision to **LimelightLib 2**, which cleared Track B's vendor gate.
  LimelightLib and BLine (Lesson 17) aren't in WPILib's marketplace, and
  their own URLs move, so `verify-lessons-v3.sh` pins both **by commit** —
  the sanctioned exceptions to "pin to the marketplace"; the reasons are in
  that doc. The marketplace's `2027_alpha7_metadata.json` names more vendors
  (maple-sim, PhotonVision, PathPlanner…) than the `2027_alpha7` folder has
  files for — only a JSON in the folder means a release exists. Lesson 15's simulated camera publishes real results frames to
  the NetworkTables topic a real Limelight uses, so the unmodified library
  runs in sim. Lesson 34 (object detection) stayed on PhotonVision (user
  decision, 2026-10-17) and was migrated on 2026-12-09 with a PhotonLib dev
  build (see the Lesson 34 block). A
  PhotonVision flavor of Lesson 15 may come back as an option once PhotonLib
  ships for alpha-7; the last PhotonVision version is at commit `94fe7b9`.
  Alpha-7
  also removed `AprilTagFieldLayout` — the field is
  `org.wpilib.fields.Field.loadField(Fields.DEFAULT_FIELD)` now. A Routine
  checks vendors every 6 hours and updates that doc's vendor-tracking table
  (silently, unless something actually changed).

## The lessons are also a website

`docs/` is built into https://frc5010.github.io/BasicRobotLessons/ by
[.github/workflows/pages.yml](.github/workflows/pages.yml) on every push to
`main` that touches `docs/`. It's Jekyll 4 with the **Just the Docs** theme
(sidebar and search), with versions pinned in `docs/Gemfile.lock`. The repo's
Settings → Pages → Source has to be **"GitHub Actions"**: the custom plugin
below can't run in Pages' own branch builds. Every `.md` file becomes a page
as it is, with no front matter. [docs/_config.yml](docs/_config.yml) keeps the
plan docs and the slide decks off the site, and
[docs/index.md](docs/index.md) is the home page. **The site has one track, the
OpMode course.** The parked classic track lives in `2026/`, outside `docs/`, so
it isn't built; the home page links to it with one line and a full GitHub URL. Material for MkDocs was
passed over because it went into maintenance mode in November 2025.

**[docs/_plugins/lesson_nav.rb](docs/_plugins/lesson_nav.rb) decides the
sidebar**, not front matter. `index.md` is Home, the track's `README.md`
(`lessons/v3/README.md`, "OpMode track") is its one item, and every other page in
that folder goes under it. A lesson's label
is `N · ` plus its `#` heading up to the colon ("18 · Scoring elevator"),
ordered by the number in its file name; the theme alone would sort labels as
text (1, 10, 2). The setup aside is "Setup", above Lesson 0; the other asides
follow Lesson 34. What that means when editing:

- A new lesson needs nothing extra: `NN-slug.md` with a `# Lesson N — …`
  heading lands in the right place. A new track folder needs an entry in the
  plugin's `TRACKS`.
- Keep the `·`. "18. Scoring elevator" looks fine in the sidebar, but the
  theme's SEO tag runs the title through Markdown for the browser tab, where
  it's a numbered list and the 18 disappears (seen in the built page).
- Search indexes each page's `#` and `##` sections.
- The debugger and git-branching asides live in `docs/lessons/v3/`, so they sit
  under the OpMode track after Lesson 34, like any other aside.

**[docs/how-lessons-are-checked.md](docs/how-lessons-are-checked.md) tells
readers how the lessons are checked against AI hallucination** (user request,
2026-11-22): the compile check, the lesson-code and marker checkers, the
claims registry and its pre-commit check, measuring numbers in simulation,
figure generators, reading library source, what those caught, and what isn't
checked. It's the one top-level page besides `index.md`: it has front matter
(`title`, `nav_order: 3`) for the sidebar, and a `defaults` entry in
`_config.yml` gives it the theme's layout (without one it renders unstyled,
with mojibake, as seen in a local build). **It quotes counts** (621 claims,
1,037 markers, 404 checked blocks, 58 figure scripts, as of 2026-11-22):
update them when they drift far, or reword them as approximate.

**The OpMode track's unconverted lessons are marked "under construction"**
by [docs/_plugins/lesson_status.rb](docs/_plugins/lesson_status.rb), on the
website only; the lesson files don't change.

- **Which lessons:** every v3 lesson above `V3_ALPHA7_THROUGH` in
  `tools/lib/v3-lessons.sh`. Raising the cut-off clears a lesson's mark with
  no other edit (checked by building with the cut-off at 23).
- **What each one gets:** a banner under its title, and a pill under its
  name in the sidebar. The pills are CSS rules on the link's `href`, emitted
  by `docs/_includes/head_custom.html`. The theme's script removes the
  `href` from the current page's own link, so that one link gets a rule
  from `page.lesson_status` instead.
- **The legend:** `docs/_includes/nav_footer_custom.html` puts a short one at
  the bottom of the sidebar on OpMode pages. The track's page gets a summary
  with counts, at `#lesson-status`.
- **States and wording** are in
  [docs/_data/lesson_status.yml](docs/_data/lesson_status.yml); colors are
  in `custom.scss`. A lesson is "not updated yet" unless it's listed under
  `waiting`: empty since Lesson 34 was migrated (2026-12-09).
  Edit `waiting` when a blocker appears or
  clears. Converted lessons ignore it.
- The Pages workflow also rebuilds on changes to `tools/lib/v3-lessons.sh`,
  so a cut-off change alone refreshes the marks.

Rules that keep it working:

- **Link to anything outside `docs/` with a full GitHub URL**
  (`https://github.com/FRC5010/BasicRobotLessons/blob/main/...`), never
  `../../`. A relative link out of `docs/` works on GitHub but 404s on the
  site. Links between lessons stay relative, ending in `.md`;
  `jekyll-relative-links` points them at the pages.
- Liquid is off for `lessons/` and `index.md` (`render_with_liquid: false`
  in the config's `defaults`), so a lesson can show `{{ … }}` or `{% … %}` in
  a code block. Don't switch it off site-wide: the theme's search index and
  stylesheets are Liquid templates.
- [docs/_sass/custom/custom.scss](docs/_sass/custom/custom.scss) holds the
  status marks' styles, the dark-mode button's, and two changes to the
  theme's look. The site title shrinks to fit two lines
  (otherwise it wraps onto three and runs into the sidebar). Code blocks get
  line spacing that matches the code: the theme draws code at 12px but spaces
  its lines for 16px text, 25.6px apart; they're 16.1px apart now, with the
  font size unchanged.
- **Every color in `custom.scss` must work in both schemes.** The file is
  compiled into the light and the dark stylesheet, so branch on
  `$color-scheme` (as `status-tint` and the summary do) rather than writing a
  pale hex that the dark scheme's light text can't be read on.

**Dark mode layers the theme's dark stylesheet over its light one**
([docs/_includes/head_custom.html](docs/_includes/head_custom.html)). The
button is in `header_custom.html`, and the comments in both files explain
how they work.

- **How it chooses:** `<link id="dark-scheme" media="screen and
  (prefers-color-scheme: dark)">` follows the system with no script, and works
  with scripts off. The button sets `media` to `screen` or `not all`. It saves
  the choice in `localStorage` under `BasicRobotLessons.theme`, because every
  `frc5010.github.io` site shares that storage. Picking what the system says
  again clears the saved choice.
- **Printing is always light**, because of `screen`. Without it, a dark-mode
  print came out as `rgb(230, 225, 232)` text on white paper.
- **Don't use the theme's `jtd.setTheme`**. It swaps the light stylesheet out,
  which leaves the page unstyled until the new one downloads (black-on-white
  raw HTML for the whole wait, measured). Its own startup `scrollIntoView`
  then runs on that unstyled layout, so every dark page opened scrolled about
  a screen down (measured `scrollY` 139), with the sidebar not showing the
  current lesson.
- **Layering is safe only while every light rule has a dark twin**,
  `!important` included. The theme builds both from the same Sass, and it
  checked out: 2,894 light declarations, none without a twin. Re-check this
  if a light-only rule is ever added.
- **On a light system the dark sheet still downloads**, at low priority and
  then cached: 144 KB before compression. If dark is picked before it
  arrives, the page waits hidden on `#27262b`. If the download fails, it shows
  at once, and if the download hangs, it shows after 3 s.
- **On a phone**, the button sits with the search box, below the lesson list
  in the opened menu, because that's where the theme puts its whole top bar.

Checked with Playwright, Chromium only (no Firefox or WebKit in the
container), with a slow, failing or hanging dark sheet. 28 checks pass:

- Following the system, both ways and live, and a saved choice beating it.
- Opening at the top with the sidebar on the lesson, and anchors landing.
- Scripts off, storage blocked, junk in storage, and printing.
- No sideways scroll at 390 px.

Breaking the hide or bringing back the swap fails them.

Preview it from `docs/` with Ruby 3.3: `bundle install`, then
`LANG=C.UTF-8 LC_ALL=C.UTF-8 bundle exec jekyll serve` and open
http://localhost:4000/BasicRobotLessons/. Without a UTF-8 locale the
stylesheet fails with "Invalid US-ASCII character". The build prints dozens of
Sass deprecation warnings (`darken()`, `map-get`); they come from the theme
and don't affect the output. One known theme bug: clicking away from an open
search box logs `TypeError: Cannot read properties of null (reading 'id')`
from `just-the-docs.js` (it reads `evt.relatedTarget.id` without checking),
and the box still closes.

Checked when it landed, on a local build:

- All 76 pages are in the sidebar and in the search index.
- All 7,410 internal links and anchors resolve.
- All 1,001 fenced code blocks come out as highlighted code.
- Nothing scrolls sideways on a 390 px-wide phone.

Re-checked 2026-11-12, after the classic track left the site: 40 pages (Home,
the OpMode track's README, its 35 lessons and three asides), none of them
classic, and all 2,385 internal links and anchors in `_site` resolve (a script
over the built HTML, not kept in the repo).

## When adding or editing a lesson

- Update the lessons table in [docs/lessons/v3/README.md](docs/lessons/v3/README.md)
  if the number, title, or "You'll build" summary changes.
- Fix the `Next:` link on the previous lesson and the intro back-reference on the next lesson.
- If you rename a symbol, `grep` the whole [docs/lessons/v3/](docs/lessons/v3/) tree for the old name — later lessons often reuse it verbatim.
- Prefer editing an existing lesson over inserting a new one; inserting shifts every downstream lesson number and every cross-link.
- Don't edit the parked classic track in `2026/` unless the user asks.

## MCP: FRC docs lookup

[.mcp.json](.mcp.json) wires in the `frc-docs` MCP server (`first-agentic-csa` via `uvx`). When a lesson touches a WPILib or Phoenix 6 API you're not sure is current, use the `mcp__frc-docs__*` tools (search / list sections / fetch page) rather than guessing — the README explicitly warns that vendordep method names drift.
