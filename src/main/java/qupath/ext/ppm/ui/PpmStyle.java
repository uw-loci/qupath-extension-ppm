package qupath.ext.ppm.ui;

import java.util.Arrays;
import java.util.Objects;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.stage.Window;
import org.kordamp.ikonli.javafx.FontIcon;
import qupath.ext.qpsc.ui.style.Card;
import qupath.ext.qpsc.ui.style.ModalityBand;
import qupath.ext.qpsc.ui.style.ModalityIdentity;
import qupath.ext.qpsc.ui.style.ModalityStripe;
import qupath.ext.qpsc.ui.style.QpscStyle;
import qupath.fx.dialogs.Dialogs;

/**
 * PPM's use of the QPSC window kit: the PPM modality cue on analysis windows, the neutral cue on
 * environment windows, and the kit containers (body, actions bar, cards) with the stylesheet's
 * classes. Every color comes from QPSC's stylesheet tokens; nothing here sets a color inline.
 */
public final class PpmStyle {

    /** Modality name the analysis windows show, whatever the current one is. */
    public static final String MODALITY = "ppm";

    private PpmStyle() {}

    /**
     * Gives every window PPM code shows QPSC's stylesheet and modality cue. Call once from
     * {@code installExtension}, after checking that the installed QPSC has the kit.
     */
    public static void registerFamily() {
        QpscStyle.registerFamilyPackage("qupath.ext.ppm.");
    }

    /**
     * An OK / Cancel confirmation, as {@code Dialogs.showConfirmDialog} builds it, carrying the
     * PPM cue or the neutral one.
     *
     * @param ppmWindow true for a PPM analysis dialog, false for a modality-neutral one
     * @param title     window title
     * @param content   the dialog's content
     * @return true if the user chose OK
     */
    public static boolean confirm(boolean ppmWindow, String title, Node content) {
        return confirm(ppmWindow, Dialogs.builder().content(content).title(title));
    }

    /** As {@link #confirm(boolean, String, Node)} with plain text content. */
    public static boolean confirm(boolean ppmWindow, String title, String text) {
        return confirm(ppmWindow, Dialogs.builder().contentText(text).title(title));
    }

    private static boolean confirm(boolean ppmWindow, Dialogs.Builder builder) {
        Dialog<ButtonType> dialog = builder.alertType(Alert.AlertType.CONFIRMATION)
                .buttons(ButtonType.OK, ButtonType.CANCEL)
                .resizable()
                .build();
        if (ppmWindow) {
            markPpm(dialog);
        } else {
            QpscStyle.markNeutral(dialog);
        }
        return dialog.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }

    /** The PPM identity, fixed. */
    public static ObservableValue<ModalityIdentity> ppm() {
        return new ReadOnlyObjectWrapper<>(ModalityIdentity.of(MODALITY));
    }

    /** No modality, fixed. */
    public static ObservableValue<ModalityIdentity> neutral() {
        return new ReadOnlyObjectWrapper<>(ModalityIdentity.NONE);
    }

    /**
     * Marks a PPM analysis window that draws its own band or stripe.
     *
     * @param window the window, before it is shown
     */
    public static void markPpmOwnCue(Window window) {
        QpscStyle.markModality(window, MODALITY);
        QpscStyle.markOwnCue(window);
    }

    /**
     * Marks a modality-neutral window; the styler adds the neutral cue above its content.
     *
     * @param window the window, before it is shown
     */
    public static void markNeutral(Window window) {
        QpscStyle.markNeutral(window);
    }

    /**
     * Marks a modality-neutral window that draws its own stripe.
     *
     * @param window the window, before it is shown
     */
    public static void markNeutralOwnCue(Window window) {
        QpscStyle.markNeutral(window);
        QpscStyle.markOwnCue(window);
    }

    /**
     * Marks a dialog as a PPM window; the styler then gives it the PPM stripe. The dialog's
     * window exists from construction, so this works before it is shown.
     *
     * @param dialog the dialog
     */
    public static void markPpm(Dialog<?> dialog) {
        if (dialog.getDialogPane().getScene() != null
                && dialog.getDialogPane().getScene().getWindow() != null) {
            QpscStyle.markModality(dialog.getDialogPane().getScene().getWindow(), MODALITY);
        } else {
            QpscStyle.mark(dialog);
        }
    }

    /**
     * Header band for a main PPM window.
     *
     * @param title    the window title, as in its title bar
     * @param subtitle one line on what the window does; null for none
     * @param trailing nodes at the far right (a help button); nulls are skipped
     */
    public static ModalityBand band(String title, String subtitle, Node... trailing) {
        return new ModalityBand(ppm(), title, subtitle, nonNull(trailing));
    }

    /**
     * Stripe header for a small PPM window.
     *
     * @param title    the title
     * @param subtitle a second line; null for none
     * @param trailing nodes at the far right; nulls are skipped
     */
    public static ModalityStripe stripe(String title, String subtitle, Node... trailing) {
        return new ModalityStripe(ppm(), title, subtitle, nonNull(trailing));
    }

