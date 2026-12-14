package io.github.mzmine.modules.dataprocessing.id_spectral_library_analog_search;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.features.FeatureList;
import io.github.mzmine.datamodel.features.FeatureListRow;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.types.DataTypes;
import io.github.mzmine.datamodel.features.types.annotations.AnalogSpectralLibraryMatchesType;
import io.github.mzmine.modules.dataprocessing.group_spectral_networking.SpectralNetworkingOptions;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.MzatlasSearchHooks;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.UnifiedSpectralLibrarySearchModule;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.selectors.SpectralLibrarySelectionException;
import io.github.mzmine.taskcontrol.AbstractFeatureListTask;
import io.github.mzmine.taskcontrol.Task;
import io.github.mzmine.taskcontrol.TaskStatus;
import io.github.mzmine.util.spectraldb.entry.SpectralDBAnnotation;
import io.github.mzmine.util.spectraldb.entry.SpectralLibrary;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.logging.Logger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The analog spectral library search: searches the selected imported spectral libraries with the
 * cosine or ML task of the algorithm, then the mzatlas databases ({@link MzatlasSearchHooks}), and
 * finally orders each row's analog matches by score, best first. Either source is skipped when it
 * has nothing to search; with neither the task fails. Owns all feature lists, as the steps
 * parallelise internally.
 */
public class AnalogSpectralLibrarySearchTask extends AbstractFeatureListTask {

  private static final Logger logger = Logger.getLogger(
      AnalogSpectralLibrarySearchTask.class.getName());

  private final MZmineProject project;
  private final ModularFeatureList[] featureLists;
  private final AnalogSearchAlgorithm algorithm;
  /** The running step, canceled with this task. */
  private volatile @Nullable Task step;
  private volatile int stepsDone;
  private volatile int steps = 1;
  private volatile String description = "Analog spectral library search";

  /**
   * @param project        the project of the feature lists
   * @param parameters     the {@link AnalogSpectralLibrarySearchParameters}
   * @param featureLists   the feature lists to search
   * @param moduleCallDate the module call date
   */
  AnalogSpectralLibrarySearchTask(@NotNull final MZmineProject project,
      @NotNull final ParameterSet parameters, @NotNull final ModularFeatureList[] featureLists,
      @NotNull final Instant moduleCallDate) {
    super(featureLists.length > 0 ? featureLists[0].getMemoryMapStorage() : null, moduleCallDate,
        parameters, AnalogSpectralLibrarySearchModule.class);
    this.project = project;
    this.featureLists = featureLists;
    this.algorithm = parameters.getValue(AnalogSpectralLibrarySearchParameters.algorithm);
  }

  @Override
  protected void process() {
    for (final ModularFeatureList flist : featureLists) {
      flist.addRowType(DataTypes.get(AnalogSpectralLibraryMatchesType.class));
    }
    final List<SpectralLibrary> libraries = selectedLibraries();
    if (isCanceled()) {
      return;
    }
    final Task mzatlas = createMzatlasSearch(!libraries.isEmpty());
    if (libraries.isEmpty() && mzatlas == null) {
      error(nothingToSearchMessage());
      return;
    }

    final Task legacy = libraries.isEmpty() ? null : createLibrarySearch();
    // decision: only matches of both sources are merged by score; each source alone keeps its own
    // order (mzatlas ranks GC-EI similarity matches by the composite, ML tasks by their score)
    final boolean merge = legacy != null && mzatlas != null;
    steps = Math.max(1, (legacy == null ? 0 : 1) + (mzatlas == null ? 0 : 1) + (merge ? 1 : 0));
    if (legacy != null && !runStep(legacy)) {
      return;
    }
    if (mzatlas != null && !runStep(mzatlas)) {
      return;
    }
    if (!merge) {
      return;
    }

    description = "Analog spectral library search: sorting matches by score";
    Arrays.stream(featureLists).flatMap(flist -> flist.getRows().stream()).parallel()
        .forEach(row -> {
          if (!isCanceled()) {
            sortByScore(row);
          }
        });
    stepsDone++;
  }

  /**
   * The selected imported libraries; empty if none are selected or imported. Asks to import
   * selected library files that are missing.
   */
  private @NotNull List<SpectralLibrary> selectedLibraries() {
    try {
      return parameters.getValue(AnalogSpectralLibrarySearchParameters.libraries)
          .getMatchingLibrariesAndCheckAvailability();
    } catch (SpectralLibrarySelectionException e) {
      error("Selected spectral libraries are not imported: " + e.getMessage(), e);
      return List.of();
    }
  }

