package qupath.ext.ppm.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import qupath.lib.images.servers.PixelCalibration;

class PPMPixelSizeTest {

    @Test
    void anImageWithoutPixelSizeGivesNaNNotOneMicron() {
        assertThat(PPMPixelSize.micronsOrNaN(PixelCalibration.getDefaultInstance()))
                .isNaN();
    }

    @Test
    void aCalibratedImageGivesItsPixelSize() {
        PixelCalibration cal =
                new PixelCalibration.Builder().pixelSizeMicrons(0.25, 0.25).build();
        assertThat(PPMPixelSize.micronsOrNaN(cal)).isEqualTo(0.25);
    }

    @Test
    void detectionsAreRefusedWithoutAPixelSize() {
        assertThatThrownBy(() ->
                        PPMDetectionCreator.create(null, null, 0f, 180f, 0.1f, 0.1f, 1.0, null, 10.0, null, Double.NaN))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("pixel size");
    }
}
