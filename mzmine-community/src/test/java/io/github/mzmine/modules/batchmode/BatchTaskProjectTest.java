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

package io.github.mzmine.modules.batchmode;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.main.MZmineCore;
import io.github.mzmine.modules.MZmineProcessingModule;
import io.github.mzmine.modules.impl.MZmineProcessingStepImpl;
import io.github.mzmine.modules.io.projectload.ProjectLoadModule;
import io.github.mzmine.modules.io.projectload.ProjectLoaderParameters;
import io.github.mzmine.modules.tools.clear_project.ClearProjectModule;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.project.impl.RawDataFileImpl;
import io.github.mzmine.taskcontrol.TaskStatus;
import io.github.mzmine.util.ExitCode;
import java.io.File;
import java.net.URISyntaxException;
import java.time.Instant;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import testutils.MZmineTestUtil;

/**
 * Tests that the {@link BatchTask} runs on its explicit project and continues on the result
 * project if a step replaces the project.
 */
class BatchTaskProjectTest {

  private static final String PROJECT_FILE = "rawdatafiles/integration_tests/workshop_dataset/project_keep_processing.mzmine";

  @BeforeAll
  static void initMzmine() {
    MZmineTestUtil.startMzmineCore();
  }

  @AfterEach
  void clearProject() {
    MZmineTestUtil.clearProjectAndLibraries();
  }

  @Test
  void projectLoadReplacesNonCurrentBatchProject() throws URISyntaxException {
    final MZmineProject current = setNewCurrentProject();
    final MZmineProject batchProject = new MZmineProjectImpl();

    final BatchTask batch = runBatch(batchProject, createProjectLoadStep(false));

    Assertions.assertEquals(TaskStatus.FINISHED, batch.getStatus(), batch.getErrorMessage());
    final MZmineProject result = batch.getProject();
    Assertions.assertNotSame(batchProject, result);
    Assertions.assertTrue(result.getNumberOfDataFiles() > 0);
    Assertions.assertTrue(result.getNumberOfFeatureLists() > 0);
    // the current GUI project is not touched by a batch on another project
    Assertions.assertSame(current, ProjectService.getProject());
    Assertions.assertEquals(0, current.getNumberOfDataFiles());
    Assertions.assertEquals(0, current.getNumberOfFeatureLists());

    // close the data files of the loaded project
    ProjectService.getProjectManager().clearProject(result);
  }

  @Test
  void projectLoadReplacesCurrentProject() throws URISyntaxException {
    final MZmineProject current = setNewCurrentProject();

    final BatchTask batch = runBatch(current, createProjectLoadStep(false));

    Assertions.assertEquals(TaskStatus.FINISHED, batch.getStatus(), batch.getErrorMessage());
    final MZmineProject result = batch.getProject();
    Assertions.assertNotSame(current, result);
    Assertions.assertTrue(result.getNumberOfFeatureLists() > 0);
    // the GUI follows if the current project was replaced
    Assertions.assertSame(result, ProjectService.getProject());
  }

  @Test
  void projectLoadMergesIntoBatchProject() throws URISyntaxException {
    final MZmineProject current = setNewCurrentProject();
    final MZmineProject batchProject = new MZmineProjectImpl();

    final BatchTask batch = runBatch(batchProject, createProjectLoadStep(true));

    Assertions.assertEquals(TaskStatus.FINISHED, batch.getStatus(), batch.getErrorMessage());
    Assertions.assertSame(batchProject, batch.getProject());
    Assertions.assertTrue(batchProject.getNumberOfFeatureLists() > 0);
    Assertions.assertSame(current, ProjectService.getProject());
    Assertions.assertEquals(0, current.getNumberOfFeatureLists());

    ProjectService.getProjectManager().clearProject(batchProject);
  }

  @Test
  void clearProjectDiscardsResultsOfPreviousSteps() throws URISyntaxException {
    final BatchTask batch = runBatch(new MZmineProjectImpl(), createProjectLoadStep(false),
        new MZmineProcessingStepImpl<>(MZmineCore.getModuleInstance(ClearProjectModule.class),
            new SimpleParameterSet().cloneParameterSet()));

    Assertions.assertEquals(TaskStatus.FINISHED, batch.getStatus(), batch.getErrorMessage());
    Assertions.assertEquals(0, batch.getProject().getNumberOfFeatureLists());
    Assertions.assertEquals(List.of(), batch.getLatestCreatedFeatureLists());
  }

