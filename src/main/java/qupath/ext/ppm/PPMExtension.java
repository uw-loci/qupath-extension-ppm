package qupath.ext.ppm;

import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.layout.Region;
import javafx.stage.Modality;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import qupath.ext.ppm.analysis.PPMBackPropagationWorkflow;
import qupath.ext.ppm.analysis.PPMBatchAnalysisWorkflow;
import qupath.ext.ppm.analysis.PPMHueRangeWorkflow;
import qupath.ext.ppm.analysis.PPMPerpendicularityWorkflow;
import qupath.ext.ppm.analysis.PPMPolarityPlotWorkflow;
import qupath.ext.ppm.service.ApposePPMService;
import qupath.ext.ppm.ui.PpmStyle;
import qupath.ext.ppm.ui.PythonConsoleWindow;
import qupath.ext.ppm.ui.SetupEnvironmentDialog;
import qupath.lib.common.GeneralTools;
import qupath.lib.common.Version;
import qupath.lib.gui.QuPathGUI;
import qupath.lib.gui.extensions.GitHubProject;
import qupath.lib.gui.extensions.QuPathExtension;

/**
 * QuPath extension entry point for PPM image analysis tools.
 *
 * <p>This extension provides analysis-only functionality: hue range filtering,
 * polarity plots, surface perpendicularity, batch analysis, and annotation
 * back-propagation. It does NOT register a modality handler -- QPSC owns the
 * PPM hardware handler (rotation, calibration, acquisition).</p>
 *
 * <p>Analysis menus are added under Extensions > PPM Analysis so they are
 * always available, even on workstations without microscope hardware.</p>
 */
public class PPMExtension implements QuPathExtension, GitHubProject {

    private static final Logger logger = LoggerFactory.getLogger(PPMExtension.class);

    private static final String EXTENSION_NAME = "PPM Analysis Extension";
    private static final String EXTENSION_DESCRIPTION = "Polarized light microscopy (PPM) image analysis for QuPath. "
            + "Provides hue range filtering, polarity plots, surface perpendicularity, "
            + "and batch analysis tools for PPM images.";
    private static final Version EXTENSION_QUPATH_VERSION = Version.parse("v0.7.0");
    private static final GitHubRepo EXTENSION_REPOSITORY =
            GitHubRepo.create(EXTENSION_NAME, "uw-loci", "qupath-extension-ppm");

    // Sentinel class used to probe whether QPSC is on the classpath. Every analysis
    // workflow in this extension imports ImageMetadataManager, so if it cannot be
    // resolved none of the menu items would work and clicking them would throw a
    // NoClassDefFoundError that ends up in QuPath's uncaught-exception handler
    // instead of in front of the user.
    static final String QPSC_SENTINEL_CLASS = "qupath.ext.qpsc.utilities.ImageMetadataManager";
    // Present only in QPSC 0.15.0 and later, which carry the shared window styling. Every PPM
    // window is built with that kit, so an older QPSC cannot run them.
    static final String QPSC_STYLE_CLASS = "qupath.ext.qpsc.ui.style.QpscStyle";
    private static final String QPSC_CATALOG_URL = "https://github.com/uw-loci/qupath-catalog-qpsc";
    private static final String QPSC_RELEASES_URL = "https://github.com/uw-loci/qupath-extension-qpsc/releases";

    @Override
    public String getName() {
        return EXTENSION_NAME;
    }

    @Override
    public String getDescription() {
        return EXTENSION_DESCRIPTION;
    }

    @Override
    public Version getQuPathVersion() {
        return EXTENSION_QUPATH_VERSION;
    }

    @Override
    public GitHubRepo getRepository() {
        return EXTENSION_REPOSITORY;
    }

