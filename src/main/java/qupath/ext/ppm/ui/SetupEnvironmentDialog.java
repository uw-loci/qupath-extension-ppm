package qupath.ext.ppm.ui;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import qupath.ext.ppm.PPMPreferences;
import qupath.ext.ppm.service.ApposeEnvLocation;
import qupath.ext.ppm.service.ApposePPMService;

/**
 * Setup wizard dialog for first-time PPM analysis environment installation.
 *
 * <p>Guides the user through downloading and configuring the Python
 * environment with ppm_library and its dependencies (~500 MB).
 * Shows download warnings, environment location, and progress during installation.
 *
 * <p>Multi-state dialog: pre-setup confirmation -> in-progress -> complete or error (with retry).
 *
 * @author UW-LOCI
 * @since 0.1.2
 */
public class SetupEnvironmentDialog {

    private static final Logger logger = LoggerFactory.getLogger(SetupEnvironmentDialog.class);

    private final Stage stage;
    private final Runnable onComplete;

    // UI components shared across states
    private final VBox contentBox;
    private final HBox actionsBar;
    private Label statusLabel;
    private Label envPathLabel;

    /**
     * Creates a new setup dialog.
     *
     * @param owner      the owner window for modality (typically QuPath's primary stage)
     * @param onComplete callback invoked on successful setup completion (may be null)
     */
    public SetupEnvironmentDialog(Window owner, Runnable onComplete) {
        this.onComplete = onComplete;
        this.stage = new Stage();
        stage.setTitle("PPM Analysis Environment Setup");
        stage.initModality(Modality.APPLICATION_MODAL);
        if (owner != null) {
            stage.initOwner(owner);
        }
        stage.setResizable(false);
        PpmStyle.markNeutralOwnCue(stage);

        contentBox = PpmStyle.body();
        contentBox.setPrefWidth(520);
        actionsBar = PpmStyle.actions();
        buildPreSetupView();

        VBox root = new VBox(PpmStyle.neutralStripe("PPM Analysis Environment Setup", null), contentBox, actionsBar);
        Scene scene = new Scene(root);
        stage.setScene(scene);
    }

    /** Shows the dialog. */
    public void show() {
        stage.show();
    }

    /**
     * Before a first build started outside this window, asks to set up now and offers the
     * location. Call on the FX thread.
     *
     * @param owner owning window
     * @return true when the environment is already built or the user chose to build it
     */
    public static boolean confirmFirstBuild(Window owner) {
        if (ApposePPMService.isEnvironmentBuilt()) {
            return true;
        }
        boolean build = ApposeEnvLocation.confirmFirstBuild(
                owner, PPMPreferences::getEnvBaseDir, PPMPreferences::setEnvBaseDir, "about 500 MB", "Set up and run");
        if (!build) {
            logger.info("PPM environment setup declined; the analysis was not run");
        }
        return build;
    }

    /** Shows where the environment will be built, after a location change. */
    private void refreshStatus() {
        if (envPathLabel != null) {
            envPathLabel.setText(ApposePPMService.getEnvironmentPath().toString());
        }
    }

    // ==================== View States ====================

    private void buildPreSetupView() {
        contentBox.getChildren().clear();

        // Description
        Label descLabel = new Label("This will download and install the Python environment required for "
                + "PPM analysis (polarity plots, perpendicularity, batch analysis). "
                + "The environment includes ppm_library and all scientific dependencies.");
        descLabel.setWrapText(true);

        // Download warning
        Label downloadLabel = new Label("The initial download is approximately 500 MB. "
                + "Subsequent launches will reuse the cached environment.");
        downloadLabel.setWrapText(true);

        // Metered connection warning
        HBox meteredLabel = PpmStyle.inlineWarning("Not recommended on metered connections.");

        // Environment location: chosen here, before the first download
        Label envLocLabel = PpmStyle.withClass(new Label("Environment location:"), "q-card-title");

        javafx.scene.Node locationRow = ApposeEnvLocation.locationRow(
                stage, PPMPreferences::getEnvBaseDir, PPMPreferences::setEnvBaseDir, this::refreshStatus);

        Label envDirLabel = new Label("The environment folder:");
        envPathLabel = new Label();
        envPathLabel.setWrapText(true);
        PpmStyle.mono(PpmStyle.withClass(envPathLabel, "q-note"));
        envPathLabel.setPadding(new Insets(0, 0, 0, 8));
        refreshStatus();

        // Buttons
        Button beginButton = new Button("Begin Setup");
        beginButton.setDefaultButton(true);
        beginButton.setOnAction(e -> startSetup());

        Button cancelButton = new Button("Cancel");
        cancelButton.setCancelButton(true);
        cancelButton.setOnAction(e -> stage.close());

        actionsBar.getChildren().setAll(cancelButton, beginButton);

        contentBox
                .getChildren()
                .addAll(descLabel, downloadLabel, meteredLabel, envLocLabel, locationRow, envDirLabel, envPathLabel);
    }

