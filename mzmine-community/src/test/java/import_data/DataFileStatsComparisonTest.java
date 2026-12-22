package import_data;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class DataFileStatsComparisonTest {

  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final DataFileStats BASELINE =
      DataFileStatsIO.readJson(MzMLImportTest.class).get("DOM_a.mzMLfalse");

  @Test
  void comparesLaterValuesAfterAnExactMatch() {
    final DataFileStats expected = withValues("scanTic", "[100,200]");
    final DataFileStats actual = withValues("scanTic", "[100,900]");

    final AssertionError error = Assertions.assertThrows(AssertionError.class,
        () -> expected.test(actual));
    Assertions.assertTrue(error.getMessage().contains("scanTic[1]"));
  }

  @Test
  void rejectsMissingAndExtraValues() {
    final DataFileStats expected = withValues("scanTic", "[100,200]");
    final DataFileStats shorter = withValues("scanTic", "[100]");
    final DataFileStats longer = withValues("scanTic", "[100,200,300]");

    Assertions.assertThrows(AssertionError.class, () -> expected.test(shorter));
    Assertions.assertThrows(AssertionError.class, () -> expected.test(longer));
  }

  @Test
  void preservesMissingValuePositions() {
    final DataFileStats expected = withValues("scanBasePeakMz", "[100,null,200]");
    final DataFileStats moved = withValues("scanBasePeakMz", "[100,200,null]");

    Assertions.assertThrows(AssertionError.class, () -> expected.test(moved));

    final DataFileStats expectedCharge = withValues("scanPrecursorCharge", "[null,2]");
    final DataFileStats movedCharge = withValues("scanPrecursorCharge", "[2,null]");
    Assertions.assertThrows(AssertionError.class, () -> expectedCharge.test(movedCharge));
  }

  @Test
  void preservesSampleGroups() {
    final DataFileStats expected = withValues("firstCenterLastMz", "[[10,20,30],[null,null,null]]");
    final DataFileStats regrouped = withValues("firstCenterLastMz", "[[10,20],[30,null,null,null]]");

    Assertions.assertThrows(AssertionError.class, () -> expected.test(regrouped));
  }

  @Test
  void acceptsAnEmptySampleAndAnInclusiveTolerance() {
    final DataFileStats expected = withValues("scanTic", "[100,null,200]");
    final DataFileStats withinTolerance = withValues("scanTic", "[100,null,250]");

    Assertions.assertDoesNotThrow(() -> expected.test(withinTolerance));
  }

  /**
   * Makes a version of a committed reference record with a replacement JSON array.
   *
   * @param field field to replace
   * @param values replacement JSON array
   * @return the reference with the chosen variation
   */
  private static @NotNull DataFileStats withValues(final @NotNull String field,
      final @NotNull String values) {
    final ObjectNode tree = MAPPER.valueToTree(BASELINE);
    tree.set(field, Assertions.assertDoesNotThrow(() -> MAPPER.readTree(values)));
    return Assertions.assertDoesNotThrow(() -> MAPPER.treeToValue(tree, DataFileStats.class));
  }
}
