/*
 * Copyright (c) 2004-2026 The mzmine Development Team
 *
 * Permission is hereby granted, free of charge, to any person
 * obtaining a copy of this software and associated documentation
 * files (the "Software"), to deal in the Software without
 * restriction, including without limitation the rights to use,
 * copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the
 * Software is furnished to do so, subject to the following
 * conditions:
 *
 * The above copyright notice and this permission notice shall be
 * included in all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
 * EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES
 * OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT
 * HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
 * WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING
 * FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR
 * OTHER DEALINGS IN THE SOFTWARE.
 */

package io.github.mzmine.modules.dataprocessing.id_mzatlas_search;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.features.FeatureList;
import io.github.mzmine.datamodel.features.FeatureListRow;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.annotationpriority.AnnotationSummary;
import io.github.mzmine.datamodel.features.types.DataTypes;
import io.github.mzmine.datamodel.features.types.annotations.SpectralLibraryMatchesType;
import io.github.mzmine.modules.dataprocessing.id_spectral_library_match.RowsSpectralMatchTask;
import io.github.mzmine.modules.tools.mzatlas_databases.MzatlasDatabasesHooks;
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
import java.util.stream.Collectors;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Searches the selected imported spectral libraries ({@link LegacyLibrarySearch}) and then the
 * mzatlas databases ({@link MzatlasDatabasesHooks}). Then sorts the matches of each row by
 * annotation quality. Fails if there is neither a library nor a database to search.
 */
public class UnifiedSpectralLibrarySearchTask extends AbstractFeatureListTask {

  private final @NotNull MZmineProject project;
  private final ModularFeatureList[] featureLists;
  /** The running step, canceled with this task. */
  private volatile @Nullable Task step;
  private volatile int stepsDone;
  private volatile int steps = 1;
  private volatile String description = "Spectral library search";

  UnifiedSpectralLibrarySearchTask(@NotNull final MZmineProject project,
      @NotNull final ParameterSet parameters,
      @NotNull final ModularFeatureList[] featureLists, @NotNull final Instant moduleCallDate) {
    super(featureLists.length > 0 ? featureLists[0].getMemoryMapStorage() : null, moduleCallDate,
        parameters, UnifiedSpectralLibrarySearchModule.class);
    this.project = project;
    this.featureLists = featureLists;
  }

  @Override
  protected void process() {
    for (final ModularFeatureList flist : featureLists) {
      flist.addRowType(DataTypes.get(SpectralLibraryMatchesType.class));
    }
    final List<SpectralLibrary> libraries = selectedLibraries();
    if (isCanceled()) {
      return;
    }
    final Task mzatlas = createMzatlasSearch(!libraries.isEmpty());
    if (libraries.isEmpty() && mzatlas == null) {
      error("""
          No spectral library to search: import spectral libraries, or select installed mzatlas \
          databases (mzmine pro: Tools > Libraries > mzatlas databases).""");
      return;
    }

    final List<FeatureListRow> rows = Arrays.stream(featureLists)
        .flatMap(flist -> flist.getRows().stream()).toList();
    final List<LegacyLibrarySearch.Search> legacy =
        libraries.isEmpty() ? List.of() : LegacyLibrarySearch.plan(parameters, rows, libraries);
    steps = legacy.size() + (mzatlas == null ? 0 : 1) + 1;
    for (final LegacyLibrarySearch.Search search : legacy) {
      if (!runStep(
          new RowsSpectralMatchTask(project, search.parameters(), search.rows(),
              getModuleCallDate(),
              search.signalFilter()))) {
        return;
      }
    }
    if (mzatlas != null && !runStep(mzatlas)) {
      return;
    }

    description = "Spectral library search: sorting matches by annotation quality";
    rows.parallelStream().forEach(row -> {
      if (!isCanceled()) {
        sortByAnnotationQuality(row);
      }
    });
    stepsDone++;
  }

  /**
   * Returns the selected imported libraries. Asks to import missing library files in the GUI and
   * sets an error if they are not imported.
   *
   * @return the libraries, empty if none are selected or imported
   */
  private @NotNull List<SpectralLibrary> selectedLibraries() {
    try {
      return parameters.getValue(UnifiedSpectralLibrarySearchParameters.libraries)
          .getMatchingLibrariesAndCheckAvailability(project);
    } catch (SpectralLibrarySelectionException e) {
      error("Selected spectral libraries are not imported: " + e.getMessage(), e);
      return List.of();
    }
  }

  /**
   * Creates the search of the mzatlas databases with the registered {@link MzatlasDatabasesHooks}.
   *
   * @param librariesSearched whether imported libraries are searched too
   * @return the task, or {@code null} if no database is selected or can be searched, e.g., in
   * mzmine community
   */
  private @Nullable Task createMzatlasSearch(final boolean librariesSearched) {
    if (!parameters.getValue(UnifiedSpectralLibrarySearchParameters.databases)) {
      return null;
    }
    description = "Spectral library search: listing mzatlas databases";
    return MzatlasDatabasesHooks.HOOKS.get()
        .createSearchTask(parameters, featureLists, librariesSearched, getMemoryMapStorage(),
            getModuleCallDate());
  }

  /**
   * Runs one step on this thread. A failed step fails this task.
   *
   * @param task the step
   * @return false if the step failed or this task or the step was canceled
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
   * Sorts the spectral library matches of a row by annotation quality, best first, with the sort
   * order of the feature list. Equal matches keep their order.
   *
   * @param row the row
   */
  static void sortByAnnotationQuality(@NotNull final FeatureListRow row) {
    final List<SpectralDBAnnotation> matches = row.getSpectralLibraryMatches();
    if (matches.size() < 2) {
      return;
    }
    final Comparator<@Nullable AnnotationSummary> bestFirst = row.getFeatureList()
        .getAnnotationSortConfig().sortOrder().getComparatorHighFirst();
    final List<SpectralDBAnnotation> sorted = matches.stream()
        .map(match -> AnnotationSummary.of(row, match)).sorted(bestFirst)
        .map(summary -> (SpectralDBAnnotation) summary.annotation())
        .collect(Collectors.toCollection(ArrayList::new));
    row.setSpectralLibraryMatch(sorted);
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
