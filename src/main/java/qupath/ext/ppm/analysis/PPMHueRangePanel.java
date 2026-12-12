package qupath.ext.ppm.analysis;

import java.util.function.Consumer;
import javafx.animation.PauseTransition;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;
import javafx.util.Duration;
import qupath.ext.ppm.PPMPreferences;
import qupath.ext.ppm.ui.PpmStyle;

/**
 * JavaFX control panel for the PPM hue range filter overlay and detection creation.
 *
 * <p>Provides sliders for angle range, saturation/value thresholds, and
 * overlay appearance controls. Changes are debounced and trigger
 * recomputation of the overlay via a callback.</p>
 *
 * <p>Also provides controls for creating QuPath detection objects from the
 * current angle range at a specified resolution level.</p>
 */
public class PPMHueRangePanel extends VBox {

    private static final double DEBOUNCE_MS = 400;
    private static final double HUE_BAR_WIDTH = 280;
    private static final double HUE_BAR_HEIGHT = 20;

    private final Slider angleLowSlider;
    private final Slider angleHighSlider;
    private final Slider saturationSlider;
    private final Slider valueSlider;
    private final Slider opacitySlider;
    private final Slider minIntensitySlider;
    private final ColorPicker colorPicker;
    private final Label statsLabel;
    private final Label angleLowValueLabel;
    private final Label angleHighValueLabel;
    private final Label satValueLabel;
    private final Label valValueLabel;
    private final Label minIntValueLabel;
    private final Label opacityValueLabel;

    // Detection creation controls
    private final ComboBox<String> downsampleCombo;
    private final Spinner<Double> minAreaSpinner;
    private final Button createDetectionsButton;

    private final PauseTransition debounce;

    private final Canvas hueBar;
    private final CheckBox showOverlayBox;

    private Runnable onParametersChanged;
    private Runnable onClear;
    private Runnable onCreateDetections;
    private Consumer<Boolean> onVisibilityChanged;
    private PPMCalibration calibration;

