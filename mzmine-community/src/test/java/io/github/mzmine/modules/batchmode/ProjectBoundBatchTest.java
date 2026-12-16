package io.github.mzmine.modules.batchmode;

import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.SimpleFeatureListAppliedMethod;
import io.github.mzmine.modules.MZmineProcessingModule;
import io.github.mzmine.modules.impl.MZmineProcessingStepImpl;
import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsParameter;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelection;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelectionType;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.taskcontrol.AbstractTask;
import io.github.mzmine.taskcontrol.Task;
import io.github.mzmine.taskcontrol.TaskStatus;
import io.github.mzmine.util.ExitCode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;

class ProjectBoundBatchTest {

  @Test
  void projectChangeBetweenApprovalAndModuleDispatchCannotRetargetTheBatch() {
    final var manager = ProjectService.getProjectManager();
    final var previous = manager.getCurrentProject();
    final var approved = new MZmineProjectImpl();
    final var replacement = new MZmineProjectImpl();
    final var step = Mockito.mock(MZmineProcessingModule.class);
    final var queue = new BatchQueue();
    queue.add(new MZmineProcessingStepImpl<>(step, new SimpleParameterSet().cloneParameterSet()));
    final var parameters = (BatchModeParameters) new BatchModeParameters().cloneParameterSet();
    parameters.setParameter(BatchModeParameters.batchQueue, queue);
    try {
      manager.setCurrentProject(approved);
      parameters.bindToProject(approved);
      manager.setCurrentProject(replacement);
      final var tasks = new ArrayList<Task>();
      Assertions.assertEquals(ExitCode.OK,
          new BatchModeModule().runModule(replacement, parameters, tasks, Instant.now()));
      final var task = Assertions.assertInstanceOf(BatchTask.class, tasks.getFirst());
      task.run();
      Assertions.assertTrue(task.isBoundToProject(approved));
      Assertions.assertTrue(task.wasCanceledByProjectChange());
      Assertions.assertEquals(TaskStatus.CANCELED, task.getStatus());
      Mockito.verify(step, Mockito.never()).runModule(Mockito.any(), Mockito.any(), Mockito.any(),
          Mockito.any());
    } finally {
      manager.setCurrentProject(previous);
    }
  }

  @Test
  void projectChangeStopsTheNextStep() {
    final var manager = ProjectService.getProjectManager();
    final var previous = manager.getCurrentProject();
    final var approved = new MZmineProjectImpl();
    final var replacement = new MZmineProjectImpl();
    final var first = Mockito.mock(MZmineProcessingModule.class);
    final var next = Mockito.mock(MZmineProcessingModule.class);
    Mockito.when(first.runModule(Mockito.same(approved), Mockito.any(), Mockito.any(),
        Mockito.any())).thenAnswer(_ -> {
      manager.setCurrentProject(replacement);
      return ExitCode.OK;
    });

    try {
      manager.setCurrentProject(approved);
      final var task = createBatch(true, first, next);
      task.run();

      Assertions.assertEquals(TaskStatus.CANCELED, task.getStatus(), task.getErrorMessage());
      Assertions.assertTrue(task.wasCanceledByProjectChange());
      Assertions.assertTrue(task.getErrorMessage().contains("active project changed"));
      Mockito.verify(next, Mockito.never()).runModule(Mockito.any(), Mockito.any(), Mockito.any(),
          Mockito.any());
    } finally {
      manager.setCurrentProject(previous);
    }
  }

  /** @param synchronous whether the module creates tables without scheduling a task */
  @ParameterizedTest
  @ValueSource(booleans = {true, false})
  void approvedBatchLastUsesOnlyTheInvokedStepsOutputs(final boolean synchronous) {
    final var manager = ProjectService.getProjectManager();
    final var previous = manager.getCurrentProject();
    final var project = new MZmineProjectImpl();
    final var producer = Mockito.mock(MZmineProcessingModule.class);
    final var consumer = Mockito.mock(MZmineProcessingModule.class);
    final var produced = new ModularFeatureList("Produced by the batch step", null);
    final var unrelated = new ModularFeatureList("Produced by a separate invocation", null);
    final var batchLast = new FeatureListsParameter();
    batchLast.setValue(new FeatureListsSelection(FeatureListsSelectionType.BATCH_LAST_FEATURELISTS));
    final var producerParameters = new SimpleParameterSet().cloneParameterSet();
    final var consumerParameters = new SimpleParameterSet(batchLast).cloneParameterSet();
    final var consumed = new ArrayList<ModularFeatureList>();
    Mockito.when(producer.getName()).thenReturn("Produce feature list");
    Mockito.when(consumer.getName()).thenReturn("Consume feature list");
    Mockito.when(producer.runModule(Mockito.same(project), Mockito.any(), Mockito.any(),
        Mockito.any())).thenAnswer(call -> {
      final Instant callTime = call.getArgument(3);
      final Collection<Task> output = call.getArgument(2);
      final var produce = new AbstractTask(null, callTime) {
        @Override
        public String getTaskDescription() {
          return "Produce one table";
        }

        @Override
        public double getFinishedPercentage() {
          return 0;
        }

        @Override
        public void run() {
          setStatus(TaskStatus.PROCESSING);
          produced.addDescriptionOfAppliedTask(
              new SimpleFeatureListAppliedMethod(producer, producerParameters, callTime));
          // A separate run inherits the input table's applied method history.
          unrelated.addDescriptionOfAppliedTask(
              new SimpleFeatureListAppliedMethod(producer, producerParameters, callTime));
          unrelated.addDescriptionOfAppliedTask(
              new SimpleFeatureListAppliedMethod(producer, producerParameters, callTime.plusSeconds(1)));
          project.addFeatureList(produced);
          CompletableFuture.runAsync(() -> project.addFeatureList(unrelated)).join();
          setStatus(TaskStatus.FINISHED);
        }
      };
      if (synchronous) {
        produce.run();
      } else {
        output.add(produce);
      }
      return ExitCode.OK;
    });
    Mockito.when(consumer.runModule(Mockito.same(project), Mockito.any(), Mockito.any(),
        Mockito.any())).thenAnswer(call -> {
      consumed.addAll(List.of(consumerParameters.getValue(batchLast).getMatchingFeatureLists()));
      return ExitCode.OK;
    });

    try {
      manager.setCurrentProject(project);
      final var queue = new BatchQueue();
      queue.add(new MZmineProcessingStepImpl<>(producer, producerParameters));
      queue.add(new MZmineProcessingStepImpl<>(consumer, consumerParameters));
      final var parameters = (BatchModeParameters) new BatchModeParameters().cloneParameterSet();
      parameters.setParameter(BatchModeParameters.batchQueue, queue);
      parameters.setProjectBoundExecution(true);
      final var batch = new BatchTask(project, parameters, Instant.now());
      batch.run();

      Assertions.assertEquals(TaskStatus.FINISHED, batch.getStatus(), batch.getErrorMessage());
      Assertions.assertTrue(project.getCurrentFeatureLists().contains(unrelated));
      Assertions.assertEquals(List.of(produced), consumed);
      Assertions.assertEquals(List.of(produced), batch.getLatestCreatedFeatureLists());
    } finally {
      manager.setCurrentProject(previous);
    }
  }

