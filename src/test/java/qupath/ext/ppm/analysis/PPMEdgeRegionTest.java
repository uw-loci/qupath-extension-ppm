package qupath.ext.ppm.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import qupath.ext.qpsc.ui.style.FxSupport;
import qupath.lib.gui.images.stores.ImageRegionStoreFactory;
import qupath.lib.gui.viewer.OverlayOptions;
import qupath.lib.gui.viewer.QuPathViewer;
import qupath.lib.images.ImageData;
import qupath.lib.images.servers.ImageServer;
import qupath.lib.images.servers.WrappedBufferedImageServer;
import qupath.lib.objects.PathObject;
import qupath.lib.objects.hierarchy.PathObjectHierarchy;
import qupath.lib.regions.ImageRegion;
import qupath.lib.regions.RegionRequest;
import qupath.lib.roi.ROIs;

/** PPM tools on annotations and viewers that reach past the image edge. */
class PPMEdgeRegionTest {

    private static final int W = 100;
    private static final int H = 80;

    private static BufferedImage solid(int w, int h, int rgb) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                img.setRGB(x, y, rgb);
            }
        }
        return img;
    }

    @Test
    void detectionsFromAnAnnotationPastTheImageEdgeCoverTheImagePart() {
        ImageServer<BufferedImage> server = new WrappedBufferedImageServer("sum", solid(W, H, 0xFF0000));
        PPMCalibration cal = new PPMCalibration(-180.0, 180.0, 0.25, 0.99, null, null);
        float angle = (float) cal.hueToAngle(0.0);
        PathObjectHierarchy hierarchy = new PathObjectHierarchy();

        int created = PPMDetectionCreator.create(
                server,
                cal,
                angle - 1f,
                angle + 1f,
                0.2f,
                0.2f,
                1.0,
                ROIs.createRectangleROI(-20, -10, W + 40, H + 30, null),
                0.0,
                hierarchy,
                1.0);

        assertThat(created).isEqualTo(1);
        PathObject detection = hierarchy.getDetectionObjects().iterator().next();
        assertThat(detection.getROI().getArea()).isCloseTo(W * H, within(1e-6));
    }

    /** Counts readRegion calls. */
    private static final class CountingServer extends WrappedBufferedImageServer {
        final AtomicInteger reads = new AtomicInteger();

        CountingServer(String name, BufferedImage img) {
            super(name, img);
        }

        @Override
        public BufferedImage readRegion(RegionRequest request) throws IOException {
            reads.incrementAndGet();
            return super.readRegion(request);
        }
    }

    /** Waits until the server has been read at least {@code atLeast} times, or the time is up. */
    private static void awaitReads(CountingServer server, int atLeast, long millis) throws InterruptedException {
        long end = System.nanoTime() + millis * 1_000_000L;
        while (server.reads.get() < atLeast && System.nanoTime() < end) {
            Thread.sleep(10);
        }
    }

    @Test
    void hueRangeOverlayDoesNotReadItsImageWhileTheViewerShowsAnother() throws Exception {
        FxSupport.startToolkit();
        CountingServer small = new CountingServer("small", solid(W, H, 0xFF0000));
        ImageData<BufferedImage> smallData = new ImageData<>(small);
        ImageData<BufferedImage> largeData =
                new ImageData<>(new WrappedBufferedImageServer("large", solid(2 * W, 2 * H, 0x00FF00)));

        QuPathViewer viewer = FxSupport.fx(
                () -> new QuPathViewer(ImageRegionStoreFactory.createImageRegionStore(), new OverlayOptions()));
        PPMHueRangeOverlay overlay = new PPMHueRangeOverlay(viewer);
        overlay.setCalibration(new PPMCalibration(-180.0, 180.0, 0.25, 0.99, null, null));
        overlay.setServer(small);
        overlay.setActive(true);

        Graphics2D g2d = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB).createGraphics();
        try {
            overlay.paintOverlay(g2d, ImageRegion.createInstance(0, 0, 2 * W, 2 * H, 0, 0), 1.0, largeData, true);
            awaitReads(small, 1, 1000);
            assertThat(small.reads.get())
                    .as("the overlay read its own image with the bounds of the image now shown")
                    .isZero();

            overlay.paintOverlay(g2d, ImageRegion.createInstance(0, 0, W, H, 0, 0), 1.0, smallData, true);
            awaitReads(small, 1, 10_000);
            assertThat(small.reads.get()).isEqualTo(1);
        } finally {
            g2d.dispose();
            overlay.dispose();
        }
    }
}