    private void showInProgressView() {
        contentBox.getChildren().clear();

        Label inProgressLabel = new Label("Installing Python environment and dependencies...");

        statusLabel = new Label("Preparing...");
        statusLabel.setWrapText(true);

        ProgressBar progressBar = new ProgressBar(-1); // indeterminate
        progressBar.setMaxWidth(Double.MAX_VALUE);

        Button cancelButton = new Button("Cancel");
        cancelButton.setCancelButton(true);
        cancelButton.setOnAction(e -> stage.close());

        actionsBar.getChildren().setAll(cancelButton);
        contentBox.getChildren().addAll(inProgressLabel, statusLabel, progressBar);
        stage.sizeToScene();
    }

    private void showCompleteView() {
        contentBox.getChildren().clear();

        HBox completeLabel = PpmStyle.statusLine("ion4-md-checkmark-circle", "q-ok-icon", "Environment setup complete");

        Label detailLabel = new Label("The PPM analysis environment is ready. You can now use:\n"
                + "  - PPM Polarity Plot\n"
                + "  - Surface Perpendicularity\n"
                + "  - Batch PPM Analysis\n\n"
                + "Use the Python Console (in the PPM menu) to monitor "
                + "Python output during analysis.");
        detailLabel.setWrapText(true);

        Button closeButton = new Button("Close");
        closeButton.setDefaultButton(true);
        closeButton.setOnAction(e -> stage.close());

        actionsBar.getChildren().setAll(closeButton);
        contentBox.getChildren().addAll(completeLabel, detailLabel);
        stage.sizeToScene();
    }

    private void showErrorView(String errorMessage) {
        contentBox.getChildren().clear();

        HBox failedLabel = PpmStyle.statusLine("ion4-md-close-circle", "q-err-icon", "Environment setup failed");

        Label errorLabel = PpmStyle.mono(PpmStyle.note(errorMessage));

        Button retryButton = new Button("Retry");
        retryButton.setDefaultButton(true);
        retryButton.setOnAction(e -> startSetup());

        Button cancelButton = new Button("Cancel");
        cancelButton.setCancelButton(true);
        cancelButton.setOnAction(e -> stage.close());

        actionsBar.getChildren().setAll(cancelButton, retryButton);
        contentBox.getChildren().addAll(failedLabel, errorLabel);
        stage.sizeToScene();
    }

    // ==================== Setup Execution ====================

    private void startSetup() {
        showInProgressView();

        Thread setupThread = new Thread(
                () -> {
                    try {
                        ApposePPMService.getInstance()
                                .initialize(status -> Platform.runLater(() -> {
                                    if (statusLabel != null) {
                                        statusLabel.setText(status);
                                    }
                                }));

                        Platform.runLater(() -> {
                            showCompleteView();
                            if (onComplete != null) {
                                onComplete.run();
                            }
                        });
                    } catch (Exception e) {
                        logger.error("Environment setup failed", e);
                        Platform.runLater(() -> showErrorView(e.getMessage()));
                    }
                },
                "PPM-EnvironmentSetup");
        setupThread.setDaemon(true);
        setupThread.start();
    }
}
