/*
 * Copyright (c) 2004-2026 The mzmine Development Team
 *
 * Permission is hereby granted, free of charge, to any person
 * obtaining a copy of this software and associated documentation
 * files (the "Software"), to deal in the Software without
 * restriction, including without limitation the rights to use,
 * copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the
 * Software is furnished to do so, subject to the following
 * conditions:
 *
 * The above copyright notice and this permission notice shall be
 * included in all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
 * EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES
 * OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT
 * HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
 * WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING
 * FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR
 * OTHER DEALINGS IN THE SOFTWARE.
 */
package io.github.mzmine.modules.io.import_rawdata_all;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.main.MZmineCore;
import io.github.mzmine.taskcontrol.AbstractTask;
import io.github.mzmine.taskcontrol.Task;
import java.io.File;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AllSpectralDataImportMainTaskTest {

  @BeforeAll
  static void initializeConfiguration() {
    MZmineCore.getConfiguration().getPreferences();
  }

  @Test
  void importOutcomeDistinguishesRequestedReusedAndNewFiles() {
    final File reusedPath = new File("/tmp/reused.mzML");
    final File newPath = new File("/tmp/new.mzML");
    final RawDataFile reusedFile = mock(RawDataFile.class);
    when(reusedFile.getAbsoluteFilePath()).thenReturn(reusedPath);
    final MZmineProject project = mock(MZmineProject.class);
    when(project.getCurrentRawDataFiles()).thenReturn(List.of(reusedFile));

    final AllSpectralDataImportParameters parameters = new AllSpectralDataImportParameters();
    parameters.setParameter(AllSpectralDataImportParameters.fileNames,
        new File[]{reusedPath, newPath});
    final Task failedImport = new AbstractTask(Instant.now()) {
      @Override
      public String getTaskDescription() {
        return "failing import";
      }

      @Override
      public double getFinishedPercentage() {
        return 0;
      }

      @Override
      public void run() {
      }
    };

    final AllSpectralDataImportMainTask task = new AllSpectralDataImportMainTask(project,
        List.of(failedImport), List.of(failedImport), parameters);
    // failures are counted by status listener, the main task does not keep the import tasks
    failedImport.error("failed");
    // a repeated error must not be counted twice
    failedImport.error("failed again");

    final var outcome = task.getImportOutcome();
    assertEquals(2, outcome.selectedRawFileCount());
    assertEquals(1, outcome.reusedRawFileCount());
    assertEquals(0, outcome.importedRawFileCount());
    assertEquals(1, outcome.failedRawFileCount());
  }
}
