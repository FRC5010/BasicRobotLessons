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
