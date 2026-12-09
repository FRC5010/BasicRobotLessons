# shellcheck shell=bash
#
# v3-lessons.sh — the rules for rolling the v3 (OpMode) track's lesson
# snapshots onto a project, shared by tools/verify-lessons-v3.sh and
# tools/update-lesson-v3.sh so the two can never disagree about what "the
# state after Lesson N" means. Source it; it defines data and functions only
# and never runs anything on its own.
#
# A snapshot, code/v3/lesson-N/, mirrors the first/robot package tree
# (root classes at the top, then opmode/, subsystems/),
# code/v3/lesson-N/tests/** maps to src/test/java/first/robot/, and
# code/v3/lesson-N/deploy/** maps to src/main/deploy/ (files the robot reads
# at runtime, like path files — not code). Applying
# snapshots 0..N in order, last writer wins, then replaying the deletions
# below, gives the state after Lesson N.

# The highest lesson whose code has been migrated to the WPILib 2027 alpha
# (written for alpha-7; builds and runs on alpha-8, which keeps alpha-7's
# vendordep year, 2027_alpha7).
# Snapshots above it still target alpha-6 and don't compile on the current
# base; raise this as Phase 1b migrates them (docs/lesson-plan-alpha7-upgrade.md).
V3_ALPHA7_THROUGH=34

# --- vendordeps -------------------------------------------------------------
# Pinned to WPILib's vendordep marketplace's 2027_alpha7 bucket, one
# immutable file per version — never a vendor's own "latest" link.
# LimelightLib 2 (vision, from Lesson 15) is not in the marketplace, and its
# own URL is a moving link — the same LimelightLib-alpha7.json was
# overwritten five times between beta5 and beta9 — so it pins to one commit
# of Limelight's repo instead, which can't drift. Its Maven repo keeps every
# version, so an old pin stays buildable. BLine (path following, from Lesson
# 17) is the same story: not in the marketplace, and its own URL follows a
# branch. It pins to the commit its v2027.0.0-beta.1 tag names; the JSON
# there points at that tag's jar on JitPack, which doesn't change either.
V3_MARKETPLACE="https://raw.githubusercontent.com/wpilibsuite/vendor-json-repo/main/2027_alpha7"
V3_LIMELIGHT_PIN="https://raw.githubusercontent.com/LimelightVision/limelightlib-public/717a921719f5dbaf4ce940819e2d84bdab8738b9"
V3_BLINE_PIN="https://raw.githubusercontent.com/edanliahovetsky/BLine-Lib/d9967810725ff861767ccde5c5d84981b9defc94"
# PhotonLib (object detection, Lesson 34) has no release for this alpha. Its
# dev builds do, and PhotonVision serves one JSON for them that it overwrites
# on every build, so this always gets the newest dev build. That breaks the
# rule above on purpose (user decision, 2026-12-09): if a dev build breaks
# Lesson 34, this is the line to look at. Every dev build's jars stay in
# PhotonVision's snapshots repo, so writing a JSON for an older one would pin it.
V3_PHOTONLIB_DEV="https://maven.photonvision.org/snapshots/org/photonvision/photonlib-json/1.0/photonlib-json-1.0.json"
# Alpha-8 moved CameraServer and AprilTag out of GradleRIO into vendordeps of
# WPILib's own, which PhotonLib requires. These are the copies at the tag.
V3_WPILIB_TAG="https://raw.githubusercontent.com/wpilibsuite/allwpilib/v2027.0.0-alpha-8"
# "<lesson it is first needed>|<url>". CommandsV3 is NOT listed — it ships
# already installed in code/OpModeV3Robot/vendordeps/, and so in every
# project made from that template.
V3_VENDORDEPS=(
  "1|$V3_MARKETPLACE/Phoenix6-26.70.0-alpha-2.json"
  "13|$V3_MARKETPLACE/AdvantageKit-27.0.0-alpha-7.json"  # first with LoggedOpModeRobot
  "15|$V3_LIMELIGHT_PIN/LimelightLib-alpha7.json"   # 2.0.0-beta9-alpha7
  "17|$V3_BLINE_PIN/BLine-Lib-2027.json"            # 2027.0.0-beta.1
  "34|$V3_PHOTONLIB_DEV"                            # newest dev build: NOT pinned
  "34|$V3_WPILIB_TAG/cameraserver/CameraServer.json"  # PhotonLib requires these two
  "34|$V3_WPILIB_TAG/apriltag/AprilTag.json"
)

