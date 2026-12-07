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

package io.github.mzmine.modules.visualization.spectra.spectralmatchresults;

import io.github.mzmine.datamodel.PolarityType;
import io.github.mzmine.datamodel.identities.iontype.IonLibraries;
import io.github.mzmine.datamodel.identities.iontype.IonSearchRow;
import io.github.mzmine.datamodel.identities.iontype.IonUtils;
import io.github.mzmine.gui.chartbasics.gui.javafx.EChartViewer;
import io.github.mzmine.gui.chartbasics.gui.javafx.model.PlotCursorUtils;
import io.github.mzmine.javafx.util.FxColorUtil;
import io.github.mzmine.main.ConfigService;
import io.github.mzmine.modules.tools.msmsscore.SignalFilter;
import io.github.mzmine.modules.tools.msmsscore.SubstructureExplanation;
import io.github.mzmine.modules.visualization.molstructure.Structure2DComponent;
import io.github.mzmine.modules.visualization.molstructure.StructureHighlights;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.taskcontrol.TaskService;
import io.github.mzmine.util.FormulaUtils;
import io.github.mzmine.util.scans.SpectraMerging;
import io.github.mzmine.util.spectraldb.entry.DBEntryField;
import io.github.mzmine.util.spectraldb.entry.SpectralDBAnnotation;
import io.mzio.fragmenter.NeutralElimination;
import io.mzio.fragmenter.StructureFragmentOptions;
import io.mzio.fragmenter.StructureFragments;
import java.awt.geom.Point2D;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.IntStream;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jfree.chart.event.ChartProgressEvent;
import org.jfree.chart.fx.ChartCanvas;
import org.jfree.chart.plot.XYPlot;
import org.jfree.data.xy.XYDataset;
import org.openscience.cdk.interfaces.IAtomContainer;
import org.openscience.cdk.interfaces.IMolecularFormula;

/**
 * Explains a selected query or library peak against the library candidate.
 */
final class SpectralMatchPeakSelection {

  static final String PROMPT = "Select a query or library peak to inspect its fragment.";
  private static final Logger logger = Logger.getLogger(SpectralMatchPeakSelection.class.getName());
  private static final MZTolerance FRAGMENT_TOLERANCE = new MZTolerance(0.002, 10);
  private static final SignalFilter FILTER = new SignalFilter(FRAGMENT_TOLERANCE, 0, 0, true);
  private static final StructureFragmentOptions FRAGMENT_OPTIONS = new StructureFragmentOptions(3,
      2, true, Set.of(NeutralElimination.HF, NeutralElimination.H2O, NeutralElimination.CO2), 4);
  // range axis margin above the base peak, relative to the axis range
  private static final double LABEL_MARGIN = 0.15;

  private final SpectralDBAnnotation hit;
  private final XYPlot query;
  private final XYPlot library;
  private final @Nullable Structure2DComponent view;
  private final @Nullable IAtomContainer parent;
  private final Label info;
  private final Label matchNote;
  private final Map<XYPlot, CompletableFuture<@Nullable SubstructureExplanation>> results = new IdentityHashMap<>();
  private final Map<XYDataset, Integer> offsets = new IdentityHashMap<>();
  private long selection;
  private @Nullable XYPlot pendingPlot;
  private @Nullable SpectralMatchFragmentLabels labels;

  /**
   * @param hit       library candidate supplying the precursor ion formula
   * @param query     upper mirror subplot
   * @param library   lower mirror subplot
   * @param view      library structure depiction, if available
   * @param info      label for the selected peak and its explanation
   * @param matchNote label for neutral eliminations or hydrogen rearrangement in the match
   */
  SpectralMatchPeakSelection(final @NotNull SpectralDBAnnotation hit, final @NotNull XYPlot query,
      final @NotNull XYPlot library, final @Nullable Structure2DComponent view,
      final @NotNull Label info, final @NotNull Label matchNote) {
    this.hit = hit;
    this.query = query;
    this.library = library;
    this.view = view;
    this.parent = view == null ? null : view.getContainer();
    this.info = info;
    this.matchNote = matchNote;
  }

  /**
   * @param viewer mirror chart whose subplots contain the query and library spectra
   */
  void attach(final @NotNull EChartViewer viewer) {
    // decision: snap by m/z so a weak peak is selectable from the space above its stick.
    query.setRangeCrosshairLockedOnData(false);
    library.setRangeCrosshairLockedOnData(false);
    // leave room above the base peak for its m/z label
    query.getRangeAxis().setUpperMargin(LABEL_MARGIN);
    library.getRangeAxis().setUpperMargin(LABEL_MARGIN);
    final ChartCanvas canvas = viewer.getCanvas();
    canvas.addEventFilter(MouseEvent.MOUSE_CLICKED, click -> selectAt(canvas, click));
    labels = new SpectralMatchFragmentLabels(this, query, library);
    canvas.addOverlay(labels);
    viewer.getChart().addProgressListener(event -> {
      if (event.getType() == ChartProgressEvent.DRAWING_FINISHED && Platform.isFxApplicationThread()
          && pendingPlot != null) {
        final XYPlot plot = pendingPlot;
        pendingPlot = null;
        // Anchor coordinates are in pixels. Release them so zooming cannot move the selection.
        canvas.setAnchor(null);
        explainCrosshair(plot);
      }
    });
  }

