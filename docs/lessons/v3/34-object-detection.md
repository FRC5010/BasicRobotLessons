# Lesson 34 — Going to get something you just saw

**Goal:** Let the robot find a game piece with a camera, work out where on the
field it is, drive there and pick it up, with no target chosen in advance.

**New Java concepts**
- **`Command.requiring(...).executing(...)`**: a command that works out what
  it will do when it starts, not when it's built. You name the mechanisms it
  needs up front, because the scheduler can't read them off commands that
  don't exist yet.

**New robot concepts**
- **Object detection**: a model that reports a class ID, a confidence and two
  angles for each thing it finds
- **From two angles to a place on the field**: a line of sight, followed down
  to the floor
- **A sighting's shelf life**, and choosing a target when there's more than one
- **One simulated world** that two simulated sensors share

---

## 1. A target you can't pick in advance

Everything the robot has driven to so far, you knew about before the match.
Lesson 26's scoring pose is typed into `Constants`, and Lesson 17's paths were
drawn while you sat at a laptop.

Game pieces don't work like that. They start in known places, and a few
seconds into a match they're wherever the robots have knocked them. An auto
that drives to where a piece was *supposed* to be spends its fifteen seconds
intaking carpet.

So the robot has to look, decide and drive, during the match, based on
something nobody knew when the code was written. Most of that already exists:
Lesson 15 put a camera behind an IO layer, Lesson 26 drives to any pose you
hand it, and Lesson 24's superstructure runs the intake on request. What's
missing is the part where a camera says *there's one over there* and the code
believes it enough to act.

---

## 2. Install PhotonLib

The tag cameras are Limelights. For finding game pieces you'll use a second
camera running **PhotonVision**, and its library, **PhotonLib**.

PhotonLib hasn't released a version for the WPILib alpha this course runs on.
PhotonVision does publish a **dev build** every time its code changes, and
those are built for this alpha. <!-- claim: photonlib.dev-builds-for-alpha -->
Same ritual as Lesson 15 (Ctrl+Shift+P → **WPILib: Manage Vendor Libraries** →
**Install new library (online)**), with this link:

```
https://maven.photonvision.org/snapshots/org/photonvision/photonlib-json/1.0/photonlib-json-1.0.json
```

> **This link is the opposite of Lesson 15's advice, on purpose.** PhotonVision
> rewrites that one file with every dev build, so it always gives you the
> newest. <!-- claim: photonlib.dev-build-moving-json --> That's the price of
> using a library before its release: if Lesson 34 stops building one day and
> nothing in your code changed, a new dev build is the first suspect. Once
> PhotonLib ships a release for this alpha, it'll be in WPILib's list like any
> other library, pinned to a version.

PhotonLib leans on two parts of WPILib that, on this alpha, come as vendor
libraries of their own: **CameraServer** and **AprilTag**. Install both the
same way, by URL:

```
https://raw.githubusercontent.com/wpilibsuite/allwpilib/v2027.0.0-alpha-8/cameraserver/CameraServer.json
```

```
https://raw.githubusercontent.com/wpilibsuite/allwpilib/v2027.0.0-alpha-8/apriltag/AprilTag.json
```

Leave one out and the build stops before it compiles anything, with *You need
to install the CameraServer vendordep from WPILib!* (or the AprilTag one).
<!-- claim: photonlib.requires-cameraserver-apriltag -->

Rebuild to confirm: `./gradlew build`.

---

## 3. What a detection is

A detection model isn't the tag pipeline from Lesson 15. A tag is a known
object at a known place, so seeing one tells you where *you* are. A detection
model doesn't know the field at all. It draws a box around something it was
trained to recognise and reports four things about it:

- **A class ID.** A number saying which of the things it was trained on this
  is.
- **A confidence.** How sure it is, from 0 to 1.
- **A yaw and a pitch.** How far right and how far up the box sits from the
  middle of the image, as angles.

That's all. No distance, no position. Turning that into something useful is
your job, and it's most of this lesson.

Start with the constants.

**Add to `VisionConstants` in `Constants.java`, below `kSimMaxRangeMeters`:**

```java
    // --- Object detection ---------------------------------------------------
    // The detection camera runs PhotonVision. Its name must match the one set
    // in PhotonVision's web UI.
    public static final String kObjectCameraName = "objects";
    /**
     * The detection camera, tilted down so it can see the floor in front of
     * the robot. Positive pitch here points the camera DOWN.
     */
    public static final Transform3d kRobotToObjectCamera = new Transform3d(
        new Translation3d(0.3, 0.0, 0.5),           // 30 cm forward, 50 cm up
        new Rotation3d(0, Math.toRadians(20), 0));  // 20° down

    // A detection model reports what it saw as a number. There is no standard
    // one: it's the index of a class in the model YOU trained, so on a real
    // robot this is whatever your model emits for a game piece.
    public static final int kGamePieceClassId = 0; // change to your model's
    /** Below this, the model is guessing and we'd rather not drive at it. */
    public static final double kMinConfidence = 0.5;
    /**
     * How long a sighting stays believable with no new frame. The camera sends
     * a frame every few ticks, so this bridges the gaps — but not much more.
     */
    public static final Time kSightingShelfLife = Seconds.of(0.25);

    /**
     * Sim only: how far the simulated detection camera can make out a piece.
     * Past this, a 15 cm ball is a few pixels across, and no real model finds it.
     */
    public static final Distance kSimObjectMaxRange = Meters.of(4.0);

    /** The game piece: a ball 15 cm across, so its middle sits 7.5 cm off the floor. */
    public static final Distance kGamePieceDiameter = Centimeters.of(15);
    public static final Distance kGamePieceHeight = kGamePieceDiameter.div(2);
```

> **There is no standard class ID.** No rulebook or library defines one. It's
> the position of "game piece" in the list of classes *your* model was trained
> on, so the only thing that matters is that this constant and your model
> agree. Get it wrong and nothing errors: the robot just never sees a piece.

Now the IO layer, which by now you can probably predict.

**Create `subsystems/ObjectDetectionIO.java`:**

