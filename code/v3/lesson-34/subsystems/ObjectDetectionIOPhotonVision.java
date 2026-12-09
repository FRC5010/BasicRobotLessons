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
