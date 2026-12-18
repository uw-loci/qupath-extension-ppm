# PPM Analysis developer glossary

One name per concept in new code, comments and docs. The *replaces* column lists spellings still
found in the code; change them only when the file is being rewritten for another reason, never
for the spelling alone. Nothing in the last section is ever renamed. Project-wide rules:
`agents/extension-team/shared/NAMING_AND_CONCEPTS.md` in the QPSC monorepo.

## Terms

| Concept | Use | Replaces |
|---|---|---|
| The extension | `PPM Analysis` in menus and window titles; package `qupath.ext.ppm`; entry class `PPMExtension` | `SetupPPM` (renamed 2026-12-17) |
| Fiber angle | `angle`, in degrees, 0 to 180, from the hue through the calibration | `orientation` for the same number |
| Polarizer setting of an acquisition | `angle` in QPSC's metadata; hardware belongs to QPSC, not this extension | -- |
| Length in microns | `Um` suffix on our identifiers (`windowSizeUm`, `dilationUm`); QuPath API names stay (`getPixelWidthMicrons`) | `Microns` in our own names |
| Pixel size | `pixelSizeUm`, read through `PPMPixelSize`; an image without one is refused, never assumed | a default of 1 um |
| Analysis window | `window`: a square neighborhood that yields one measurement (`windowSizeUm`) | `tile` |
| A JavaFX node inside a window | `Pane` in new classes | `Panel` (`PPMHueRangePanel`, `PPMBatchAnalysisPanel`, `PPMPerpendicularityPanel`, `PolarHistogramPanel` keep their names) |
| Canceled | `canceled` in prose and UI text | `cancelled` in text |
| Sum image, birefringence image | `sum image` (angle analysis runs on it), `biref image` (masking) | -- |

## Look-alikes that stay separate

| Term | Meaning |
|---|---|
| calibration (`PPMCalibration`) | the hue-to-angle table made from the sunburst slide by `ppm_library`; not QuPath's `PixelCalibration` and not a white-balance or polarizer calibration (those are QPSC's) |
| working image | the image a sub-image was acquired from: the base, or a rotated and/or mirrored copy of it; resolved by QPSC's `PropagationMapping` |
| base image | the unrotated, unflipped original a working image was made from |
| sub-image | a higher-resolution acquisition of one region of a working image |
| collection | QPSC's `image_collection` metadata value that groups a base, its working images and their sub-images |
| foreground mask | the pixels analyzed: birefringence threshold or a pixel classifier, never both |
| zone | the band around a boundary that Surface Perpendicularity measures (`PPM-Zone`) |
| preferences (`PPMPreferences`, this repo) | analysis parameters only; QPSC has a class of the same name for hardware settings |

## Never change

These are contracts with saved projects, result files, Python or QPSC; a rename breaks a user's
data or the other program. Add to them, do not rename or remove.

- **Preference keys** in `PPMPreferences` (no prefix, frozen as they are): `PPMBirefringenceThreshold`,
  `PPMHistogramBins`, `PPMSaturationThreshold`, `PPMValueThreshold`, `PPMDilationUm`,
  `PPMTacsThresholdDeg`, `PPMMinPolylineLengthPx`, `PPMMinRgbIntensity`, `PPMPerpBoundaryClass`,
  `PPMBirefBlurSigma`, `PPMHsvBlurSigma`, `PPMMaskOverlayColor`, `PPMZoneMode`, `PPMFillHoles`,
  `PPMUseClassifier`, `PPMExtendedTACSEnabled`, `PPMMinCollagenDensity`, `PPMMinSignalThreshold`,
  `PPMBoundarySmoothing`, `PPMTACSContourSmoothing`, `PPMMinCollagenArea`, `PPMMaskSmoothingSigma`,
  `PPMSelectedClassifier`, `PPMWindowAnalysisEnabled`, `PPMWindowSizeUm`, `PPMWindowOverlapPercent`,
  `PPMWindowCreateObjects`, `PPMActiveCalibrationPath`, `PPMEnvBaseDir`, `PPMEnvLastBuiltDir`.
  Seven of these are also created by QPSC's `PPMPreferences` and so share one stored value
  (accepted, listed in `tools/pref_keys_baseline.json`).
