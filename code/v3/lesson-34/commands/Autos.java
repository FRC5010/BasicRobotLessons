package first.robot.commands;

import static org.wpilib.units.Units.Meters;

import java.util.Optional;

import org.wpilib.command3.Command;
import org.wpilib.driverstation.Alliance;
import org.wpilib.driverstation.MatchState;
import org.wpilib.math.controller.PIDController;
import org.wpilib.math.geometry.Pose2d;
import org.wpilib.math.geometry.Rotation2d;
import org.wpilib.math.geometry.Translation2d;
import org.wpilib.telemetry.Telemetry;

import first.robot.Constants.DriveConstants;
import first.robot.Constants.PathConstants;
import first.robot.subsystems.Drivetrain;
import first.robot.subsystems.Elevator;
import first.robot.subsystems.GamePieceDetector;
import first.robot.subsystems.Localizer;
import first.robot.subsystems.Superstructure;
import first.robot.Tuning;
import frc.robot.lib.BLine.commands.FollowPath;
import frc.robot.lib.BLine.commands.FollowPath.RotationOverrideBehavior;
import frc.robot.lib.BLine.field.FlippingUtil;
import frc.robot.lib.BLine.following.DriveType;
import frc.robot.lib.BLine.path.Path;

public final class Autos {
  private Autos() {} // utility class — never instantiated

  /** Drive 1 m, turn to 90°, drive 1 m more. */
  public static Command driveTurnDrive(Drivetrain drivetrain) {
    return Command.noRequirements(coroutine -> {
          coroutine.await(drivetrain.driveDistance(1.0));  // step 1: forward 1 meter
          coroutine.await(drivetrain.turnToHeading(90));   // step 2: face 90°
          coroutine.await(drivetrain.driveDistance(1.0));  // step 3: forward 1 meter
        })
        .named("Drive Turn Drive");
  }

  /**
   * Get somewhere exactly, in two stages: cover ground on firm limits, then hand
   * over, still moving, to a gentler approach that picks up from however the
   * robot is really moving and finishes stopped on the spot.
   */
  public static Command driveToScoringPose(Drivetrain drivetrain, Localizer localizer) {
    return Command.noRequirements(coroutine -> {
          // The pose in Constants is drawn for blue; on red, the same spot on our side.
          Pose2d target = onRedAlliance()
              ? FlippingUtil.flipFieldPose(PathConstants.kScoringPose)
              : PathConstants.kScoringPose;
          coroutine.await(drivetrain.travelToward(target, localizer::getPose));
          coroutine.await(drivetrain.approach(target, localizer::getPose));
        })
        .named("Drive To Scoring Pose");
  }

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

  /** Everything about following a path that doesn't depend on which path it is. */
  public static FollowPath.Builder makePathBuilder(Drivetrain drivetrain, Localizer localizer) {
    PIDController translation = new PIDController(PathConstants.kTranslationP, 0, 0);
    PIDController rotation = new PIDController(PathConstants.kRotationP, 0, 0);
    PIDController crossTrack = new PIDController(PathConstants.kCrossTrackP, 0, 0);
    // Each controller's P, tunable: SimGUI reads it with getP and changes it with setP,
    // so a new value is in the controller on the next tick, even mid-path.
    Tuning.property("Paths/TranslationP", translation::getP, translation::setP);
    Tuning.property("Paths/RotationP", rotation::getP, rotation::setP);
    Tuning.property("Paths/CrossTrackP", crossTrack::getP, crossTrack::setP);

    return new FollowPath.Builder(
        DriveType.SWERVE,                  // what kind of drivetrain this is
        drivetrain,                        // the mechanism the command will require
        localizer::getPose,                // where we are (fused, Lesson 14)
        localizer::resetPose,              // how to tell the estimate where we are
        drivetrain::getChassisVelocities,  // how fast we're going, robot-relative
        drivetrain::driveRobotRelative,    // how to make the robot move
        translation,
        rotation,
        crossTrack)
        .withDefaultShouldFlip()           // mirror the path for the red alliance
        .withTelemetry(Telemetry.getTable()); // log what the follower is doing
  }