    public PPMHueRangePanel() {
        getStyleClass().add("q-body");
        setAlignment(Pos.TOP_LEFT);

        angleLowSlider = createSlider(0, 180, 0);
        angleLowSlider.setTooltip(new Tooltip("Lower bound of the angle range filter (0-180 deg).\n"
                + "Pixels with fiber orientation angles below this value are excluded."));
        angleHighSlider = createSlider(0, 180, 180);
        angleHighSlider.setTooltip(new Tooltip("Upper bound of the angle range filter (0-180 deg).\n"
                + "Pixels with fiber orientation angles above this value are excluded."));
        angleLowValueLabel = new Label("0");
        angleHighValueLabel = new Label("180");

        GridPane angleGrid = sliderGrid();
        Label lowLabel = new Label("Low:");
        lowLabel.setTooltip(new Tooltip("Lower bound of the angle range filter (0-180 deg)"));
        angleGrid.add(lowLabel, 0, 0);
        angleGrid.add(angleLowSlider, 1, 0);
        angleGrid.add(angleLowValueLabel, 2, 0);
        Label highLabel = new Label("High:");
        highLabel.setTooltip(new Tooltip("Upper bound of the angle range filter (0-180 deg)"));
        angleGrid.add(highLabel, 0, 1);
        angleGrid.add(angleHighSlider, 1, 1);
        angleGrid.add(angleHighValueLabel, 2, 1);

        angleLowValueLabel.setMinWidth(35);
        angleHighValueLabel.setMinWidth(35);

        // Hue spectrum bar (colored by calibration); follows the card's width
        hueBar = new Canvas(HUE_BAR_WIDTH, HUE_BAR_HEIGHT + 15);
        Pane hueBarHolder = new Pane(hueBar);
        hueBarHolder.setMinWidth(0);
        hueBarHolder.setPrefWidth(HUE_BAR_WIDTH);
        hueBarHolder.setMinHeight(HUE_BAR_HEIGHT + 15);
        hueBarHolder.setPrefHeight(HUE_BAR_HEIGHT + 15);
        hueBar.widthProperty().bind(hueBarHolder.widthProperty());
        hueBar.widthProperty().addListener((obs, o, n) -> drawHueBar());

        double satDefault = PPMPreferences.getSaturationThreshold();
        double valDefault = PPMPreferences.getValueThreshold();
        saturationSlider = createSlider(0, 1, satDefault);
        saturationSlider.setTooltip(new Tooltip("Minimum saturation threshold for valid pixels.\n"
                + "Pixels with saturation below this value are excluded."));
        valueSlider = createSlider(0, 1, valDefault);
        valueSlider.setTooltip(new Tooltip("Minimum brightness (value) threshold for valid pixels.\n"
                + "Pixels with brightness below this value are excluded."));
        satValueLabel = new Label(String.format("%.2f", satDefault));
        valValueLabel = new Label(String.format("%.2f", valDefault));

        GridPane threshGrid = sliderGrid();
        Label satLabel = new Label("Saturation:");
        satLabel.setTooltip(new Tooltip("Minimum saturation threshold for valid pixels"));
        threshGrid.add(satLabel, 0, 0);
        threshGrid.add(saturationSlider, 1, 0);
        threshGrid.add(satValueLabel, 2, 0);
        Label valLabel = new Label("Value:");
        valLabel.setTooltip(new Tooltip("Minimum brightness (value) threshold for valid pixels"));
        threshGrid.add(valLabel, 0, 1);
        threshGrid.add(valueSlider, 1, 1);
        threshGrid.add(valValueLabel, 2, 1);

        minIntensitySlider = createSlider(0, 255, 100);
        minIntensitySlider.setBlockIncrement(5);
        minIntensitySlider.setTooltip(new Tooltip("Minimum max(R,G,B) pixel intensity.\n"
                + "Excludes dark absorbing tissue (e.g. hematoxylin nuclei)\n"
                + "whose color comes from dye, not birefringence.\n"
                + "Set to 0 to disable. Default 100."));
        minIntValueLabel = new Label("100");
        Label minIntLabel = new Label("Min intensity:");
        minIntLabel.setTooltip(new Tooltip(
                "Minimum max(R,G,B) pixel intensity.\n" + "Excludes dark absorbing tissue. Set to 0 to disable."));
        threshGrid.add(minIntLabel, 0, 2);
        threshGrid.add(minIntensitySlider, 1, 2);
        threshGrid.add(minIntValueLabel, 2, 2);

        satValueLabel.setMinWidth(35);
        valValueLabel.setMinWidth(35);
        minIntValueLabel.setMinWidth(35);

        colorPicker = new ColorPicker(Color.LIME);
        colorPicker.setTooltip(new Tooltip("Choose the color used to highlight matching pixels.\n"
                + "This color is overlaid on the image at the specified opacity."));

        opacitySlider = createSlider(0, 1, 0.5);
        opacitySlider.setTooltip(new Tooltip("Opacity of the highlight overlay (0 = transparent, 1 = opaque)."));
        opacityValueLabel = new Label("0.50");

        GridPane appearGrid = sliderGrid();
        Label colorLabel = new Label("Color:");
        colorLabel.setTooltip(new Tooltip("Color used to highlight matching pixels in the overlay"));
        appearGrid.add(colorLabel, 0, 0);
        appearGrid.add(colorPicker, 1, 0);
        Label opacityLabel = new Label("Opacity:");
        opacityLabel.setTooltip(new Tooltip("Opacity of the highlight overlay (0 = transparent, 1 = opaque)"));
        appearGrid.add(opacityLabel, 0, 1);
        appearGrid.add(opacitySlider, 1, 1);
        appearGrid.add(opacityValueLabel, 2, 1);

        opacityValueLabel.setMinWidth(35);

        // Stats
        statsLabel = PpmStyle.mono(PpmStyle.note("Adjust sliders to filter by angle range"));
        // The canvas labels take the text color the stylesheet gives this label.
        statsLabel.textFillProperty().addListener((obs, o, n) -> drawHueBar());

        // Show/hide overlay checkbox
        showOverlayBox = new CheckBox("Show overlay");
        showOverlayBox.setSelected(true);
        showOverlayBox.setTooltip(
                new Tooltip("Toggle the hue range overlay on/off.\n" + "Uncheck to temporarily hide the overlay."));
        showOverlayBox.selectedProperty().addListener((obs, oldV, newV) -> {
            if (onVisibilityChanged != null) onVisibilityChanged.accept(newV);
        });

        // Clear button
        Button clearButton = new Button("Clear Overlay");
        clearButton.setTooltip(new Tooltip("Remove the hue range filter overlay from the viewer."));
        clearButton.setOnAction(e -> {
            if (onClear != null) onClear.run();
        });

        HBox overlayButtons = new HBox(12, showOverlayBox, clearButton);
        overlayButtons.setAlignment(Pos.CENTER_LEFT);

        // --- Object Creation Section ---
        downsampleCombo = new ComboBox<>();
        downsampleCombo.getItems().addAll("1x (full resolution)", "2x", "4x", "8x", "16x");
        downsampleCombo.setValue("4x");
        downsampleCombo.setMaxWidth(160);
        downsampleCombo.setTooltip(new Tooltip("Resolution level for detection creation.\n"
                + "Higher downsamples are faster but produce coarser objects.\n"
                + "4x is a good balance for most images."));

        minAreaSpinner = new Spinner<>(new SpinnerValueFactory.DoubleSpinnerValueFactory(0, 100000, 100, 50));
        minAreaSpinner.setEditable(true);
        minAreaSpinner.setMaxWidth(120);
        minAreaSpinner.setTooltip(new Tooltip("Minimum area in um^2 for created detections.\n"
                + "Objects smaller than this are filtered out as noise."));

        createDetectionsButton = new Button("Create Detections");
        createDetectionsButton.setTooltip(new Tooltip("Create detection objects for regions matching the current\n"
                + "angle range and threshold settings. If an annotation is\n"
                + "selected, detections are created within it. Otherwise,\n"
                + "the full image is processed."));
        createDetectionsButton.setOnAction(e -> {
            if (onCreateDetections != null) onCreateDetections.run();
        });

        GridPane detectGrid = sliderGrid();
        Label resLabel = new Label("Resolution:");
        resLabel.setTooltip(new Tooltip("Resolution level for detection creation.\n"
                + "Higher downsamples are faster but produce coarser objects."));
        detectGrid.add(resLabel, 0, 0);
        detectGrid.add(downsampleCombo, 1, 0);
        Label minAreaLabel = new Label("Min area (um^2):");
        minAreaLabel.setTooltip(new Tooltip("Minimum area in um^2 for created detections.\n"
                + "Objects smaller than this are filtered out as noise."));
        detectGrid.add(minAreaLabel, 0, 1);
        detectGrid.add(minAreaSpinner, 1, 1);

        HBox detectButtons = new HBox(8, createDetectionsButton);
        detectButtons.setAlignment(Pos.CENTER_LEFT);

        getChildren()
                .addAll(
                        PpmStyle.card("Angle Range (degrees)", "ion4-md-compass", angleGrid, hueBarHolder),
                        PpmStyle.card("Validity Thresholds", "ion4-md-funnel", threshGrid),
                        PpmStyle.card(
                                "Overlay Appearance", "ion4-md-color-palette", appearGrid, statsLabel, overlayButtons),
                        PpmStyle.card(
                                "Create Detection Objects", "ion4-md-add-circle-outline", detectGrid, detectButtons));

        // Debounce timer for overlay parameter changes
        debounce = new PauseTransition(Duration.millis(DEBOUNCE_MS));
        debounce.setOnFinished(e -> {
            if (onParametersChanged != null) onParametersChanged.run();
        });

        // Wire slider listeners
        angleLowSlider.valueProperty().addListener((obs, oldV, newV) -> {
            angleLowValueLabel.setText(String.valueOf(newV.intValue()));
            drawHueBar();
            debounce.playFromStart();
        });
        angleHighSlider.valueProperty().addListener((obs, oldV, newV) -> {
            angleHighValueLabel.setText(String.valueOf(newV.intValue()));
            drawHueBar();
            debounce.playFromStart();
        });
        saturationSlider.valueProperty().addListener((obs, oldV, newV) -> {
            satValueLabel.setText(String.format("%.2f", newV.doubleValue()));
            debounce.playFromStart();
        });
        valueSlider.valueProperty().addListener((obs, oldV, newV) -> {
            valValueLabel.setText(String.format("%.2f", newV.doubleValue()));
            debounce.playFromStart();
        });
        minIntensitySlider.valueProperty().addListener((obs, oldV, newV) -> {
            minIntValueLabel.setText(String.valueOf(newV.intValue()));
            debounce.playFromStart();
        });
        opacitySlider.valueProperty().addListener((obs, oldV, newV) -> {
            opacityValueLabel.setText(String.format("%.2f", newV.doubleValue()));
            debounce.playFromStart();
        });
        colorPicker.setOnAction(e -> debounce.playFromStart());
    }

