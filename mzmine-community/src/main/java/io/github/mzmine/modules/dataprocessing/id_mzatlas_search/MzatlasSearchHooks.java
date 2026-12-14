package io.github.mzmine.modules.dataprocessing.id_mzatlas_search;

import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.taskcontrol.Task;
import io.github.mzmine.util.MemoryMapStorage;
import java.time.Instant;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Extension point of the spectral library search for the mzatlas databases, registered with
 * {@link UnifiedSpectralLibrarySearchModule#setHooks(MzatlasSearchHooks)}. Without a registration
 * no mzatlas database is searched, and the search covers the imported spectral libraries only.
 */
public interface MzatlasSearchHooks {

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
   * @return the task, or {@code null} if no mzatlas database can be searched
   */
  default @Nullable Task createSearchTask(@NotNull ParameterSet parameters,
      @NotNull ModularFeatureList[] featureLists, boolean librariesSearched,
      @Nullable MemoryMapStorage storage, @NotNull Instant moduleCallDate) {
    return null;
  }
}
