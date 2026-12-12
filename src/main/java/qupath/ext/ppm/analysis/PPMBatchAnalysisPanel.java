package qupath.ext.ppm.analysis;

import java.util.ArrayList;
import java.util.List;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import qupath.ext.ppm.PPMPreferences;
import qupath.ext.ppm.ui.PpmStyle;

/**
 * JavaFX panel for configuring batch PPM analysis.
 *
 * <p>Shows a checklist of discovered PPM analysis sets, analysis type selection,
 * and perpendicularity parameters. The user selects which sets to analyze and
 * clicks "Run".</p>
 *
 * @author Mike Nelson
 * @since 1.0
 */
public class PPMBatchAnalysisPanel extends VBox {

    /**
     * Represents a discovered PPM analysis set in the checklist.
     */
    public static class AnalysisSetItem {
        public final String displayName;
        public final String imageName;
        public final int imageCollection;
        public final String sampleName;
        public final String annotationName;
        public final String calibrationPath;
        public final boolean hasBiref;
        public final int annotationCount;
        public boolean selected;

        public AnalysisSetItem(
                String displayName,
                String imageName,
                int imageCollection,
                String sampleName,
                String annotationName,
                String calibrationPath,
                boolean hasBiref,
                int annotationCount) {
            this.displayName = displayName;
            this.imageName = imageName;
            this.imageCollection = imageCollection;
            this.sampleName = sampleName;
            this.annotationName = annotationName;
            this.calibrationPath = calibrationPath;
            this.hasBiref = hasBiref;
            this.annotationCount = annotationCount;
            this.selected = true;
        }
    }

    private final List<AnalysisSetItem> items;
    private final List<CheckBox> checkBoxes = new ArrayList<>();

    // Analysis type
    private final CheckBox polarityCheck = new CheckBox("Polarity Plot (histogram + circular stats)");
    private final CheckBox perpCheck = new CheckBox("Surface Perpendicularity (simple + PS-TACS)");

    // Perpendicularity parameters
    private final ChoiceBox<String> boundaryClassChoice = new ChoiceBox<>();
    private final Spinner<Double> dilationSpinner;
    private final ChoiceBox<String> zoneModeChoice = new ChoiceBox<>();
    private final Spinner<Double> tacsThresholdSpinner;
    private final CheckBox fillHolesCheck = new CheckBox("Fill holes in boundary");

    // Callbacks
    private Runnable onRun;
    private Runnable onCancel;

