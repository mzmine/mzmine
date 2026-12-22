package io.github.mzmine.modules.dataprocessing.id_spectral_library_match;

import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.datamodel.MassSpectrum;
import io.github.mzmine.datamodel.MassSpectrumType;
import io.github.mzmine.datamodel.MergedMassSpectrum;
import io.github.mzmine.datamodel.MergedMassSpectrum.MergingType;
import io.github.mzmine.datamodel.PolarityType;
import io.github.mzmine.datamodel.PseudoSpectrumType;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.features.Feature;
import io.github.mzmine.datamodel.features.FeatureListRow;
import io.github.mzmine.datamodel.impl.SimplePseudoSpectrum;
import io.github.mzmine.datamodel.impl.SimpleScan;
import io.github.mzmine.datamodel.impl.masslist.ScanPointerMassList;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.combowithinput.MsLevelFilter;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.project.impl.RawDataFileImpl;
import io.github.mzmine.util.exceptions.MissingMassListException;
import io.github.mzmine.util.scans.ScanUtils;
import io.github.mzmine.util.scans.SpectraMerging;
import io.github.mzmine.util.scans.SpectraMerging.IntensityMergingType;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import javafx.scene.paint.Color;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/**
 * The query spectra of {@link RowsSpectralMatchTask}: MS1 matching searches the GC-EI pseudo
 * spectra of a row, also after the spectra merge selection merged them across samples.
 */
class RowsSpectralMatchTaskTest {

  private final RawDataFile fileA = new RawDataFileImpl("query-scans-a", null, null, Color.BLACK);
  private final RawDataFile fileB = new RawDataFileImpl("query-scans-b", null, null, Color.BLACK);

  @Test
  void ms1MatchingSearchesThePseudoSpectraMergedAcrossSamples() throws MissingMassListException {
    final Scan pseudoA = gcEiPseudoSpectrum(fileA);
    final Scan pseudoB = gcEiPseudoSpectrum(fileB);
    final Scan ms1 = ms1Scan(fileA);
    final FeatureListRow row = row(List.of(pseudoA, pseudoB), ms1);

    // the default spectra merge selection keeps merged spectra only, no input scans
    final List<Scan> scans = task(row).getScans(row);

    Assertions.assertFalse(scans.isEmpty());
    Assertions.assertFalse(scans.contains(ms1), "the raw MS1 scan is not searched");
    Assertions.assertTrue(scans.stream().allMatch(ScanUtils::isGcEiScan));
    final MergedMassSpectrum merged = scans.stream().filter(MergedMassSpectrum.class::isInstance)
        .map(MergedMassSpectrum.class::cast).findFirst().orElseThrow();
    Assertions.assertEquals(Set.<MassSpectrum>of(pseudoA, pseudoB),
        Set.copyOf(merged.getSourceSpectra()));
  }

  @Test
  void ms1MatchingSearchesTheSinglePseudoSpectrumOfASample() throws MissingMassListException {
    final Scan pseudo = gcEiPseudoSpectrum(fileA);
    final FeatureListRow row = row(List.of(pseudo), ms1Scan(fileA));

    Assertions.assertEquals(List.of(pseudo), task(row).getScans(row));
  }

  @Test
  void ms1MatchingSearchesTheMs1ScanOfRowsWithoutPseudoSpectra()
      throws MissingMassListException {
    final Scan ms1 = ms1Scan(fileA);
    final FeatureListRow row = row(List.of(), ms1);

    Assertions.assertEquals(List.of(ms1), task(row).getScans(row));
  }

  @Test
  void ms1MatchingSearchesTheMs1ScanOfRowsWithoutGcEiSpectra() throws MissingMassListException {
    final Scan ms1 = ms1Scan(fileA);
    final FeatureListRow row = row(List.of(diaPseudoSpectrum(fileA)), ms1);

    Assertions.assertEquals(List.of(ms1), task(row).getScans(row));
  }

  @Test
  void mergedSpectraAreGcEiOnlyIfAllSourcesAre() {
    final Scan pseudoA = gcEiPseudoSpectrum(fileA);
    final Scan pseudoB = gcEiPseudoSpectrum(fileB);
    final Scan ms1 = ms1Scan(fileB);
    final Scan dia = diaPseudoSpectrum(fileB);

    Assertions.assertTrue(ScanUtils.isGcEiScan(pseudoA));
    Assertions.assertFalse(ScanUtils.isGcEiScan(ms1));
    Assertions.assertFalse(ScanUtils.isGcEiScan(dia));
    Assertions.assertFalse(ScanUtils.isGcEiScan(null));
    Assertions.assertTrue(ScanUtils.isGcEiScan(merge(pseudoA, pseudoB)));
    Assertions.assertFalse(ScanUtils.isGcEiScan(merge(pseudoA, ms1)));
    Assertions.assertFalse(ScanUtils.isGcEiScan(merge(pseudoA, dia)));
  }

  /**
   * A task that matches MS1 spectra with the default spectra merge selection.
   */
  private static @NotNull RowsSpectralMatchTask task(@NotNull final FeatureListRow row) {
    final ParameterSet parameters = new SpectralLibrarySearchParameters().cloneParameterSet();
    parameters.setParameter(SpectralLibrarySearchParameters.msLevelFilter, MsLevelFilter.of(1));
    return new RowsSpectralMatchTask(new MZmineProjectImpl(), parameters, List.of(row),
        Instant.now());
  }

  private static @NotNull FeatureListRow row(@NotNull final List<Scan> fragmentScans,
      @Nullable final Scan representativeScan) {
    final Feature feature = Mockito.mock(Feature.class);
    Mockito.when(feature.getRepresentativeScan()).thenReturn(representativeScan);
    final FeatureListRow row = Mockito.mock(FeatureListRow.class);
    Mockito.when(row.getAllFragmentScans()).thenReturn(fragmentScans);
    Mockito.when(row.getBestFeature()).thenReturn(feature);
    return row;
  }

  private static @NotNull Scan gcEiPseudoSpectrum(@NotNull final RawDataFile file) {
    return new SimplePseudoSpectrum(file, 1, 5f, null, new double[]{57.07, 71.09, 85.10},
        new double[]{100, 60, 30}, PolarityType.POSITIVE, "pseudo", PseudoSpectrumType.GC_EI);
  }

  /**
   * A DIA pseudo MS2 spectrum, which is a pseudo spectrum but no GC-EI spectrum.
   */
  private static @NotNull Scan diaPseudoSpectrum(@NotNull final RawDataFile file) {
    return new SimplePseudoSpectrum(file, 2, 5f, null, new double[]{57.07, 71.09, 85.10},
        new double[]{100, 60, 30}, PolarityType.POSITIVE, "dia", PseudoSpectrumType.LC_DIA);
  }

  private static @NotNull Scan ms1Scan(@NotNull final RawDataFile file) {
    final Scan scan = new SimpleScan(file, 1, 1, 5f, null,
        new double[]{43.05, 57.07, 71.09, 85.10, 207.03}, new double[]{80, 100, 60, 30, 500},
        MassSpectrumType.CENTROIDED, PolarityType.POSITIVE, "ms1", null);
    scan.addMassList(new ScanPointerMassList(scan));
    return scan;
  }

  private static @NotNull MergedMassSpectrum merge(@NotNull final Scan... scans) {
    return SpectraMerging.mergeSpectra(List.of(scans), new MZTolerance(0.01, 10),
        MergingType.ALL_ENERGIES, IntensityMergingType.MAXIMUM, null);
  }
}
