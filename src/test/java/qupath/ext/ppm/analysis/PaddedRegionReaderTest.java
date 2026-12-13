package qupath.ext.ppm.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.awt.image.BufferedImage;
import java.awt.image.WritableRaster;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.ShortBuffer;
import java.util.List;
import org.apposed.appose.NDArray;
import org.junit.jupiter.api.Test;
import qupath.ext.ppm.analysis.PPMImageSetDiscovery.PPMAnalysisSet;
import qupath.ext.ppm.service.ApposeArrays;
import qupath.lib.images.ImageData;
import qupath.lib.images.servers.ImageServer;
import qupath.lib.images.servers.WrappedBufferedImageServer;
import qupath.lib.projects.ProjectImageEntry;
import qupath.lib.regions.RegionRequest;

/**
 * Region reads that reach past the image edge return the requested size, the image's
 * pixels where it overlaps, and zeros elsewhere.
 */
class PaddedRegionReaderTest {

    private static final int W = 60;
    private static final int H = 40;

    /** A W x H 16-bit image whose pixel (x, y) is 1 + x + 100 * y. */
    private static BufferedImage gray16() {
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_USHORT_GRAY);
        WritableRaster r = img.getRaster();
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                r.setSample(x, y, 0, 1 + x + 100 * y);
            }
        }
        return img;
    }

    private static ImageServer<BufferedImage> server(BufferedImage img) {
        return new WrappedBufferedImageServer("test", img);
    }

    private static int expected(int x, int y) {
        return x >= 0 && y >= 0 && x < W && y < H ? 1 + x + 100 * y : 0;
    }

    private static void assertPadded(BufferedImage out, int rx, int ry, int rw, int rh) {
        assertThat(out.getWidth()).isEqualTo(rw);
        assertThat(out.getHeight()).isEqualTo(rh);
        for (int y = 0; y < rh; y++) {
            for (int x = 0; x < rw; x++) {
                assertThat(out.getRaster().getSample(x, y, 0))
                        .as("pixel (%d, %d) of a request at (%d, %d)", x, y, rx, ry)
                        .isEqualTo(expected(rx + x, ry + y));
            }
        }
    }

    @Test
    void inBoundsReadIsUnchanged() throws IOException {
        ImageServer<BufferedImage> server = server(gray16());
        RegionRequest request = RegionRequest.createInstance(server.getPath(), 1.0, 5, 6, 20, 10);
        assertPadded(PaddedRegionReader.readRegionPadded(server, request), 5, 6, 20, 10);
    }

    @Test
    void everyEdgeOverhangIsZeroFilledAtTheRequestedSize() throws IOException {
        ImageServer<BufferedImage> server = server(gray16());
        int[][] rects = {
            {-7, 3, 20, 10}, // left
            {50, 3, 20, 10}, // right
            {10, -4, 20, 10}, // top
            {10, 35, 20, 10}, // bottom
            {-5, -5, W + 10, H + 10} // all four
        };
        for (int[] r : rects) {
            RegionRequest request = RegionRequest.createInstance(server.getPath(), 1.0, r[0], r[1], r[2], r[3]);
            assertPadded(PaddedRegionReader.readRegionPadded(server, request), r[0], r[1], r[2], r[3]);
        }
    }

    @Test
    void aRequestThatMissesTheImageIsAllZero() throws IOException {
        ImageServer<BufferedImage> server = server(gray16());
        RegionRequest request = RegionRequest.createInstance(server.getPath(), 1.0, W + 10, 0, 8, 6);
        BufferedImage out = PaddedRegionReader.readRegionPadded(server, request);
        assertPadded(out, W + 10, 0, 8, 6);
        assertThat(out.getRaster().getDataBuffer().getDataType())
                .isEqualTo(gray16().getRaster().getDataBuffer().getDataType());
    }

    @Test
    void downsampledOverhangKeepsTheDownsampledSize() throws IOException {
        BufferedImage flat = new BufferedImage(W, H, BufferedImage.TYPE_USHORT_GRAY);
        WritableRaster r = flat.getRaster();
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                r.setSample(x, y, 0, 500);
            }
        }
        ImageServer<BufferedImage> server = server(flat);
        RegionRequest request = RegionRequest.createInstance(server.getPath(), 2.0, -10, 0, 40, 20);
        BufferedImage out = PaddedRegionReader.readRegionPadded(server, request);
        assertThat(out.getWidth()).isEqualTo(20);
        assertThat(out.getHeight()).isEqualTo(10);
        for (int y = 0; y < 10; y++) {
            for (int x = 0; x < 20; x++) {
                assertThat(out.getRaster().getSample(x, y, 0))
                        .as("pixel (%d, %d)", x, y)
                        .isEqualTo(x < 5 ? 0 : 500);
            }
        }
    }

    @Test
    void rgbOverhangIsBlack() throws IOException {
        BufferedImage rgb = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                rgb.setRGB(x, y, 0xFF2000);
            }
        }
        ImageServer<BufferedImage> server = server(rgb);
        RegionRequest request = RegionRequest.createInstance(server.getPath(), 1.0, W - 4, H - 3, 10, 10);
        BufferedImage out = PaddedRegionReader.readRegionPadded(server, request);
        assertThat(out.getWidth()).isEqualTo(10);
        assertThat(out.getHeight()).isEqualTo(10);
        assertThat(out.getRGB(0, 0) & 0xFFFFFF).isEqualTo(0xFF2000);
        assertThat(out.getRGB(3, 2) & 0xFFFFFF).isEqualTo(0xFF2000);
        assertThat(out.getRGB(4, 0) & 0xFFFFFF).isZero();
        assertThat(out.getRGB(0, 3) & 0xFFFFFF).isZero();
    }

    /**
     * Reads with QuPath's own readRegion where it pads, or null where it refuses.
     */
    private static BufferedImage readRegionOrNull(ImageServer<BufferedImage> server, RegionRequest request) {
        try {
            return server.readRegion(request);
        } catch (IOException e) {
            return null;
        }
    }

    private static void assertSamePixels(BufferedImage padded, BufferedImage direct) {
        assertThat(padded.getWidth()).isEqualTo(direct.getWidth());
        assertThat(padded.getHeight()).isEqualTo(direct.getHeight());
        int[] a = padded.getRaster().getPixels(0, 0, padded.getWidth(), padded.getHeight(), (int[]) null);
        int[] b = direct.getRaster().getPixels(0, 0, direct.getWidth(), direct.getHeight(), (int[]) null);
        assertThat(a).isEqualTo(b);
    }

    /** Where QuPath's readRegion pads (0.7.0), the helper returns exactly what it returns. */
    @Test
    void matchesReadRegionOnRightAndBottomOverhang() throws IOException {
        ImageServer<BufferedImage> server = server(gray16());
        RegionRequest request = RegionRequest.createInstance(server.getPath(), 1.0, 45, 30, 30, 20);
        BufferedImage direct = readRegionOrNull(server, request);
        assumeTrue(direct != null, "this QuPath refuses out-of-bounds reads, so there is no oracle");
        assertSamePixels(PaddedRegionReader.readRegionPadded(server, request), direct);
    }

    /** RGB reads in QuPath 0.7.0 pad every edge in place; the helper matches them. */
    @Test
    void matchesReadRegionOnRgbOverhangOnEveryEdge() throws IOException {
        BufferedImage rgb = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                rgb.setRGB(x, y, (x * 4) << 16 | (y * 6) << 8 | 9);
            }
        }
        ImageServer<BufferedImage> server = server(rgb);
        RegionRequest request = RegionRequest.createInstance(server.getPath(), 1.0, -5, -3, W + 10, H + 7);
        BufferedImage direct = readRegionOrNull(server, request);
        assumeTrue(direct != null, "this QuPath refuses out-of-bounds reads, so there is no oracle");
        assertSamePixels(PaddedRegionReader.readRegionPadded(server, request), direct);
    }

    /** Batch analysis: a biref image smaller than the sum rectangle still gives the h x w collagen input. */
    @Test
    void batchBirefSmallerThanTheSumRectangleIsStillRead() {
        ImageData<BufferedImage> birefData = new ImageData<>(server(gray16()));
        ProjectImageEntry<?> birefEntry = (ProjectImageEntry<?>) Proxy.newProxyInstance(
                ProjectImageEntry.class.getClassLoader(), new Class<?>[] {ProjectImageEntry.class}, (p, m, a) -> {
                    if (m.getName().equals("readImageData")) {
                        return birefData;
                    }
                    throw new UnsupportedOperationException(m.getName());
                });
        PPMAnalysisSet set = new PPMAnalysisSet(null, birefEntry, List.of(), null);

        int x = 0, y = 0, w = W + 20, h = H + 10;
        NDArray array = PPMBatchAnalysisWorkflow.readBirefNDArray(set, x, y, w, h);
        assertThat(array)
                .as("the biref read failed, so the result would be unmasked")
                .isNotNull();
        try {
            assertThat(ApposeArrays.shape(array)).containsExactly(h, w);
            ShortBuffer buf = ApposeArrays.bytes(array).asShortBuffer();
            for (int yy = 0; yy < h; yy++) {
                for (int xx = 0; xx < w; xx++) {
                    assertThat(buf.get(yy * w + xx) & 0xFFFF)
                            .as("pixel (%d, %d)", xx, yy)
                            .isEqualTo(expected(xx, yy));
                }
            }
        } finally {
            array.close();
        }
    }
}
