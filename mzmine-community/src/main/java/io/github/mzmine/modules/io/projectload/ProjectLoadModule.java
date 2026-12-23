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

package io.github.mzmine.modules.io.projectload;

import static io.github.mzmine.util.ExitCode.OK;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.main.MZmineCore;
import io.github.mzmine.modules.MZmineModuleCategory;
import io.github.mzmine.modules.MZmineProcessingModule;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.taskcontrol.Task;
import io.github.mzmine.util.ExitCode;
import java.io.File;
import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import javafx.stage.FileChooser;
import org.jetbrains.annotations.NotNull;

/**
 * This class implements BatchStep interface, so project loading can be activated in a batch.
 *
 */
public class ProjectLoadModule implements MZmineProcessingModule {

  private static final String MODULE_NAME = "Open project...";
  private static final String MODULE_DESCRIPTION = "This module opens an existing mzmine project.";

  @Override
  public @NotNull String getName() {
    return MODULE_NAME;
  }

  @Override
  public @NotNull String getDescription() {
    return MODULE_DESCRIPTION;
  }

  @Override
  @NotNull
  public ExitCode runModule(@NotNull MZmineProject project, @NotNull ParameterSet parameters,
      @NotNull Collection<Task> tasks, @NotNull Instant moduleCallDate) {
    ProjectOpeningTask newTask = new ProjectOpeningTask(parameters, moduleCallDate);
    tasks.add(newTask);
    return OK;
  }

  @Override
  public @NotNull MZmineModuleCategory getModuleCategory() {
    return MZmineModuleCategory.PROJECTIO;
  }

  @Override
  public @NotNull Class<? extends ParameterSet> getParameterSetClass() {
    return ProjectLoaderParameters.class;
  }

  public static void openQuickSelect() {
    FileChooser fileChooser = new FileChooser();
    fileChooser.setTitle("Open mzmine project");
    fileChooser.getExtensionFilters().addAll(ProjectLoaderParameters.extensions);

    final File currentFile = Optional.of(ProjectService.getProject())
        .map(MZmineProject::getProjectFile).orElse(null);
    if (currentFile != null) {
      File currentDir = currentFile.getParentFile();
      if ((currentDir != null) && (currentDir.exists())) {
        fileChooser.setInitialDirectory(currentDir);
      }
    }

    File selectedFile = fileChooser.showOpenDialog(null);
    if (selectedFile == null) {
      return;
    }

    // keep libraries in quick open as most people have a single library they want to use for all
    // decision: quick open does not import the libraries of the project, library matches load
    // without them
    ProjectLoaderParameters param = ProjectLoaderParameters.create(selectedFile, false, true,
        false);

    MZmineCore.runMZmineModule(ProjectLoadModule.class, param);
  }

  public static void showImportDialog(@NotNull File file) {
    ProjectLoaderParameters projectLoaderParameters = ProjectLoaderParameters.create(file, false,
        true, false);
    ExitCode exitCode = projectLoaderParameters.showSetupDialog(true);
    if (exitCode == OK) {
      MZmineCore.runMZmineModule(ProjectLoadModule.class, projectLoaderParameters);
    }
  }
}
