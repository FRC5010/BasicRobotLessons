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
