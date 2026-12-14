package io.github.mzmine.modules.dataprocessing.id_spectral_library_analog_search;

import io.github.mzmine.datamodel.MassSpectrumType;
import io.github.mzmine.datamodel.PolarityType;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.features.FeatureListRow;
import io.github.mzmine.datamodel.features.ModularFeature;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.ModularFeatureListRow;
import io.github.mzmine.datamodel.features.types.annotations.AnalogSpectralLibraryMatchesType;
import io.github.mzmine.datamodel.features.types.numbers.MZType;
import io.github.mzmine.datamodel.impl.SimpleScan;
import io.github.mzmine.datamodel.impl.masslist.ScanPointerMassList;
import io.github.mzmine.modules.dataprocessing.group_spectral_networking.cosine_no_precursor.NoPrecursorCosineSpectralNetworkingParameters;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.MzatlasSearchHooks;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.UnifiedSpectralLibrarySearchModule;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.project.impl.RawDataFileImpl;
import io.github.mzmine.taskcontrol.AbstractTask;
import io.github.mzmine.taskcontrol.Task;
import io.github.mzmine.taskcontrol.TaskStatus;
import io.github.mzmine.util.MemoryMapStorage;
import io.github.mzmine.util.scans.similarity.SpectralSimilarity;
import io.github.mzmine.util.spectraldb.entry.DBEntryField;
import io.github.mzmine.util.spectraldb.entry.SpectralDBAnnotation;
import io.github.mzmine.util.spectraldb.entry.SpectralDBEntry;
import io.github.mzmine.util.spectraldb.entry.SpectralLibrary;
import java.io.File;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import javafx.scene.paint.Color;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The analog search asks the registered {@link MzatlasSearchHooks} for its mzatlas search only
 * for an algorithm that searches mzatlas, with its databases turned on. Without imported libraries
 * and an mzatlas search there is nothing to search; with both, their matches are merged by score.
 */
class AnalogSpectralLibrarySearchTaskTest {

  @BeforeEach
  void emptyProject() {
    ProjectService.getProjectManager().setCurrentProject(new MZmineProjectImpl());
  }

  @AfterEach
  void unregisterHooks() {
    UnifiedSpectralLibrarySearchModule.setHooks(new MzatlasSearchHooks() {
    });
    ProjectService.getProjectManager().setCurrentProject(new MZmineProjectImpl());
  }

  @Test
  void registeredMzatlasSearchRunsForBothCosines() {
    // no imported library is needed when mzatlas databases are searched
    for (final AnalogSearchAlgorithm algorithm : new AnalogSearchAlgorithm[]{
        AnalogSearchAlgorithm.MODIFIED_COSINE, AnalogSearchAlgorithm.COSINE_NO_PRECURSOR}) {
      final RecordingHooks hooks = new RecordingHooks();
      UnifiedSpectralLibrarySearchModule.setHooks(hooks);

      final Task task = searchTask(algorithm, true);
      task.run();

      Assertions.assertEquals(TaskStatus.FINISHED, task.getStatus(), task.getErrorMessage());
      Assertions.assertEquals(1, hooks.calls, algorithm.toString());
      Assertions.assertFalse(hooks.librariesSearched);
      Assertions.assertNotNull(hooks.search);
      Assertions.assertEquals(TaskStatus.FINISHED, hooks.search.getStatus());
    }
  }

  @Test
  void turnedOffDatabasesAreNotSearched() {
    for (final AnalogSearchAlgorithm algorithm : new AnalogSearchAlgorithm[]{
        AnalogSearchAlgorithm.MODIFIED_COSINE, AnalogSearchAlgorithm.COSINE_NO_PRECURSOR}) {
      final RecordingHooks hooks = new RecordingHooks();
      UnifiedSpectralLibrarySearchModule.setHooks(hooks);

      final Task task = searchTask(algorithm, false);
      task.run();

      Assertions.assertEquals(0, hooks.calls, algorithm.toString());
      Assertions.assertEquals(TaskStatus.ERROR, task.getStatus());
    }
  }

  @Test
  void libraryOnlyAlgorithmsDoNotSearchMzatlas() {
    final RecordingHooks hooks = new RecordingHooks();
    UnifiedSpectralLibrarySearchModule.setHooks(hooks);

    final Task task = searchTask(AnalogSearchAlgorithm.DREAMS, true);
    task.run();

    Assertions.assertEquals(0, hooks.calls);
    Assertions.assertEquals(TaskStatus.ERROR, task.getStatus());
    Assertions.assertTrue(task.getErrorMessage().contains("imported spectral libraries only"),
        task.getErrorMessage());
  }

