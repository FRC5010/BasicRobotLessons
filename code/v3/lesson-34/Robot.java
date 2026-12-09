// Copyright (c) FIRST and other WPILib contributors.
// Open Source Software; you can modify and/or share it under the terms of
// the WPILib BSD license file in the root directory of this project.

package first.robot;

import static org.wpilib.units.Units.Amps;
import static org.wpilib.units.Units.Volts;

import java.util.function.Supplier;

import org.wpilib.command3.Mechanism;
import org.wpilib.command3.Scheduler;
import org.wpilib.command3.SchedulerEvent;
import org.wpilib.command3.button.CommandGamepad;
import org.wpilib.driverstation.RobotState;
import org.wpilib.hardware.hal.RobotMode;
import org.wpilib.simulation.BatterySim;
import org.wpilib.simulation.RoboRioSim;
import org.wpilib.system.DataLogManager;
import org.wpilib.system.RobotController;
import org.wpilib.units.measure.Current;
import org.wpilib.units.measure.Voltage;
import org.wpilib.util.Alert;
import org.wpilib.util.Alert.Level;

import org.littletonrobotics.junction.LogFileUtil;
import org.littletonrobotics.junction.LoggedOpModeRobot;
import org.littletonrobotics.junction.Logger;
import org.littletonrobotics.junction.networktables.NT4Publisher;
import org.littletonrobotics.junction.wpilog.WPILOGReader;
import org.littletonrobotics.junction.wpilog.WPILOGWriter;

import first.robot.Constants.DriveConstants;
import first.robot.Constants.PowerConstants;
import first.robot.Constants.VisionConstants;
import first.robot.commands.Autos;
import first.robot.opmode.PathAuto;
import first.robot.opmode.RobotAutoDriveToPose;
import first.robot.subsystems.Arm;
import first.robot.subsystems.Drivetrain;
import first.robot.subsystems.Elevator;
import first.robot.subsystems.Flywheel;
import first.robot.subsystems.GamePieceDetector;
import first.robot.subsystems.Leds;
import first.robot.subsystems.LimelightPoseProvider;
import first.robot.subsystems.Localizer;
import first.robot.subsystems.SimulatedField;
import first.robot.subsystems.Superstructure;
import first.robot.subsystems.SuperstructureState;
import frc.robot.lib.BLine.commands.FollowPath;

/**
 * The methods in this class are called automatically as described in the OpModeRobot documentation.
 * OpMode classes anywhere in the package (or sub-packages) where this class is located are
 * automatically registered to display in the Driver Station. If you change the name of this class
 * or the package after creating this project, you must also update the Main.java file in the
 * project.
 */
public class Robot extends LoggedOpModeRobot {
  // Logging starts before anything else is built. A bare { } block in a class
  // runs while the object is being built, in order with the fields around it,
  // so everything declared below this is built with the logger already running.
  {
    startLogging();
  }

  // The robot's hardware lives here — built once, when the robot boots, and
  // alive for as long as the robot runs. Opmodes are rebuilt fresh every time
  // they're selected, so they reach in and use these instead of owning them.
  public final CommandGamepad driverController = new CommandGamepad(0);
  public final Drivetrain drivetrain = new Drivetrain();
  // Localizer reads the drivetrain's kinematics/rotation/module positions at
  // construction, so drivetrain must be built first — it already is, above.
  public final Localizer localizer = new Localizer(drivetrain);
  // Blank finals: each camera is built and registered with localizer in the
  // constructor body, below, which runs after every field initializer above.
  public final LimelightPoseProvider frontCamera;
  public final LimelightPoseProvider backCamera;

  // How this robot follows a path. It's the same for every path, so it's
  // built once, here, and every autonomous opmode reaches in and uses it.
  public final FollowPath.Builder pathBuilder = Autos.makePathBuilder(drivetrain, localizer);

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
  // Superstructure reads both, so elevator and arm must be finished objects
  // first — they already are, above.
  public final Superstructure superstructure = new Superstructure(elevator, arm);
  public final Leds leds = new Leds(superstructure::getState); // reads it; drives nothing
  public final Flywheel flywheel = new Flywheel();

