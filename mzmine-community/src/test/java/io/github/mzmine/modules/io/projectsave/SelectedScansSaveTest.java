package io.github.mzmine.modules.io.projectsave;

import com.google.common.collect.Range;
import io.github.mzmine.datamodel.FeatureStatus;
import io.github.mzmine.datamodel.MassSpectrumType;
import io.github.mzmine.datamodel.PolarityType;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.featuredata.impl.SimpleIonTimeSeries;
import io.github.mzmine.datamodel.features.FeatureList;
import io.github.mzmine.datamodel.features.ModularFeature;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.ModularFeatureListRow;
import io.github.mzmine.datamodel.features.SimpleFeatureListAppliedMethod;
import io.github.mzmine.datamodel.impl.SimpleScan;
import io.github.mzmine.modules.MZmineRunnableModule;
import io.github.mzmine.modules.dataprocessing.align_path.PathAlignerParameters;
import io.github.mzmine.modules.dataprocessing.align_path.functions.ScoreAligner;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.MassDetectionModule;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.MassDetectionParameters;
import io.github.mzmine.modules.dataprocessing.filter_neutralloss.NeutralLossFilterModule;
import io.github.mzmine.modules.dataprocessing.filter_neutralloss.NeutralLossFilterParameters;
import io.github.mzmine.modules.dataprocessing.id_isotopepeakscanner.IsotopePeakScannerModule;
import io.github.mzmine.modules.dataprocessing.id_isotopepeakscanner.IsotopePeakScannerParameters;
import io.github.mzmine.modules.dataprocessing.id_spectral_library_match.library_to_featurelist.SpectralLibraryToFeatureListModule;
import io.github.mzmine.modules.dataprocessing.id_spectral_library_match.library_to_featurelist.SpectralLibraryToFeatureListParameters;
import io.github.mzmine.modules.dataprocessing.norm_intensity.FeatureRowNormalizationFunction;
import io.github.mzmine.modules.dataprocessing.norm_intensity.IntensityNormalizationSummary;
import io.github.mzmine.modules.dataprocessing.norm_intensity.RawFileNormalizationFunction;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelection;
import io.github.mzmine.parameters.parametertypes.selectors.SpectralLibrarySelection;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.parameters.parametertypes.tolerances.RTTolerance;
import io.github.mzmine.parameters.parametertypes.tolerances.RTTolerance.Unit;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.project.impl.RawDataFileImpl;
import io.github.mzmine.taskcontrol.Task;
import io.github.mzmine.taskcontrol.TaskStatus;
import io.github.mzmine.util.spectraldb.entry.DBEntryField;
import io.github.mzmine.util.spectraldb.entry.SpectralDBEntry;
import io.github.mzmine.util.spectraldb.entry.SpectralLibrary;
import java.io.File;
import java.io.OutputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipOutputStream;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Feature lists can only be saved in a project if the module that created them set the selected
 * scans.
 */
class SelectedScansSaveTest {

  private static final double MZ = 500d;
  private MZmineProjectImpl project;

  @BeforeEach
  void setUp() {
    project = new MZmineProjectImpl();
    ProjectService.getProjectManager().setCurrentProject(project);
  }

  @AfterEach
  void tearDown() {
    ProjectService.getProjectManager().setCurrentProject(new MZmineProjectImpl());
  }

  @Test
  void neutralLossFilter() throws Exception {
    final double waterLoss = 18.0106;
    final ModularFeatureList source = createSourceList(MZ + waterLoss, 1E5);

    final ParameterSet parameters = new NeutralLossFilterParameters().cloneParameterSet();
    parameters.setParameter(NeutralLossFilterParameters.PEAK_LISTS,
        new FeatureListsSelection(source));
    parameters.setParameter(NeutralLossFilterParameters.mzTolerance, new MZTolerance(0.005, 5));
    parameters.setParameter(NeutralLossFilterParameters.checkRT, true);
    parameters.setParameter(NeutralLossFilterParameters.rtTolerance,
        new RTTolerance(0.1f, Unit.MINUTES));
    parameters.setParameter(NeutralLossFilterParameters.minHeight, 0d);
    parameters.setParameter(NeutralLossFilterParameters.neutralLoss, waterLoss);
    parameters.setParameter(NeutralLossFilterParameters.molecule, "");
    parameters.setParameter(NeutralLossFilterParameters.suffix, "filtered");

    runAndAssertSavable(new NeutralLossFilterModule(), parameters, source);
  }

