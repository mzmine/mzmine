package io.github.mzmine.modules.tools.output_compare_csv;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MZmineModularCsvTest {

  @TempDir
  Path tempDir;

  @Test
  void acceptsNumbersAndEmptyCells() throws IOException {
    final MZmineModularCsv parsed = parse("id,area\n1,\n2,1.25E3\n");

    Assertions.assertNotNull(parsed);
    final ColumnData<?> area = parsed.data().get(MZmineModularCsv.Column.forHeader("area"));
    Assertions.assertNotNull(area);
    Assertions.assertNull(area.getValue(0));
    Assertions.assertEquals(1250d, area.getValue(1));
  }

  @Test
  void rejectsAnInvalidNumericCell() throws IOException {
    Assertions.assertNull(parse("id,area\n1,broken\n"));
  }

  @Test
  void preservesExplicitNonFiniteValues() throws IOException {
    final MZmineModularCsv parsed = parse("id,area\n1,NaN\n2,Infinity\n3,+Infinity\n4,-Infinity\n");

    Assertions.assertNotNull(parsed);
    final ColumnData<?> area = parsed.data().get(MZmineModularCsv.Column.forHeader("area"));
    Assertions.assertNotNull(area);
    Assertions.assertEquals(Double.NaN, area.getValue(0));
    Assertions.assertEquals(Double.POSITIVE_INFINITY, area.getValue(1));
    Assertions.assertEquals(Double.POSITIVE_INFINITY, area.getValue(2));
    Assertions.assertEquals(Double.NEGATIVE_INFINITY, area.getValue(3));
  }

  @Test
  void rejectsOverflowOfEitherSign() throws IOException {
    Assertions.assertNull(parse("id,area\n1,1e309\n"));
    Assertions.assertNull(parse("id,area\n1,-1e309\n"));
  }

  @Test
  void rejectsADuplicateRowIdHeader() throws IOException {
    Assertions.assertNull(parse("id,id,area\n1,2,100\n"));
  }

  @Test
  void rejectsDuplicateHeadersForTheSameDataFile() throws IOException {
    Assertions.assertNull(parse("id,datafile:a:area,datafile:a:area\n1,100,200\n"));
    Assertions.assertNotNull(parse("id,datafile:a:area,datafile:b:area\n1,100,200\n"));
  }

  @Test
  void rejectsAnExtraCell() throws IOException {
    Assertions.assertNull(parse("id,area\n1,100,101\n"));
  }

  @Test
  void rejectsAMissingCell() throws IOException {
    Assertions.assertNull(parse("id,area\n1\n"));
  }

  /**
   * Parses a temporary modular export with an explicit comma separator.
   *
   * @param text header and rows
   * @return the parsed export, or null when it is invalid
   * @throws IOException if the fixture cannot be written
   */
  private @Nullable MZmineModularCsv parse(final @NotNull String text) throws IOException {
    final Path csv = Files.writeString(tempDir.resolve("export.csv"), "sep=,\n" + text);
    return MZmineModularCsv.parseFile(csv.toFile());
  }
}
