package io.github.mzmine.modules.batchmode;

import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.main.MZmineCore;
import io.github.mzmine.modules.MZmineProcessingModule;
import io.github.mzmine.modules.impl.MZmineProcessingStepImpl;
import io.github.mzmine.parameters.Parameter;
import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsParameter;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelection;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelectionType;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesParameter;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesSelection;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesSelectionType;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.taskcontrol.TaskStatus;
import io.github.mzmine.util.ExitCode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class BatchInputSelectionTest {

  @Test
  void tasklessStepsCarryInputsUntilEachTypeHasProducedOutput() throws Exception {
    MZmineCore.getConfiguration().getPreferences();
    final var manager = ProjectService.getProjectManager();
    final var previous = manager.getCurrentProject();
    final var project = new MZmineProjectImpl();
    final var file = MZmineCore.createNewFile("input.mzML", null, null);
    final var original = new ModularFeatureList("original", null, file);
    final var produced = new ModularFeatureList("produced", null, file);
    final var selectedLists = new ArrayList<List<ModularFeatureList>>();
    final var selectedFiles = new ArrayList<List<String>>();
    try {
      manager.setCurrentProject(project);
      project.addFile(file);
      project.addFeatureList(original);
      final var queue = new BatchQueue();
      for (int i = 0; i < 4; i++) {
        final var raw = new RawDataFilesParameter(new RawDataFilesSelection(i == 0
            ? RawDataFilesSelectionType.ALL_FILES : RawDataFilesSelectionType.BATCH_LAST_FILES));
        final var lists = new FeatureListsParameter();
        lists.setValue(switch (i) {
          case 0 -> new FeatureListsSelection(FeatureListsSelectionType.ALL_FEATURELISTS);
          case 2 -> new FeatureListsSelection(original);
          default -> new FeatureListsSelection(FeatureListsSelectionType.BATCH_LAST_FEATURELISTS);
        });
        final var params = new SimpleParameterSet(new Parameter[]{raw, lists}).cloneParameterSet();
        final var module = Mockito.mock(MZmineProcessingModule.class);
        Mockito.when(module.getName()).thenReturn("Observe step " + i);
        final boolean produce = i == 1;
        Mockito.when(module.runModule(Mockito.same(project), Mockito.same(params), Mockito.any(),
            Mockito.any())).thenAnswer(_ -> {
          selectedLists.add(List.of(params.getValue(lists).getMatchingFeatureLists()));
          selectedFiles.add(java.util.Arrays.stream(params.getValue(raw).getMatchingRawDataFiles())
              .map(f -> f.getName()).toList());
          if (produce) project.addFeatureList(produced);
          return ExitCode.OK;
        });
        queue.add(new MZmineProcessingStepImpl<>(module, params));
      }
      final var parameters = new BatchModeParameters().cloneParameterSet();
      parameters.setParameter(BatchModeParameters.batchQueue, queue);
      final var batch = new BatchTask(project, parameters, Instant.now());
      batch.run();
      Assertions.assertEquals(TaskStatus.FINISHED, batch.getStatus(), batch.getErrorMessage());
      Assertions.assertEquals(List.of(List.of(original), List.of(original), List.of(original),
          List.of(produced)), selectedLists);
      Assertions.assertEquals(java.util.Collections.nCopies(4, List.of(file.getName())), selectedFiles);
      Assertions.assertEquals(List.of(produced), batch.getLatestCreatedFeatureLists());
    } finally {
      manager.setCurrentProject(previous);
      file.close();
    }
  }
}