```java
package first.robot.subsystems;

import org.littletonrobotics.junction.AutoLog;

public interface ObjectDetectionIO {
  @AutoLog
  public static class ObjectDetectionIOInputs {
    public boolean cameraConnected = false;
    /** True on a tick when a new camera frame arrived; most ticks, none does. */
    public boolean newFrame = false;
    /** Everything the model found in that frame, as it reported it. */
    public Detection[] detections = new Detection[0];
  }

  /**
   * One thing the camera saw, exactly as the camera saw it: which kind of
   * thing the model thinks it is, how sure it is, and two angles. Deliberately
   * not a place on the field — the camera has no idea where it is, and turning
   * these into a position is somebody else's job.
   */
  public static record Detection(
      int classId, double confidence, double yawDegrees, double pitchDegrees) {}

  public default void updateInputs(ObjectDetectionIOInputs inputs) {}
}
```

**The inputs hold every detection, as the camera reported it.** Not only game
pieces, not only confident ones, and not positions on the field. That's Lesson
13's rule, and here's where it pays off. A field position depends on the
robot's pose estimate, which isn't sensor data; record a position and you've
baked in whatever the estimate was at the time. Filter here, and a replay can
never ask "what if the confidence floor were lower?", because the low ones were
never recorded. Record the raw readings, and every decision made from them can
be replayed and changed.

**An IO layer records what the sensor said, not what you concluded from it.**

`newFrame` is there because the camera and the robot run on different clocks.
The camera sends a frame when it has one; the robot ticks 50 times a second.
Most ticks, nothing new has arrived, and "no new frame" isn't the same as "no
pieces", so the inputs say which it is.

---

## 4. The real camera

**Create `subsystems/ObjectDetectionIOPhotonVision.java`:**

```java
package first.robot.subsystems;

import java.util.List;

import org.photonvision.PhotonCamera;
import org.photonvision.targeting.PhotonPipelineResult;
import org.photonvision.targeting.PhotonTrackedTarget;

/** IO implementation for a real PhotonVision camera running a detection model. */
public class ObjectDetectionIOPhotonVision implements ObjectDetectionIO {
  protected final PhotonCamera m_camera;

  public ObjectDetectionIOPhotonVision(String cameraName) {
    m_camera = new PhotonCamera(cameraName);
  }

  @Override
  public void updateInputs(ObjectDetectionIOInputs inputs) {
    inputs.cameraConnected = m_camera.isConnected();

    // Every frame since the last tick, oldest first. Only the newest one
    // matters: the older ones show the same pieces from a moment ago.
    List<PhotonPipelineResult> results = m_camera.getAllUnreadResults();
    inputs.newFrame = !results.isEmpty();
    if (!inputs.newFrame) {
      inputs.detections = new Detection[0];
      return;
    }

    PhotonPipelineResult newest = results.get(results.size() - 1);
    List<PhotonTrackedTarget> targets = newest.getTargets();
    inputs.detections = new Detection[targets.size()];
    for (int i = 0; i < targets.size(); i++) {
      PhotonTrackedTarget target = targets.get(i);
      inputs.detections[i] = new Detection(
          target.getDetectedObjectClassID(), target.getDetectedObjectConfidence(),
          target.getYaw(), target.getPitch());
    }
  }
}
```

`getAllUnreadResults()` hands back every frame that arrived since you last
asked. Usually that's none or one. If the loop ever runs late it can be two,
and they show the same pieces a fraction of a second apart, so only the newest
counts. `protected final PhotonCamera m_camera` for the same reason as Lesson
15's camera: the simulated version is about to extend this class.

---

## 5. One simulated world

The simulated camera needs game pieces to look at, and the simulator already
has some. Since Lesson 22, `ArmIOSim` keeps a list of pieces lying on the
field, takes one out when the intake catches it and puts one back when it
spits one out.

The camera has to see *those* pieces. A camera with a list of its own would
keep seeing a piece after the intake had taken it, and miss every piece the
robot spat out somewhere new. In the real world there's one field, and both
sensors look at it. So the simulator needs one too: an object that holds the
truth about the world outside the robot, which both simulated sensors share.

**Create `subsystems/SimulatedField.java`:**

```java
package first.robot.subsystems;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.wpilib.math.geometry.Pose2d;
import org.wpilib.math.geometry.Translation2d;

import first.robot.Constants.ArmConstants;
import frc.robot.lib.BLine.field.FlippingUtil;

/**
 * The simulated world outside the robot: where the robot really is, and where
 * the game pieces really lie. Simulation only. The intake catches pieces from
 * it and the detection camera looks at it, so the two always agree about what
 * is on the field. Nothing in the robot's own code reads it: the robot learns
 * about a piece only through its sensors.
 */
public class SimulatedField {
  private final Supplier<Pose2d> m_robotPose;
  private final List<Translation2d> m_pieces = piecesOnBothHalves();

  /** 'robotPose' is the simulated chassis, the truth, not the estimate. */
  public SimulatedField(Supplier<Pose2d> robotPose) {
    m_robotPose = robotPose;
  }

  /**
   * The spots in Constants are drawn for the blue half of the field. The field
   * is the same from either end, so the red half has the same pieces, turned
   * round — the same flip B-Line makes for a path.
   */
  private static List<Translation2d> piecesOnBothHalves() {
    List<Translation2d> pieces = new ArrayList<>();
    for (Translation2d spot : ArmConstants.kSimGamePiecePositions) {
      pieces.add(spot);
      pieces.add(FlippingUtil.flipFieldPosition(spot));
    }
    return pieces;
  }

  /** Where the robot really is. */
  public Pose2d getRobotPose() {
    return m_robotPose.get();
  }

  /**
   * Every piece lying on the field right now. Not a copy: this is the one
   * list, so a piece the intake takes out is gone for the camera too.
   */
  public List<Translation2d> getPieces() {
    return m_pieces;
  }
}
```

`piecesOnBothHalves()` is the method from `ArmIOSim`, moved here unchanged.
`getPieces()` hands out the list itself rather than a copy, which you'd
normally avoid. Here it's the point: there's exactly one list of pieces in the
world, and anyone who changes it changes it for everyone.

**In `ArmIOSim.java`, delete `piecesOnBothHalves()`, and replace the
`m_piecesOnField` field and the constructor:**