  @Test
  void isotopePeakScanner() throws Exception {
    // 79Br and 81Br
    final ModularFeatureList source = createSourceList(MZ + 1.99795, 0.9728E5);

    final ParameterSet parameters = new IsotopePeakScannerParameters().cloneParameterSet();
    parameters.setParameter(IsotopePeakScannerParameters.PEAK_LISTS,
        new FeatureListsSelection(source));
    parameters.setParameter(IsotopePeakScannerParameters.mzTolerance, new MZTolerance(0.005, 5));
    parameters.setParameter(IsotopePeakScannerParameters.checkRT, true);
    parameters.setParameter(IsotopePeakScannerParameters.rtTolerance,
        new RTTolerance(0.1f, Unit.MINUTES));
    parameters.setParameter(IsotopePeakScannerParameters.element, "Br");
    parameters.setParameter(IsotopePeakScannerParameters.autoCarbonOpt, false);
    parameters.setParameter(IsotopePeakScannerParameters.charge, 1);
    parameters.setParameter(IsotopePeakScannerParameters.minPatternIntensity, 0.01);
    parameters.setParameter(IsotopePeakScannerParameters.mergeWidth, 0.0005);
    parameters.setParameter(IsotopePeakScannerParameters.minHeight, 0d);
    parameters.setParameter(IsotopePeakScannerParameters.checkIntensity, true);
    parameters.setParameter(IsotopePeakScannerParameters.minRating, 0.9);
    parameters.setParameter(IsotopePeakScannerParameters.ratingChoices,
        IsotopePeakScannerParameters.ratingTypeChoices[0]);
    parameters.setParameter(IsotopePeakScannerParameters.calculate_accurate_average, false);
    parameters.setParameter(IsotopePeakScannerParameters.suffix, "isotopes");

    runAndAssertSavable(new IsotopePeakScannerModule(), parameters, source);
  }

  @Test
  void spectralLibraryToFeatureList() {
    final SpectralLibrary library = new SpectralLibrary(null, new File("library.mgf"));
    // two entries of the same compound, so that the single scans and the grouped list are created
    for (int i = 0; i < 2; i++) {
      library.addEntry(new SpectralDBEntry(null, new double[]{100d, 200d}, new double[]{50d, 100d},
          Map.of(DBEntryField.NAME, "compound", DBEntryField.PRECURSOR_MZ, MZ)));
    }
    project.addSpectralLibrary(library);

    final ParameterSet parameters = new SpectralLibraryToFeatureListParameters().cloneParameterSet();
    parameters.setParameter(SpectralLibraryToFeatureListParameters.libraries,
        new SpectralLibrarySelection());

    runModule(new SpectralLibraryToFeatureListModule(), parameters);

    final List<FeatureList> results = project.getCurrentFeatureLists();
    Assertions.assertEquals(2, results.size());
    for (final FeatureList result : results) {
      final RawDataFile file = result.getRawDataFile(0);
      // saving is not tested, projects cannot store the library scans in the matches
      Assertions.assertEquals(file.getScans(), result.getSeletedScans(file));
    }
  }

  /**
   * Lists without rows, because the aligner cannot align rows of different feature lists
   */
  @Test
  @Timeout(30)
  void pathAlignerMergesSelectedScans() {
    final RawDataFile fileA = createRawFile("a.mzML", MZ + 1, 1E5);
    final RawDataFile fileB = createRawFile("b.mzML", MZ + 1, 1E5);
    final ModularFeatureList listA = new ModularFeatureList("a", null, fileA);
    final ModularFeatureList listB = new ModularFeatureList("b", null, fileB);
    listA.setSelectedScans(fileA, List.copyOf(fileA.getScans().subList(0, 3)));
    listB.setSelectedScans(fileB, List.copyOf(fileB.getScans().subList(2, 6)));
    addAppliedMethod(listA);
    addAppliedMethod(listB);

    final ParameterSet parameters = new PathAlignerParameters().cloneParameterSet();
    parameters.setParameter(PathAlignerParameters.peakListName, "aligned");
    final FeatureList aligned = new ScoreAligner(new FeatureList[]{listA, listB}, parameters,
        null).align();

    Assertions.assertEquals(listA.getSeletedScans(fileA), aligned.getSeletedScans(fileA));
    Assertions.assertEquals(listB.getSeletedScans(fileB), aligned.getSeletedScans(fileB));
    // same as in the join aligner, only the history of the first list is kept
    Assertions.assertEquals(listA.getAppliedMethods(), aligned.getAppliedMethods());
  }