    @Override
    public void installExtension(QuPathGUI qupath) {
        // Expose the Python environment location in QuPath's Preferences.
        PPMPreferences.installPreferencePane(qupath);
        String extVersion = GeneralTools.getPackageVersion(PPMExtension.class);
        logger.info("Installing PPM Analysis extension v{}", extVersion != null ? extVersion : "dev");

        // Every analysis workflow links against QPSC utility classes (ImageMetadataManager,
        // DocumentationHelper, AffineTransformManager, ForwardPropagationWorkflow). If QPSC
        // is not installed, the menu items would silently throw NoClassDefFoundError when
        // clicked. Detect the missing dependency up front and surface a clear message.
        QpscStatus qpsc = probeQpsc(PPMExtension.class.getClassLoader());
        if (qpsc == QpscStatus.MISSING) {
            logger.error(
                    "QPSC extension not found on classpath (probed {}). "
                            + "PPM Analysis menus will be replaced with an install-QPSC placeholder.",
                    QPSC_SENTINEL_CLASS);
            installMissingDependencyMenu(qupath);
            Platform.runLater(PPMExtension::showMissingQPSCDialog);
            return;
        }
        if (qpsc == QpscStatus.NO_WINDOW_KIT) {
            String qpscVersion = installedQpscVersion();
            logger.error(
                    "QPSC {} is installed but lacks the window styling PPM Analysis needs (probed {}). "
                            + "PPM Analysis menus will be replaced with an update-QPSC placeholder.",
                    qpscVersion,
                    QPSC_STYLE_CLASS);
            installUpdateQpscMenu(qupath, qpscVersion);
            Platform.runLater(() -> showOutdatedQPSCDialog(qpscVersion));
            return;
        }
        // PPM's windows use QPSC's stylesheet, window kit and modality cue.
        PpmStyle.registerFamily();

        // Add analysis menus under Extensions > PPM Analysis
        Menu extensionsMenu = qupath.getMenu("Extensions", true);
        Menu ppmMenu = new Menu("PPM Analysis");

        ppmMenu.getItems()
                .addAll(
                        createMenuItem("PPM Hue Range Filter...", PPMHueRangeWorkflow::run),
                        createMenuItem("PPM Polarity Plot...", PPMPolarityPlotWorkflow::run),
                        createMenuItem("Surface Perpendicularity...", PPMPerpendicularityWorkflow::run),
                        createMenuItem("Batch PPM Analysis...", PPMBatchAnalysisWorkflow::run),
                        createMenuItem("Back-Propagate Annotations...", PPMBackPropagationWorkflow::run),
                        new SeparatorMenuItem(),
                        createMenuItem("PPM Analysis Environment...", PPMExtension::showManageEnvironmentDialog),
                        createMenuItem(
                                "Python Console...",
                                () -> PythonConsoleWindow.getInstance().show()));

        extensionsMenu.getItems().add(ppmMenu);

        logger.info("PPM Analysis menus registered under Extensions > PPM Analysis");
    }

    /** What the startup probe found of QPSC. */
    enum QpscStatus {
        /** QPSC with the window kit: PPM installs its menus. */
        OK,
        /** No QPSC at all. */
        MISSING,
        /** A QPSC without the window kit (0.14.0 or older): PPM cannot build its windows. */
        NO_WINDOW_KIT
    }

    /**
     * Checks that QPSC, and QPSC's window kit, can be loaded. This is the guard that keeps PPM
     * from installing menus whose windows would fail with NoClassDefFoundError; it tests for the
     * classes themselves, so it holds whatever version number QPSC carries.
     *
     * @param loader the class loader PPM's classes resolve QPSC through
     * @return what was found
     */
    static QpscStatus probeQpsc(ClassLoader loader) {
        if (!isClassAvailable(QPSC_SENTINEL_CLASS, loader)) {
            return QpscStatus.MISSING;
        }
        if (!isClassAvailable(QPSC_STYLE_CLASS, loader)) {
            return QpscStatus.NO_WINDOW_KIT;
        }
        return QpscStatus.OK;
    }

    private static boolean isClassAvailable(String className, ClassLoader loader) {
        try {
            // initialize=false so we don't run QPSC's static initializers as a side-effect
            // of the probe -- we just want to know whether the class is resolvable.
            Class.forName(className, false, loader);
            return true;
        } catch (ClassNotFoundException | NoClassDefFoundError e) {
            return false;
        }
    }

    /** The installed QPSC's version from its jar manifest, or "unknown". */
    private static String installedQpscVersion() {
        try {
            Class<?> c = Class.forName(QPSC_SENTINEL_CLASS, false, PPMExtension.class.getClassLoader());
            String v = GeneralTools.getPackageVersion(c);
            return v == null || v.isBlank() ? "unknown" : v;
        } catch (ClassNotFoundException | NoClassDefFoundError | RuntimeException e) {
            return "unknown";
        }
    }

    private static void installUpdateQpscMenu(QuPathGUI qupath, String qpscVersion) {
        Menu extensionsMenu = qupath.getMenu("Extensions", true);
        Menu ppmMenu = new Menu("PPM Analysis");
        MenuItem updateItem = new MenuItem("Update QPSC extension (required)...");
        updateItem.setOnAction(e -> showOutdatedQPSCDialog(qpscVersion));
        ppmMenu.getItems().add(updateItem);
        extensionsMenu.getItems().add(ppmMenu);
    }