```java
  // The game pieces lying on the field: the simulated world's list, shared
  // with the detection camera, so a piece caught here vanishes from its view
  // too. Nothing in the robot's own code reads it: the only way the robot
  // learns about a piece is the beam break, and only once a piece is really
  // inside the intake.
  private final List<Translation2d> m_piecesOnField;
  private boolean m_holdingPiece = false;
  private double m_rollerOutput = 0.0;

  /** Where the robot really is: the simulated chassis, not the estimate. */
  private final Supplier<Pose2d> m_robotPose;

  public ArmIOSim(SimulatedField field) {
    super(); // build both motors and apply the real configs
    m_pivotSim = m_pivot.getSimState();
    m_rollerSim = m_roller.getSimState();
    m_piecesOnField = field.getPieces();
    m_robotPose = field::getRobotPose;
  }
```

**Remove the two imports only `piecesOnBothHalves()` used,
`java.util.ArrayList` and `FlippingUtil`.**

Nothing else in `ArmIOSim` changes. It still has a list called
`m_piecesOnField` and a pose supplier called `m_robotPose`, so every line that
uses them reads exactly as before. They just come from the shared world now.

The arm passes the world through. **In `Arm.java`, change the constructor's
first lines to:**

```java
  public Arm(Elevator elevator, SimulatedField simulatedField) {
    // Chosen here rather than up with the fields: the simulated intake needs
    // the simulated world, and only the constructor is told.
    m_io = switch (Constants.kCurrentMode) {
      case REAL -> new ArmIOTalonFX();
      case SIM -> new ArmIOSim(simulatedField);
      case REPLAY -> new ArmIO() {}; // inputs come from the log
    };
```

**Remove `Arm`'s `Pose2d` import**, which nothing uses now.

---

## 6. The simulated camera

PhotonVision ships its own simulator: describe a camera and some targets, and
it projects the targets into a pretend image and reports what a real
PhotonVision camera would.

**Create `subsystems/ObjectDetectionIOPhotonVisionSim.java`:**

```java
package first.robot.subsystems;

import static org.wpilib.units.Units.Meters;

import org.photonvision.estimation.TargetModel;
import org.photonvision.simulation.PhotonCameraSim;
import org.photonvision.simulation.SimCameraProperties;
import org.photonvision.simulation.VisionSystemSim;
import org.photonvision.simulation.VisionTargetSim;

import org.wpilib.math.geometry.Pose3d;
import org.wpilib.math.geometry.Rotation2d;
import org.wpilib.math.geometry.Rotation3d;
import org.wpilib.math.geometry.Translation2d;
import org.wpilib.math.geometry.Translation3d;

import first.robot.Constants.VisionConstants;

/**
 * IO implementation for a simulated detection camera: PhotonVision's own
 * simulator draws the simulated field's game pieces into a pretend camera
 * image, so the real class above reads real-looking frames.
 */
public class ObjectDetectionIOPhotonVisionSim extends ObjectDetectionIOPhotonVision {
  private final VisionSystemSim m_visionSim;
  private final SimulatedField m_field;
  private final TargetModel m_pieceModel =
      new TargetModel(VisionConstants.kGamePieceDiameter.in(Meters));

  public ObjectDetectionIOPhotonVisionSim(String cameraName, SimulatedField field) {
    super(cameraName);
    m_field = field;
    m_visionSim = new VisionSystemSim(cameraName);

    // A plausible camera, not any one camera's spec sheet: 960 × 720 pixels,
    // 90° across the diagonal, 20 frames a second.
    SimCameraProperties cameraProps = new SimCameraProperties();
    cameraProps.setCalibration(960, 720, Rotation2d.fromDegrees(90));
    cameraProps.setCalibError(0.25, 0.08);
    cameraProps.setFPS(20);

    PhotonCameraSim cameraSim = new PhotonCameraSim(m_camera, cameraProps);
    cameraSim.setMaxSightRange(VisionConstants.kSimObjectMaxRange.in(Meters));
    m_visionSim.addCamera(cameraSim, VisionConstants.kRobotToObjectCamera);
  }

  @Override
  public void updateInputs(ObjectDetectionIOInputs inputs) {
    // The pieces move — the intake takes them and the robot spits them out —
    // so the camera is shown where they are this tick.
    m_visionSim.removeVisionTargets("pieces");
    for (Translation2d piece : m_field.getPieces()) {
      Pose3d piecePose = new Pose3d(
          new Translation3d(piece.getX(), piece.getY(),
              VisionConstants.kGamePieceHeight.in(Meters)),
          new Rotation3d());
      // Four arguments: a detection class and a confidence. Three would be an
      // AprilTag's ID instead, and the model would never report it.
      m_visionSim.addVisionTargets("pieces", new VisionTargetSim(
          piecePose, m_pieceModel, VisionConstants.kGamePieceClassId, 0.9f));
    }

    m_visionSim.update(m_field.getRobotPose());
    super.updateInputs(inputs);

    // PhotonVision's simulator works out a target's pitch more simply than a
    // real PhotonVision camera does, and off to the side the two disagree.
    // Convert it to the real camera's, so the code above this sees what a
    // real camera would send.
    for (int i = 0; i < inputs.detections.length; i++) {
      Detection seen = inputs.detections[i];
      double yaw = Math.toRadians(seen.yawDegrees());
      double realPitch = Math.atan(Math.tan(Math.toRadians(seen.pitchDegrees())) * Math.cos(yaw));
      inputs.detections[i] = new Detection(
          seen.classId(), seen.confidence(), seen.yawDegrees(), Math.toDegrees(realPitch));
    }
  }
}
```

Three things in there will each cost you an afternoon if you meet them the
hard way.

**The camera is shown the world every tick.** `removeVisionTargets("pieces")`
clears the pieces it was shown last tick, and the loop adds back whatever is
on the field now. The `"pieces"` is just a label for the group, so you can
clear them without touching anything else.

**The four-argument `VisionTargetSim` is not the three-argument one with a
default.** Three arguments make an *AprilTag*, and the third is its ID. Four
make an object-detection target, with a class and a confidence. Both start
`(Pose3d, TargetModel, int, ...)`, so the compiler is happy either way, and
the three-argument target is never reported as a detection at all.
<!-- claim: photonlib.three-arg-target-is-a-tag -->

