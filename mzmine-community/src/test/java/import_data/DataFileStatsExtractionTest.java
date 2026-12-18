package import_data;

import com.google.common.collect.Range;
import io.github.mzmine.datamodel.ImagingFrame;
import io.github.mzmine.datamodel.PolarityType;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.features.FeatureList.FeatureListAppliedMethod;
import io.github.mzmine.modules.io.import_rawdata_all.AllSpectralDataImportParameters;
import io.github.mzmine.modules.io.import_rawdata_imzml.Coordinates;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.util.exceptions.MissingMassListException;
import java.util.Arrays;
import java.util.List;
import javafx.collections.FXCollections;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import testutils.MZmineTestUtil;

class DataFileStatsExtractionTest {

  @BeforeAll
  static void initMzmine() {
    MZmineTestUtil.startMzmineCore();
  }

  @Test
  void preservesThePositionOfMissingValuesInMixedSamples() {
    final ImagingFrame missing = frame();
    final ImagingFrame present = frame();
    Mockito.doReturn(23).when(present).getMaxMobilityScanMassListDataPoints();
    Mockito.when(present.getCoordinates()).thenReturn(new Coordinates(2, 4, 0));

    final DataFileStats missingFirst = extractFrames(missing, present);
    final DataFileStats missingLast = extractFrames(present, missing);
    Assertions.assertAll(
        () -> Assertions.assertEquals(Arrays.asList(null, 23), missingFirst.imsMaxCentroidDataPoints()),
        () -> Assertions.assertEquals(Arrays.asList(23, null), missingLast.imsMaxCentroidDataPoints()),
        () -> Assertions.assertEquals(Arrays.asList(null, "2,4"), missingFirst.imageScanCoord()),
        () -> Assertions.assertEquals(Arrays.asList("2,4", null), missingLast.imageScanCoord()));
  }

  @Test
  void surfacesUnexpectedStorageErrorsDuringExtraction() {
    final ImagingFrame broken = frame();
    Mockito.doThrow(new IllegalStateException("Broken storage")).when(broken)
        .getMaxMobilityScanMassListDataPoints();

    final IllegalStateException error = Assertions.assertThrows(IllegalStateException.class,
        () -> extractFrames(broken, frame()));
    Assertions.assertEquals("Broken storage", error.getMessage());
  }

  @Test
  void retainsEmptyListsWhenEverySampleIsMissing() {
    final DataFileStats stats = extractFrames(frame(), frame());

    Assertions.assertEquals(List.of(), stats.imsMaxCentroidDataPoints());
    Assertions.assertEquals(List.of(), stats.imageScanCoord());
  }

  /**
   * Builds a file of supplied imaging frames and executes the real statistics extraction.
   *
   * @param frames Imaging frames in raw data order
   * @return the extracted statistics
   */
  private static @NotNull DataFileStats extractFrames(final @NotNull ImagingFrame... frames) {
    final RawDataFile raw = Mockito.mock(RawDataFile.class);
    final FeatureListAppliedMethod applied = Mockito.mock(FeatureListAppliedMethod.class);
    final ParameterSet parameters = Mockito.mock(ParameterSet.class);
    Mockito.when(raw.getAppliedMethods()).thenReturn(FXCollections.observableArrayList(applied));
    Mockito.when(applied.getParameters()).thenReturn(parameters);
    Mockito.when(parameters.getValue(AllSpectralDataImportParameters.advancedImport)).thenReturn(false);
    Mockito.when(raw.getNumOfScans()).thenReturn(frames.length);
    for (int i = 0; i < frames.length; i++) {
      Mockito.when(raw.getScan(i)).thenReturn(frames[i]);
    }
    return DataFileStats.extract(raw);
  }

  /**
   * Builds an imaging frame with raw data and absent optional results.
   *
   * @return the imaging frame used as input
   */
  private static @NotNull ImagingFrame frame() {
    final ImagingFrame frame = Mockito.mock(ImagingFrame.class);
    Mockito.when(frame.getScanningMZRange()).thenReturn(Range.closed(100d, 500d));
    Mockito.when(frame.getPolarity()).thenReturn(PolarityType.POSITIVE);
    Mockito.when(frame.getMobilityRange()).thenReturn(Range.closed(0.5, 1.5));
    Mockito.when(frame.getMobilityScans()).thenReturn(List.of());
    // Use doThrow so the case with a present mass list can override this default.
    Mockito.doThrow(new MissingMassListException("Fixture has no mobility mass list"))
        .when(frame).getMaxMobilityScanMassListDataPoints();
    return frame;
  }
}
