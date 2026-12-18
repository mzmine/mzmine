/*
 * Copyright (c) 2004-2024 The mzmine Development Team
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

package io.github.mzmine.modules.visualization.equivalentcarbonnumberplot;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.features.FeatureList;
import io.github.mzmine.main.MZmineCore;
import io.github.mzmine.modules.MZmineModuleCategory;
import io.github.mzmine.modules.MZmineRunnableModule;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.taskcontrol.Task;
import io.github.mzmine.util.ExitCode;
import java.time.Instant;
import java.util.Collection;
import java.util.logging.Logger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * This module is designed to plot Equivalent Carbon Number (ECN) models for feature lists after
 * they were annotated using
 * {@link
 * io.github.mzmine.modules.dataprocessing.id_lipidid.annotation_modules.LipidAnnotationModule}. The
 * ECN plot provides a visualization of lipid annotations based on their equivalent carbon number.
 * <p>
 * The module extracts lipid annotations from the provided feature lists, groups them by lipid class
 * and number of DBEs and creates ECN plots for each group. If no lipid annotations are present, it
 * logs a warning advising the user to run the
 * {@link
 * io.github.mzmine.modules.dataprocessing.id_lipidid.annotation_modules.LipidAnnotationModule}
 * module first.
 * <p>
 */
public class EquivalentCarbonNumberModule implements MZmineRunnableModule {

  private static final Logger logger = Logger.getLogger(EquivalentCarbonNumberModule.class.getName());

  @Override
  public @NotNull String getName() {
    return "Lipid ECN (Equivalent Carbon Number) plot";
  }

  @Override
  public @Nullable Class<? extends ParameterSet> getParameterSetClass() {
    return EquivalentCarbonNumberParameters.class;
  }


  @Override
  public @NotNull String getDescription() {
    return "This module plots the equivalent carbon number models of a selected feature list";
  }

  /**
   * @param project        mzmine project for this invocation
   * @param parameters     view settings with the requested feature lists
   * @param tasks          tasks to schedule, unused because this module opens tabs directly
   * @param moduleCallDate time this invocation was requested
   * @return OK when at least one requested feature list produced a tab
   */
  @Override
  public @NotNull ExitCode runModule(final @NotNull MZmineProject project,
      final @NotNull ParameterSet parameters, final @NotNull Collection<Task> tasks,
      final @NotNull Instant moduleCallDate) {
    final var featureLists = parameters.getValue(EquivalentCarbonNumberParameters.featureLists)
        .getMatchingFeatureLists();
    if (featureLists.length == 0) {
      logger.warning("Select a feature list with lipid annotations to open " + getName() + ".");
      return ExitCode.ERROR;
    }

    boolean openedTab = false;
    for (final FeatureList featureList : featureLists) {
      if (featureList.getRows().stream().anyMatch(row -> !row.getLipidMatches().isEmpty())) {
        final var tab = new EquivalentCarbonNumberTab("ECN models for " + featureList.getName(),
            parameters, featureList);
        MZmineCore.getDesktop().addTab(tab);
        openedTab = true;
      } else {
        logger.warning(() -> "No lipid annotations found in " + featureList.getName()
            + ". Run Lipid annotation first.");
      }
    }
    return openedTab ? ExitCode.OK : ExitCode.ERROR;
  }

  @Override
  public @NotNull MZmineModuleCategory getModuleCategory() {
    return MZmineModuleCategory.VISUALIZATIONFEATURELIST;
  }
}