**The last loop fixes a disagreement inside PhotonVision.** A pitch angle
sounds simple, but off to the side of the image there are two ways to measure
it. A real PhotonVision camera uses the exact one; its simulator, in this dev
build, uses a simpler one that drifts as the target moves away from the middle.
<!-- claim: photonlib.sim-pitch-differs-from-real --> Without the conversion,
the next section's maths would put a piece 3 m ahead and 1.5 m to the side
about 66 cm from where it really is. <!-- claim: l34.no-pitch-conversion-error -->
A simulated sensor's job is to send what the real one would, so the fix
belongs here, in the sim, not in the code above it.

---

## 7. From two angles to a place on the field

Now the part that really is new.

You have a yaw and a pitch. You want a point on the field. Each angle on its
own says almost nothing, but together they say *which direction* the piece is
from the camera: a **line of sight**, an arrow from the lens through the
middle of the piece and on out. The piece is somewhere along that line. What
the camera can't tell you is how far along.

**One fact closes the gap: a game piece lies on the floor.** Its middle is
always 7.5 cm up. So follow the line of sight down from the lens, and the one
spot where it's 7.5 cm off the floor is the piece. That single fact is what
makes one camera enough; without it, you'd need a second camera looking from
somewhere else to pin down how far.

*Nothing to add — this is the same idea for a piece straight ahead, as a
triangle:*

```
  lens ●
       |\
  42.5 | \  line of sight, 20° + pitch below level
   cm  |  \
       |   \
       +----● piece's middle, 7.5 cm off the floor
         ?
```

Straight ahead, it's a right-angled triangle: the drop from lens to piece is
one side (50 − 7.5 = 42.5 cm), the angle below level is the camera's tilt plus
the pitch, and the distance is the other side. That's how the trick is often
taught. It's only right straight ahead, though: off to the side, adding the
tilt to the pitch stops being the same as turning the line of sight by the
tilt, and the error grows quickly. Measured here, the triangle put a piece 2 m
ahead and 1 m to the side 27 cm from where it was.
<!-- claim: l34.triangle-off-side-error --> So the code does it properly, in 3D.

**Create `subsystems/GamePieceDetector.java`, starting with the conversion:**

```java
package first.robot.subsystems;

import static org.wpilib.units.Units.Meters;

import java.util.Optional;

import org.wpilib.math.geometry.Pose2d;
import org.wpilib.math.geometry.Rotation3d;
import org.wpilib.math.geometry.Transform3d;
import org.wpilib.math.geometry.Translation2d;
import org.wpilib.math.geometry.Translation3d;

import first.robot.Constants.VisionConstants;
import first.robot.subsystems.ObjectDetectionIO.Detection;

public class GamePieceDetector {
  /**
   * Two angles plus the robot's pose make a position. The angles give a line
   * of sight from the camera; the piece is somewhere along it. Knowing that a
   * game piece sits on the floor, so its middle is always the same height up,
   * says where: the one spot on that line at that height. That one fact is
   * what makes a single camera enough.
   */
  private Optional<Translation2d> toFieldPosition(Detection detection, Pose2d robot) {
    Transform3d robotToCamera = VisionConstants.kRobotToObjectCamera;

    // The line of sight, as an arrow one meter long in the camera's own frame
    // (x ahead, y left, z up). PhotonVision's yaw is positive to the right and
    // its pitch positive up; WPILib turns the other way both times, hence the
    // two minus signs.
    Translation3d sightLine = new Translation3d(1.0, 0.0, 0.0).rotateBy(new Rotation3d(
        0.0, -Math.toRadians(detection.pitchDegrees()), -Math.toRadians(detection.yawDegrees())));

    // Turned the way the camera is mounted, it's an arrow in the robot's frame.
    Translation3d sightLineOnRobot = sightLine.rotateBy(robotToCamera.getRotation());

    // Level or pointing up, the line never comes down to a piece on the floor:
    // whatever the camera saw is not lying on the floor.
    if (sightLineOnRobot.getZ() >= 0) {
      return Optional.empty();
    }

    // Follow the line down from the lens until it's at a piece's height.
    double drop = robotToCamera.getZ() - VisionConstants.kGamePieceHeight.in(Meters);
    Translation3d robotToPiece = robotToCamera.getTranslation()
        .plus(sightLineOnRobot.times(drop / -sightLineOnRobot.getZ()));

    // Robot frame -> field frame: turn by the robot's heading, add its position.
    return Optional.of(robot.getTranslation()
        .plus(robotToPiece.toTranslation2d().rotateBy(robot.getRotation())));
  }
}
```

Read it as four steps, and each one is something you've done before, one
dimension up.

**Make the arrow.** Start with an arrow pointing straight ahead, one meter
long, and turn it by the yaw and the pitch. Now it points where the camera
saw the piece. `Translation3d` and `Rotation3d` are `Translation2d` and
`Rotation2d` with a third axis, and `rotateBy` means what it always has.

**Mount it.** That arrow is in the *camera's* frame, and the camera is tilted
20° down. Turning it by the camera's mounting rotation gives the same arrow in
the robot's frame, where up is really up.

**Follow it down.** The arrow drops `-getZ()` meters for every meter it
travels. The lens is `drop` meters above a piece's middle, so stretch the arrow
by `drop / -getZ()` and its tip is at the piece's height. Add where the lens
is on the robot, and you have the piece relative to the robot's centre.

**Put it on the field.** Turn by the robot's heading and add its position:
the robot frame to the field frame, exactly as Lesson 19's drawing nested a
segment on its carriage.

**The level-or-up check is a real case, not paranoia.** A line of sight that
doesn't point down never reaches the floor, and the arithmetic would hand back
a spot *behind* the camera. On a real field that's a reflection, a light, or a
piece someone is holding up. Driving to it would send the robot backwards.

**The minus signs are where this goes wrong silently.** PhotonVision measures
yaw positive to the right and pitch positive up; WPILib's rotations run the
other way on both. Get one wrong and nothing crashes: the robot drives,
confidently, to a mirror image of the piece.

---

## 8. Choosing which one, and the rest of the class

**Finish `GamePieceDetector`: the fields and the constructor go above
`toFieldPosition`:**