    /** Stripe header for a modality-neutral window. */
    public static ModalityStripe neutralStripe(String title, String subtitle, Node... trailing) {
        return new ModalityStripe(neutral(), title, subtitle, nonNull(trailing));
    }

    /** The window's content area: kit padding, spacing and metrics. */
    public static VBox body(Node... children) {
        VBox body = new VBox(nonNull(children));
        body.getStyleClass().add("q-body");
        return body;
    }

    /**
     * A body that scrolls vertically and fills the window's width.
     *
     * @param body the content, usually from {@link #body}
     */
    public static ScrollPane scroll(Region body) {
        ScrollPane sp = new ScrollPane(body);
        sp.setFitToWidth(true);
        sp.getStyleClass().add("edge-to-edge");
        VBox.setVgrow(sp, Priority.ALWAYS);
        return sp;
    }

    /** The bottom button bar; buttons sit right, a leading node (a Help button) can sit left. */
    public static HBox actions(Node... nodes) {
        HBox bar = new HBox(nonNull(nodes));
        bar.getStyleClass().add("q-actions");
        return bar;
    }

    /**
     * A bottom button bar that wraps its buttons onto a second line when the window is too
     * narrow for one, instead of cutting their text.
     */
    public static FlowPane wrappingActions(Node... nodes) {
        FlowPane bar = new FlowPane(8, 8, nonNull(nodes));
        bar.getStyleClass().add("q-actions");
        bar.setAlignment(Pos.CENTER_RIGHT);
        for (Node n : bar.getChildren()) {
            if (n instanceof Region r) {
                r.setMinWidth(Region.USE_PREF_SIZE);
            }
        }
        return bar;
    }

    /** A spacer that pushes what follows it in an HBox to the right. */
    public static Region hspacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    /**
     * A section card.
     *
     * @param title       section title
     * @param iconLiteral Ionicons 4 literal; null for none
     * @param children    the section's content
     */
    public static Card card(String title, String iconLiteral, Node... children) {
        return new Card(title, iconLiteral, nonNull(children));
    }

    /** Adds style classes to a node and returns it. */
    public static <T extends Node> T withClass(T node, String... classes) {
        node.getStyleClass().addAll(classes);
        return node;
    }

    /** A secondary note (11 px, secondary text color). */
    public static Label note(String text) {
        Label l = withClass(new Label(text), "q-note");
        l.setWrapText(true);
        return l;
    }

    /** A bold section label inside a card (11 px, secondary text color). */
    public static Label sectionLabel(String text) {
        return withClass(new Label(text), "q-section-label");
    }

    /** Monospaced text, for aligned columns of numbers. Family only; size and color come from classes. */
    public static <T extends Node> T mono(T node) {
        node.setStyle("-fx-font-family: monospace;");
        return node;
    }

    /**
     * An inline warning: warning icon and text inside the warning-edged box.
     *
     * @param text the warning
     */
    public static HBox inlineWarning(String text) {
        FontIcon icon = new FontIcon("ion4-md-warning");
        icon.getStyleClass().addAll("q-warn-icon", "q-icon-md");
        Label label = withClass(new Label(text), "q-warn-text");
        label.setWrapText(true);
        label.setMinWidth(0);
        HBox.setHgrow(label, Priority.ALWAYS);
        HBox box = new HBox(icon, label);
        box.getStyleClass().add("q-inline-warn");
        box.setAlignment(Pos.TOP_LEFT);
        return box;
    }

    /**
     * A status line: an icon in a status color and bold text, so the state is never told by
     * color alone.
     *
     * @param iconLiteral Ionicons 4 literal
     * @param iconClass   "q-ok-icon", "q-warn-icon" or "q-err-icon"
     * @param text        the status
     */
    public static HBox statusLine(String iconLiteral, String iconClass, String text) {
        FontIcon icon = new FontIcon(iconLiteral);
        icon.getStyleClass().addAll(iconClass, "q-icon-lg");
        Label label = withClass(new Label(text), "q-card-title");
        label.setWrapText(true);
        HBox box = new HBox(8, icon, label);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    /**
     * Text color for drawing on a canvas, as the stylesheet resolved it for {@code reference} (a
     * label in the same window). Black until the reference has been styled.
     */
    public static Color textColor(Label reference) {
        Paint p = reference.getTextFill();
        return p instanceof Color c ? c : Color.BLACK;
    }

    /** Insets for an indented row under a checkbox or a heading. */
    public static Insets indent() {
        return new Insets(0, 0, 0, 16);
    }

    private static Node[] nonNull(Node... nodes) {
        return nodes == null
                ? new Node[0]
                : Arrays.stream(nodes).filter(Objects::nonNull).toArray(Node[]::new);
    }
}
