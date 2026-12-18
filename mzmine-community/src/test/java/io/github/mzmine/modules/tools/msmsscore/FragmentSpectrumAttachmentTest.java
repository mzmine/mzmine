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

package io.github.mzmine.modules.tools.msmsscore;

import io.github.mzmine.gui.chartbasics.gui.javafx.model.FxXYPlot;
import io.github.mzmine.gui.chartbasics.simplechart.PlotCursorPosition;
import io.github.mzmine.gui.chartbasics.simplechart.SimpleXYChart;
import io.github.mzmine.modules.tools.msmsscore.SubstructureExplanation.FragmentEvidence;
import io.github.mzmine.modules.tools.msmsscore.SubstructureExplanation.SubStructureSignal;
import io.github.mzmine.modules.visualization.molstructure.FragmentSpectrumAttachment;
import io.github.mzmine.modules.visualization.molstructure.Structure2DComponent;
import io.github.mzmine.modules.visualization.molstructure.StructureHighlights;
import io.github.mzmine.modules.visualization.spectra.simplespectra.SpectraPlot;
import io.mzio.fragmenter.StructureFragmentOptions;
import io.mzio.fragmenter.StructureFragments;
import java.awt.Color;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.openscience.cdk.renderer.generators.standard.StandardGenerator;

class FragmentSpectrumAttachmentTest {

  @Test
  @EnabledOnOs(OS.WINDOWS)
  void bothChartTypesSelectAndDetach() throws Exception {
    final var test = new FutureTask<Void>(() -> {
      final var index = StructureFragments.of("CCO", StructureFragmentOptions.DEFAULT);
      final var match = index.find("CH3");
      final var structure = new SubStructureSignal(0, 15, 10, FragmentEvidence.SUBSTRUCTURE, "CH3",
          "CH3O", match);
      final var formula = new SubStructureSignal(1, 18, 5, FragmentEvidence.SUB_FORMULA, "H2O",
          "C2H4", null);
      final var result = new SubstructureExplanation(List.of(structure, formula), 1, 0, 10, 5, 15,
          index);
      for (final FxXYPlot plot : List.of(new SimpleXYChart<>().getXYPlot(),
          new SpectraPlot(false).getXYPlot())) {
        final var series = new XYSeries("Source");
        series.add(15, 10);
        series.add(18, 5);
        final var source = new XYSeriesCollection(series);
        plot.addDataset(source, null);
        final int before = plot.getNonNullDatasetCount();
        final var view = new Structure2DComponent(null,
            StructureHighlights.createFragmentRenderer());
        try (final var attachment = new FragmentSpectrumAttachment(plot, source, view, result,
            Color.BLUE, Color.ORANGE)) {
          Assertions.assertEquals(before + 2, plot.getNonNullDatasetCount());
          plot.cursorPositionProperty().set(new PlotCursorPosition(15, 10, 0, source));
          Assertions.assertNull(view.getContainer().getAtom(match.atoms().getFirst())
              .getProperty(StandardGenerator.HIGHLIGHT_COLOR));
          // the O of CCO is never part of the CH3 fragment
          final int lost = 2;
          Assertions.assertEquals(StructureHighlights.LOST_COLOR,
              view.getContainer().getAtom(lost).getProperty(StandardGenerator.HIGHLIGHT_COLOR));
          Assertions.assertNull(
              index.molecule().getAtom(lost).getProperty(StandardGenerator.HIGHLIGHT_COLOR));
          plot.cursorPositionProperty().set(new PlotCursorPosition(18, 5, 1, source));
          Assertions.assertSame(index.molecule(), view.getContainer());
        }
        Assertions.assertEquals(before, plot.getNonNullDatasetCount());
        plot.cursorPositionProperty().set(new PlotCursorPosition(15, 10, 0, source));
        Assertions.assertNull(view.getContainer());
      }
      return null;
    });
    try {
      Platform.startup(test);
    } catch (IllegalStateException alreadyRunning) {
      Platform.runLater(test);
    }
    test.get(45, TimeUnit.SECONDS);
  }
}