  @Test
  void ordinaryBatchCanContinueAfterLoadingAnotherProject() {
    final var manager = ProjectService.getProjectManager();
    final var previous = manager.getCurrentProject();
    final var project = new MZmineProjectImpl();
    final var replacement = new MZmineProjectImpl();
    final var load = Mockito.mock(MZmineProcessingModule.class);
    final var next = Mockito.mock(MZmineProcessingModule.class);
    Mockito.when(load.runModule(Mockito.same(project), Mockito.any(), Mockito.any(),
        Mockito.any())).thenAnswer(_ -> {
      manager.setCurrentProject(replacement);
      return ExitCode.OK;
    });
    Mockito.when(next.runModule(Mockito.same(replacement), Mockito.any(), Mockito.any(),
        Mockito.any())).thenReturn(ExitCode.OK);
    try {
      manager.setCurrentProject(project);
      final var task = createBatch(false, load, next);
      Assertions.assertFalse(task.isBoundToProject(project));
      task.run();
      Assertions.assertEquals(TaskStatus.FINISHED, task.getStatus(), task.getErrorMessage());
      Mockito.verify(next).runModule(Mockito.same(replacement), Mockito.any(), Mockito.any(),
          Mockito.any());
    } finally {
      manager.setCurrentProject(previous);
    }
  }

  @Test
  void lastChildTaskSwitchingProjectsCannotReportSuccess() {
    final var manager = ProjectService.getProjectManager();
    final var previous = manager.getCurrentProject();
    final var project = new MZmineProjectImpl();
    final var last = Mockito.mock(MZmineProcessingModule.class);
    Mockito.when(last.runModule(Mockito.same(project), Mockito.any(), Mockito.any(), Mockito.any()))
        .thenAnswer(call -> {
          final Collection<Task> output = call.getArgument(2);
          output.add(new AbstractTask(null, call.getArgument(3, Instant.class)) {
            @Override
            public String getTaskDescription() {
              return "Switch projects";
            }

            @Override
            public double getFinishedPercentage() {
              return 0;
            }

            @Override
            public void run() {
              setStatus(TaskStatus.PROCESSING);
              manager.setCurrentProject(new MZmineProjectImpl());
              setStatus(TaskStatus.FINISHED);
            }
          });
          return ExitCode.OK;
        });
    try {
      manager.setCurrentProject(project);
      final var queue = new BatchQueue();
      queue.add(new MZmineProcessingStepImpl<>(last, new SimpleParameterSet().cloneParameterSet()));
      final var task = BatchModeModule.prepareProjectBoundBatchTask(project, queue, Instant.now());
      Assertions.assertNotNull(task);
      Assertions.assertTrue(task.isBoundToProject(project));
      task.run();
      Assertions.assertEquals(TaskStatus.CANCELED, task.getStatus(), task.getErrorMessage());
    } finally {
      manager.setCurrentProject(previous);
    }
  }

  /**
   * @param bound whether this is a project-specific invocation
   * @param modules parameterless processing steps
   * @return the batch for the current project
   */
  private static @NotNull BatchTask createBatch(final boolean bound,
      final @NotNull MZmineProcessingModule... modules) {
    final var queue = new BatchQueue();
    for (final var module : modules) {
      queue.add(new MZmineProcessingStepImpl<>(module, new SimpleParameterSet().cloneParameterSet()));
    }
    final var parameters = (BatchModeParameters) new BatchModeParameters().cloneParameterSet();
    parameters.setParameter(BatchModeParameters.batchQueue, queue);
    parameters.setProjectBoundExecution(bound);
    return new BatchTask(ProjectService.getProject(), parameters, Instant.now());
  }
}
