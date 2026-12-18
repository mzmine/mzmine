package io.github.mzmine.modules.io.import_features_mztabm;

import de.isas.mztab2.io.MzTabFileParser;
import de.isas.mztab2.model.Metadata;
import de.isas.mztab2.model.MzTab;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.taskcontrol.TaskStatus;
import java.io.File;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import uk.ac.ebi.pride.jmztab2.utils.errors.MZTabErrorList;

class MzTabmImportTaskTest {

  @Test
  void importedTableRecordsTheOriginalModuleInvocation() {
    final var project = new MZmineProjectImpl();
    final var file = new File("example.mzTab");
    final var parameters = new MzTabmImportParameters().cloneParameterSet();
    parameters.setParameter(MzTabmImportParameters.file, new File[]{file});
    parameters.setParameter(MzTabmImportParameters.importRawFiles, false);
    final var invocation = Instant.now();
    final var task = new MzTabmImportTask(project, parameters, file, null, invocation);
    final var parsed = new MzTab().metadata(new Metadata().msRun(List.of()).assay(List.of())
            .studyVariable(List.of())).smallMoleculeFeature(List.of())
        .smallMoleculeEvidence(List.of()).smallMoleculeSummary(List.of());
    try (final var parser = Mockito.mockConstruction(MzTabFileParser.class, (mock, _) -> {
      Mockito.when(mock.getErrorList()).thenReturn(new MZTabErrorList());
      Mockito.when(mock.getMZTabFile()).thenReturn(parsed);
    })) {
      task.run();
    }

    Assertions.assertEquals(TaskStatus.FINISHED, task.getStatus(), task.getErrorMessage());
    final var history = project.getCurrentFeatureLists().getFirst().getAppliedMethods();
    Assertions.assertEquals(1, history.size());
    final var method = history.getFirst();
    Assertions.assertInstanceOf(MZTabmImportModule.class, method.getModule());
    Assertions.assertEquals(invocation, method.getModuleCallDate());
    Assertions.assertArrayEquals(new File[]{file}, method.getParameters().getValue(
        MzTabmImportParameters.file));
  }
}
