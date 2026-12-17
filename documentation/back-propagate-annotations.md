# Back-Propagate Annotations

[Back to README](../README.md) | [QPSC Documentation](https://github.com/uw-loci/qupath-extension-qpsc) | [ppm_library Reference](https://github.com/uw-loci/ppm_library)

---

## Purpose

Transfers annotations from sub-images (acquired via QPSC's Existing Image workflow) back to the parent/base image, transforming coordinates from each sub-image onto the base image. This allows analysis performed on high-resolution sub-acquisitions to be visualized and compared in the context of the original overview image.

## When to Use

- After drawing or generating annotations on PPM sub-images (e.g., tumor boundaries, collagen regions)
- When you want to see all annotations from multiple sub-acquisitions overlaid on a single parent image
- To consolidate results from [Batch PPM Analysis](batch-ppm-analysis.md) onto the overview image

## Prerequisites

1. **Multi-sample project** -- A QPSC project with sub-images acquired via the Existing Image workflow
2. **Placement data** -- Sub-images need the source rectangle recorded on them, or tile outlines on the parent image, or alignment transforms and XY offset metadata (all set automatically during acquisition; see How It Works)
3. **Classified annotations** -- Annotations on sub-images must have a classification (PathClass) assigned

## How It Works

The coordinate transform chain for each annotation:

```
sub-image pixels  -->  working image pixels  -->  original base pixels
        (where the sub-image sits)      (undo mirror, then rotation)
```

The working image is the parent the sub-image was acquired from: the base itself, or a
rotated and/or mirrored copy of it (for example "(rotated 270) (Camera View)" on the
four-slide holder). Its rotation and mirror are read from the project and undone in one step.

Where the sub-image sits on the working image is taken from the first of these that exists,
the same order the QPSC Propagation Manager uses:

1. the source rectangle recorded on the sub-image;
2. the acquisition's tile outlines on the working image;
3. the slide alignment plus the sub-image's recorded stage position (pixel size, XY offset,
   half a field of view).

The first two do not depend on the stage, so they stay right after a slide is realigned.

1. **Discovery** -- Finds image collections with both sub-images and parent images
2. **Class collection** -- Discovers all annotation classes across sub-images
3. **Configuration** -- User selects target image and classes to propagate
4. **Transformation** -- Each annotation is transformed through the coordinate chain
5. **Insertion** -- Transformed annotations are added to the target image and saved

## Dialog Settings

### Target Image

| Option | Description |
|--------|-------------|
| **Original base image** (default) | Propagate to the original (unrotated, non-flipped) image |
| **Flipped XY parent** | Propagate to the rotated and/or flipped working image the sub-images were acquired from |

If any collection is missing the original base image, a note appears on the Original option.

### Annotation Classes

- All discovered annotation classes are listed with checkboxes (all selected by default)
- Use **Check All** / **Check None** to quickly toggle selections
- Only annotations with a selected class will be propagated

### Options

| Option | Default | Description |
|--------|---------|-------------|
| **Include measurements** | Enabled | Copy measurement values from the source annotations to the propagated copies |
| **Lock propagated annotations** | Enabled | Lock the propagated annotations to prevent accidental editing. Recommended since these are derived data |

## Output

- **Propagated annotations** -- Appear on the target image with names prefixed by the source acquisition region (e.g., "Region_1: Tumor boundary")
- **Preserved classification** -- All PathClass assignments are maintained
- **Preserved measurements** -- If enabled, all measurement values are copied
- **Summary notification** -- Shows how many annotations were successfully propagated

## Important Notes

- Annotations without a classification (PathClass) are **not propagated** -- classify them first
- The transform depends on correct placement data -- if the source rectangle, tile outlines or alignment used for a sub-image was poor, propagated annotations may be offset
- The shift by half a field of view comes from the sub-image's recorded field of view (or its modality, objective and detector in the microscope configuration), so the same project gives the same positions with or without a microscope connected. Annotations propagated before this change, with no microscope connected or with a different objective mounted, may be off by up to half a field of view; run the propagation again
- Annotations propagated earlier from a rotated working image (for example "(rotated 270)") were placed in the wrong position on the base image. Delete them and run the propagation again
- Propagated annotations are **copies** -- editing or deleting them does not affect the originals on sub-images
- The workflow processes all sub-images in a collection automatically

## Troubleshooting

| Problem | Likely Cause | Solution |
|---------|-------------|----------|
| No collections found | Missing metadata | Ensure sub-images were acquired via QPSC's Existing Image workflow |
| No classified annotations | Annotations not classified | Assign PathClass to annotations on sub-images |
| Annotations offset on target | Poor alignment | Re-run Microscope Alignment workflow in QPSC |
| Log: "no stamped rectangle, no tile detections on the parent image and no slide alignment" | Nothing records where the sub-image sits | Ensure alignment was completed for this sample, or keep the acquisition's tile outlines on the parent image |
| Log: "Cannot determine the field of view" | The sub-image records no field of view and its objective and detector are not in the active microscope configuration | Open the project with the acquiring microscope's configuration |

## Related Workflows

- [Batch PPM Analysis](batch-ppm-analysis.md) -- Generate analysis annotations to propagate
- [Surface Perpendicularity](surface-perpendicularity.md) -- Analysis that produces annotations suitable for propagation
- [QPSC Existing Image Acquisition](https://github.com/uw-loci/qupath-extension-qpsc) -- Creates the sub-images and alignment data