  /**
   * @param canvas rendered mirror chart
   * @param click  mouse position in canvas coordinates
   */
  private void selectAt(final @NotNull ChartCanvas canvas, final @NotNull MouseEvent click) {
    if (click.getButton() != MouseButton.PRIMARY || !click.isStillSincePress()
        || click.getClickCount() != 1) {
      return;
    }
    ++selection;
    matchNote.setText("");
    if (view != null) {
      view.setMolecule(parent);
    }
    // a click on a peak label selects the peak it points to
    final var label = labels == null ? null : labels.placementAt(click.getX(), click.getY());
    final var point = label == null ? new Point2D.Double(click.getX(), click.getY())
        : new Point2D.Double(label.target().x(), label.target().apex());
    final int side = canvas.getRenderingInfo().getPlotInfo().getSubplotIndex(point);
    pendingPlot = switch (side) {
      case 0 -> query;
      case 1 -> library;
      default -> null;
    };
    query.setDomainCrosshairVisible(side == 0);
    library.setDomainCrosshairVisible(side == 1);
    if (pendingPlot == null) {
      info.setText(PROMPT);
      return;
    }
    canvas.setAnchor(point);
  }

  /**
   * @param plot clicked subplot after its renderer has snapped the domain crosshair to a peak
   */
  private void explainCrosshair(final @NotNull XYPlot plot) {
    final double mz = plot.getDomainCrosshairValue();
    final var peak = PlotCursorUtils.moveDomainCursorFindInData(null, datasets(plot), mz);
    if (peak.getDataset() == null || !plot.getDomainAxis().getRange().contains(mz)) {
      plot.setDomainCrosshairVisible(false);
      info.setText(PROMPT);
      return;
    }
    final long request = selection;
    final String prefix =
        (plot == library ? "Library" : "Query") + " m/z " + ConfigService.getGuiFormats().mz(mz)
            + " · ";
    if (!isExplainable(plot)) {
      info.setText(
          prefix + "Fragment lookup is only available for the library spectrum of analog matches");
      return;
    }
    final var result = explanation(plot);
    final int index = offsets.get(peak.getDataset()) + peak.getValueIndex();
    info.setText(prefix + "Finding fragment…");
    result.whenCompleteAsync((explanation, error) -> {
      if (request != selection) {
        return;
      }
      if (error != null) {
        logger.log(Level.WARNING, "Cannot explain spectral library match peak", error);
        results.remove(plot);
        info.setText(prefix + "Fragment lookup failed");
      } else if (explanation == null) {
        info.setText(prefix + "Requires a singly charged library ion formula");
      } else {
        final var signal = explanation.signals().stream().filter(s -> s.peakIndex() == index)
            .findFirst().orElse(null);
        if (signal == null) {
          info.setText(prefix + "No fragment assignment");
          return;
        }
        final String evidence = signal.match() == null ? "Subformula" : "Substructure";
        final String ionFormula =
            "[" + signal.fragmentFormula() + "]" + IonUtils.getChargeString(explanation.charge());
        info.setText(prefix + evidence + " " + ionFormula + " · Loss " + signal.lossFormula());
        if (view != null && signal.match() != null) {
          final var color = ConfigService.getDefaultColorPalette().getPositiveColorAWT();
          view.setMolecule(
              StructureHighlights.highlight(explanation.fragments().molecule(), signal.match(),
                  color));
          final String note = matchNote(signal.match(), explanation.charge());
          if (!note.isEmpty()) {
            final var glow = FxColorUtil.awtColorToFX(StructureHighlights.glowColor(color));
            matchNote.setBackground(
                new Background(new BackgroundFill(glow, new CornerRadii(3), Insets.EMPTY)));
            matchNote.setText(note);
          }
        }
      }
    }, Platform::runLater);
  }

  /**
   * @param match  structural assignment before neutral elimination
   * @param charge signed fragment ion charge
   * @return the changes needed to explain the peak, or an empty string for a direct match
   */
  private static @NotNull String matchNote(final StructureFragments.@NotNull Match match,
      final int charge) {
    final var notes = new StringJoiner(", ");
    for (final var loss : NeutralElimination.values()) {
      final int count = match.eliminated().getOrDefault(loss, 0);
      if (count > 0) {
        notes.add((count == 1 ? "" : count + " ") + loss + " loss");
      }
    }
    if (match.isHydrogenRearrangement(charge)) {
      notes.add("H rearrangement");
    }
    return notes.toString();
  }