- **Measurement names written to objects.** On annotations, the `PPM: ` prefix and every key in
  `PPMBatchResultsWriter` (`PPM: circular_mean`, `PPM: circular_std`, `PPM: resultant_length`,
  `PPM: pct_parallel`, `PPM: pct_tacs2`, `PPM: contour_length_um`, `PPM: biref_mask_applied`, ...).
  From the Polarity Plot: `PPM Polarity: Mean angle (deg)`, `PPM Polarity: Circ std (deg)`,
  `PPM Polarity: Resultant length`, `PPM Polarity: Dominant bin center (deg)`,
  `PPM Polarity: Valid pixels`, `PPM Polarity: Biref mask applied`. On detections and window
  objects: `Window mean angle (deg)`, `Window order parameter`, `Window valid pixels`,
  `Perp. parent`, `Area um^2`, `Foreground %`, `Foreground pixels`, `Total pixels`,
  `Zone area (px)`, `Zone mode`, `Dilation (um)`.
- **Class names written to objects:** `PPM-Foreground`, `PPM-Window`, `PPM-Zone`, `TACS-1`,
  `TACS-2`, `TACS-3`, and the hue-range classes `PPM <low>-<high>`.
- **Result files:** `batch_results.csv` and its first six columns (`image_name`,
  `image_collection`, `sample_name`, `annotation_name`, `annotation_class`, `analysis_type`);
  `results.json` and `windows.json` in each Surface Perpendicularity output folder.
- **Appose input keys** (`inputs.put(...)` in the three workflows; snake_case, units in the name):
  `sum_image`, `biref_image`, `roi_mask`, `foreground_mask`, `geojson_boundary`,
  `calibration_path`, `pixel_size_um`, `dilation_um`, `window_size_um`, `tacs_threshold`, `bins`,
  ... and the output keys the Java side reads (`result_json`, `foreground_mask`). Both ends ship
  in one jar, so a key may change only in one commit that changes both ends.
- **The Appose environment name** `ppm-analysis` (a folder on the user's disk), and the shared
  preference `appose.gpuDevice`.
- **`REQUIRED_PPM_VERSION`** in `ApposePPMService` moves only with the `ppm_library` version it
  needs (pyproject, CHANGELOG, then this constant).
- **Documentation keys** passed to QPSC's `DocumentationHelper`: `ppmBackPropagate`,
  `ppmBatchAnalysis`, `ppmHueRangeFilter`, `ppmPerpendicularity`, `ppmPolarityPlot`.
- **The entry class** named in `META-INF/services/qupath.lib.gui.extensions.QuPathExtension`
  (`qupath.ext.ppm.PPMExtension`): it changes only together with that file, in one commit.
- **QPSC classes this extension compiles against** (QPSC must not rename them without a matching
  change here): `controller.PropagationMapping`, `controller.ForwardPropagationWorkflow`,
  `utilities.ImageMetadataManager` (and the metadata keys it defines), `utilities.DocumentationHelper`,
  `ui.style.QpscStyle`, `Card`, `ModalityBand`, `ModalityIdentity`, `ModalityStripe`.
  `PPMExtension.QPSC_SENTINEL_CLASS` and `QPSC_STYLE_CLASS` name two of them as strings.
- **Shared-by-copy files** in `service/` (`ApposeEnvLocation`, `ApposeSupport`, `ApposeTaskRunner`,
  `ApposeArrays`, `ApposeGpu`, `ApposeHostWatcher`, `appose_host_watcher.py`, their tests): change
  them in every copy at once (`tools/check_appose_copies.py`).

There is no public scripting API (`scripting/` package) in this extension.
