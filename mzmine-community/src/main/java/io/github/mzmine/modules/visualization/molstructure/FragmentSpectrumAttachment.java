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

package io.github.mzmine.modules.visualization.molstructure;

import io.github.mzmine.gui.chartbasics.gui.javafx.model.FxXYPlot;
import io.github.mzmine.gui.chartbasics.simplechart.PlotCursorPosition;
import io.github.mzmine.modules.tools.msmsscore.SubstructureExplanation;
import io.github.mzmine.modules.tools.msmsscore.SubstructureExplanation.FragmentEvidence;
import io.github.mzmine.modules.tools.msmsscore.SubstructureExplanation.SubStructureSignal;
import io.github.mzmine.modules.visualization.spectra.simplespectra.renderers.SpectraMassListRenderer;
import java.awt.Color;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javafx.beans.value.ChangeListener;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jfree.data.xy.XYDataset;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;
import org.openscience.cdk.interfaces.IAtomContainer;

/**
 * Detachable peak markers and selection listener for SimpleXYChart.getXYPlot() or
 * SpectraPlot.getXYPlot().
 */
public final class FragmentSpectrumAttachment implements AutoCloseable {

  private final FxXYPlot plot;
  private final XYDataset spectrum;
  private final Structure2DComponent view;
  private final IAtomContainer previous;
  private final IAtomContainer parent;
  private final Color structureColor;
  private final Map<Integer, SubStructureSignal> sourceSignals = new HashMap<>();
  private final Map<XYDataset, List<SubStructureSignal>> overlays = new HashMap<>();
  private final ChangeListener<PlotCursorPosition> selection = (_, _, cursor) -> select(cursor);

  /**
   * Attach on the FX thread. Close before changing the source spectrum.
   *
   * @param plot           chart's existing XY plot
   * @param spectrum       single-series source dataset in the same peak order as the explanation
   * @param view           structure canvas, optionally constructed with
   *                       StructureHighlights.createFragmentRenderer()
   * @param result         peak assignments
   * @param structureColor color for assigned structures
   * @param formulaColor   color for formula-only assignments
   */
  public FragmentSpectrumAttachment(final @NotNull FxXYPlot plot, final @NotNull XYDataset spectrum,
      final @NotNull Structure2DComponent view, final @NotNull SubstructureExplanation result,
      final @NotNull Color structureColor, final @NotNull Color formulaColor) {
    this.plot = plot;
    this.spectrum = spectrum;
    this.view = view;
    this.structureColor = structureColor;
    previous = view.getContainer();
    parent = result.fragments() == null || result.fragments().molecule() == null ? previous
        : result.fragments().molecule();
    for (final SubStructureSignal signal : result.signals()) {
      if (spectrum.getSeriesCount() != 1 || signal.peakIndex() >= spectrum.getItemCount(0)
          || Double.compare(spectrum.getXValue(0, signal.peakIndex()), signal.mz()) != 0) {
        throw new IllegalArgumentException("Spectrum peak indices must match the explanation");
      }
      sourceSignals.put(signal.peakIndex(), signal);
    }
    add(result, FragmentEvidence.SUBSTRUCTURE, "Substructure", structureColor);
    add(result, FragmentEvidence.SUB_FORMULA, "Sub-formula", formulaColor);
    plot.cursorPositionProperty().addListener(selection);
    select(plot.cursorPositionProperty().get());
  }

  private void add(final @NotNull SubstructureExplanation result,
      final @NotNull SubstructureExplanation.FragmentEvidence evidence,
      final @NotNull String name, final @NotNull Color color) {
    final List<SubStructureSignal> signals = result.signals().stream()
        .filter(s -> s.evidence() == evidence)
        .toList();
    if (signals.isEmpty()) {
      return;
    }
    final XYSeries series = new XYSeries(name, false, true);
    for (final SubStructureSignal signal : signals) {
      series.add(signal.mz(), spectrum.getYValue(0, signal.peakIndex()));
    }
    final XYSeriesCollection dataset = new XYSeriesCollection(series);
    final SpectraMassListRenderer renderer = new SpectraMassListRenderer(color);
    renderer.setDefaultToolTipGenerator(
        (_, _, item) -> signals.get(item).fragmentFormula() + " (loss " + signals.get(item)
            .lossFormula() + ")");
    overlays.put(dataset, signals);
    plot.addDataset(dataset, renderer);
  }

  private void select(final @Nullable PlotCursorPosition cursor) {
    SubStructureSignal signal = null;
    if (cursor != null) {
      if (cursor.getDataset() == spectrum) {
        signal = sourceSignals.get(cursor.getValueIndex());
      } else {
        final List<SubStructureSignal> signals = overlays.get(cursor.getDataset());
        if (signals != null && cursor.getValueIndex() >= 0
            && cursor.getValueIndex() < signals.size()) {
          signal = signals.get(cursor.getValueIndex());
        }
      }
    }
    view.setMolecule(
        signal != null && signal.match() != null ? StructureHighlights.highlight(parent,
            signal.match(), view.getRenderConfig(), structureColor) : parent);
  }

  /**
   * Remove this attachment's peak markers and restore the previous depiction.
   */
  @Override
  public void close() {
    plot.cursorPositionProperty().removeListener(selection);
    overlays.keySet().forEach(plot::removeDataSet);
    overlays.clear();
    view.setMolecule(previous);
  }
}
