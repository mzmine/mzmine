package io.github.mzmine.util.scans.similarity;

import io.github.mzmine.datamodel.DataPoint;
import java.util.List;
import java.util.function.IntPredicate;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Searches query spectra against a list of library entries. Created once by
 * {@link SpectralSimilarityFunction#prepareLibrarySearch}, e.g., to build an index of the library.
 * Thread safe, so queries may run in parallel.
 */
public interface LibrarySpectralSearch {

  /**
   * Searches one query spectrum in the library.
   *
   * @param query       the data points of the query, not modified
   * @param scanStartMz the lowest scanned m/z of the query, or null if unknown
   * @param admitted    tests if the caller accepts the entry at an index, e.g., by retention time
   *                    or polarity. Applied before candidates are selected, so rejected entries do
   *                    not count against a candidate limit.
   * @return the matches that pass the thresholds of the similarity function
   */
  @NotNull
  List<LibraryMatch> search(@NotNull DataPoint[] query, @Nullable Double scanStartMz,
      @NotNull IntPredicate admitted);

  /**
   * A match of one library entry.
   *
   * @param entryIndex index of the library entry in the list
   * @param similarity the similarity to the query
   */
  record LibraryMatch(int entryIndex, @NotNull SpectralSimilarity similarity) {

  }
}