  /**
   * The search of the imported libraries: the cosine or the ML task of the algorithm's networking
   * similarity.
   *
   * @return the task
   */
  private @NotNull Task createLibrarySearch() {
    final SpectralNetworkingOptions networking = algorithm.networkingOption();
    return switch (networking) {
      case MODIFIED_COSINE, COSINE_NO_PRECURSOR ->
          new AnalogSpectralLibrarySearchCosineTask(project, parameters, networking, featureLists,
              getModuleCallDate(), AnalogSpectralLibrarySearchModule.class);
      case MS2_DEEPSCORE, DREAMS ->
          new AnalogSpectralLibrarySearchMlTask(project, parameters, networking, featureLists,
              getModuleCallDate(), AnalogSpectralLibrarySearchModule.class);
      case STRUCTURE_TANIMOTO -> throw new IllegalStateException(
          "Structure similarity is no spectral analog search: " + networking);
    };
  }

  /**
   * The search of the mzatlas databases from the registered {@link MzatlasSearchHooks}: the analog
   * search for modified cosine, the GC-EI similarity search for the cosine without precursor.
   *
   * @param librariesSearched whether imported libraries are searched too
   * @return the task, or {@code null} if the algorithm does not search mzatlas, its databases are
   * off, or none can be searched, which is always the case without mzmine pro
   */
  private @Nullable Task createMzatlasSearch(final boolean librariesSearched) {
    final ParameterSet algorithmParameters = parameters.getEmbeddedParameterValue(
        AnalogSpectralLibrarySearchParameters.algorithm);
    if (algorithm.selectedDatabases(algorithmParameters) == null) {
      return null;
    }
    description = "Analog spectral library search: listing mzatlas databases";
    return UnifiedSpectralLibrarySearchModule.getHooks()
        .createAnalogSearchTask(parameters, featureLists, librariesSearched, getMemoryMapStorage(),
            getModuleCallDate());
  }

  /**
   * @return why nothing was searched, for the selected algorithm
   */
  private @NotNull String nothingToSearchMessage() {
    if (!algorithm.supportsMzatlas()) {
      return algorithm + " searches imported spectral libraries only: import spectral libraries.";
    }
    return """
        No spectral library to search: import spectral libraries, or select installed mzatlas \
        databases (mzmine pro: Tools > Libraries > mzatlas databases).""";
  }

  /**
   * Runs one step on this thread.
   *
   * @return whether to go on: false if the step failed, which fails this task, or either was
   * canceled
   */
  private boolean runStep(@NotNull final Task task) {
    step = task;
    if (isCanceled()) {
      task.cancel();
      return false;
    }
    task.run();
    step = null;
    stepsDone++;
    if (task.getStatus() == TaskStatus.ERROR) {
      error(task.getErrorMessage());
      return false;
    }
    return !isCanceled() && task.getStatus() != TaskStatus.CANCELED;
  }

  /**
   * Orders a row's analog matches of all sources by score, best first. Equally scored matches keep
   * their order.
   */
  static void sortByScore(@NotNull final FeatureListRow row) {
    final List<SpectralDBAnnotation> matches = row.getAnalogSpectralLibraryMatches();
    if (matches.size() < 2) {
      return;
    }
    final List<SpectralDBAnnotation> sorted = new ArrayList<>(matches);
    sorted.sort(Comparator.comparingDouble(
        (SpectralDBAnnotation match) -> match.getSimilarity().getScore()).reversed());
    row.setAnalogSpectralLibraryMatch(sorted);
  }

  @Override
  public void cancel() {
    super.cancel();
    final Task running = step;
    if (running != null) {
      running.cancel();
    }
  }

  @Override
  public double getFinishedPercentage() {
    final Task running = step;
    final double current = running == null ? 0 : running.getFinishedPercentage();
    return Math.min(1d, (stepsDone + current) / steps);
  }

  @Override
  public String getTaskDescription() {
    final Task running = step;
    return running != null ? running.getTaskDescription() : description;
  }

  @Override
  protected @NotNull List<FeatureList> getProcessedFeatureLists() {
    return List.of(featureLists);
  }
}
