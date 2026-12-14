package io.github.mzmine.modules.visualization;

import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.ModularFeatureListRow;
import io.github.mzmine.gui.DesktopService;
import io.github.mzmine.gui.MZmineDesktop;
import io.github.mzmine.gui.mainwindow.MZmineTab;
import io.github.mzmine.main.MZmineCore;
import io.github.mzmine.modules.MZmineRunnableModule;
import io.github.mzmine.modules.dataprocessing.id_lipidid.common.identification.matched_levels.MatchedLipid;
import io.github.mzmine.modules.visualization.equivalentcarbonnumberplot.EquivalentCarbonNumberModule;
import io.github.mzmine.modules.visualization.equivalentcarbonnumberplot.EquivalentCarbonNumberParameters;
import io.github.mzmine.modules.visualization.equivalentcarbonnumberplot.EquivalentCarbonNumberTab;
import io.github.mzmine.modules.visualization.lipidannotationsummary.LipidAnnotationSummaryModule;
import io.github.mzmine.modules.visualization.lipidannotationsummary.LipidAnnotationSummaryParameters;
import io.github.mzmine.modules.visualization.lipidannotationsummary.LipidAnnotationSummaryTab;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsParameter;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelection;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelectionType;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.util.ExitCode;
import java.util.List;
import java.util.stream.Stream;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mockito;

class LipidViewsTest {

  /**
   * @return each view with its own parameter set and feature-list parameter
   */
  static @NotNull Stream<Arguments> views() {
    return Stream.of(Arguments.of(LipidAnnotationSummaryModule.class,
            new LipidAnnotationSummaryParameters().cloneParameterSet(),
            LipidAnnotationSummaryParameters.featureLists),
        Arguments.of(EquivalentCarbonNumberModule.class,
            new EquivalentCarbonNumberParameters().cloneParameterSet(),
            EquivalentCarbonNumberParameters.featureLists));
  }

  /**
   * @param module module to launch through mzmine core
   * @param parameters module parameters
   * @param selection feature-list parameter of the module
   */
  @ParameterizedTest
  @MethodSource("views")
  void mixedSelectionOpensOnlyTheAnnotatedTableAndSucceeds(
      final @NotNull Class<? extends MZmineRunnableModule> module,
      final @NotNull ParameterSet parameters, final @NotNull FeatureListsParameter selection) {
    final var annotated = new ModularFeatureList("Annotated", null);
    final var row = new ModularFeatureListRow(annotated, 1);
    row.addLipidAnnotation(List.of(Mockito.mock(MatchedLipid.class)));
    annotated.addRow(row);
    parameters.setParameter(selection,
        new FeatureListsSelection(annotated, new ModularFeatureList("Empty", null)));
    final var desktop = Mockito.mock(MZmineDesktop.class);
    final Class<? extends MZmineTab> view = module == LipidAnnotationSummaryModule.class
        ? LipidAnnotationSummaryTab.class : EquivalentCarbonNumberTab.class;
    try (final var service = Mockito.mockStatic(DesktopService.class);
        final var tabs = Mockito.mockConstruction(view, (_, context) ->
            Assertions.assertSame(annotated, context.arguments().get(2)))) {
      service.when(DesktopService::getDesktop).thenReturn(desktop);
      Assertions.assertEquals(ExitCode.OK,
          MZmineCore.runMZmineModule(module, parameters, null).exitCode());
      Assertions.assertEquals(1, tabs.constructed().size());
      Mockito.verify(desktop).addTab(tabs.constructed().getFirst());
    }
  }

  /**
   * @param module module to launch through mzmine core
   * @param parameters module parameters
   * @param selection feature-list parameter of the module
   */
  @ParameterizedTest
  @MethodSource("views")
  void emptyAndUnannotatedSelectionsFailWithoutJavaFx(
      final @NotNull Class<? extends MZmineRunnableModule> module,
      final @NotNull ParameterSet parameters, final @NotNull FeatureListsParameter selection) {
    final var manager = ProjectService.getProjectManager();
    final var previous = manager.getCurrentProject();
    final var project = new MZmineProjectImpl();
    try {
      manager.setCurrentProject(project);
      parameters.setParameter(selection,
          new FeatureListsSelection(FeatureListsSelectionType.ALL_FEATURELISTS));
      Assertions.assertEquals(ExitCode.ERROR,
          MZmineCore.runMZmineModule(module, parameters, null).exitCode());
      final var unannotated = new ModularFeatureList("Unannotated", null);
      unannotated.addRow(new ModularFeatureListRow(unannotated, 1));
      project.addFeatureList(unannotated);
      Assertions.assertEquals(ExitCode.ERROR,
          MZmineCore.runMZmineModule(module, parameters, null).exitCode());
    } finally {
      manager.setCurrentProject(previous);
    }
  }
}
