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

import io.github.mzmine.parameters.Parameter;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.BooleanParameter;
import io.github.mzmine.parameters.parametertypes.filenames.FileNameParameter;
import io.github.mzmine.parameters.parametertypes.filenames.FileSelectionType;
import java.io.File;
import java.util.List;
import java.util.Map;
import javafx.stage.FileChooser.ExtensionFilter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class ProjectLoaderParameters extends SimpleParameterSet {

  protected static final List<ExtensionFilter> extensions = List.of( //
      new ExtensionFilter("mzmine project file", "*.mzmine"), //
      new ExtensionFilter("All files", "*.*") //
  );

  public static final FileNameParameter projectFile = new FileNameParameter("Project file",
      "File name of project to be loaded", extensions, FileSelectionType.OPEN);

  public static final BooleanParameter mergeOntoExisting = new BooleanParameter(
      "Merge onto existing", """
      If selected, the loaded project will be merged into the current one.
      When loading a standalone project, the resulting project can only be saved as a standalone 
      project, not as a referencing project.""", false);

  public static final BooleanParameter keepLibraries = new BooleanParameter(
      "Keep current spectral libraries", """
      If selected, the spectral libraries that are currently loaded are kept.
      Otherwise, they are removed before the project is opened.""", false);

  public static final BooleanParameter loadProjectConfiguration = new BooleanParameter(
      "Load configuration from project", """
      If selected, the module parameters stored in the project replace the current parameters,
      e.g., the batch queue and all module settings at the time the project was saved.
      Otherwise, the current configuration is kept.""", false);

  public static final BooleanParameter importProjectLibraries = new BooleanParameter(
      "Import spectral libraries of the project", """
      If selected, the spectral libraries listed in the MS data import of the project are imported
      again from their original file paths. Libraries that cannot be found are skipped with a
      notification in the graphical interface and stop the project import in headless batch mode.
      Library matches stored in the project are loaded either way.""", false);


  public ProjectLoaderParameters() {
    super(
        "https://mzmine.github.io/mzmine_documentation/module_docs/project_io/project_io.html#open-project",
        projectFile, mergeOntoExisting, keepLibraries, loadProjectConfiguration,
        importProjectLibraries);
  }

  @Override
  public int getVersion() {
    return 2;
  }

  @Override
  public @Nullable String getVersionMessage(final int version) {
    return switch (version) {
      case 2 -> """
          Opening a project no longer imports the spectral libraries listed in its MS data import.
          Select "%s" in the "Open project" step to import them.""".formatted(
          importProjectLibraries.getName());
      default -> null;
    };
  }

  @Override
  public void handleLoadedParameters(Map<String, Parameter<?>> loadedParams, int loadedVersion) {
    super.handleLoadedParameters(loadedParams, loadedVersion);

    if (!loadedParams.containsKey(keepLibraries.getName())) {
      setParameter(keepLibraries, false);
    }
    if (!loadedParams.containsKey(mergeOntoExisting.getName())) {
      setParameter(mergeOntoExisting, false);
    }
    // older batches always loaded the configuration from the project
    if (!loadedParams.containsKey(loadProjectConfiguration.getName())) {
      setParameter(loadProjectConfiguration, true);
    }
    // decision: older batches imported the project libraries again on every open. The user
    // decided that they do not anymore, getVersionMessage informs about the change.
    if (!loadedParams.containsKey(importProjectLibraries.getName())) {
      setParameter(importProjectLibraries, false);
    }
  }

  /**
   * Creates parameters to open a project.
   *
   * @param file                   the project file
   * @param mergeOntoExisting      merge the loaded project into the current one
   * @param keepCurrentLibraries   keep the spectral libraries that are currently loaded
   * @param importProjectLibraries import the spectral libraries listed in the MS data import of
   *                               the project again
   * @return the new parameters
   */
  public static @NotNull ProjectLoaderParameters create(@NotNull final File file,
      final boolean mergeOntoExisting, final boolean keepCurrentLibraries,
      final boolean importProjectLibraries) {
    final ParameterSet parameterSet = new ProjectLoaderParameters().cloneParameterSet();
    parameterSet.getParameter(projectFile).setValue(file);
    parameterSet.getParameter(ProjectLoaderParameters.mergeOntoExisting)
        .setValue(mergeOntoExisting);
    parameterSet.getParameter(keepLibraries).setValue(keepCurrentLibraries);
    parameterSet.getParameter(ProjectLoaderParameters.importProjectLibraries)
        .setValue(importProjectLibraries);
    return (ProjectLoaderParameters) parameterSet;
  }

  /**
   * Default is to replace the project, to keep the current spectral libraries and not to import the
   * spectral libraries of the project.
   *
   * @param file the project file
   * @return the new parameters
   */
  public static @NotNull ProjectLoaderParameters create(@NotNull final File file) {
    return create(file, false, true, false);
  }
}