  @Test
  void clearProjectReplacesBatchProject() {
    final MZmineProject current = setNewCurrentProject();
    final MZmineProject batchProject = new MZmineProjectImpl();
    batchProject.addFile(new RawDataFileImpl("a.mzML", null, null));

    final BatchTask batch = runBatch(batchProject,
        new MZmineProcessingStepImpl<>(MZmineCore.getModuleInstance(ClearProjectModule.class),
            new SimpleParameterSet()));

    Assertions.assertEquals(TaskStatus.FINISHED, batch.getStatus(), batch.getErrorMessage());
    final MZmineProject result = batch.getProject();
    Assertions.assertNotSame(batchProject, result);
    Assertions.assertEquals(0, result.getNumberOfDataFiles());
    // the current GUI project is not touched by a batch on another project
    Assertions.assertSame(current, ProjectService.getProject());
  }

  @Test
  void clearProjectReplacesCurrentProject() {
    final MZmineProject current = setNewCurrentProject();
    current.addFile(new RawDataFileImpl("a.mzML", null, null));

    final BatchTask batch = runBatch(current,
        new MZmineProcessingStepImpl<>(MZmineCore.getModuleInstance(ClearProjectModule.class),
            new SimpleParameterSet()));

    Assertions.assertEquals(TaskStatus.FINISHED, batch.getStatus(), batch.getErrorMessage());
    final MZmineProject result = batch.getProject();
    Assertions.assertNotSame(current, result);
    Assertions.assertEquals(0, result.getNumberOfDataFiles());
    // the GUI follows if the current project was replaced
    Assertions.assertSame(result, ProjectService.getProject());
  }

  /**
   * The current project may change while the batch is running, e.g., by the user in the GUI. Only a
   * step that declares a result project may change the project of the batch.
   */
  @Test
  void changingCurrentProjectDuringBatchKeepsBatchProject() {
    final MZmineProject batchProject = setNewCurrentProject();
    final MZmineProject otherProject = new MZmineProjectImpl();

    final MZmineProcessingModule first = Mockito.mock(MZmineProcessingModule.class);
    Mockito.when(first.runModule(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()))
        .thenAnswer(_ -> {
          ProjectService.getProjectManager().setCurrentProject(otherProject);
          return ExitCode.OK;
        });
    // adds a file to the project that is passed to the step
    final MZmineProcessingModule second = Mockito.mock(MZmineProcessingModule.class);
    Mockito.when(second.runModule(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any()))
        .thenAnswer(call -> {
          call.getArgument(0, MZmineProject.class)
              .addFile(new RawDataFileImpl("a.mzML", null, null));
          return ExitCode.OK;
        });

    final BatchTask batch = runBatch(batchProject,
        new MZmineProcessingStepImpl<>(first, new SimpleParameterSet().cloneParameterSet()),
        new MZmineProcessingStepImpl<>(second, new SimpleParameterSet().cloneParameterSet()));

    Assertions.assertEquals(TaskStatus.FINISHED, batch.getStatus(), batch.getErrorMessage());
    Assertions.assertSame(batchProject, batch.getProject());
    Mockito.verify(second)
        .runModule(Mockito.same(batchProject), Mockito.any(), Mockito.any(), Mockito.any());
    Assertions.assertEquals(1, batchProject.getNumberOfDataFiles());
    // the other project stays the current project and is not touched
    Assertions.assertSame(otherProject, ProjectService.getProject());
    Assertions.assertEquals(0, otherProject.getNumberOfDataFiles());
    Assertions.assertEquals(0, otherProject.getNumberOfFeatureLists());

    // close the data file of the batch project
    ProjectService.getProjectManager().clearProject(batchProject);
  }

  private static @NotNull MZmineProject setNewCurrentProject() {
    final MZmineProject current = new MZmineProjectImpl();
    ProjectService.getProjectManager().setCurrentProject(current);
    return current;
  }

  @SafeVarargs
  private static @NotNull BatchTask runBatch(@NotNull final MZmineProject project,
      @NotNull final MZmineProcessingStepImpl<MZmineProcessingModule>... steps) {
    final BatchQueue queue = new BatchQueue();
    for (final MZmineProcessingStepImpl<MZmineProcessingModule> step : steps) {
      queue.add(step);
    }
    final ParameterSet parameters = new BatchModeParameters().cloneParameterSet();
    parameters.setParameter(BatchModeParameters.batchQueue, queue);

    final BatchTask batch = new BatchTask(project, parameters, Instant.now(), null);
    batch.run();
    return batch;
  }

  private static @NotNull MZmineProcessingStepImpl<MZmineProcessingModule> createProjectLoadStep(
      final boolean merge) throws URISyntaxException {
    final File projectFile = new File(
        BatchTaskProjectTest.class.getClassLoader().getResource(PROJECT_FILE).toURI());
    final ProjectLoaderParameters parameters = ProjectLoaderParameters.create(projectFile, merge,
        true);
    // keep the global configuration of the test unchanged
    parameters.setParameter(ProjectLoaderParameters.loadProjectConfiguration, false);
    return new MZmineProcessingStepImpl<>(MZmineCore.getModuleInstance(ProjectLoadModule.class),
        parameters);
  }
}
