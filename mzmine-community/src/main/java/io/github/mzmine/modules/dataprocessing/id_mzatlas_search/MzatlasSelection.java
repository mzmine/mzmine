package io.github.mzmine.modules.dataprocessing.id_mzatlas_search;

import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * The mzatlas databases selected in {@link MzatlasDatabaseSelectionParameter} and the filters of
 * their shards.
 *
 * @param tokens                  {@code ALL}, group tags, or database ids
 * @param includeLowResolutionMs2 also search the low-resolution MS2 shards of the selected
 *                                databases; on by default, since many compounds have only such
 *                                spectra (on the NIST MS/MS gate a third of the held-out
 *                                positive-mode compounds, mzatlas doc 10 §4)
 * @param includeNonCommercial    also return library spectra whose license forbids commercial use
 *                                (CC BY-NC families of open databases); off by default. Licensed
 *                                databases such as NIST gate their content with their key and have
 *                                no such spectra.
 */
public record MzatlasSelection(@NotNull List<String> tokens, boolean includeLowResolutionMs2,
                               boolean includeNonCommercial) {

  public MzatlasSelection {
    tokens = List.copyOf(MzatlasDatabaseSelectionParameter.orAll(
        MzatlasDatabaseSelectionParameter.clean(tokens)));
  }

  /**
   * The given tokens with the default filters: low resolution MS2 included, non-commercial left
   * out.
   *
   * @param tokens the selected tokens; {@code null} or empty selects all databases
   * @return the selection with the default filters
   */
  public static @NotNull MzatlasSelection of(@Nullable List<String> tokens) {
    return new MzatlasSelection(tokens == null ? List.of() : tokens,
        MzatlasDatabaseSelectionParameter.DEFAULT_INCLUDE_LR_MS2, false);
  }
}
