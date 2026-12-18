package io.github.mzmine.modules.dataprocessing.id_mzatlas_search;

import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Value of {@link MzatlasDatabaseSelectionParameter}: the selected mzatlas databases and two
 * filters. The selection is a list of entries, each a database id, a group name (e.g.
 * {@code ALL_MS2}, {@code ALL_GC_EI}) or {@code ALL}.
 *
 * @param tokens                  the selected entries; {@code ALL} if empty
 * @param includeLowResolutionMs2 also search the low-resolution MS2 spectra (ion trap, triple
 *                                quadrupole) of the selected databases; on by default
 * @param includeNonCommercial    also return library spectra with a non-commercial license, such
 *                                as CC BY-NC; off by default
 */
public record MzatlasSelection(@NotNull List<String> tokens, boolean includeLowResolutionMs2,
                               boolean includeNonCommercial) {

  public MzatlasSelection {
    tokens = List.copyOf(MzatlasDatabaseSelectionParameter.orAll(
        MzatlasDatabaseSelectionParameter.clean(tokens)));
  }

  /**
   * Creates a selection with the default filters: low-resolution MS2 included, non-commercial
   * excluded.
   *
   * @param tokens the selected entries; {@code null} or empty selects all databases
   * @return the selection
   */
  public static @NotNull MzatlasSelection of(@Nullable List<String> tokens) {
    return new MzatlasSelection(tokens == null ? List.of() : tokens,
        MzatlasDatabaseSelectionParameter.DEFAULT_INCLUDE_LR_MS2, false);
  }
}
