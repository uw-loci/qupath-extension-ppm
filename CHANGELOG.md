# Changelog

All notable changes to the QuPath PPM Extension will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Fixed

- **The Python worker watches QuPath itself, so it can exit when QuPath is force-killed.** The worker watched
  its parent process, which is the pixi launcher and not QuPath, checked every 3 seconds and could
  leave without a word. It now watches the QuPath process itself (with a check against a reused
  process ID), checks every second, and writes `PPM WORKER EXIT: host process N is gone` as its
  last line. Not yet checked on Windows with a force-killed QuPath.
- **Works on QuPath 0.7.1.** An annotation or object reaching past the image edge, or a
  birefringence image smaller than its sum image, no longer makes Polarity Plot, Surface
  Perpendicularity, Batch PPM Analysis or the mask preview drop the collagen mask (or fail), and
  Create Detections no longer skips such an annotation. Results match QuPath 0.7.0, except that the
  birefringence mask for an object past the left or top image edge now lines up with the object
  (QuPath 0.7.0 shifted it by the overhang). The Hue Range Filter highlight no longer logs errors
  after a different image is opened in its viewer; it pauses until the original image is shown
  again.
- **Back-Propagate Annotations works on rotated working images.** Sub-images acquired from a
  rotated parent, such as "(rotated 270) (Camera View)" on the four-slide holder, had their
  annotations put in the wrong place on the original base image, because only the mirror was
  undone and the rotation was ignored. A parent that was rotated but not mirrored was not found
  at all. The command now uses the same sub-image to base mapping as the QPSC Propagation
  Manager: the recorded source rectangle, then the tile outlines on the parent, then the slide
  alignment. Annotations propagated earlier from a rotated parent are in the wrong place; delete
  them and run the propagation again. A sub-image whose field of view cannot be determined is now
  skipped with a log message instead of being placed with no half-field shift.
- **Back-Propagate Annotations closes the images it reads.** Every sub-image and target image
  it opened stayed open until QuPath closed, which on Windows keeps the image files locked (they
  could not be moved, renamed or deleted while QuPath was running).
- **Back-Propagate Annotations places annotations the same way with or without a microscope.**
  The shift by half a field of view was taken from the connected microscope's current objective,
  and was zero with no microscope connected, so the same project gave different positions at the
  microscope and on an analysis computer. It now comes from the sub-image's own recorded field of
  view (or its modality, objective and detector in the microscope configuration). For a 20x
  sub-image with a 681.6 um wide field the difference is 340.8 um. Annotations propagated
  earlier with no microscope connected, or with a different objective mounted, may be off by up
  to half a field; run the propagation again. The command also no longer tries to connect to
  the microscope server when the sub-image records its field of view.
- **An image with no pixel size is refused instead of treated as 1 um per pixel.** Create
  Detections in the Hue Range Filter stops with a message (it used to apply the minimum-area
  filter and write "Area um^2" in pixel units). Batch PPM Analysis skips surface perpendicularity
  for such an image, counts it as an error and names it in the summary; polarity, which does not
  use the pixel size, still runs.
- **A task that dies part-way is no longer run a second time when its script reports no
  progress.** The retry on a replacement worker used to apply to any thread death before the first
  progress report, so a script that never reported progress could run twice and repeat its work.
  Once Python has started the task, a thread death is reported as a failure, as it already was for
  a script that did report progress.

### Changed

- Requires ppm_library 1.6.0, which refuses 16-bit and other non-8-bit images with an error
  instead of wrapping their values to 8 bits.

## [0.3.0] - 2026-12-13

### Changed

- **Requires QPSC 0.15.0 or later.** PPM Analysis now shares its window style with QPSC, which
  first ships in QPSC 0.15.0. With an older QPSC, PPM Analysis shows "PPM Analysis - QPSC Update
  Needed" when QuPath starts, and its menu offers only **Update QPSC extension (required)...**
  until QPSC is updated.
- **New window style.** The analysis windows (Hue Range Filter, Polarity Plot and its Run on
  Objects dialog, Surface Perpendicularity and its results, Batch PPM Analysis and its progress
  window, the mask preview, and the Back-Propagate Annotations confirmation) have a colored PPM
  header with a "PPM" label, group their settings in framed sections, and keep their buttons in a
  bar along the bottom. The environment setup, environment location and Python console windows
  show "No modality" instead. Colors follow QuPath's light and dark themes, including the text on
  the plots, which was black and hard to read on the dark theme. Long names wrap instead of being
  cut off, and in the Batch PPM Analysis list, sample names with underscores show in full (an
  underscore used to disappear).
- **The Python environment location is offered before the first download.** The setup window
  shows the location with **Change...** and **Use default**, and an analysis started before the
  environment exists asks first (Polarity Plot, Surface Perpendicularity, Batch PPM Analysis);
  Cancel downloads nothing. With a chosen location, the download cache goes in a `pixi-cache`
  folder beside the environments instead of your home folder.