    /** Sets the callback invoked when any overlay parameter changes (after debounce). */
    public void setOnParametersChanged(Runnable callback) {
        this.onParametersChanged = callback;
    }

    /** Sets the callback invoked when the Clear button is pressed. */
    public void setOnClear(Runnable callback) {
        this.onClear = callback;
    }

    /** Sets the callback invoked when the Create Detections button is pressed. */
    public void setOnCreateDetections(Runnable callback) {
        this.onCreateDetections = callback;
    }

    public float getAngleLow() {
        return (float) angleLowSlider.getValue();
    }

    public float getAngleHigh() {
        return (float) angleHighSlider.getValue();
    }

    public float getSaturationThreshold() {
        return (float) saturationSlider.getValue();
    }

    public float getValueThreshold() {
        return (float) valueSlider.getValue();
    }

    public int getMinRgbIntensity() {
        return (int) minIntensitySlider.getValue();
    }

    public double getOverlayOpacity() {
        return opacitySlider.getValue();
    }

    /** Returns the highlight color as a packed RGB int (no alpha). */
    public int getHighlightRGB() {
        Color c = colorPicker.getValue();
        int r = (int) (c.getRed() * 255);
        int g = (int) (c.getGreen() * 255);
        int b = (int) (c.getBlue() * 255);
        return (r << 16) | (g << 8) | b;
    }

