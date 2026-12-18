"""
Appose worker initialization script for PPM analysis (ppm_library).

Called once via pythonService.init() when the worker process starts.
Sets up persistent globals that remain available across all task() calls.

CRITICAL: All output must go to sys.stderr, NOT sys.stdout.
Appose uses stdout for its JSON-based IPC protocol.
"""
import sys
import os
import logging
import threading
import time

logging.basicConfig(
    level=logging.INFO,
    stream=sys.stderr,
    format="%(asctime)s - %(name)s - %(levelname)s - %(message)s"
)

logger = logging.getLogger("ppm.appose")

try:
    # Set non-interactive backend before any matplotlib import
    # (ppm_library imports matplotlib for visualization)
    import matplotlib
    matplotlib.use('Agg')

    import numpy
    import scipy
    import skimage
    import ppm_library
    from ppm_library.analysis.region_analysis import analyze_region
    from ppm_library.analysis.surface_analysis import (
        analyze_perpendicularity,
        rasterize_geojson_to_mask,
    )
    from ppm_library.calibration.radial import RadialCalibrationResult

    logger.info("PPM analysis packages loaded successfully")
    logger.info("  ppm_library: %s", getattr(ppm_library, '__version__', 'unknown'))
    logger.info("  numpy: %s", numpy.__version__)
    logger.info("  scipy: %s", scipy.__version__)
    logger.info("  scikit-image: %s", skimage.__version__)

    init_error = None

except Exception as e:
    logger.error("Failed to initialize PPM analysis: %s", e)
    init_error = str(e)