### Fixed

- **The polarity plot draws its wedges on the same side as the mean line.** The histogram
  wedges were drawn mirrored below the baseline (a 40-50 deg bin appeared at about -45 deg),
  while the mean line and the 0 / 90 / 180 labels were correctly above it. Angles are measured
  counterclockwise from the image's horizontal axis, and the wedges now follow that, so a
  40-50 deg bin sits up and to the right, beside the mean line. Only the picture was wrong: the
  histogram counts, circular mean, standard deviation and alignment, the measurements added to
  objects, and the batch result files are unchanged.
- **The Python analysis uses UTF-8 on every computer.** On Windows it no longer falls back to the
  system code page for files, paths and error messages, which could garble names that contain
  non-English characters.

## [0.2.5] - 2026-11-10

### Changed

- **Hue-to-angle uses the spoke table from the reference-slide calibration.** Calibration
  files written by ppm_library after 2026-11-04 carry `lut_angle`, a table through the measured
  spokes; `PPMCalibration.hueToAngle` and `angleToHue` interpolate it, matching ppm_library's
  `hue_to_angle` to 1e-6 deg. The straight line was 2 to 3.5 deg RMS off on the PPM rig's
  sunburst images. Older files, with no table, still use the straight line. The log line on
  loading says which is in use.
- **The Python worker no longer picks up packages and libraries from outside its environment.**
  A `pip install --user` package in `~/.local`, a `PYTHONPATH` or `PYTHONHOME` QuPath was started
  with, and `LD_LIBRARY_PATH` folders added by a QuPath launch script reached the worker ahead of
  the locked packages. The worker now starts with user site-packages off, `PYTHONPATH`/`PYTHONHOME`
  empty, and on Linux `LD_LIBRARY_PATH` set to the environment's own `lib` folder plus any folder
  holding the NVIDIA driver. What was not passed on is named in the QuPath log.

### Fixed

- **Works when QuPath's language or number format is Turkish, German, French or another
  non-English locale.** With QuPath's language set to Turkish, an image whose angle tag or name
  read `BIREF` lowered to a dotless i and was not found as the analysis set's birefringence image.
  Every case conversion now uses `Locale.ROOT`. Hue-range detection class names (`PPM 0-30`),
  the per-annotation output folders and back-propagated annotation names no longer take local
  digits.

## [0.2.4] - 2026-10-21

### Changed
- **Built against qupath-extension-qpsc 0.11.0** (was 0.10.0). PPM compiles against QPSC classes, so it is built against the release users run; CI and the release build check out qpsc v0.11.0 and tiles-to-pyramid v0.7.1.
- **The Appose plumbing is the copy shared with the other Appose extensions** (ApposeSupport, ApposeTaskRunner, ApposeEnvLocation, ApposeArrays, ApposeGpu). A task that fails with a dead worker or "thread death" before it has reported progress is retried once on a replacement worker. The environment pins appose 0.12, the release with the thread-death fix, and the lock is regenerated for it.

### Fixed
- **Dialog titles are unique, so saved window sizes no longer collide.** The Dialog Position Manager keys saved geometry on the window title. An error or progress popup that shared a content window's title overwrote that window's saved size when it closed, and two different content dialogs with one title overwrote each other. Popups now carry a suffix (- Error, - Confirm, - Progress, - Result).
- **The catalog notification reads the jar URL under either field name.** The dispatch died with "No .jar asset found on release v0.2.3" while the jar was on the release, because `gh release view` names the field differently from the release webhook.

## [0.2.3] - 2026-09-20

### Fixed
- **A dead Appose worker no longer fails silently.** The analysis workflows recover from a worker that has died, run without a network connection, and report failures instead of swallowing them.
- **Back-propagation follows QPSC's baked parity** rather than deriving orientation itself, so propagated objects land correctly on stage-inverted scopes.

### Changed
- **Built against qupath-extension-qpsc 0.10.0** (was 0.9.0), the current release. PPM compiles against QPSC classes, so it must be built against the version users actually run.
- **Requires QuPath 0.7.0** (was declared as 0.6.0).
- **The Appose environment location is configurable**, and each extension names itself in its own environment-cleanup dialog, so it is clear which extension is asking.

### Added
- **Documented the biref-mask provenance columns** and what a window-analysis failure means.
- **Automated releases.** Tagging `vX.Y.Z` now builds the shadow jar and publishes the release; previously the jar was built by hand on a maintainer's machine.

## [0.2.2] - 2026-07-23

### Changed
- Appose (the embedded Python environment manager for the PPM analysis workflows) bumped from 0.10.0 to 0.12.0. No analysis behavior changes.

## [0.2.1] - 2026-06-09

## [0.2.0] - 2026-05-27

### Changed
- QuPath 0.7.0 / Java 25; analysis-only (hardware code lives in qupath-extension-qpsc).