```java
  private final ObjectDetectionIO m_io;
  private final ObjectDetectionIOInputsAutoLogged m_inputs =
      new ObjectDetectionIOInputsAutoLogged();

  /** Where the robot thinks it is: the estimate, the only pose a real robot has. */
  private final Supplier<Pose2d> m_robotPose;

  // How sure the model must be, and how long a sighting stays believable, as
  // tunables (see Tuning). Both are decided here, from the recorded detections,
  // so a replay can try other values.
  private final TunableDouble m_minConfidence =
      Tuning.number("ObjectDetection/MinConfidence", VisionConstants.kMinConfidence);
  private final Supplier<Time> m_shelfLife =
      Tuning.value("ObjectDetection/ShelfLife", VisionConstants.kSightingShelfLife, Seconds);

  private final Alert m_disconnected = new Alert(
      "ObjectDetection/Disconnected", "Object camera is not connected", Level.HIGH);

  /** Where the pieces are, in field coordinates, from the newest believable frame. */
  private Translation2d[] m_pieces = new Translation2d[0];
  /** When that frame arrived. */
  private double m_lastFrameSeconds = 0.0;

  public GamePieceDetector(Supplier<Pose2d> robotPose, SimulatedField simulatedField) {
    m_robotPose = robotPose;
    m_io = switch (Constants.kCurrentMode) {
      case REAL -> new ObjectDetectionIOPhotonVision(VisionConstants.kObjectCameraName);
      case SIM -> new ObjectDetectionIOPhotonVisionSim(
          VisionConstants.kObjectCameraName, simulatedField);
      case REPLAY -> new ObjectDetectionIO() {}; // inputs come from the log
    };
    Scheduler.getDefault().addPeriodic(this::periodic);
  }
```

It takes two worlds, and they're easy to mix up. `robotPose` is the
*estimate*: where the robot thinks it is, the only pose a real robot has, so
it's what the conversion uses. The simulated field knows the *truth*, and only
the simulated camera gets it, because a camera sees from where the robot
really is.

**Then `periodic()` and the rest, below the constructor:**

```java
  private void periodic() {
    m_io.updateInputs(m_inputs);
    Logger.processInputs("ObjectDetection", m_inputs); // every detection, under ObjectDetection/
    m_disconnected.set(!m_inputs.cameraConnected);

    double now = Timer.getTimestamp();
    if (m_inputs.newFrame) {
      List<Translation2d> pieces = new ArrayList<>();
      for (Detection detection : m_inputs.detections) {
        if (isGamePiece(detection)) {
          toFieldPosition(detection, m_robotPose.get()).ifPresent(pieces::add);
        }
      }
      m_pieces = pieces.toArray(new Translation2d[0]);
      m_lastFrameSeconds = now;
    } else if (now - m_lastFrameSeconds > m_shelfLife.get().in(Seconds)) {
      // No frame for too long: whatever the last one showed is too old to act on.
      m_pieces = new Translation2d[0];
    }

    Logger.recordOutput("ObjectDetection/Pieces", m_pieces);
    Logger.recordOutput("ObjectDetection/HasTarget", hasTarget());
  }

  /**
   * Two filters, and they reject different things: the wrong class is a
   * different object, low confidence is the same object badly seen.
   */
  private boolean isGamePiece(Detection detection) {
    return detection.classId() == VisionConstants.kGamePieceClassId
        && detection.confidence() >= m_minConfidence.get();
  }

  /** Every piece the camera can see, in field coordinates. */
  public Translation2d[] getPieces() {
    return m_pieces;
  }

  public boolean hasTarget() {
    return m_pieces.length > 0;
  }

  /**
   * The piece worth going for: the nearest one. Change this and you change
   * what the robot does — nearest is quick, but it isn't the only sensible
   * answer.
   */
  public Optional<Translation2d> bestPiece() {
    Translation2d robot = m_robotPose.get().getTranslation();
    Translation2d best = null;
    double bestDistance = Double.MAX_VALUE;
    for (Translation2d piece : m_pieces) {
      double distance = piece.getDistance(robot);
      if (distance < bestDistance) {
        bestDistance = distance;
        best = piece;
      }
    }
    return Optional.ofNullable(best);
  }
```

**Add the imports this file needs, each to the group it belongs in:**

```java
import static org.wpilib.units.Units.Meters;
import static org.wpilib.units.Units.Seconds;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import org.wpilib.command3.Scheduler;
import org.wpilib.math.geometry.Pose2d;
import org.wpilib.math.geometry.Rotation3d;
import org.wpilib.math.geometry.Transform3d;
import org.wpilib.math.geometry.Translation2d;
import org.wpilib.math.geometry.Translation3d;
import org.wpilib.system.Timer;
import org.wpilib.tunable.TunableDouble;
import org.wpilib.units.measure.Time;
import org.wpilib.util.Alert;
import org.wpilib.util.Alert.Level;

import org.littletonrobotics.junction.Logger;

import first.robot.Constants;
import first.robot.Constants.VisionConstants;
import first.robot.Tuning;
import first.robot.subsystems.ObjectDetectionIO.Detection;
```

`GamePieceDetector` is a plain class, the same shape as `Localizer`: it drives
nothing, and no command ever needs to require it, so a periodic heartbeat is
all it needs.

**The shelf life is what makes `hasTarget()` trustworthy.** The simulated
camera sends 20 frames a second and the robot ticks 50 times, so a new frame
arrives on about two ticks in every five. <!-- claim: l34.new-frame-ticks -->
Treat "no new frame this tick" as "no pieces" and `hasTarget()` flickers
false three ticks in five, so a driver pressing a button at the wrong moment
gets nothing. The detector keeps the newest frame's pieces until a newer frame
replaces them, or until a quarter of a second passes with no frame at all.
A quarter second bridges a gap or two between frames. It's not long enough to
keep chasing a piece that's really gone.

**The selection rule is strategy, written as code.** Nearest is a defensible
default, not the only one. Most-centred means less turning; most-confident
means fewer wild-goose chases. Each is a one-line change to `bestPiece`, and
it's the cheapest thing on this whole robot to change your mind about.

*Nothing to add — this is the whole file, in order, to check yours against:*