  /** One drawn path, as a command. */
  public static Command followPath(FollowPath.Builder pathBuilder, Path path) {
    return handingRotationBack(pathBuilder.build(path)
        .withPoseReset()); // start by telling the estimate we're at the path's start
  }

  /**
   * The same path, asking to score over the last stretch of it. Whether the
   * robot really has something to score is the superstructure's call, not
   * this command's: if it doesn't, the request is refused and logged.
   */
  public static Command followPathAndScore(
      FollowPath.Builder pathBuilder, Path path, Superstructure superstructure) {
    // Keep the FollowPath itself, not just a Command: only it can say how much
    // path is left, and wrapping it would hide that.
    FollowPath follow = pathBuilder.build(path).withPoseReset();
    Command scoreNearTheEnd = Command.noRequirements(coroutine -> {
          // Until the path has run once, "distance left" reads 0.0, which looks
          // exactly like "arrived". So first wait for a real answer...
          coroutine.waitUntil(() -> follow.getRemainingPathDistanceMeters() > 0);
          // ...then for the answer you actually want.
          coroutine.waitUntil(() -> follow.getRemainingPathDistanceMeters()
              < PathConstants.kScoreDistance.in(Meters));
          coroutine.await(superstructure.requestScore());
        })
        .named("Score Near The End");
    return handingRotationBack(Command.parallel(follow, scoreNearTheEnd).named("Follow And Score"));
  }

  /**
   * Gets the mechanisms where an auto expects them, then runs it: home the
   * elevator, wait for the superstructure to settle in IDLE, and only then
   * start. A coroutine awaiting each step, not Command.sequence: a sequence
   * holds every step's mechanisms until its last step ends, so it would keep
   * the elevator from the superstructure for the whole auto.
   */
  public static Command getReadyThen(Elevator elevator, Superstructure superstructure, Command auto) {
    return Command.noRequirements(coroutine -> {
          coroutine.await(elevator.home()); // done at once if it's already on the switch
          coroutine.waitUntil(superstructure::isSettled); // IDLE stows everything first
          coroutine.await(auto);
        })
        .named("Get Ready, Then " + auto.name());
  }

  /**
   * Runs a path auto, then gives rotation back to the path follower however it
   * ended. The override is a static setting that outlives whatever set it,
   * and a path can't finish while something else is steering it.
   */
  private static Command handingRotationBack(Command auto) {
    return Command.noRequirements(coroutine -> {
          coroutine.await(auto);
        })
        .whenExited(FollowPath::clearRotationOverride) // however it ended
        .named(auto.name());
  }

  /** True on the red alliance. With no alliance yet, blue — the same rule BLine's flip follows. */
  public static boolean onRedAlliance() {
    return MatchState.getAlliance().orElse(Alliance.BLUE) == Alliance.RED;
  }

  /** Where a path starts, on this alliance's side of the field — the same flip BLine makes. */
  public static Pose2d startPose(Path path) {
    Pose2d start = path.getAuthoredStartPose().get(); // every path here starts with a waypoint
    return onRedAlliance() ? FlippingUtil.flipFieldPose(start) : start;
  }

  /** Names a path file can fire with lib_key. BLine keeps them for the whole program. */
  public static void registerEventTriggers(
      Superstructure superstructure, Drivetrain drivetrain, Localizer localizer) {
    // Ask for the intake before the robot gets there, so it arrives already
    // collecting. The superstructure does the rest: it drops the arm, runs the
    // roller, and hands the piece off once the beam break sees it.
    FollowPath.registerEventTrigger("intake", superstructure.requestIntake());

    // Hand rotation to the aiming loop, and later give it back. Translation
    // keeps following the path the whole time — only the spin changes hands.
    FollowPath.registerEventTrigger("aim", () -> FollowPath.overrideRotation(
        () -> Aim.omegaTowardTag(drivetrain, localizer, PathConstants.kAimTagId),
        RotationOverrideBehavior.RESPECT_CONSTRAINTS));
    FollowPath.registerEventTrigger("release", FollowPath::clearRotationOverride);
  }
}