  private void runAndAssertSavable(final @NotNull MZmineRunnableModule module,
      final @NotNull ParameterSet parameters, final @NotNull ModularFeatureList source)
      throws Exception {
    runModule(module, parameters);

    final List<FeatureList> results = project.getCurrentFeatureLists().stream()
        .filter(list -> list != source).toList();
    Assertions.assertEquals(1, results.size());
    final FeatureList result = results.getFirst();
    Assertions.assertEquals(2, result.getNumberOfRows());
    final RawDataFile file = source.getRawDataFile(0);
    Assertions.assertEquals(source.getSeletedScans(file), result.getSeletedScans(file));
    // history of the source once and the new step
    Assertions.assertEquals(source.getAppliedMethods(),
        result.getAppliedMethods().subList(0, result.getAppliedMethods().size() - 1));
    // rows keep their IDs, so that the normalization of the source still applies
    Assertions.assertNotNull(result.getSettings().normalization());
    Assertions.assertEquals(source.getSettings(), result.getSettings());
    assertSavable(result);
  }

  private void runModule(final @NotNull MZmineRunnableModule module,
      final @NotNull ParameterSet parameters) {
    final List<Task> tasks = new ArrayList<>();
    module.runModule(project, parameters, tasks, Instant.now());
    Assertions.assertEquals(1, tasks.size());
    tasks.getFirst().run();
    Assertions.assertEquals(TaskStatus.FINISHED, tasks.getFirst().getStatus(),
        tasks.getFirst().getErrorMessage());
  }

  private static void assertSavable(final @NotNull FeatureList featureList) throws Exception {
    try (ZipOutputStream out = new ZipOutputStream(OutputStream.nullOutputStream())) {
      final FeatureListSaveTask task = new FeatureListSaveTask((ModularFeatureList) featureList,
          out);
      task.run();
      Assertions.assertEquals(TaskStatus.FINISHED, task.getStatus());
    }
  }

  /**
   * @return a list with two co-eluting features at {@link #MZ} and secondMz, that only uses a part
   * of the scans of the raw data file
   */
  private @NotNull ModularFeatureList createSourceList(final double secondMz,
      final double secondIntensity) {
    final RawDataFile raw = createRawFile("sample.mzML", secondMz, secondIntensity);
    project.addFile(raw);

    final List<Scan> selectedScans = List.copyOf(raw.getScans().subList(1, 5));
    final ModularFeatureList featureList = new ModularFeatureList("source", null, raw);
    featureList.setSelectedScans(raw, selectedScans);
    addRow(featureList, raw, selectedScans, 1, MZ, 1E5);
    addRow(featureList, raw, selectedScans, 2, secondMz, secondIntensity);
    featureList.setSettings(featureList.getSettings().withNormalization(
        new IntensityNormalizationSummary(List.of(new RawFileNormalizationFunction(raw,
            new FeatureRowNormalizationFunction(Map.of(1, 2d, 2, 3d), Map.of()))))));
    addAppliedMethod(featureList);
    project.addFeatureList(featureList);
    return featureList;
  }

  private static @NotNull RawDataFile createRawFile(final @NotNull String name,
      final double secondMz, final double secondIntensity) {
    final RawDataFileImpl raw = new RawDataFileImpl(name, null, null);
    for (int i = 0; i < 6; i++) {
      raw.addScan(new SimpleScan(raw, i + 1, 1, i, null, new double[]{MZ, secondMz},
          new double[]{1E5, secondIntensity}, MassSpectrumType.CENTROIDED, PolarityType.POSITIVE,
          "", Range.closed(0d, 2000d)));
    }
    return raw;
  }

  private static void addAppliedMethod(final @NotNull ModularFeatureList featureList) {
    featureList.addDescriptionOfAppliedTask(
        new SimpleFeatureListAppliedMethod(MassDetectionModule.class,
            new MassDetectionParameters().cloneParameterSet(), Instant.now()));
  }

  private static void addRow(final @NotNull ModularFeatureList featureList,
      final @NotNull RawDataFile raw, final @NotNull List<Scan> scans, final int id,
      final double mz, final double height) {
    final double[] mzs = {mz, mz, mz, mz};
    final double[] intensities = {height / 10, height, height / 2, height / 10};
    final ModularFeature feature = new ModularFeature(featureList, raw,
        new SimpleIonTimeSeries(null, mzs, intensities, scans), FeatureStatus.DETECTED);
    featureList.addRow(new ModularFeatureListRow(featureList, id, feature));
  }
}
