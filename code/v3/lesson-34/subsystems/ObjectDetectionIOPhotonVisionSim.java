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