```java
package first.robot.subsystems;

import static org.wpilib.units.Units.Meters;
import static org.wpilib.units.Units.Seconds;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import org.wpilib.command3.Scheduler;
import org.wpilib.math.geometry.Pose2d;
import org.wpilib.math.geometry.Rotation3d;
import org.wpilib.math.geometry.Transform3d;
import org.wpilib.math.geometry.Translation2d;
import org.wpilib.math.geometry.Translation3d;
import org.wpilib.system.Timer;
import org.wpilib.tunable.TunableDouble;
import org.wpilib.units.measure.Time;
import org.wpilib.util.Alert;
import org.wpilib.util.Alert.Level;

import org.littletonrobotics.junction.Logger;

import first.robot.Constants;
import first.robot.Constants.VisionConstants;
import first.robot.Tuning;
import first.robot.subsystems.ObjectDetectionIO.Detection;

/**
 * Turns "the camera saw something at these angles" into "there is a game
 * piece at this spot on the field", which needs one thing the camera doesn't
 * have: knowing where the robot is.
 *
 * <p>Not a Mechanism, same reasoning as Localizer — it drives nothing and no
 * command ever needs to require it, so a plain periodic heartbeat is all it
 * needs.
 */
public class GamePieceDetector {
  private final ObjectDetectionIO m_io;
  private final ObjectDetectionIOInputsAutoLogged m_inputs =
      new ObjectDetectionIOInputsAutoLogged();

  /** Where the robot thinks it is: the estimate, the only pose a real robot has. */
  private final Supplier<Pose2d> m_robotPose;

  // How sure the model must be, and how long a sighting stays believable, as
  // tunables (see Tuning). Both are decided here, from the recorded detections,
  // so a replay can try other values.
  private final TunableDouble m_minConfidence =
      Tuning.number("ObjectDetection/MinConfidence", VisionConstants.kMinConfidence);
  private final Supplier<Time> m_shelfLife =
      Tuning.value("ObjectDetection/ShelfLife", VisionConstants.kSightingShelfLife, Seconds);

  private final Alert m_disconnected = new Alert(
      "ObjectDetection/Disconnected", "Object camera is not connected", Level.HIGH);

  /** Where the pieces are, in field coordinates, from the newest believable frame. */
  private Translation2d[] m_pieces = new Translation2d[0];
  /** When that frame arrived. */
  private double m_lastFrameSeconds = 0.0;

  public GamePieceDetector(Supplier<Pose2d> robotPose, SimulatedField simulatedField) {
    m_robotPose = robotPose;
    m_io = switch (Constants.kCurrentMode) {
      case REAL -> new ObjectDetectionIOPhotonVision(VisionConstants.kObjectCameraName);
      case SIM -> new ObjectDetectionIOPhotonVisionSim(
          VisionConstants.kObjectCameraName, simulatedField);
      case REPLAY -> new ObjectDetectionIO() {}; // inputs come from the log
    };
    Scheduler.getDefault().addPeriodic(this::periodic);
  }

  private void periodic() {
    m_io.updateInputs(m_inputs);
    Logger.processInputs("ObjectDetection", m_inputs); // every detection, under ObjectDetection/
    m_disconnected.set(!m_inputs.cameraConnected);

    double now = Timer.getTimestamp();
    if (m_inputs.newFrame) {
      List<Translation2d> pieces = new ArrayList<>();
      for (Detection detection : m_inputs.detections) {
        if (isGamePiece(detection)) {
          toFieldPosition(detection, m_robotPose.get()).ifPresent(pieces::add);
        }
      }
      m_pieces = pieces.toArray(new Translation2d[0]);
      m_lastFrameSeconds = now;
    } else if (now - m_lastFrameSeconds > m_shelfLife.get().in(Seconds)) {
      // No frame for too long: whatever the last one showed is too old to act on.
      m_pieces = new Translation2d[0];
    }

    Logger.recordOutput("ObjectDetection/Pieces", m_pieces);
    Logger.recordOutput("ObjectDetection/HasTarget", hasTarget());
  }

  /**
   * Two filters, and they reject different things: the wrong class is a
   * different object, low confidence is the same object badly seen.
   */
  private boolean isGamePiece(Detection detection) {
    return detection.classId() == VisionConstants.kGamePieceClassId
        && detection.confidence() >= m_minConfidence.get();
  }

  /** Every piece the camera can see, in field coordinates. */
  public Translation2d[] getPieces() {
    return m_pieces;
  }

  public boolean hasTarget() {
    return m_pieces.length > 0;
  }

  /**
   * The piece worth going for: the nearest one. Change this and you change
   * what the robot does — nearest is quick, but it isn't the only sensible
   * answer.
   */
  public Optional<Translation2d> bestPiece() {
    Translation2d robot = m_robotPose.get().getTranslation();
    Translation2d best = null;
    double bestDistance = Double.MAX_VALUE;
    for (Translation2d piece : m_pieces) {
      double distance = piece.getDistance(robot);
      if (distance < bestDistance) {
        bestDistance = distance;
        best = piece;
      }
    }
    return Optional.ofNullable(best);
  }

  /**
   * Two angles plus the robot's pose make a position. The angles give a line
   * of sight from the camera; the piece is somewhere along it. Knowing that a
   * game piece sits on the floor, so its middle is always the same height up,
   * says where: the one spot on that line at that height. That one fact is
   * what makes a single camera enough.
   */
  private Optional<Translation2d> toFieldPosition(Detection detection, Pose2d robot) {
    Transform3d robotToCamera = VisionConstants.kRobotToObjectCamera;

    // The line of sight, as an arrow one meter long in the camera's own frame
    // (x ahead, y left, z up). PhotonVision's yaw is positive to the right and
    // its pitch positive up; WPILib turns the other way both times, hence the
    // two minus signs.
    Translation3d sightLine = new Translation3d(1.0, 0.0, 0.0).rotateBy(new Rotation3d(
        0.0, -Math.toRadians(detection.pitchDegrees()), -Math.toRadians(detection.yawDegrees())));

    // Turned the way the camera is mounted, it's an arrow in the robot's frame.
    Translation3d sightLineOnRobot = sightLine.rotateBy(robotToCamera.getRotation());

    // Level or pointing up, the line never comes down to a piece on the floor:
    // whatever the camera saw is not lying on the floor.
    if (sightLineOnRobot.getZ() >= 0) {
      return Optional.empty();
    }

    // Follow the line down from the lens until it's at a piece's height.
    double drop = robotToCamera.getZ() - VisionConstants.kGamePieceHeight.in(Meters);
    Translation3d robotToPiece = robotToCamera.getTranslation()
        .plus(sightLineOnRobot.times(drop / -sightLineOnRobot.getZ()));

    // Robot frame -> field frame: turn by the robot's heading, add its position.
    return Optional.of(robot.getTranslation()
        .plus(robotToPiece.toTranslation2d().rotateBy(robot.getRotation())));
  }
}
```