    private static void showOutdatedQPSCDialog(String qpscVersion) {
        String msg = "PPM Analysis needs a newer QPSC extension.\n\n"
                + "The installed QPSC (version " + qpscVersion + ") does not include the window "
                + "styling that this version of PPM Analysis is built on. PPM Analysis needs QPSC "
                + "0.15.0 or later.\n\n"
                + "To fix this:\n"
                + "  1. Open Extensions > Manage extensions.\n"
                + "  2. Update \"QuPath Scope (QPSC)\" from the QPSC catalog:\n"
                + "       " + QPSC_CATALOG_URL + "\n"
                + "  3. Restart QuPath.\n\n"
                + "Or download the newest QPSC jar directly:\n"
                + "  " + QPSC_RELEASES_URL + "\n"
                + "and replace the old one in your QuPath extensions folder.";
        showStartupError("PPM Analysis - QPSC Update Needed", msg);
    }

    private static void installMissingDependencyMenu(QuPathGUI qupath) {
        Menu extensionsMenu = qupath.getMenu("Extensions", true);
        Menu ppmMenu = new Menu("PPM Analysis");
        MenuItem installItem = new MenuItem("Install QPSC extension (required)...");
        installItem.setOnAction(e -> showMissingQPSCDialog());
        ppmMenu.getItems().add(installItem);
        extensionsMenu.getItems().add(ppmMenu);
    }

    private static void showMissingQPSCDialog() {
        String msg = "PPM Analysis requires the QPSC extension, which is not installed.\n\n"
                + "All PPM analysis tools (hue range, polarity plot, perpendicularity, "
                + "batch analysis, back-propagation) depend on shared utilities that live "
                + "in QPSC.\n\n"
                + "To fix this:\n"
                + "  1. Open Extensions > Manage extensions.\n"
                + "  2. Add the QPSC catalog:\n"
                + "       " + QPSC_CATALOG_URL + "\n"
                + "  3. Install \"QuPath Scope (QPSC)\" from the catalog.\n"
                + "  4. Restart QuPath.\n\n"
                + "Or download the QPSC jar directly:\n"
                + "  " + QPSC_RELEASES_URL + "\n"
                + "and drop it into your QuPath extensions folder.\n\n"
                + "(On a workstation without a microscope, QPSC will warn about a missing "
                + "configuration at startup -- that is expected; PPM analysis menus will "
                + "still work.)";
        showStartupError("PPM Analysis - Missing Dependency", msg);
    }

    /**
     * An error shown while QuPath starts: owned by QuPath's window and non-modal, so it does not
     * block the rest of startup. Uses only JavaFX, because QPSC may be missing.
     */
    private static void showStartupError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message, ButtonType.OK);
        QuPathGUI gui = QuPathGUI.getInstance();
        if (gui != null && gui.getStage() != null) {
            alert.initOwner(gui.getStage());
        }
        alert.initModality(Modality.NONE);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.getDialogPane().setMinHeight(Region.USE_PREF_SIZE);
        alert.show();
    }

    private static MenuItem createMenuItem(String text, Runnable action) {
        MenuItem item = new MenuItem(text);
        item.setOnAction(e -> action.run());
        return item;
    }

    private static void showManageEnvironmentDialog() {
        ApposePPMService service = ApposePPMService.getInstance();
        QuPathGUI gui = QuPathGUI.getInstance();
        javafx.stage.Window owner = gui != null ? gui.getStage() : null;

        if (!ApposePPMService.isEnvironmentBuilt()) {
            SetupEnvironmentDialog dialog = new SetupEnvironmentDialog(owner, null);
            dialog.show();
            return;
        }

        String installed = service.getInstalledPpmVersion();
        String required = ApposePPMService.getRequiredPpmVersion();
        boolean compatible = service.isVersionCompatible();
        boolean available = service.isAvailable();

        StringBuilder msg = new StringBuilder();
        msg.append("Environment: ")
                .append(ApposePPMService.getEnvironmentPath())
                .append("\n\n");
        if (available) {
            msg.append("ppm_library version: ")
                    .append(installed != null ? installed : "unknown")
                    .append("\n");
            msg.append("Required version: >= ").append(required).append("\n");
            msg.append("Status: ")
                    .append(compatible ? "Ready" : "OUTDATED - rebuild recommended")
                    .append("\n");
        } else {
            msg.append("Status: Environment exists but service is not initialized.\n");
        }
        msg.append("\nRebuild will delete and reinstall the environment (~500 MB download).\n");
        msg.append("This is needed when ppm_library has been updated.");

        boolean rebuild = PpmStyle.confirm(false, "PPM Analysis Environment", msg.toString());
        if (!rebuild) return;

        try {
            service.shutdown();
            service.deleteEnvironment();
        } catch (Exception e) {
            logger.error("Failed to delete environment: {}", e.getMessage(), e);
            qupath.fx.dialogs.Dialogs.showErrorMessage(
                    "PPM Analysis Environment", "Failed to delete environment: " + e.getMessage());
            return;
        }

        SetupEnvironmentDialog dialog = new SetupEnvironmentDialog(owner, null);
        dialog.show();
    }
}
