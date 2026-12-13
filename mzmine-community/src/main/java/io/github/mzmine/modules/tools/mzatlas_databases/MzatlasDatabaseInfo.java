package io.github.mzmine.modules.tools.mzatlas_databases;

import java.util.List;
import org.jetbrains.annotations.NotNull;

/**
 * One database of the mzatlas engine as the database selection lists it
 * ({@link MzatlasDatabasesHooks#listDatabases()}).
 *
 * @param databaseId the id that selects the database
 * @param label      one line describing the database: id, version, data kinds, spectra, lock
 *                   state
 * @param groups     the group tags that also select it, such as {@code ALL_MS2} or {@code open}
 */
public record MzatlasDatabaseInfo(@NotNull String databaseId, @NotNull String label,
                                  @NotNull List<String> groups) {

  public MzatlasDatabaseInfo {
    groups = List.copyOf(groups);
  }
}