Now build the world and the detector in `Robot`. The world has to exist before
the arm, which needs it, and the detector needs `localizer`.

**In `Robot.java`, add these fields just above `elevator`, and change the
`arm` line below them:**

```java
  // The simulated world: where the robot really is (only drivetrain knows) and
  // where the game pieces lie. The intake and the detection camera share it, so
  // they agree about what's on the field. On a real robot nothing reads it.
  public final SimulatedField simulatedField = new SimulatedField(drivetrain::getSimulatedPose);
  // Finds game pieces with its own camera and works out where they are, which
  // needs the estimate — localizer is a finished object by now, above.
  public final GamePieceDetector pieceDetector =
      new GamePieceDetector(localizer::getPose, simulatedField);

  public final Elevator elevator = new Elevator();
  // Arm reads elevator.getCarriage() in its constructor, so elevator must be
  // a finished object first — it already is, above. In simulation its intake
  // also reaches into the simulated world.
  public final Arm arm = new Arm(elevator, simulatedField);
```

**Add the imports:**

```java
import first.robot.subsystems.GamePieceDetector;
import first.robot.subsystems.SimulatedField;
```

---

## 9. Driving to something you only just learned about

Now a problem that's been waiting since Lesson 26.

Every command you've bound to a button so far was built when the opmode was
built: `Autos.driveToScoringPose(...)` aims at a constant that existed before
the robot was switched on. A piece's position doesn't exist yet when the
opmode is built. Nobody has seen anything.

*Nothing to add — this is the version we're about to reject:*

```java
    // Built with the opmode, before the camera has seen anything.
    robot.driverController.rightBumper().whileTrue(Autos.fetchPieceAt(
        robot.pieceDetector.bestPiece().orElseThrow()));
```

That throws as soon as you select the opmode, because `bestPiece()` is empty
then. Patch it to tolerate empty, and the target is still frozen at whatever
`bestPiece()` said at that moment, which is always nothing.

**`Command.requiring(...).executing(...)` fixes it.** `executing` takes a
coroutine body, like `run` does, and the body runs when the command *starts*,
so that's where it looks for a piece. Inside, it builds the drive commands it
needs and awaits them. Because those commands don't exist until then, the
scheduler can't read their requirements off them in advance, so `requiring`
says up front which mechanisms the whole thing will need.
<!-- claim: commandsv3.requiring-executing -->

You'll also need somewhere to stop. Not on the piece: the intake is at the
front, so by the time the middle of the robot reached the piece, the piece
would be under the frame where the intake can't reach. Stop a little short,
with the piece just in front of the bumper.

**Add to `PathConstants` in `Constants.java`, above `kHandoffDistance`:**

```java
    /**
     * Going after a game piece, stop with it this far in front of the bumper,
     * inside the intake's reach, rather than on top of it.
     */
    public static final Distance kPickupStandoff = Centimeters.of(15);
```

**Add to `Autos.java`, above `makePathBuilder`:**

```java
  /**
   * Where to stand to collect a piece: facing it from where we are now, the
   * bumper just short of it, so the piece ends up inside the intake's reach.
   * Not on top of it: by the time the robot's middle got there, the piece
   * would be under the frame, where the intake can't reach.
   */
  private static Pose2d collectPose(Pose2d robot, Translation2d piece) {
    Rotation2d facing = piece.minus(robot.getTranslation()).getAngle()
        .orElse(robot.getRotation()); // already on it: keep facing the way we are
    double backOff = DriveConstants.kHalfLength + PathConstants.kPickupStandoff.in(Meters);
    return new Pose2d(piece.minus(new Translation2d(backOff, facing)), facing);
  }

  /**
   * Go and get the nearest piece the camera can see right now, running the
   * intake on the way.
   *
   * <p>Where to go can't be worked out when this is built, because then nobody
   * has seen anything. The body runs when the command starts, so that's where
   * it looks. Since the drive commands inside are only made then, the
   * requirement is declared up front: the scheduler can't read it off a command
   * that doesn't exist yet.
   */
  public static Command fetchPiece(
      Drivetrain drivetrain, Localizer localizer, GamePieceDetector detector,
      Superstructure superstructure) {
    return Command.requiring(drivetrain)
        .executing(coroutine -> {
          Optional<Translation2d> piece = detector.bestPiece();
          if (piece.isEmpty()) {
            return; // saw nothing: the robot doesn't move
          }
          // Whether the intake may run is the superstructure's call, the same
          // guarded request the intake button makes.
          coroutine.await(superstructure.requestIntake());
          Pose2d target = collectPose(localizer.getPose(), piece.get());
          coroutine.await(drivetrain.travelToward(target, localizer::getPose));
          coroutine.await(drivetrain.approach(target, localizer::getPose));
        })
        .named("Fetch Piece");
  }
```

**Add the imports:**

```java
import java.util.Optional;

import org.wpilib.math.geometry.Rotation2d;
import org.wpilib.math.geometry.Translation2d;

import first.robot.Constants.DriveConstants;
import first.robot.subsystems.GamePieceDetector;
```

`new Translation2d(backOff, facing)` is a translation given as a length and a
direction instead of x and y. Taking it away from the piece steps back along
the line the robot is coming in on.

`superstructure.requestIntake()` is Lesson 24 paying off. `fetchPiece` never
touches the arm or the roller. It asks the superstructure to change state, the
same guarded request the intake button makes, and Lesson 24's bindings in
`Robot` run the intake motion the moment the state becomes `INTAKING`. So
`fetchPiece` only requires the drivetrain: the intake half of the job isn't
its job. If the superstructure says no, because the elevator hasn't homed
say, the robot still drives over and simply doesn't pick anything up.

