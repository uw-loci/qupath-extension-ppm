package qupath.ext.ppm;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import qupath.ext.qpsc.ui.style.QpscStyle;
import qupath.ext.qpsc.utilities.ImageMetadataManager;

/**
 * The startup guard: PPM installs its menus only when QPSC and QPSC's window kit load. A QPSC
 * without the kit (0.14.0 and older) or no QPSC at all is simulated by a class loader that hides
 * those packages.
 */
class PPMExtensionQpscProbeTest {

    /** A loader that delegates to the test's loader but cannot find classes under the prefixes. */
    private static ClassLoader hiding(String... prefixes) {
        return new ClassLoader(PPMExtensionQpscProbeTest.class.getClassLoader()) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                for (String p : prefixes) {
                    if (name.startsWith(p)) {
                        throw new ClassNotFoundException(name);
                    }
                }
                return super.loadClass(name, resolve);
            }
        };
    }

    @Test
    void qpscWithTheWindowKitIsAccepted() {
        assertEquals(
                PPMExtension.QpscStatus.OK, PPMExtension.probeQpsc(PPMExtensionQpscProbeTest.class.getClassLoader()));
    }

    @Test
    void qpscWithoutQpscStyleIsRefused() {
        assertEquals(
                PPMExtension.QpscStatus.NO_WINDOW_KIT,
                PPMExtension.probeQpsc(hiding("qupath.ext.qpsc.ui.style.")),
                "a QPSC whose jar has no QpscStyle must not get PPM's menus");
    }

    @Test
    void noQpscIsReportedAsMissing() {
        assertEquals(PPMExtension.QpscStatus.MISSING, PPMExtension.probeQpsc(hiding("qupath.ext.qpsc.")));
    }

    /** The probe names real classes, so a rename in QPSC fails here rather than in a user's QuPath. */
    @Test
    void probedClassNamesExistInQpsc() {
        assertEquals(QpscStyle.class.getName(), PPMExtension.QPSC_STYLE_CLASS);
        assertEquals(ImageMetadataManager.class.getName(), PPMExtension.QPSC_SENTINEL_CLASS);
    }
}