    /** Returns the selected downsample factor for detection creation. */
    public double getDetectionDownsample() {
        String val = downsampleCombo.getValue();
        if (val == null) return 4.0;
        // Parse "4x" or "1x (full resolution)" -> extract leading number
        String num = val.replaceAll("[^0-9]", "");
        try {
            return Double.parseDouble(num);
        } catch (NumberFormatException e) {
            return 4.0;
        }
    }

    /** Returns the minimum area in um^2 for detection creation. */
    public double getMinAreaUm2() {
        return minAreaSpinner.getValue();
    }

    /** Enables or disables the Create Detections button (e.g., while processing). */
    public void setCreateDetectionsEnabled(boolean enabled) {
        createDetectionsButton.setDisable(!enabled);
    }

    /** Updates the stats display with current overlay results. */
    public void updateStats(int matchingPixels, int totalValidPixels) {
        if (totalValidPixels == 0) {
            statsLabel.setText("No valid pixels found");
            return;
        }
        double pct = 100.0 * matchingPixels / totalValidPixels;
        statsLabel.setText(String.format(
                "Matching: %,d / %,d valid pixels (%.1f%%)\n" + "Angle range: %.0f - %.0f deg (visible area)",
                matchingPixels, totalValidPixels, pct, angleLowSlider.getValue(), angleHighSlider.getValue()));
    }

    /** Sets the callback invoked when the show overlay checkbox changes. */
    public void setOnOverlayVisibilityChanged(Consumer<Boolean> callback) {
        this.onVisibilityChanged = callback;
    }