  @Test
  void withoutRegistrationAndLibrariesThereIsNothingToSearch() {
    final Task task = searchTask(AnalogSearchAlgorithm.COSINE_NO_PRECURSOR, true);
    task.run();

    // mzmine community searches no mzatlas database, and the project has no library
    Assertions.assertEquals(TaskStatus.ERROR, task.getStatus());
    Assertions.assertTrue(task.getErrorMessage().contains("No spectral library to search"),
        task.getErrorMessage());
  }

  @Test
  void matchesOfBothSourcesAreMergedAndSortedByScore() {
    final RawDataFile file = new RawDataFileImpl("analog-merge", null, null, Color.BLACK);
    // a GC-EI pseudo spectrum without precursor, the row's fragment scan
    final Scan query = new SimpleScan(file, 1, 1, 1f, null,
        new double[]{50, 80, 100, 150, 200}, new double[]{20, 100, 60, 40, 10},
        MassSpectrumType.CENTROIDED, PolarityType.POSITIVE, "", null);
    query.addMassList(new ScanPointerMassList(query));
    file.addScan(query);
    final ModularFeatureList flist = new ModularFeatureList("analog-merge", null, file);
    final ModularFeatureListRow row = new ModularFeatureListRow(flist, 1);
    final ModularFeature feature = new ModularFeature(flist, file, null, null);
    feature.set(MZType.class, 300d);
    feature.setAllMS2FragmentScans(List.of(query));
    row.addFeature(file, feature);
    flist.addRow(row);
    Assertions.assertEquals(300d, row.getAverageMZ());

    // an imported library with one analog: same signals, other intensities and precursor m/z
    final SpectralLibrary library = new SpectralLibrary(null, "analog-merge",
        new File("analog-merge.json"));
    library.addEntry(new SpectralDBEntry(null, new double[]{50, 80, 100, 150, 200},
        new double[]{20, 40, 100, 60, 10},
        Map.of(DBEntryField.NAME, "library analog", DBEntryField.PRECURSOR_MZ, 350d)));
    ProjectService.getProject().addSpectralLibrary(library);

    final AddingHooks hooks = new AddingHooks();
    UnifiedSpectralLibrarySearchModule.setHooks(hooks);

    final ParameterSet parameters =
        new AnalogSpectralLibrarySearchParameters().cloneParameterSet();
    final ParameterSet cosine = parameters.getParameter(
            AnalogSpectralLibrarySearchParameters.algorithm)
        .setOptionGetParameters(AnalogSearchAlgorithm.COSINE_NO_PRECURSOR);
    cosine.setParameter(AnalogNoPrecursorCosineParameters.databases, true);
    cosine.setParameter(NoPrecursorCosineSpectralNetworkingParameters.MIN_MATCH, 4);
    cosine.setParameter(NoPrecursorCosineSpectralNetworkingParameters.MIN_COSINE_SIMILARITY,
        0.5);
    final Task task = new AnalogSpectralLibrarySearchTask(ProjectService.getProject(), parameters,
        new ModularFeatureList[]{flist}, Instant.now());
    task.run();

    Assertions.assertEquals(TaskStatus.FINISHED, task.getStatus(), task.getErrorMessage());
    Assertions.assertTrue(hooks.librariesSearched);
    // the library search runs first and finds its analog, the mzatlas search appends its own
    Assertions.assertNotNull(hooks.libraryMatches);
    Assertions.assertEquals(1, hooks.libraryMatches.size());
    final SpectralDBAnnotation libraryMatch = hooks.libraryMatches.getFirst();
    final double libraryScore = libraryMatch.getSimilarity().getScore();
    Assertions.assertTrue(
        libraryScore > AddingHooks.LOW_SCORE && libraryScore < AddingHooks.HIGH_SCORE,
        "the library match scores between the mzatlas matches: " + libraryScore);

    final List<SpectralDBAnnotation> merged = row.getAnalogSpectralLibraryMatches();
    Assertions.assertEquals(3, merged.size());
    Assertions.assertEquals(AddingHooks.HIGH_SCORE, merged.get(0).getSimilarity().getScore());
    Assertions.assertSame(libraryMatch, merged.get(1));
    Assertions.assertEquals(AddingHooks.LOW_SCORE, merged.get(2).getSimilarity().getScore());
  }

