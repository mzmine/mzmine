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
 * Extension points of the mzatlas databases: the database manager view, the actions around an
 * install of mzatlas database files, and the search of the databases in the spectral library and
 * the analog spectral library search. mzmine pro registers its implementation in {@link #HOOKS}
 * at startup. Without a registration every method does nothing: the files are still installed
 * into the chosen folder, and the searches cover the imported spectral libraries only.
 */
public interface MzatlasDatabasesHooks {

  /**
   * The registered hooks, used by every mzatlas feature of mzmine community. Holds hooks that do
   * nothing until mzmine pro sets its own at startup.
   */
  AtomicReference<MzatlasDatabasesHooks> HOOKS = new AtomicReference<>(
      new MzatlasDatabasesHooks() {
      });

  /**
   * Show the database manager.
   */
  default void showDatabaseManager() {
  }

  /**
   * The engine's databases, locked ones included, for the database selection of searches and
   * lookups. Called off the JavaFX thread; may start the engine.
   *
   * @return the databases in the engine's order
   * @throws UnsupportedOperationException without a registration, since mzmine community has no
   *                                       engine; registrations throw other runtime exceptions if
   *                                       the engine cannot be started or reached
   */
  default @NotNull List<MzatlasDatabaseInfo> listDatabases() {
    throw new UnsupportedOperationException("mzatlas databases not available in community build.");
  }

  /**
   * Whether mzatlas databases are installed for the search, for example to decide if the batch
   * wizard adds a spectral library search without imported libraries. Called on the JavaFX
   * thread, so it checks the database folders on disk and does not start the engine.
   *
   * @return true if at least one mzatlas database is installed; false without a registration
   */
  default boolean hasInstalledDatabases() {
    return false;
  }

  /**
   * The mzatlas part of one spectral library search. {@link UnifiedSpectralLibrarySearchTask} calls
   * this on its own thread, so it may start the engine, and then runs the returned task on that
   * thread after the imported libraries, forwarding a cancel. The task adds its matches to the
   * rows' spectral library matches.
   *
   * @param parameters        the {@link UnifiedSpectralLibrarySearchParameters}, with the mzatlas
   *                          databases selected
   * @param featureLists      the feature lists to search
   * @param librariesSearched whether imported libraries are searched too
   * @param storage           storage of the matched library spectra
   * @param moduleCallDate    the module call date
   * @return the task, or {@code null} if no mzatlas database can be searched, always without a
   * registration
   */
  default @Nullable Task createSearchTask(@NotNull ParameterSet parameters,
      @NotNull ModularFeatureList[] featureLists, boolean librariesSearched,
      @Nullable MemoryMapStorage storage, @NotNull Instant moduleCallDate) {
    return null;
  }

  /**
   * The mzatlas part of one analog spectral library search: the engine's analog search for
   * modified cosine, its GC-EI similarity search for the cosine without precursor.
   * {@link AnalogSpectralLibrarySearchTask} calls this on its own thread, so it may start the
   * engine, and then runs the returned task on that thread after the imported libraries,
   * forwarding a cancel. The task adds its matches to the rows' analog spectral library matches.
   *
   * @param parameters        the {@link AnalogSpectralLibrarySearchParameters}, with an algorithm
   *                          that searches mzatlas and its databases selected
   * @param featureLists      the feature lists to search
   * @param librariesSearched whether imported libraries are searched too
   * @param storage           storage of the matched library spectra
   * @param moduleCallDate    the module call date
   * @return the task, or {@code null} if no mzatlas database can be searched, always without a
   * registration
   */
  default @Nullable Task createAnalogSearchTask(@NotNull ParameterSet parameters,
      @NotNull ModularFeatureList[] featureLists, boolean librariesSearched,
      @Nullable MemoryMapStorage storage, @NotNull Instant moduleCallDate) {
    return null;
  }

  /**
   * Called on the install task's thread before releases are written into {@code folder}: release
   * every file of the databases there, since Windows cannot rename files that are open or mapped.
   *
   * @param folder            the database folder the releases go to
   * @param releasesToInstall the releases that will be installed
   */
  default void beforeInstall(@NotNull File folder,
      @NotNull List<MzatlasArchiveRelease> releasesToInstall) {
  }

  /**
   * Called on the install task's thread after the install ended, also when it failed or was
   * canceled, so views of the installed databases show the new state.
   *
   * @param folder    the database folder the releases went to
   * @param installed the releases that were installed
   */
  default void afterInstall(@NotNull File folder, @NotNull List<MzatlasArchiveRelease> installed) {
  }
}
