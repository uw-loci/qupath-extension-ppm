package qupath.ext.ppm.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static qupath.ext.qpsc.ui.style.FxSupport.fx;

import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import qupath.ext.qpsc.ui.style.FxSupport;
import qupath.ext.qpsc.ui.style.ModalityColors.Theme;

/**
 * The polarity plot draws fiber angles the way PPM measures them: degrees counterclockwise from
 * image +x with y up (ppm_library calibration/radial.py), on a half circle above the baseline
 * with 0 at the right, 90 at the top and 180 at the left. A histogram with all its counts in one
 * bin must put the wedge at that bin's angle, above the baseline, on the same side as the mean
 * line.
 */
class PolarHistogramPanelDirectionTest {

    @BeforeAll
    static void setUp() {
        FxSupport.startToolkit();
    }

    /** Where the drawn things point, in plot degrees (0 right, 90 up), from the rendered pixels. */
    record Directions(double wedgeDeg, double wedgeMeanDy, double meanLineDeg, int wedgePixels) {}

    static Directions render(int bin, double meanDeg) throws Exception {
        return fx(() -> {
            PolarHistogramPanel panel = new PolarHistogramPanel();
            int[] counts = new int[18];
            counts[bin] = 1000;
            FxSupport.themedScene(panel, Theme.LIGHT, 480, 640);
            FxSupport.settle(panel, 480, 640);
            panel.update(counts, meanDeg, 3.0, 0.98, 1000, "synthetic");
            Canvas canvas = panel.canvas();
            SnapshotParameters sp = new SnapshotParameters();
            sp.setFill(Color.TRANSPARENT);
            WritableImage img = canvas.snapshot(sp, null);
            PixelReader pr = img.getPixelReader();
            double w = img.getWidth();
            double h = img.getHeight();
            // Plot center as PolarHistogramPanel lays it out: horizontally centered, 60 px up from the bottom.
            double cx = w / 2;
            double cy = h - 60;
            double wx = 0, wy = 0, lx = 0, ly = 0;
            int nw = 0, nl = 0;
            for (int y = 0; y < (int) h; y++) {
                for (int x = 0; x < (int) w; x++) {
                    Color c = pr.getColor(x, y);
                    if (c.getOpacity() < 0.3 || c.getSaturation() < 0.35) {
                        continue;
                    }
                    double hue = c.getHue();
                    double dx = x - cx;
                    double dy = y - cy;
                    if (Math.hypot(dx, dy) < 8) {
                        continue; // the hub, where line and wedge overlap
                    }
                    boolean red = (hue < 8 || hue > 352) && c.getSaturation() > 0.85 && c.getBrightness() > 0.85;
                    if (red) {
                        lx += dx;
                        ly += dy;
                        nl++;
                    } else {
                        wx += dx;
                        wy += dy;
                        nw++;
                    }
                }
            }
            double wedgeDeg = Math.toDegrees(Math.atan2(-wy / nw, wx / nw));
            double lineDeg = Math.toDegrees(Math.atan2(-ly / nl, lx / nl));
            return new Directions(wedgeDeg, wy / nw, lineDeg, nw);
        });
    }

    @Test
    void binAt40To50DegreesIsDrawnUpAndRight() throws Exception {
        Directions d = render(4, 45.0);
        assertTrue(d.wedgePixels() > 100, "wedge drawn: " + d);
        assertTrue(d.wedgeMeanDy() < 0, "wedge above the baseline: " + d);
        assertEquals(45.0, d.wedgeDeg(), 6.0, "wedge at 45 deg: " + d);
        assertEquals(d.meanLineDeg(), d.wedgeDeg(), 6.0, "mean line and wedge point the same way: " + d);
    }

    @Test
    void binAt130To140DegreesIsDrawnUpAndLeft() throws Exception {
        Directions d = render(13, 135.0);
        assertTrue(d.wedgePixels() > 100, "wedge drawn: " + d);
        assertTrue(d.wedgeMeanDy() < 0, "wedge above the baseline: " + d);
        assertEquals(135.0, d.wedgeDeg(), 6.0, "wedge at 135 deg: " + d);
        assertEquals(d.meanLineDeg(), d.wedgeDeg(), 6.0, "mean line and wedge point the same way: " + d);
    }
}