# --- build.gradle -----------------------------------------------------------
# Lesson 13 installs AdvantageKit and has the student edit build.gradle:
# tools/lib/patch_build_gradle.py makes the same edits and says why. They're
# made once, from Lesson 13 on, and a rollback leaves them in place, like a
# vendordep: they only read vendordeps/AdvantageKit.json, which a rollback
# leaves installed too.
V3_AKIT_FROM=13

# --- deletions --------------------------------------------------------------
# Snapshots can only add or replace files, so the removals the lessons
# instruct are listed here: "<lesson that deletes it>|<path under first/robot>".
# When the lesson has the student RENAME the file rather than delete it, a
# third field names what it became; tools/check-lesson-markers-v3.py then
# checks the old file's markers against the renamed one.
V3_DELETIONS=(
  "7|subsystems/DriveModule.java|subsystems/SwerveModule.java"
  "9|opmode/MyTeleop.java|opmode/RobotTeleop.java"
  "9|opmode/MyAuto.java|opmode/RobotAuto.java"
  "15|subsystems/VisionPoseProvider.java"  # replaced by LimelightPoseProvider
  "25|opmode/RobotAutoTwoCorners.java"  # path autos are PathAuto + addOpMode
  "25|opmode/RobotAutoFarSide.java"
)

# v3_python
# Prints a command that runs a working Python 3: $PYTHON if it's set (the
# lesson-update app sets it to its own interpreter), else the first of
# python3, python and py that actually runs. On Windows, python3 and python
# can be Microsoft Store placeholders that only print an install hint, while
# py (the launcher the python.org installer adds) works.
v3_python() {
  local c
  for c in "${PYTHON:-}" python3 python py; do
    [ -n "$c" ] || continue
    if "$c" -c 'import sys; sys.exit(0 if sys.version_info >= (3, 8) else 1)' >/dev/null 2>&1; then
      echo "$c"
      return 0
    fi
  done
  echo "  no working Python 3 found (tried \$PYTHON, python3, python, py) — see docs/lessons/v3/aside-setup.md" >&2
  return 1
}

# v3_patch_build_gradle REPO THROUGH PROJECT_DIR
# Makes Lesson 13's build.gradle edits when THROUGH has reached it; prints
# each change it made.
v3_patch_build_gradle() {
  local repo="$1" through="$2" project="$3" py
  [ "$through" -ge "$V3_AKIT_FROM" ] || return 0
  py="$(v3_python)" || return 1
  "$py" "$repo/tools/lib/patch_build_gradle.py" "$project/build.gradle"
}

# v3_fetch_vendordep URL DEST_DIR
# Downloads one vendordep JSON into DEST_DIR, saved under the "fileName" its
# own contents declare (not the URL's basename). Retries network failures;
# returns non-zero after four failed attempts.
v3_fetch_vendordep() {
  local url="$1" dest="$2" tmp attempt name py
  py="$(v3_python)" || return 1
  tmp="$(mktemp)"
  for attempt in 1 2 3 4; do
    if curl -fsSL --max-time 60 -o "$tmp" "$url"; then
      name="$("$py" -c 'import json,sys; print(json.load(open(sys.argv[1]))["fileName"])' "$tmp")"
      mkdir -p "$dest"
      mv "$tmp" "$dest/$name"
      echo "  ok  $name"
      return 0
    fi
    echo "  retry $attempt  $url" >&2
    sleep $((attempt * 2))
  done
  rm -f "$tmp"
  echo "  FAILED after 4 attempts (network, not your code): $url" >&2
  return 1
}

# v3_fetch_vendordeps THROUGH DEST_DIR
# Fetches every pinned vendordep that lessons 0..THROUGH need.
v3_fetch_vendordeps() {
  local through="$1" dest="$2" entry
  for entry in "${V3_VENDORDEPS[@]}"; do
    if [ "$through" -ge "${entry%%|*}" ]; then
      v3_fetch_vendordep "${entry#*|}" "$dest" || return 1
    fi
  done
}

# v3_apply_snapshots REPO THROUGH PROJECT_DIR
# Copies code/v3/lesson-0 .. lesson-THROUGH onto PROJECT_DIR in order.
# v3_snapshot_files, below, lists the same paths — change the two together.
v3_apply_snapshots() {
  local repo="$1" through="$2" project="$3" n d f
  local java_dir="$project/src/main/java/first/robot"
  for n in $(seq 0 "$through" 2>/dev/null || true); do
    d="$repo/code/v3/lesson-$n"
    [ -d "$d" ] || continue
    # ./tests/* and ./deploy/* are excluded here — they map elsewhere, below.
    while IFS= read -r -d '' f; do
      mkdir -p "$java_dir/$(dirname "$f")"
      cp "$d/$f" "$java_dir/$f"
    done < <(cd "$d" && find . -name '*.java' -not -path './tests/*' -not -path './deploy/*' -print0)
    if [ -d "$d/tests" ]; then
      mkdir -p "$project/src/test/java/first/robot"
      cp -r "$d/tests/." "$project/src/test/java/first/robot/"
    fi
    if [ -d "$d/deploy" ]; then
      mkdir -p "$project/src/main/deploy"
      cp -r "$d/deploy/." "$project/src/main/deploy/"
    fi
    echo "  applied lesson-$n"
  done
}