  // The power budget, as tunables (see Tuning), under Power/ beside the readings it's
  // about: one winding cap every mechanism motor shares, each motor's slice of the
  // battery, and the line that counts as a brownout. A change to any limit is sent to
  // every mechanism at once, because each motor takes its two limits together.
  private final Supplier<Current> m_statorLimit =
      Tuning.value("Power/StatorLimit", PowerConstants.kStatorLimit, Amps, this::sendCurrentLimits);
  private final Supplier<Current> m_elevatorSupplyLimit = Tuning.value(
      "Power/ElevatorSupplyLimit", PowerConstants.kElevatorSupplyLimit,
      Amps, this::sendCurrentLimits);
  private final Supplier<Current> m_armPivotSupplyLimit = Tuning.value(
      "Power/ArmPivotSupplyLimit", PowerConstants.kArmPivotSupplyLimit,
      Amps, this::sendCurrentLimits);
  private final Supplier<Current> m_armRollerSupplyLimit = Tuning.value(
      "Power/ArmRollerSupplyLimit", PowerConstants.kArmRollerSupplyLimit,
      Amps, this::sendCurrentLimits);
  private final Supplier<Current> m_flywheelSupplyLimit = Tuning.value(
      "Power/FlywheelSupplyLimit", PowerConstants.kFlywheelSupplyLimit,
      Amps, this::sendCurrentLimits);
  private final Supplier<Voltage> m_brownoutVoltage =
      Tuning.value("Power/BrownoutVoltage", PowerConstants.kBrownoutVoltage, Volts);
  private final Supplier<Voltage> m_lowBatteryVoltage =
      Tuning.value("Power/LowBatteryVoltage", PowerConstants.kLowBatteryVoltage, Volts);

  /** Not an error: the robot works fine on a low battery, right up until it doesn't. */
  private final Alert m_lowBattery = new Alert(
      "Power/LowBattery", "Battery is low — swap it before the next match", Level.MEDIUM);

  /**
   * This function is run when the robot is first started up and should be used for any
   * initialization code.
   */
  public Robot() {
    Scheduler.getDefault().addEventListener(this::logCommandStart);
    // Once, for the whole program. The markers now ask the superstructure for
    // things, read the pose and the wheels' speed, so they need all three —
    // already built, above.
    Autos.registerEventTriggers(superstructure, drivetrain, localizer);

    // Motion that belongs to a state, bound to being in it. No guard here:
    // being in the state at all means the state machine already said yes. The
    // moment the state changes, whileTrue cancels the old motion. HOLDING has
    // none — the elevator and arm are already where they need to be. These are
    // made here, not in an opmode, so they hold in every opmode there is.
    //
    // "And enabled" keeps the motion alive across a disable. Disabling cancels
    // every command that moves a mechanism, and a state that didn't change
    // gives whileTrue no new edge to start from. This way, enabling the robot
    // is that edge.
    superstructure.inState(SuperstructureState.INTAKING)
        .and(RobotState::isEnabled)
        .whileTrue(superstructure.intakeMotion());
    superstructure.inState(SuperstructureState.HANDOFF)
        .and(RobotState::isEnabled)
        .whileTrue(superstructure.handoffMotion());
    superstructure.inState(SuperstructureState.SCORING)
        .and(RobotState::isEnabled)
        .whileTrue(superstructure.scoreMotion());
    superstructure.inState(SuperstructureState.IDLE)
        .and(RobotState::isEnabled)
        .whileTrue(superstructure.idleMotion());

    // Vision now checks its simulated eyesight against ground truth, not
    // against its own guess — the fix Lesson 15 admitted it was missing.
    frontCamera = LimelightPoseProvider.makeCamera(
        VisionConstants.kFrontCameraName, VisionConstants.kFrontRobotToCamera, drivetrain::getSimulatedPose);
    backCamera = LimelightPoseProvider.makeCamera(
        VisionConstants.kBackCameraName, VisionConstants.kBackRobotToCamera, drivetrain::getSimulatedPose);
    localizer.addProvider(frontCamera);
    localizer.addProvider(backCamera);

    // Where was the robot set down at power-on? The simulator knows, because
    // it put the chassis at kSimStartingPose; a real robot doesn't. Recorded
    // like any reading, so a replay starts the estimate wherever the run did.
    StartingPlacementAutoLogged placement = new StartingPlacementAutoLogged();
    if (Constants.kCurrentMode == Constants.Mode.SIM) {
      placement.known = true;
      placement.pose = DriveConstants.kSimStartingPose;
    }
    Logger.processInputs("StartingPlacement", placement);
    if (placement.known) {
      localizer.resetPose(placement.pose); // instead of guessing (0, 0, 0°)
    }

    // The path autos. Every one is the same opmode with a different path and
    // a different idea of what to do along it, so each is one line here
    // instead of a class of its own. The lambda builds the opmode when the
    // Driver Station selects it, just as an annotated class would be built.
    addOpMode(RobotMode.AUTONOMOUS, "Two Corners", "Paths",
        () -> new PathAuto(this, "TwoCorners", path -> Autos.followPath(pathBuilder, path)));
    addOpMode(RobotMode.AUTONOMOUS, "Far Side", "Paths",
        () -> new PathAuto(this, "FarSide", path -> Autos.followPath(pathBuilder, path)));
    addOpMode(RobotMode.AUTONOMOUS, "Aim While Driving", "Paths",
        () -> new PathAuto(this, "AimWhileDriving", path -> Autos.followPath(pathBuilder, path)));
    addOpMode(RobotMode.AUTONOMOUS, "Pick Up", "Paths",
        () -> new PathAuto(this, "PickUp",
            path -> Autos.followPathAndScore(pathBuilder, path, superstructure)));
    // Not a drawn path, so it has its own opmode class, but registered the same
    // way: an annotated class would be found by the scan, and this one isn't.
    addOpMode(RobotMode.AUTONOMOUS, "Drive To Pose", "Poses", () -> new RobotAutoDriveToPose(this));
    // The list went to the Driver Station before this constructor ran, with
    // only the annotated classes on it. Send it again with these added.
    publishOpModes();
  }