    /** Returns whether the overlay should be visible. */
    public boolean isOverlayVisible() {
        return showOverlayBox.isSelected();
    }

    /**
     * Sets the calibration used to render the hue spectrum bar.
     * Call this after constructing the panel to enable the hue visualization.
     */
    public void setCalibration(PPMCalibration cal) {
        this.calibration = cal;
        drawHueBar();
    }

    /** Draws the hue spectrum bar colored by the calibration's angle-to-hue mapping. */
    private void drawHueBar() {
        GraphicsContext gc = hueBar.getGraphicsContext2D();
        double w = hueBar.getWidth();
        gc.clearRect(0, 0, w, hueBar.getHeight());

        if (calibration == null) {
            gc.setFill(Color.gray(0.85));
            gc.fillRect(0, 0, w, HUE_BAR_HEIGHT);
            gc.setFill(Color.gray(0.3));
            gc.setFont(Font.font("System", 10));
            gc.fillText("No calibration loaded", 4, HUE_BAR_HEIGHT / 2 + 3);
            return;
        }

        // Draw hue spectrum: each column colored by the PPM hue at that angle
        for (int px = 0; px < (int) w; px++) {
            double angle = px * 180.0 / w;
            double hue = calibration.angleToHue(angle);
            // Ensure hue is in 0-1 range
            hue = ((hue % 1.0) + 1.0) % 1.0;
            gc.setFill(Color.hsb(hue * 360, 1.0, 1.0));
            gc.fillRect(px, 0, 1, HUE_BAR_HEIGHT);
        }

        // Dim areas outside the selected angle range
        double low = angleLowSlider.getValue();
        double high = angleHighSlider.getValue();
        double lowPx = low * w / 180.0;
        double highPx = high * w / 180.0;

        gc.setFill(Color.rgb(0, 0, 0, 0.6));
        if (low <= high) {
            gc.fillRect(0, 0, lowPx, HUE_BAR_HEIGHT);
            gc.fillRect(highPx, 0, w - highPx, HUE_BAR_HEIGHT);
        } else {
            // Wrap-around range: dim between high and low
            gc.fillRect(highPx, 0, lowPx - highPx, HUE_BAR_HEIGHT);
        }

        // Range marker lines
        gc.setStroke(Color.WHITE);
        gc.setLineWidth(2);
        gc.strokeLine(lowPx, 0, lowPx, HUE_BAR_HEIGHT);
        gc.strokeLine(highPx, 0, highPx, HUE_BAR_HEIGHT);

        // Degree labels, under the bar on the window background
        gc.setFill(PpmStyle.textColor(statsLabel));
        gc.setFont(Font.font("System", 10));
        for (int deg = 0; deg <= 180; deg += 45) {
            double x = deg * w / 180.0;
            String label = String.valueOf(deg);
            gc.setTextAlign(deg == 0 ? TextAlignment.LEFT : deg == 180 ? TextAlignment.RIGHT : TextAlignment.CENTER);
            gc.fillText(label, x, HUE_BAR_HEIGHT + 12);
        }
    }

    /**
     * A label / control / value grid: labels keep their full width, the middle column takes the
     * room that is left.
     */
    private static GridPane sliderGrid() {
        GridPane grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(6);
        ColumnConstraints label = new ColumnConstraints();
        label.setMinWidth(Region.USE_PREF_SIZE);
        ColumnConstraints control = new ColumnConstraints();
        control.setHgrow(Priority.ALWAYS);
        control.setMinWidth(60);
        ColumnConstraints value = new ColumnConstraints();
        value.setMinWidth(Region.USE_PREF_SIZE);
        grid.getColumnConstraints().addAll(label, control, value);
        return grid;
    }

    private static Slider createSlider(double min, double max, double value) {
        Slider slider = new Slider(min, max, value);
        slider.setPrefWidth(180);
        slider.setMinWidth(60);
        slider.setMaxWidth(Double.MAX_VALUE);
        slider.setBlockIncrement(1);
        return slider;
    }
}
