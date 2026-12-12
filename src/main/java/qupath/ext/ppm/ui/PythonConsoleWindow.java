package qupath.ext.ppm.ui;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedList;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.TextArea;
import javafx.scene.control.ToolBar;
import javafx.scene.layout.BorderPane;
import javafx.scene.text.Font;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import qupath.lib.gui.QuPathGUI;

/**
 * Singleton JavaFX window displaying live Python process output from Appose.
 *
 * <p>Messages are buffered from the moment {@link #appendMessage(String)} is first called,
 * even before the window is created or shown. When the user opens the console,
 * all buffered history is immediately visible.
 *
 * <p>Thread safety: {@link #appendMessage(String)} can be called from any thread.
 * Messages are queued in a lock-free {@link ConcurrentLinkedQueue} and flushed
 * to the JavaFX TextArea via coalesced {@code Platform.runLater()} calls.
 *
 * <p><b>Wiring:</b> In {@code ApposePPMService}, the Appose {@code Service.debug()}
 * handler calls {@code PythonConsoleWindow.appendMessage(msg)} so all Python stderr
 * output appears here automatically.
 *
 * @author UW-LOCI
 * @since 0.1.2
 */
public class PythonConsoleWindow {

    private static final Logger logger = LoggerFactory.getLogger(PythonConsoleWindow.class);

    private static final int MAX_BUFFER_LINES = 10_000;
    private static final int TRIM_AMOUNT = 2_000;
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    /** Lock-free queue for messages from any thread. */
    private static final ConcurrentLinkedQueue<String> messageQueue = new ConcurrentLinkedQueue<>();

    /** Guards against scheduling multiple runLater calls when one is already pending. */
    private static final AtomicBoolean flushPending = new AtomicBoolean(false);

    /** Bounded buffer of formatted lines (accessed only on FX thread during flush). */
    private static final LinkedList<String> lineBuffer = new LinkedList<>();

    private static PythonConsoleWindow instance;

    private Stage stage;
    private TextArea textArea;
    private CheckBox autoScrollCheck;

    private PythonConsoleWindow() {
        // Private constructor - use getInstance()
    }

    /**
     * Gets the singleton instance, creating the window lazily.
     * Safe from any thread; the window is built on the FX thread when first shown.
     *
     * @return the console window instance
     */
    public static synchronized PythonConsoleWindow getInstance() {
        if (instance == null) {
            instance = new PythonConsoleWindow();
        }
        return instance;
    }

    /**
     * Appends a message to the console. Thread-safe -- can be called from any thread.
     *
     * <p>Messages are buffered immediately so no output is lost, even if the
     * console window has not yet been created or shown.
     *
     * @param msg the raw message from Python stderr (via Appose debug handler)
     */
    public static void appendMessage(String msg) {
        if (msg == null) return;

        // Format with a short timestamp prefix for quick visual scanning.
        String timestamp = LocalTime.now().format(TIME_FMT);
        String formatted = "[" + timestamp + "] " + msg;

        messageQueue.add(formatted);

        // Schedule a flush on the FX thread (coalesced -- at most one pending)
        if (flushPending.compareAndSet(false, true)) {
            Platform.runLater(PythonConsoleWindow::flushQueue);
        }
    }

    /**
     * Drains the message queue into the line buffer and updates the TextArea.
     * Called on the FX thread only.
     */
    private static void flushQueue() {
        flushPending.set(false);

        // Drain all pending messages into the line buffer
        String msg;
        while ((msg = messageQueue.poll()) != null) {
            lineBuffer.add(msg);
        }

        // Trim if buffer exceeds max
        if (lineBuffer.size() > MAX_BUFFER_LINES) {
            int toRemove = lineBuffer.size() - MAX_BUFFER_LINES + TRIM_AMOUNT;
            for (int i = 0; i < toRemove && !lineBuffer.isEmpty(); i++) {
                lineBuffer.removeFirst();
            }
        }

        // Update TextArea if the window exists
        if (instance != null && instance.textArea != null) {
            instance.rebuildTextArea();
        }
    }

    /**
     * Rebuilds the TextArea content from the line buffer.
     */
    private void rebuildTextArea() {
        StringBuilder sb = new StringBuilder();
        for (String line : lineBuffer) {
            sb.append(line).append('\n');
        }
        textArea.setText(sb.toString());

        if (autoScrollCheck != null && autoScrollCheck.isSelected()) {
            textArea.positionCaret(textArea.getLength());
        }
    }

    private void createWindow() {
        stage = new Stage();
        QuPathGUI qupathGui = QuPathGUI.getInstance();
        if (qupathGui != null && qupathGui.getStage() != null) {
            stage.initOwner(qupathGui.getStage());
        }
        stage.setTitle("PPM Analysis - Python Console");
        // About the Python environment, not a modality: neutral cue.
        PpmStyle.markNeutral(stage);
        stage.setWidth(800);
        stage.setHeight(500);

        // TextArea - monospace, read-only, no wrap
        textArea = new TextArea();
        textArea.setEditable(false);
        textArea.setWrapText(false);
        textArea.setFont(Font.font("monospace", 12));

        // Toolbar
        Button clearBtn = new Button("Clear");
        clearBtn.setOnAction(e -> {
            lineBuffer.clear();
            messageQueue.clear();
            textArea.clear();
        });

        autoScrollCheck = new CheckBox("Auto-scroll");
        autoScrollCheck.setSelected(true);

        Button saveBtn = new Button("Save to File...");
        saveBtn.setOnAction(e -> saveToFile());

        ToolBar toolbar = new ToolBar(clearBtn, autoScrollCheck, saveBtn);

        // Layout
        BorderPane root = new BorderPane();
        root.setTop(toolbar);
        root.setCenter(textArea);
        BorderPane.setMargin(textArea, new Insets(2));

        Scene scene = new Scene(root);
        stage.setScene(scene);

        // Hide on close instead of destroying
        stage.setOnCloseRequest(e -> {
            e.consume();
            stage.hide();
        });

        // Populate TextArea with any buffered messages
        if (!lineBuffer.isEmpty()) {
            rebuildTextArea();
        }
    }

    /**
     * Shows the console window, bringing it to front if already open.
     */
    public void show() {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(this::show);
            return;
        }
        if (stage == null) {
            createWindow(); // built on first show, on the FX thread, whichever thread fetched the instance
        }
        stage.show();
        stage.toFront();
    }

    /**
     * Saves the current buffer contents to a user-selected log file.
     */
    private void saveToFile() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Save Python Console Log");
        fileChooser.setInitialFileName("ppm_python_console.log");
        fileChooser
                .getExtensionFilters()
                .addAll(
                        new FileChooser.ExtensionFilter("Log files", "*.log"),
                        new FileChooser.ExtensionFilter("Text files", "*.txt"),
                        new FileChooser.ExtensionFilter("All files", "*.*"));

        File file = fileChooser.showSaveDialog(stage);
        if (file == null) return;

        try {
            StringBuilder sb = new StringBuilder();
            for (String line : lineBuffer) {
                sb.append(line).append(System.lineSeparator());
            }
            Files.writeString(file.toPath(), sb.toString(), StandardCharsets.UTF_8);
            logger.info("Python console log saved to: {}", file.getAbsolutePath());
        } catch (IOException ex) {
            logger.error("Failed to save console log: {}", ex.getMessage());
        }
    }
}