  /** Tells AdvantageKit where readings come from and where results go, then starts it. */
  private void startLogging() {
    if (Constants.kCurrentMode == Constants.Mode.REPLAY) {
      // Replay: every reading comes from a saved log, and the code runs as fast
      // as it can instead of once every 20 ms.
      setUseTiming(false);
      String logPath = LogFileUtil.findReplayLog();
      Logger.setReplaySource(new WPILOGReader(logPath));
      // What the code works out this time goes to a new file beside it, ending in _sim.
      Logger.addDataReceiver(new WPILOGWriter(LogFileUtil.addPathSuffix(logPath, "_sim")));
    } else {
      // A real robot, or a fresh simulation: publish live, and save it all to a file.
      Logger.addDataReceiver(new NT4Publisher());
      Logger.addDataReceiver(new WPILOGWriter());
      DataLogManager.start(); // still saves everything else that's published, like the field widget
    }
    Logger.start();
  }

  /** This function is called exactly once when the DS first connects. */
  @Override
  public void driverStationConnected() {}

  /** Runs every tick, no matter which opmode is selected or whether the robot is enabled. */
  @Override
  public void robotPeriodic() {
    Scheduler.getDefault().run();

    // The battery's voltage is a reading, like a sensor's, so it's recorded as
    // one: a replay gets the voltage the robot really had, not a fresh guess.
    PowerReadingsAutoLogged power = new PowerReadingsAutoLogged();
    power.batteryVolts = RobotController.getBatteryVoltage();
    Logger.processInputs("Power", power);
    Logger.recordOutput("Power/TotalCurrentAmps", getTotalCurrentAmps());
    // Compared against the threshold here rather than read from a flag, so the
    // answer is the same on a robot and in simulation, and you choose the line.
    Logger.recordOutput(
        "Power/BrownedOut", power.batteryVolts < m_brownoutVoltage.get().in(Volts));
    // The robot's, not any subsystem's: nothing smaller knows about it. Only
    // judged while disabled, because a battery under load always reads low;
    // what says it's flat is the voltage at rest.
    m_lowBattery.set(
        RobotState.isDisabled() && power.batteryVolts < m_lowBatteryVoltage.get().in(Volts));
  }

  /** Send every mechanism its current limits; runs whenever SimGUI changes one of them. */
  private void sendCurrentLimits() {
    elevator.setCurrentLimits(m_statorLimit.get(), m_elevatorSupplyLimit.get());
    arm.setCurrentLimits(m_statorLimit.get(), m_armPivotSupplyLimit.get(), m_armRollerSupplyLimit.get());
    flywheel.setCurrentLimits(m_statorLimit.get(), m_flywheelSupplyLimit.get());
  }

  /**
   * No single mechanism knows what the others are drawing — this is the one
   * place that can add all three up.
   */
  private double getTotalCurrentAmps() {
    return elevator.getSupplyCurrentAmps() + arm.getSupplyCurrentAmps() + flywheel.getSupplyCurrentAmps();
  }

  private void logCommandStart(SchedulerEvent event) {
    if (event instanceof SchedulerEvent.Scheduled scheduled) {
      for (Mechanism mechanism : scheduled.command().requirements()) {
        Logger.recordOutput(mechanism.getName() + "/CurrentCommand", scheduled.command().name());
      }
    }
  }

  /** Runs every tick, but only while the code is running in simulation. */
  @Override
  public void simulationPeriodic() {
    // Empty since Lesson 13 moved every mechanism's physics inside its own IO
    // implementation. The battery doesn't fit that pattern — no single
    // mechanism owns it, and every one of them changes it — so it's the
    // first thing since then with a real reason to live here.
    RoboRioSim.setVInVoltage(BatterySim.calculateDefaultBatteryLoadedVoltage(getTotalCurrentAmps()));
  }

  /**
   * This function is called periodically anytime when no opmode is selected, including when the
   * Driver Station is disconnected.
   */
  @Override
  public void nonePeriodic() {}
}
