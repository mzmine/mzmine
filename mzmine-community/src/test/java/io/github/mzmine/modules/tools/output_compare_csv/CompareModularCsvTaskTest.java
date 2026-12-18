package io.github.mzmine.modules.tools.output_compare_csv;

import io.github.mzmine.modules.tools.output_compare_csv.CheckResult.Severity;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.taskcontrol.TaskStatus;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CompareModularCsvTaskTest {

  @TempDir
  Path tempDir;

  @Test
  void malformedInputFailsTheTaskAndWritesItsDiagnostic() throws IOException {
    final Path base = writeExport("reference.csv", "1,100");
    final Path invalid = writeExport("candidate.csv", "1,broken");
    final Path report = tempDir.resolve("comparison.csv");

    final CompareModularCsvTask task = compare(base, invalid, report);

    Assertions.assertEquals(TaskStatus.ERROR, task.getStatus());
    Assertions.assertTrue(task.getErrorMessage().contains("candidate.csv"));
    Assertions.assertTrue(task.getErrorMessage().contains("column 'area', data row 1"));
    Assertions.assertTrue(task.getChecks().stream().anyMatch(result ->
        result.severity() == Severity.ERROR && result.message().contains("candidate.csv")));
    final String csv = Files.readString(report);
    Assertions.assertTrue(csv.contains("file parsing"));
    Assertions.assertTrue(csv.contains("candidate.csv"));
    Assertions.assertTrue(csv.contains("column 'area', data row 1"));
  }

  @Test
  void differentOverflowingNumbersCannotCompareAsIdentical() throws IOException {
    final Path base = writeExport("reference.csv", "1,1e309");
    final Path other = writeExport("candidate.csv", "1,2e309");
    final Path report = tempDir.resolve("comparison.csv");

    final CompareModularCsvTask task = compare(base, other, report);

    Assertions.assertEquals(TaskStatus.ERROR, task.getStatus());
    final String csv = Files.readString(report);
    Assertions.assertTrue(csv.contains("column 'area', data row 1"));
    Assertions.assertTrue(csv.contains("1e309"));
    Assertions.assertTrue(csv.contains("2e309"));
  }

  @Test
  void differentValidExportsFinishAndReturnTheComparison() throws IOException {
    final Path base = writeExport("reference.csv", "1,100");
    final Path other = writeExport("candidate.csv", "1,200");

    final CompareModularCsvTask task = compare(base, other, null);

    Assertions.assertEquals(TaskStatus.FINISHED, task.getStatus());
    Assertions.assertEquals(1, task.getChecks().size());
    Assertions.assertEquals("area", task.getChecks().getFirst().identifier());
  }

  /**
   * @param name test file name
   * @param row data row to include
   * @return the test export
   * @throws IOException if the test export cannot be written
   */
  private @NotNull Path writeExport(final @NotNull String name,
      final @NotNull String row) throws IOException {
    return Files.writeString(tempDir.resolve(name), "sep=,\nid,area\n" + row + "\n");
  }

  /**
   * @param base reference export
   * @param other candidate export
   * @param report optional path for the report
   * @return the completed task
   */
  private static @NotNull CompareModularCsvTask compare(final @NotNull Path base,
      final @NotNull Path other, final @Nullable Path report) {
    final ParameterSet parameters = new CompareModularCsvParameters().cloneParameterSet();
    parameters.setParameter(CompareModularCsvParameters.baseFile, base.toFile());
    parameters.setParameter(CompareModularCsvParameters.compareFile, other.toFile());
    parameters.setParameter(CompareModularCsvParameters.filterLevel, Severity.WARN);
    parameters.setParameter(CompareModularCsvParameters.outFile, report != null,
        report == null ? null : report.toFile());
    final CompareModularCsvTask task = new CompareModularCsvTask(Instant.now(), parameters);
    task.run();
    return task;
  }
}
