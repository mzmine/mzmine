package io.github.mzmine.modules.tools.mzatlas_databases;

import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.UnifiedSpectralLibrarySearchParameters;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.UnifiedSpectralLibrarySearchTask;
import io.github.mzmine.modules.dataprocessing.id_spectral_library_analog_search.AnalogSpectralLibrarySearchParameters;
import io.github.mzmine.modules.dataprocessing.id_spectral_library_analog_search.AnalogSpectralLibrarySearchTask;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.taskcontrol.Task;
import io.github.mzmine.util.MemoryMapStorage;
import java.io.File;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Hooks for the mzatlas databases: the database manager, installing database files, and searching
 * the databases in the spectral library search and the analog spectral library search. mzmine pro
 * sets its implementation in {@link #HOOKS} at startup. Without it, database files are still
 * installed and both searches use only the imported libraries.
 */
public interface MzatlasDatabasesHooks {

  /**
   * The registered hooks. The default hooks do nothing.
   */
  AtomicReference<MzatlasDatabasesHooks> HOOKS = new AtomicReference<>(
      new MzatlasDatabasesHooks() {
      });

  /**
   * Shows the database manager.
   */
  default void showDatabaseManager() {
  }

  /**
   * Lists the mzatlas databases, including locked ones, for the database selection of a search.
   * Call it off the JavaFX thread, as it may take a while.
   *
   * @return the databases
   * @throws UnsupportedOperationException if no implementation is registered
   * @throws RuntimeException              if the databases cannot be loaded
   */
  default @NotNull List<MzatlasDatabaseInfo> listDatabases() {
    throw new UnsupportedOperationException("mzatlas databases not available in community build.");
  }

  /**
   * Checks if any mzatlas database is installed, e.g., to decide if the batch wizard adds a
   * spectral library search. Fast enough for the JavaFX thread.
   *
   * @return true if at least one mzatlas database is installed, false if no implementation is
   * registered
   */
  default boolean hasInstalledDatabases() {
    return false;
  }

  /**
   * Returns the database formats this mzmine can read, to flag releases that cannot be used. Fast
   * enough for the JavaFX thread.
   *
   * @return the formats, or {@code null} if unknown. Then no release is flagged.
   */
  default @Nullable MzatlasReleaseFormats supportedReleaseFormats() {
    return null;
  }

  /**
   * Creates the task that searches the selected mzatlas databases in a spectral library search.
   * {@link UnifiedSpectralLibrarySearchTask} calls this and runs the task on its own thread, after
   * the imported libraries. The task adds its matches to the feature list rows.
   *
   * @param parameters        the {@link UnifiedSpectralLibrarySearchParameters}
   * @param featureLists      the feature lists to search
   * @param librariesSearched whether imported libraries are searched too
   * @param storage           storage of the matched library spectra
   * @param moduleCallDate    the module call date
   * @return the task, or {@code null} if no mzatlas database can be searched or no implementation
   * is registered
   */
  default @Nullable Task createSearchTask(@NotNull ParameterSet parameters,
      @NotNull ModularFeatureList[] featureLists, boolean librariesSearched,
      @Nullable MemoryMapStorage storage, @NotNull Instant moduleCallDate) {
    return null;
  }

  /**
   * Creates the task that searches the selected mzatlas databases in an analog spectral library
   * search: the engine's analog search for modified cosine, its GC-EI similarity search for the
   * cosine without precursor. {@link AnalogSpectralLibrarySearchTask} calls this and runs the task
   * on its own thread, after the imported libraries. The task adds its matches to the rows' analog
   * spectral library matches.
   *
   * @param parameters        the {@link AnalogSpectralLibrarySearchParameters}, with an algorithm
   *                          that searches mzatlas and its databases selected
   * @param featureLists      the feature lists to search
   * @param librariesSearched whether imported libraries are searched too
   * @param storage           storage of the matched library spectra
   * @param moduleCallDate    the module call date
   * @return the task, or {@code null} if no mzatlas database can be searched or no implementation
   * is registered
   */
  default @Nullable Task createAnalogSearchTask(@NotNull ParameterSet parameters,
      @NotNull ModularFeatureList[] featureLists, boolean librariesSearched,
      @Nullable MemoryMapStorage storage, @NotNull Instant moduleCallDate) {
    return null;
  }

  /**
   * Called before releases are installed into {@code folder}. Implementations close all open
   * database files in that folder, since Windows cannot replace open files.
   *
   * @param folder            the database folder to install into
   * @param releasesToInstall the releases that will be installed
   */
  default void beforeInstall(@NotNull File folder,
      @NotNull List<MzatlasArchiveRelease> releasesToInstall) {
  }

  /**
   * Called after an install ended, also if it failed or was canceled, to refresh views of the
   * installed databases.
   *
   * @param folder    the database folder installed into
   * @param installed the releases that were installed
   */
  default void afterInstall(@NotNull File folder, @NotNull List<MzatlasArchiveRelease> installed) {
  }
}