  /**
   * @param algorithm the analog search algorithm
   * @param databases whether the mzatlas databases of the algorithm are selected
   * @return a search of no feature lists
   */
  private static @NotNull Task searchTask(@NotNull final AnalogSearchAlgorithm algorithm,
      final boolean databases) {
    final ParameterSet parameters =
        new AnalogSpectralLibrarySearchParameters().cloneParameterSet();
    final ParameterSet algorithmParameters = parameters.getParameter(
        AnalogSpectralLibrarySearchParameters.algorithm).setOptionGetParameters(algorithm);
    switch (algorithm) {
      case MODIFIED_COSINE ->
          algorithmParameters.setParameter(AnalogModifiedCosineParameters.databases, databases);
      case COSINE_NO_PRECURSOR ->
          algorithmParameters.setParameter(AnalogNoPrecursorCosineParameters.databases, databases);
      case MS2_DEEPSCORE, DREAMS -> {
        // no mzatlas databases to select
      }
    }
    return new AnalogSpectralLibrarySearchTask(ProjectService.getProject(), parameters,
        new ModularFeatureList[0], Instant.now());
  }

  /**
   * Returns an mzatlas search that records the library matches it finds on each row, then appends
   * one match scoring above and one below them, best first as the engine orders them.
   */
  private static final class AddingHooks implements MzatlasSearchHooks {

    private static final double HIGH_SCORE = 0.99;
    private static final double LOW_SCORE = 0.2;

    private boolean librariesSearched;
    private @Nullable List<SpectralDBAnnotation> libraryMatches;

    @Override
    public @Nullable Task createAnalogSearchTask(@NotNull final ParameterSet parameters,
        @NotNull final ModularFeatureList[] featureLists, final boolean librariesSearched,
        @Nullable final MemoryMapStorage storage, @NotNull final Instant moduleCallDate) {
      this.librariesSearched = librariesSearched;
      return new AbstractTask(null, moduleCallDate) {
        @Override
        public void run() {
          for (final ModularFeatureList flist : featureLists) {
            for (final FeatureListRow row : flist.getRows()) {
              libraryMatches = List.copyOf(row.getAnalogSpectralLibraryMatches());
              row.addAnalogSpectralLibraryMatches(
                  List.of(mzatlasMatch(HIGH_SCORE), mzatlasMatch(LOW_SCORE)));
            }
          }
          setStatus(TaskStatus.FINISHED);
        }

        @Override
        public String getTaskDescription() {
          return "mzatlas analog search stub";
        }

        @Override
        public double getFinishedPercentage() {
          return 1;
        }
      };
    }

    private static @NotNull SpectralDBAnnotation mzatlasMatch(final double score) {
      final SpectralDBEntry entry = new SpectralDBEntry(null, new double[]{80, 100},
          new double[]{100, 50}, Map.of(DBEntryField.NAME, "mzatlas " + score));
      return new SpectralDBAnnotation(entry, new SpectralSimilarity("mzatlas", score, 2, 1d),
          null, null, 300d, null, null, AnalogSpectralLibraryMatchesType.class);
    }
  }

  /**
   * Records the calls and returns a search that finishes at once.
   */
  private static final class RecordingHooks implements MzatlasSearchHooks {

    private int calls;
    private boolean librariesSearched;
    private @Nullable Task search;

    @Override
    public @Nullable Task createAnalogSearchTask(@NotNull final ParameterSet parameters,
        @NotNull final ModularFeatureList[] featureLists, final boolean librariesSearched,
        @Nullable final MemoryMapStorage storage, @NotNull final Instant moduleCallDate) {
      calls++;
      this.librariesSearched = librariesSearched;
      search = new FinishingTask();
      return search;
    }
  }

  /**
   * A search that finds nothing.
   */
  private static final class FinishingTask extends AbstractTask {

    private FinishingTask() {
      super(null, Instant.now());
    }

    @Override
    public void run() {
      setStatus(TaskStatus.FINISHED);
    }

    @Override
    public String getTaskDescription() {
      return "mzatlas analog search stub";
    }

    @Override
    public double getFinishedPercentage() {
      return 1;
    }
  }
}
