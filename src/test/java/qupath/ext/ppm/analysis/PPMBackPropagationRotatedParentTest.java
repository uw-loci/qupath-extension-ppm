package qupath.ext.ppm.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import qupath.ext.qpsc.project.QPProjectFunctions;
import qupath.ext.qpsc.utilities.AffineTransformManager;
import qupath.ext.qpsc.utilities.ImageMetadataManager;
import qupath.lib.images.ImageData;
import qupath.lib.images.servers.ImageServer;
import qupath.lib.images.servers.ImageServerMetadata;
import qupath.lib.images.servers.ImageServers;
import qupath.lib.images.servers.RotatedImageServer;
import qupath.lib.objects.PathObject;
import qupath.lib.objects.PathObjects;
import qupath.lib.objects.classes.PathClass;
import qupath.lib.projects.Project;
import qupath.lib.projects.ProjectImageEntry;
import qupath.lib.projects.Projects;
import qupath.lib.regions.ImagePlane;
import qupath.lib.regions.RegionRequest;
import qupath.lib.roi.ROIs;

/**
 * Back-propagation from a sub-image acquired on a rotated and mirrored working image, in a
 * real project.
 *
 * <p>Every base pixel has a unique color and the sub-image is cut from the working image's
 * own pixels, so the expected base position of a sub-image pixel is read from its color and
 * not from the transform under test.
 */
class PPMBackPropagationRotatedParentTest {

    private static final int BASE_W = 400;
    private static final int BASE_H = 300;
    /** Where the sub-image sits on the working image, in working-image pixels. */
    private static final int RX = 60, RY = 150, RW = 120, RH = 90;
    /** Sub-image pixels per working-image pixel. */
    private static final int SCALE = 2;
    /** Working-image pixel size in the slide alignment, um per pixel. */
    private static final double WORKING_UM = 2.0;

    private static final double STAGE_X0 = 1000.0, STAGE_Y0 = 2000.0;
    private static final String SAMPLE = "Slide_1";

    @TempDir
    Path tmp;

    private Project<BufferedImage> project;
    private ProjectImageEntry<BufferedImage> base;
    private ProjectImageEntry<BufferedImage> working;
    private ProjectImageEntry<BufferedImage> sub;
    private BufferedImage subImage;

    /** An image file left open stays locked on Windows, where the project could not be deleted. */
    @AfterEach
    void noImageFileIsLeftOpen() throws IOException {
        Path fds = Path.of("/proc/self/fd");
        if (!Files.isDirectory(fds)) return;
        List<String> open = new ArrayList<>();
        try (Stream<Path> links = Files.list(fds)) {
            for (Path link : (Iterable<Path>) links::iterator) {
                try {
                    Path target = Files.readSymbolicLink(link);
                    if (target.startsWith(tmp) && target.toString().endsWith(".png")) open.add(target.toString());
                } catch (IOException gone) {
                    // the descriptor closed while listing
                }
            }
        }
        assertThat(open).as("image files still open after the test").isEmpty();
    }

    private static int colorAt(int x, int y) {
        return ((x & 0xFF) << 16) | ((y & 0xFF) << 8) | (((x >> 8) << 4) | (y >> 8));
    }