  /**
   * @return m/z and fragment structure labels of the mirror chart, null before
   * {@link #attach(EChartViewer)}
   */
  @Nullable SpectralMatchFragmentLabels getFragmentLabels() {
    return labels;
  }

  /**
   * @return true if the library structure is available to explain peaks by substructures
   */
  boolean hasStructure() {
    return parent != null;
  }

  /**
   * @param plot query or library subplot
   * @return true if the library formula can explain the peaks of this subplot
   */
  boolean isExplainable(final @NotNull XYPlot plot) {
    // decision: the library formula cannot explain the mass-shifted fragments of an analog query.
    return plot != query || !hit.isAnalogMatch();
  }

  /**
   * Call on the FX thread, the first call snapshots the displayed peaks.
   *
   * @param plot query or library subplot
   * @return the background calculation for this subplot, shared by all callers
   */
  @NotNull CompletableFuture<@Nullable SubstructureExplanation> explanation(
      final @NotNull XYPlot plot) {
    return results.computeIfAbsent(plot, this::explain);
  }

  /**
   * @param plot one side of the mirror chart
   * @return single-series peak datasets in alignment tier order
   */
  private static @NotNull List<XYDataset> datasets(final @NotNull XYPlot plot) {
    return IntStream.range(0, plot.getDatasetCount()).mapToObj(plot::getDataset)
        .filter(Objects::nonNull).toList();
  }

  /**
   * @param plot one side of the mirror plot, with one single-series dataset per alignment category
   * @return the background calculation for this spectrum, yielding null for unsupported ion
   * metadata
   */
  private @NotNull CompletableFuture<@Nullable SubstructureExplanation> explain(
      final @NotNull XYPlot plot) {
    // Snapshot the displayed tiers on the FX thread. Item indices restart at zero in each tier.
    final var datasets = datasets(plot);
    final int size = datasets.stream().mapToInt(d -> d.getItemCount(0)).sum();
    final double[] mzs = new double[size];
    final double[] intensities = new double[size];
    int index = 0;
    for (final XYDataset dataset : datasets) {
      offsets.put(dataset, index);
      for (int item = 0; item < dataset.getItemCount(0); item++) {
        mzs[index] = dataset.getXValue(0, item);
        intensities[index++] = dataset.getYValue(0, item);
      }
    }
    return CompletableFuture.supplyAsync(() -> {
      final var ion = libraryIonFormula(hit);
      if (ion == null || Math.abs(FormulaUtils.getCharge(ion)) != 1) {
        return null;
      }
      return SubstructureExplanation.compute(mzs, intensities, FormulaUtils.calculateMzRatio(ion),
          ion, Set.of(), FRAGMENT_TOLERANCE, FILTER,
          targets -> StructureFragments.forTargets(parent, FRAGMENT_OPTIONS, targets, true));
      // decision: high priority pool so a click does not queue behind running batch tasks.
    }, TaskService.getController().getHighPriorityExecutor());
  }

  /**
   * @param hit spectral match supplying the library formula, precursor m/z and polarity
   * @return the library ion formula, or null if its ionization cannot be established
   */
  static @Nullable IMolecularFormula libraryIonFormula(final @NotNull SpectralDBAnnotation hit) {
    final var entry = hit.getEntry();
    final var formula = FormulaUtils.parse(hit.getFormula());
    if (FormulaUtils.getCharge(formula) != 0 || !entry.getAsString(DBEntryField.ION_TYPE).orElse("")
        .isBlank()) {
      return FormulaUtils.getIonizedFormula(hit);
    }
    final Double observed = hit.getPrecursorMZ();
    final var polarity = entry.getPolarity();
    if (formula == null || observed == null || !Double.isFinite(observed) || observed <= 0
        || polarity == PolarityType.NEUTRAL) {
      return null;
    }
    final var row = new IonSearchRow(observed, entry.getAsInteger(DBEntryField.CHARGE).orElse(null),
        null, polarity);
    if (polarity.isDefined() && row.polarity() != polarity) {
      return null;
    }
    final double neutralMass = FormulaUtils.getMonoisotopicMass(formula);
    return IonLibraries.MZMINE_DEFAULT_DUAL_POLARITY_MAIN_SEARCHABLE.searchRows(row, neutralMass,
            SpectraMerging.defaultMs1MergeTol).stream()
        .filter(type -> Math.abs(type.totalCharge()) == 1)
        .sorted(Comparator.comparingDouble(type -> Math.abs(type.getMZ(neutralMass) - observed)))
        .flatMap(type -> type.addToFormula(formula, true).stream()).findFirst().orElse(null);
  }
}
