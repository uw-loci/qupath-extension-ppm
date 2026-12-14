package qupath.ext.ppm.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import qupath.ext.qpsc.utilities.ImageMetadataManager;
import qupath.lib.projects.ProjectImageEntry;

class PPMBackPropagationTransformTest {

    /** A project entry that answers only getMetadata() and getImageName(). */
    @SuppressWarnings("unchecked")
    private static ProjectImageEntry<BufferedImage> entryWith(Map<String, String> metadata) {
        return (ProjectImageEntry<BufferedImage>) Proxy.newProxyInstance(
                PPMBackPropagationTransformTest.class.getClassLoader(),
                new Class<?>[] {ProjectImageEntry.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getMetadata" -> metadata;
                    case "getImageName" -> "sub_20x";
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    @Test
    void halfTheSubImagesOwnFieldOfViewIsSubtractedWithNoMicroscope() {
        Map<String, String> meta = new HashMap<>();
        meta.put(ImageMetadataManager.FOV_X_UM, "681.6");
        meta.put(ImageMetadataManager.FOV_Y_UM, "453.9");

        AffineTransform t =
                PPMBackPropagationWorkflow.subToStage(0.25, new double[] {12000.0, 8000.0}, entryWith(meta));

        assertThat(t.getScaleX()).isEqualTo(0.25);
        assertThat(t.getScaleY()).isEqualTo(0.25);
        assertThat(t.getTranslateX()).isCloseTo(12000.0 - 340.8, within(1e-9));
        assertThat(t.getTranslateY()).isCloseTo(8000.0 - 226.95, within(1e-9));
    }
}
