# Changelog

All notable changes to the QuPath PPM Extension will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Changed

- **PPM windows use the QPSC look.** The analysis windows (Hue Range Filter, Polarity Plot and
  its Run on Objects dialog, Surface Perpendicularity and its results, Batch PPM Analysis and its
  progress window, the mask preview, the back-propagation confirmation) carry a PPM header band or
  stripe with a PPM chip, group their settings in cards and keep their buttons in a bar at the
  bottom; the environment setup and Python console windows carry the
  neutral "No modality" cue. Colors follow QuPath's light and dark themes, including the text on
  the plots. Long names wrap instead of being cut, and sample names with underscores show in full
  in the batch list (an underscore used to be taken as a keyboard shortcut marker).
- **Requires the QPSC release after 0.14.0** (built against the QPSC 0.14.0 development line that
  carries the shared window styling). With an older QPSC, PPM shows "PPM Analysis - QPSC Update
  Needed" at startup and its menu offers only **Update QPSC extension (required)...**.

- **The Python environment location is offered before the first download.** The setup window
  shows the location with **Change...** and **Use default**, and an analysis started before the
  environment exists asks first (Polarity Plot, Surface Perpendicularity, Batch PPM Analysis);
  Cancel builds nothing. With a chosen location, pixi's download cache goes in `pixi-cache`
  beside the environments instead of the home folder.

### Fixed

- **The polarity plot draws its wedges on the right side.** The histogram wedges were drawn
  mirrored below the baseline (a 40-50 deg bin appeared at about -45 deg) while the mean line,
  the tick marks and the 0 / 90 / 180 labels were above it, as they should be. PPM measures fiber
  angles counterclockwise from the image's +x axis with y up, and the wedges now follow that
  convention, so a 40-50 deg bin sits up and to the right, beside the mean line. Only the
  on-screen drawing was wrong: the histogram counts, circular mean, standard deviation and
  alignment, the measurements written to objects and the batch results files were never computed
  from the drawing and are unchanged.
- **The Python worker runs in UTF-8 mode on every host.** It starts with `PYTHONUTF8=1` (unless
  QuPath was started with `PYTHONUTF8` set), so on Windows files it reads or writes without an
  explicit encoding, paths and its error output use UTF-8 like the Linux and macOS workers,
  instead of the ANSI code page. Shared Appose plumbing; the same change is in QP-CAT, the DL
  Pixel Classifier, cellAPpose and Fiber Analysis.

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