    /** The base pixel [x, y] that has this color. */
    private static int[] basePixelOf(int rgb) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        return new int[] {r | ((b >> 4) << 8), g | ((b & 0xF) << 8)};
    }

    private void buildProject(RotatedImageServer.Rotation rotation, boolean flipX, boolean flipY) throws Exception {
        File dir = tmp.resolve("proj").toFile();
        assertThat(dir.mkdirs()).isTrue();
        project = Projects.createProject(dir, BufferedImage.class);

        BufferedImage baseImage = new BufferedImage(BASE_W, BASE_H, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < BASE_H; y++) for (int x = 0; x < BASE_W; x++) baseImage.setRGB(x, y, colorAt(x, y));
        Path baseFile = tmp.resolve("Slide_1.png");
        assertThat(ImageIO.write(baseImage, "png", baseFile.toFile())).isTrue();
        try (ImageServer<BufferedImage> server = ImageServers.buildServer(baseFile.toUri())) {
            base = project.addImage(server.getBuilder());
        }
        base.setImageName("Slide_1.png");

        working = rotation == RotatedImageServer.Rotation.ROTATE_NONE
                ? QPProjectFunctions.createFlippedDuplicate(project, base, flipX, flipY, SAMPLE)
                : QPProjectFunctions.createRotatedFlippedDuplicate(project, base, rotation, flipX, flipY, SAMPLE);
        assertThat(working).isNotNull();
        working.getMetadata().put(ImageMetadataManager.LP_BAKED_PARITY_X, flipX ? "1" : "0");
        working.getMetadata().put(ImageMetadataManager.LP_BAKED_PARITY_Y, flipY ? "1" : "0");
        working.getMetadata().put(ImageMetadataManager.ORIGINAL_IMAGE_ID, base.getID());
        working.getMetadata().put(ImageMetadataManager.SAMPLE_NAME, SAMPLE);
        working.getMetadata().put(ImageMetadataManager.IMAGE_COLLECTION, "1");

        ImageData<BufferedImage> workingData = working.readImageData();
        BufferedImage crop;
        ImageServer<BufferedImage> workingServer = workingData.getServer();
        try {
            crop = workingServer.readRegion(RegionRequest.createInstance(workingServer.getPath(), 1.0, RX, RY, RW, RH));
        } finally {
            QPProjectFunctions.closeServerChain(workingServer);
        }
        subImage = new BufferedImage(RW * SCALE, RH * SCALE, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < RH * SCALE; y++) {
            for (int x = 0; x < RW * SCALE; x++) {
                subImage.setRGB(x, y, crop.getRGB(x / SCALE, y / SCALE) & 0xFFFFFF);
            }
        }
        Path subFile = tmp.resolve("Slide_1_pos1.png");
        assertThat(ImageIO.write(subImage, "png", subFile.toFile())).isTrue();
        try (ImageServer<BufferedImage> server = ImageServers.buildServer(subFile.toUri())) {
            sub = project.addImage(server.getBuilder());
        }
        sub.setImageName("Slide_1_pos1.png");
        double subUm = WORKING_UM / SCALE;
        double fovX = RW * WORKING_UM, fovY = RH * WORKING_UM;
        sub.getMetadata().put(ImageMetadataManager.ORIGINAL_IMAGE_ID, working.getID());
        sub.getMetadata().put(ImageMetadataManager.ANNOTATION_NAME, "pos1");
        sub.getMetadata().put(ImageMetadataManager.IMAGE_COLLECTION, "1");
        sub.getMetadata().put(ImageMetadataManager.FOV_X_UM, String.valueOf(fovX));
        sub.getMetadata().put(ImageMetadataManager.FOV_Y_UM, String.valueOf(fovY));
        // The recorded offset is the center of the first field: the image corner plus half a field.
        sub.getMetadata()
                .put(ImageMetadataManager.XY_OFFSET_X, String.valueOf(STAGE_X0 + RX * WORKING_UM + fovX / 2.0));
        sub.getMetadata()
                .put(ImageMetadataManager.XY_OFFSET_Y, String.valueOf(STAGE_Y0 + RY * WORKING_UM + fovY / 2.0));

        // Pixel size and one classified annotation covering exactly one working-image pixel.
        ImageData<BufferedImage> subData = sub.readImageData();
        ImageServer<BufferedImage> subServer = subData.getServer();
        subServer.setMetadata(new ImageServerMetadata.Builder(subServer.getMetadata())
                .pixelSizeMicrons(subUm, subUm)
                .build());
        sub.saveImageData(subData);
        QPProjectFunctions.closeServerChain(subServer);

        // The slide alignment is built on the working image: working pixels to stage microns.
        AffineTransformManager.saveSlideAlignment(
                project,
                SAMPLE,
                "ppm",
                new AffineTransform(WORKING_UM, 0, 0, WORKING_UM, STAGE_X0, STAGE_Y0),
                null,
                flipX,
                flipY);
        project.syncChanges();
    }

    /** Adds a classified annotation over the sub-image pixels of one working-image pixel. */
    private void annotateSub(int workingDx, int workingDy) throws Exception {
        ImageData<BufferedImage> subData = sub.readImageData();
        try {
            PathObject ann = PathObjects.createAnnotationObject(
                    ROIs.createRectangleROI(
                            workingDx * SCALE, workingDy * SCALE, SCALE, SCALE, ImagePlane.getDefaultPlane()),
                    PathClass.fromString("Fiber"));
            subData.getHierarchy().addObject(ann);
            sub.saveImageData(subData);
        } finally {
            QPProjectFunctions.closeServerChain(subData.getServer());
        }
    }

    private static List<PathObject> annotationsOn(ProjectImageEntry<BufferedImage> entry) throws Exception {
        ImageData<BufferedImage> data = entry.readImageData();
        try {
            return List.copyOf(data.getHierarchy().getAnnotationObjects());
        } finally {
            QPProjectFunctions.closeServerChain(data.getServer());
        }
    }

    private int propagate(boolean toOriginal) {
        List<PPMBackPropagationWorkflow.CollectionGroup> groups =
                PPMBackPropagationWorkflow.discoverCollections(project);
        assertThat(groups).hasSize(1);
        assertThat(PPMBackPropagationWorkflow.collectAnnotationClasses(groups)).containsExactly("Fiber");
        return PPMBackPropagationWorkflow.executePropagation(project, groups, toOriginal, Set.of("Fiber"), true, true);
    }

    private void assertLandsOnTheSameBasePixel(RotatedImageServer.Rotation rotation, boolean flipX, boolean flipY)
            throws Exception {
        buildProject(rotation, flipX, flipY);
        int dx = 37, dy = 11;
        annotateSub(dx, dy);
        int[] expected = basePixelOf(subImage.getRGB(dx * SCALE, dy * SCALE) & 0xFFFFFF);

        assertThat(propagate(true)).as("annotations written to the base").isEqualTo(1);

        List<PathObject> onBase = annotationsOn(base);
        assertThat(onBase).hasSize(1);
        assertThat(onBase.get(0).getROI().getCentroidX())
                .as("base x for %s flip=(%s, %s)", rotation, flipX, flipY)
                .isCloseTo(expected[0] + 0.5, within(1e-6));
        assertThat(onBase.get(0).getROI().getCentroidY())
                .as("base y for %s flip=(%s, %s)", rotation, flipX, flipY)
                .isCloseTo(expected[1] + 0.5, within(1e-6));
    }

    @Test
    void rotated270AndMirroredParentLandsOnTheSameBasePixel() throws Exception {
        assertLandsOnTheSameBasePixel(RotatedImageServer.Rotation.ROTATE_270, true, true);
    }

    @Test
    void rotated90MirroredOnOneAxisLandsOnTheSameBasePixel() throws Exception {
        assertLandsOnTheSameBasePixel(RotatedImageServer.Rotation.ROTATE_90, true, false);
    }

    @Test
    void rotatedOnlyParentIsFoundAndLandsOnTheSameBasePixel() throws Exception {
        assertLandsOnTheSameBasePixel(RotatedImageServer.Rotation.ROTATE_270, false, false);
    }

    @Test
    void mirroredOnlyParentStillLandsOnTheSameBasePixel() throws Exception {
        assertLandsOnTheSameBasePixel(RotatedImageServer.Rotation.ROTATE_NONE, true, true);
    }

    @Test
    void targetingTheWorkingImagePutsTheAnnotationWhereTheSubImageWasCut() throws Exception {
        buildProject(RotatedImageServer.Rotation.ROTATE_270, true, true);
        int dx = 37, dy = 11;
        annotateSub(dx, dy);

        assertThat(propagate(false)).isEqualTo(1);

        List<PathObject> onWorking = annotationsOn(working);
        assertThat(onWorking).hasSize(1);
        assertThat(onWorking.get(0).getROI().getCentroidX()).isCloseTo(RX + dx + 0.5, within(1e-6));
        assertThat(onWorking.get(0).getROI().getCentroidY()).isCloseTo(RY + dy + 0.5, within(1e-6));
        assertThat(annotationsOn(base)).isEmpty();
    }

    @Test
    void withoutABaseEntryTheWorkingImageIsStillTheTarget() throws Exception {
        buildProject(RotatedImageServer.Rotation.ROTATE_270, true, true);
        working.getMetadata().remove(ImageMetadataManager.ORIGINAL_IMAGE_ID);
        int dx = 37, dy = 11;
        annotateSub(dx, dy);

        assertThat(propagate(true)).isEqualTo(1);

        List<PathObject> onWorking = annotationsOn(working);
        assertThat(onWorking).hasSize(1);
        assertThat(onWorking.get(0).getROI().getCentroidX()).isCloseTo(RX + dx + 0.5, within(1e-6));
        assertThat(onWorking.get(0).getROI().getCentroidY()).isCloseTo(RY + dy + 0.5, within(1e-6));
    }
}