# v3_snapshot_files DIR
# Lists what one snapshot writes into a project, one path per line, relative
# to the project — the same mapping v3_apply_snapshots uses.
v3_snapshot_files() {
  local d="$1"
  [ -d "$d" ] || return 0
  (cd "$d" && find . -name '*.java' -not -path './tests/*' -not -path './deploy/*' | sed 's|^\./|src/main/java/first/robot/|')
  if [ -d "$d/tests" ]; then
    (cd "$d/tests" && find . -type f | sed 's|^\./|src/test/java/first/robot/|')
  fi
  if [ -d "$d/deploy" ]; then
    (cd "$d/deploy" && find . -type f | sed 's|^\./|src/main/deploy/|')
  fi
  return 0
}

# v3_later_files REPO THROUGH
# Prints "<lesson> <path>" for every file that only lessons after THROUGH
# add: in some later snapshot, but not in the state after lesson THROUGH.
# <lesson> is the first lesson that adds it. Sorted by path. (awk, not an
# associative array, so it runs on macOS's bash 3.2.)
v3_later_files() {
  local repo="$1" through="$2" d n entry path
  {
    for entry in "${V3_DELETIONS[@]}"; do
      path="${entry#*|}"
      path="${path%%|*}"
      if [ "$through" -ge "${entry%%|*}" ]; then
        echo "- src/main/java/first/robot/$path"
      fi
    done
    for d in "$repo"/code/v3/lesson-*; do
      n="${d##*lesson-}"
      case "$n" in ''|*[!0-9]*) continue ;; esac
      v3_snapshot_files "$d" | sed "s|^|$n |"
    done
  } | awk -v t="$through" '
    $1 == "-"    { gone[$2] = 1; next }
    $1 + 0 <= t  { have[$2] = 1; next }
    !($2 in first) || $1 + 0 < first[$2] { first[$2] = $1 + 0 }
    END { for (p in first) if (!(p in have) || (p in gone)) print first[p], p }' | sort -k2
}

# v3_remove_later_files REPO THROUGH PROJECT_DIR
# Going back to an earlier lesson: deletes the files that only lessons after
# THROUGH add, so they can't be left behind referring to code that isn't
# there any more. Files that are in no snapshot are the student's own and are
# left alone, and so is Constants.java, which holds their robot. Prints one
# line per file.
v3_remove_later_files() {
  local repo="$1" through="$2" project="$3" n f show dir
  while read -r n f; do
    [ -e "$project/$f" ] || continue
    case "$f" in
      src/main/java/first/robot/*) show="${f#src/main/java/first/robot/}" ;;
      *) show="$f" ;;
    esac
    if [ "$f" = src/main/java/first/robot/Constants.java ]; then
      echo "  kept    $show  (Lesson $n has you create it, but yours holds your robot's values)"
      continue
    fi
    rm -f "$project/$f"
    echo "  removed $show  (from Lesson $n)"
    # Tidy up folders that only held lesson files (deploy/autos/paths, then
    # deploy/autos), stopping at the package root, the test root or deploy/
    # itself. rmdir refuses a folder that still has anything in it.
    dir="$(dirname "$project/$f")"
    while :; do
      case "$dir" in
        */first/robot|*/src/main/deploy) break ;;
      esac
      rmdir "$dir" 2>/dev/null || break
      dir="$(dirname "$dir")"
    done
  done < <(v3_later_files "$repo" "$through")
  return 0
}

# v3_apply_deletions THROUGH PROJECT_DIR
# Removes the files lessons 0..THROUGH tell the student to delete.
v3_apply_deletions() {
  local through="$1" project="$2" entry path
  local java_dir="$project/src/main/java/first/robot"
  for entry in "${V3_DELETIONS[@]}"; do
    path="${entry#*|}"
    path="${path%%|*}"
    if [ "$through" -ge "${entry%%|*}" ] && [ -e "$java_dir/$path" ]; then
      rm -f "$java_dir/$path"
      echo "  deleted $path"
    fi
  done
}
