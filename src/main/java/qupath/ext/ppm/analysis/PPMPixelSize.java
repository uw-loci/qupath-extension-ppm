package qupath.ext.ppm.analysis;

import qupath.lib.images.servers.PixelCalibration;

/** Reads an image's pixel size for analyses that report in microns. */
final class PPMPixelSize {

    private PPMPixelSize() {}

    /**
     * @param calibration the image's pixel calibration
     * @return the averaged pixel size in um/pixel, or NaN when the image has none
     */
    static double micronsOrNaN(PixelCalibration calibration) {
        return calibration.hasPixelSizeMicrons() ? calibration.getAveragedPixelSizeMicrons() : Double.NaN;
    }

    /**
     * @param imageName the image the message is about
     * @return the message shown when an analysis in microns is refused for an uncalibrated image
     */
    static String missingMessage(String imageName) {
        return "Image '" + imageName + "' has no pixel size (um per pixel), so results in microns cannot be"
                + " computed. Set the pixel width and height in the Image tab, then run again.";
    }
}