The two drive stages are Lesson 26's, unchanged. They take any pose, and
nothing about them cares that this one was worked out a moment ago from a
camera.

**Add the binding in `RobotTeleop.java`'s constructor, below the left
bumper's:**

```java
    // Hold the right bumper to go and get a game piece: the nearest one the
    // camera can see at the moment you press it.
    robot.driverController.rightBumper().whileTrue(Autos.fetchPiece(
        robot.drivetrain, robot.localizer, robot.pieceDetector, robot.superstructure));
```

`whileTrue` builds the command once, here, but each press *starts* it again,
and every start runs the body afresh, so every press looks for the nearest
piece at that moment. Let go and the drive stops, like the left bumper's.

---

## 10. Run it

Run the robot in simulation, pick **Teleoperated** and **RobotTeleop**,
enable, and home the elevator with **Back** (**B**). The robot starts at
(3, 3) facing along the field, with a piece about 1.5 m ahead.

Open AdvantageScope's **2D Field**, drag **AdvantageKit → RealOutputs →
ObjectDetection → Pieces** into its **Poses**, and drag **AdvantageKit →
RealOutputs → Sim → GamePieces** in beside it. The detected pieces should sit
on the true ones: within about a centimetre and a half anywhere out to the
4 m the simulated camera can see. <!-- claim: l34.detection-accuracy -->
Farther pieces, and everything behind the robot, aren't detected at all.
<!-- claim: l34.sim-max-range -->

Then hold the **right bumper** (**,** on the keyboard). The arm drops, the
roller starts, and the robot drives itself onto the piece; the beam break
trips about one and a half seconds after you press. <!-- claim: l34.fetch-time -->
The piece disappears from both lists at once, because there's only one list.

Things worth doing on purpose:

- **Press the bumper facing an empty part of the field.** Nothing moves, and
  nothing breaks.
- **Set the shelf life to 0.** In SimGUI's **NetworkTables View**, under
  **Transitory Values → Tunables → ObjectDetection**, set **ShelfLife** to 0
  and watch `ObjectDetection/HasTarget`: with the robot sitting still in front
  of a piece, it's true on about two ticks in five.
  <!-- claim: l34.shelf-life-zero-flicker --> That's section 8, live. Put it
  back to 0.25.
- **Set `kGamePieceClassId` to 1 and run again.** No error, no warning, no
  pieces. The detections are still there, under **AdvantageKit →
  ObjectDetection → Detections**, with class 0: the readings are fine, and
  the code's idea of what they mean is wrong. Put it back.
- **Replay it.** Record a run, then replay it the way Lesson 13 taught, with
  `kMinConfidence` in `Constants` raised to 0.95. Every piece vanishes from
  the replay's `ObjectDetection/Pieces`, because the simulated pieces report a
  confidence of 0.9. That only works because the IO records every detection.

---

## Try it

1. **Change the selection rule.** Make `bestPiece` prefer the most *centred*
   piece, the one needing the least turning, instead of the nearest. Which
   picks up more pieces in fifteen seconds is a real question you can measure.
2. **Find the confidence floor in the model, not in the constant.** Every
   simulated piece reports 0.9, so the floor never bites here. Change the
   `0.9f` in `ObjectDetectionIOPhotonVisionSim` to something below 0.5 and
   watch the pieces vanish while they sit right in front of the camera. Then
   find it the other way round, by changing **MinConfidence** while the robot
   runs.
3. **Look again on the way in.** `fetchPiece` decides once, when it starts,
   and drives to that spot no matter what. Split it so that, after the first
   stage, it asks `bestPiece()` again and aims the approach at what it sees
   then. Decide what to do if nothing is visible at that moment.
4. **Make a lost target loud.** Add an `Alert`, or a `Leds` pattern, that's on
   while `fetchPiece` is driving to a piece the camera can no longer see.
5. **Reject the impossible.** A detection outside the field is wrong however
   confident the model is. Add that filter, and decide where it belongs: the
   IO layer, or the detector. (Section 3 has an opinion.)
6. **Use the pose when the frame was taken.** A real camera's frame is a few
   hundredths of a second old by the time it arrives, and a robot driving at
   3 m/s moves several centimetres in that time. Each `PhotonPipelineResult`
   has `getTimestampSeconds()`; find out how to ask the pose estimator where
   the robot was then, and use that instead of the pose now.
7. **Test the empty field.** Write the JUnit test Lesson 31 taught you: build
   a `GamePieceDetector` in simulation with every piece cleared from its
   `SimulatedField`, run the scheduler for a second, and assert that
   `bestPiece()` comes back empty.

---

## What you learned

The robot can now be told "go and get that" by something other than a person.

**A detection is a direction, not a place.** The camera reports where something
sits in its picture and nothing more. Turning that into a point on the field
takes one assumption about the world, that the piece is on the floor, and one
thing the camera doesn't know, where the robot is. Neither comes from the
camera, which is why this lesson needed Lesson 14's pose estimator as much as
it needed a camera.

**The easy maths and the right maths agree only straight ahead.** The triangle
is the idea; following the line of sight down to the floor is the method, and
it's the same `rotateBy` you already know, in three dimensions.

**IO layers record readings, not conclusions.** Every detection, as the camera
reported it, goes into the log, and every decision made from them, the class,
the confidence floor, the shelf life, the position, can be replayed and
changed.

**Some commands can't be built in advance.** Until now everything was put
together when the opmode was built, because everything was known then.
`Command.requiring(...).executing(...)` is for the moment that stops being
true, and the price is naming the requirements yourself.

And the one worth carrying past this lesson: **a reading has a shelf life.**
The detector keeps a sighting a quarter of a second and no longer, and
`fetchPiece` commits to what it saw when you pressed the button and never looks
again. Knowing how old your information is, and how much older it gets while
you act on it, is what separates an auto that works in the pit from one that
works on the field.

That's the end of this track. You started with one motor that spun while you
held a button. The robot you're leaving with knows where it is, homes its own
mechanisms, runs a state machine, drives paths while it works, tells you what's
wrong before a match, tunes itself while it runs, and now goes after things its
camera finds. Every piece of it is code you wrote and can explain, and that's
the part that carries over to whatever robot comes next.
