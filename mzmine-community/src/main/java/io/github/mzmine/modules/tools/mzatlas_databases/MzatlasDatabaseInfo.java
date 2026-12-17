package io.github.mzmine.modules.tools.mzatlas_databases;

import java.util.List;
import org.jetbrains.annotations.NotNull;

/**
 * A database of the mzatlas engine as listed in the database selection.
 *
 * @param databaseId the id that selects the database
 * @param label      a one line description: id, version, data kinds, spectra, lock state
 * @param groups     the group names that also select it, such as {@code ALL_MS2} or {@code open}.
 *                   Text, as the databases define their groups.
 */
public record MzatlasDatabaseInfo(@NotNull String databaseId, @NotNull String label,
                                  @NotNull List<String> groups) {

  public MzatlasDatabaseInfo {
    groups = List.copyOf(groups);
  }
}
