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