    /**
     * Creates the batch analysis panel.
     *
     * @param items discovered analysis sets to display in checklist
     * @param availableClasses annotation classes available for perpendicularity boundary
     */
    public PPMBatchAnalysisPanel(List<AnalysisSetItem> items, List<String> availableClasses) {
        this.items = items;

        // --- Analysis set checklist ---

        HBox checkAllBox = new HBox(8);
        Button checkAll = new Button("Check All");
        Button checkNone = new Button("Check None");
        checkAll.setOnAction(e -> setAllChecked(true));
        checkNone.setOnAction(e -> setAllChecked(false));
        checkAllBox.getChildren().addAll(checkAll, checkNone);

        VBox checklistContent = new VBox(4);
        for (AnalysisSetItem item : items) {
            CheckBox cb = new CheckBox(item.displayName);
            cb.setWrapText(true);
            cb.setMnemonicParsing(false);
            cb.setMaxWidth(Double.MAX_VALUE);
            cb.setSelected(item.selected);
            cb.selectedProperty().addListener((obs, old, val) -> item.selected = val);
            checkBoxes.add(cb);
            checklistContent.getChildren().add(cb);
        }

        // --- Analysis type selection ---

        polarityCheck.setSelected(true);
        polarityCheck.setTooltip(
                new Tooltip("Generate polarity plots with fiber orientation histograms and circular statistics.\n"
                        + "Produces mean angle, circular variance, and directional distribution for each annotation."));
        perpCheck.setSelected(false);
        perpCheck.setTooltip(new Tooltip("Compute fiber perpendicularity relative to an annotation boundary.\n"
                + "Calculates both simple perpendicularity and PS-TACS (Tumor-Associated\n"
                + "Collagen Signatures) classification based on fiber-boundary angles."));

        // --- Perpendicularity parameters ---
        GridPane perpGrid = new GridPane();
        perpGrid.setHgap(10);
        perpGrid.setVgap(6);
        ColumnConstraints labelColumn = new ColumnConstraints();
        labelColumn.setMinWidth(Region.USE_PREF_SIZE);
        perpGrid.getColumnConstraints().add(labelColumn);

        int row = 0;

        Label boundaryLabel = new Label("Boundary class:");
        boundaryLabel.setTooltip(
                new Tooltip("Annotation class that defines the boundary for perpendicularity analysis"));
        perpGrid.add(boundaryLabel, 0, row);
        boundaryClassChoice.getItems().addAll(availableClasses);
        if (!availableClasses.isEmpty()) {
            boundaryClassChoice.setValue(availableClasses.get(0));
        }
        boundaryClassChoice.setTooltip(
                new Tooltip(
                        "Select the annotation class that defines the boundary for perpendicularity analysis.\n"
                                + "Fiber angles will be measured relative to the nearest edge of annotations with this class."));
        perpGrid.add(boundaryClassChoice, 1, row);
        row++;

        Label dilationLabel = new Label("Dilation (um):");
        dilationLabel.setTooltip(new Tooltip("Distance from the boundary within which fibers are analyzed"));
        perpGrid.add(dilationLabel, 0, row);
        dilationSpinner = new Spinner<>(
                new SpinnerValueFactory.DoubleSpinnerValueFactory(1, 500, PPMPreferences.getDilationUm(), 5));
        dilationSpinner.setEditable(true);
        dilationSpinner.setTooltip(new Tooltip("Range: 1-500 um. Distance from the boundary within which\n"
                + "fibers are analyzed for TACS classification.\n\n"
                + "Increase for broad stromal regions; decrease for tight\n"
                + "peri-tumoral analysis near the boundary."));
        perpGrid.add(dilationSpinner, 1, row);
        row++;

        Label zoneModeLabel = new Label("Zone mode:");
        zoneModeLabel.setTooltip(new Tooltip("Which side of the boundary to analyze (outside, inside, or both)"));
        perpGrid.add(zoneModeLabel, 0, row);
        zoneModeChoice.getItems().addAll("outside", "inside", "both");
        zoneModeChoice.setValue("outside");
        zoneModeChoice.setTooltip(new Tooltip("Which side of the boundary to analyze:\n"
                + "  'outside' - stroma outside the boundary (most common)\n"
                + "  'inside' - tissue inside the boundary annotation\n"
                + "  'both' - fibers on both sides of the boundary\n\n"
                + "For tumor/stroma boundaries, 'outside' analyzes the\n"
                + "peri-tumoral stroma where TACS patterns are most relevant."));
        perpGrid.add(zoneModeChoice, 1, row);
        row++;

        Label tacsLabel = new Label("TACS threshold (deg):");
        tacsLabel.setTooltip(new Tooltip("Angle cutoff for TACS classification (5-85 deg)"));
        perpGrid.add(tacsLabel, 0, row);
        tacsThresholdSpinner = new Spinner<>(
                new SpinnerValueFactory.DoubleSpinnerValueFactory(5, 85, PPMPreferences.getTacsThresholdDeg(), 5));
        tacsThresholdSpinner.setEditable(true);
        tacsThresholdSpinner.setTooltip(new Tooltip("Range: 5-85 degrees. Angle cutoff for TACS classification.\n"
                + "Fibers within this angle of perpendicular -> TACS-3.\n"
                + "Fibers within this angle of parallel -> TACS-2.\n\n"
                + "Lower values = stricter classification (fewer fibers classified).\n"
                + "30 deg is a common default for collagen alignment studies."));
        perpGrid.add(tacsThresholdSpinner, 1, row);
        row++;

        fillHolesCheck.setSelected(true);
        fillHolesCheck.setTooltip(new Tooltip("Fill internal holes in the boundary annotation before\n"
                + "computing perpendicularity. Enable (default) to treat the\n"
                + "boundary as a solid region. Disable only if the holes are\n"
                + "intentional features to analyze around."));
        perpGrid.add(fillHolesCheck, 0, row, 2, 1);

        // Enable/disable perp params based on checkbox
        perpGrid.disableProperty().bind(perpCheck.selectedProperty().not());

        VBox body = PpmStyle.body(
                PpmStyle.card("Analysis Sets", "ion4-md-images", checkAllBox, checklistContent),
                PpmStyle.card("Analysis Types", "ion4-md-analytics", polarityCheck, perpCheck),
                PpmStyle.card("Perpendicularity Parameters", "ion4-md-options", perpGrid));

        // --- Buttons ---
        Button runButton = new Button("Run Batch Analysis");
        Button cancelButton = new Button("Cancel");
        runButton.setDefaultButton(true);

        runButton.setOnAction(e -> {
            if (onRun != null) onRun.run();
        });
        cancelButton.setOnAction(e -> {
            if (onCancel != null) onCancel.run();
        });

        VBox.setVgrow(this, Priority.ALWAYS);
        getChildren().addAll(PpmStyle.scroll(body), PpmStyle.actions(cancelButton, runButton));
    }

    // --- Accessors ---

    public List<AnalysisSetItem> getSelectedItems() {
        List<AnalysisSetItem> selected = new ArrayList<>();
        for (AnalysisSetItem item : items) {
            if (item.selected) selected.add(item);
        }
        return selected;
    }

    public boolean isPolaritySelected() {
        return polarityCheck.isSelected();
    }

    public boolean isPerpendicularitySelected() {
        return perpCheck.isSelected();
    }

    public String getBoundaryClass() {
        return boundaryClassChoice.getValue();
    }

    public double getDilationUm() {
        return dilationSpinner.getValue();
    }

    public String getZoneMode() {
        return zoneModeChoice.getValue();
    }

    public double getTacsThreshold() {
        return tacsThresholdSpinner.getValue();
    }

    public boolean getFillHoles() {
        return fillHolesCheck.isSelected();
    }

    public void setOnRun(Runnable onRun) {
        this.onRun = onRun;
    }

    public void setOnCancel(Runnable onCancel) {
        this.onCancel = onCancel;
    }

    private void setAllChecked(boolean checked) {
        for (CheckBox cb : checkBoxes) {
            cb.setSelected(checked);
        }
    }
}
