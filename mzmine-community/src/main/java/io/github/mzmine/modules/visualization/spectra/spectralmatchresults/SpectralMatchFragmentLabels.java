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

import io.github.mzmine.main.ConfigService;
import io.github.mzmine.modules.tools.msmsscore.SubstructureExplanation;
import io.github.mzmine.modules.tools.msmsscore.SubstructureExplanation.SubStructureSignal;
import io.github.mzmine.modules.visualization.molstructure.Structure2DRenderConfig;
import io.github.mzmine.modules.visualization.molstructure.Structure2DRenderConfig.Sizing;
import io.github.mzmine.modules.visualization.molstructure.Structure2DRenderer;
import io.github.mzmine.modules.visualization.molstructure.StructureRenderService;
import io.github.mzmine.modules.visualization.spectra.spectralmatchresults.MirrorLabelLayout.Half;
import io.github.mzmine.modules.visualization.spectra.spectralmatchresults.MirrorLabelLayout.Placement;
import io.github.mzmine.modules.visualization.spectra.spectralmatchresults.MirrorLabelLayout.Request;
import io.github.mzmine.modules.visualization.spectra.spectralmatchresults.MirrorLabelLayout.Stick;
import io.github.mzmine.modules.visualization.spectra.spectralmatchresults.MirrorLabelLayout.Target;
import io.github.mzmine.taskcontrol.TaskService;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.application.Platform;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.ChartRenderingInfo;
import org.jfree.chart.fx.ChartCanvas;
import org.jfree.chart.fx.overlay.OverlayFX;
import org.jfree.chart.panel.AbstractOverlay;
import org.jfree.chart.plot.PlotRenderingInfo;
import org.jfree.chart.plot.XYPlot;
import org.jfree.data.xy.XYDataset;
import org.openscience.cdk.interfaces.IAtom;
import org.openscience.cdk.interfaces.IAtomContainer;
import org.openscience.cdk.interfaces.IElement;
import org.openscience.cdk.renderer.generators.BasicSceneGenerator;
import org.openscience.cdk.renderer.visitor.AWTDrawVisitor;
import org.openscience.cdk.tools.manipulator.AtomContainerManipulator;

/**
 * Labels the peaks of the mirror plot. A peak explained by a fragmenter substructure shows the
 * structure with its m/z, pointing to one of the peaks of this substructure in the query or library
 * half. Every other peak shows its m/z directly above the peak, or below it in the library half.
 * More intense peaks are labeled first, whatever the label type, and peaks below 1% of the range
 * axis upper bound get no label. The layout is recomputed on every redraw, so zooming in shows
 * labels that did not fit before.
 */
final class SpectralMatchFragmentLabels extends AbstractOverlay implements OverlayFX {

  private static final Logger logger = Logger.getLogger(
      SpectralMatchFragmentLabels.class.getName());
  // depiction size relative to the default structure rendering and limits in px
  private static final double ZOOM = 0.7;
  private static final double MARGIN = 6;
  private static final double MAX_WIDTH = 150;
  private static final double MAX_HEIGHT = 100;
  private static final double MIN_SIZE = 26;
  // space between the border of a structure label and its m/z in px
  private static final double TEXT_PAD = 3;
  // decision: peaks below this fraction of the range axis upper bound get no label, so zooming
  // out on the intensity axis hides the labels of small peaks
  private static final double MIN_LABEL_INTENSITY = 0.01;
  private static final Font FALLBACK_FONT = new Font(Font.SANS_SERIF, Font.PLAIN, 10);
  private static final Color BACKGROUND = new Color(255, 255, 255, 230);
  private static final Color BORDER = new Color(190, 190, 190);
  private static final Color CONNECTOR = new Color(110, 110, 110);
  // m/z inside the white structure label, independent of the chart theme
  private static final Color STRUCTURE_TEXT = Color.BLACK;

  private final @NotNull SpectralMatchPeakSelection selection;
  // index is the subplot and layout half: query, library
  private final @NotNull List<XYPlot> plots;
  private final @NotNull Structure2DRenderer renderer;
  private final @NotNull MirrorLabelLayout layout = new MirrorLabelLayout();
  private final @NotNull Map<List<Integer>, Depiction> depictions = new ConcurrentHashMap<>();
  // FX thread only: sorted substructure atoms of the explained peaks by m/z, one map per half
  private final @NotNull List<Map<Double, List<Integer>>> fragments = List.of(new HashMap<>(),
      new HashMap<>());
  private @NotNull List<Placement<SpectralMatchLabelKey>> placements = List.of();
  private boolean started;

  /**
   * @param selection provides the fragment explanations of both subplots
   * @param query     upper mirror subplot
   * @param library   lower mirror subplot
   */
  SpectralMatchFragmentLabels(final @NotNull SpectralMatchPeakSelection selection,
      final @NotNull XYPlot query, final @NotNull XYPlot library) {
    this.selection = selection;
    this.plots = List.of(query, library);
    renderer = StructureRenderService.createRenderer(StructureRenderService.FONT);
    renderer.getRenderer2DModel().set(BasicSceneGenerator.Margin.class, MARGIN);
  }

  /**
   * @param x canvas x
   * @param y canvas y
   * @return the label drawn at this point in the last redraw
   */
  @Nullable Placement<SpectralMatchLabelKey> placementAt(final double x, final double y) {
    for (final Placement<SpectralMatchLabelKey> placement : placements) {
      if (placement.contains(x, y)) {
        return placement;
      }
    }
    return null;
  }

  /**
   * @return labels drawn in the last redraw, in priority order
   */
  @NotNull List<Placement<SpectralMatchLabelKey>> placements() {
    return placements;
  }

  @Override
  public void paintOverlay(final @NotNull Graphics2D g2, final @NotNull ChartCanvas canvas) {
    placements = List.of();
    final ChartRenderingInfo info = canvas.getRenderingInfo();
    if (info == null || info.getPlotInfo().getSubplotCount() < plots.size()) {
      return;
    }
    final PlotRenderingInfo plotInfo = info.getPlotInfo();
    final List<Half> halves = new ArrayList<>();
    final List<Peak> peaks = new ArrayList<>();
    for (int i = 0; i < plots.size(); i++) {
      final Rectangle2D area = plotInfo.getSubplotInfo(i).getDataArea();
      if (area == null || area.isEmpty()) {
        return;
      }
      halves.add(half(i, area, peaks));
    }
    // decision: start the calculation on the first visible redraw, not for hidden panels
    if (!started) {
      started = true;
      start();
    }
    if (peaks.isEmpty()) {
      return;
    }
    final Font font = font();
    final FontMetrics metrics = g2.getFontMetrics(font);
    placements = layout.place(halves, requests(peaks, metrics));
    final Map<Target, Peak> byTarget = new HashMap<>();
    for (final Peak peak : peaks) {
      byTarget.put(peak.target(), peak);
    }
    draw(g2, font, metrics, byTarget);
  }

  /**
   * Swing charts are not supported.
   */
  @Override
  public void paintOverlay(final @NotNull Graphics2D g2, final @NotNull ChartPanel chartPanel) {
  }

  /**
   * Calculates the explanations of both subplots and their depictions in the background. Call on
   * the FX thread.
   */
  private void start() {
    if (!selection.hasStructure()) {
      return;
    }
    for (int i = 0; i < plots.size(); i++) {
      final XYPlot plot = plots.get(i);
      if (!selection.isExplainable(plot)) {
        continue;
      }
      final int half = i;
      selection.explanation(plot)
          .thenApplyAsync(this::depict, TaskService.getController().getHighPriorityExecutor())
          .whenCompleteAsync((found, error) -> {
            if (error != null) {
              logger.log(Level.WARNING, "Cannot depict fragment structures", error);
            } else if (!found.isEmpty()) {
              fragments.get(half).putAll(found);
              fireOverlayChanged();
            }
          }, Platform::runLater);
    }
  }

  /**
   * @param explanation peak assignments, null for unsupported ion metadata
   * @return sorted substructure atoms by peak m/z, only for peaks with a drawable substructure
   */
  private @NotNull Map<Double, List<Integer>> depict(
      final @Nullable SubstructureExplanation explanation) {
    if (explanation == null || explanation.fragments() == null
        || explanation.fragments().molecule() == null) {
      return Map.of();
    }
    final IAtomContainer molecule = explanation.fragments().molecule();
    final Map<Double, List<Integer>> found = new HashMap<>();
    for (final SubStructureSignal signal : explanation.signals()) {
      if (signal.match() == null) {
        continue;
      }
      // assumption: atom indices of both subplots' fragment indices refer to the same parent
      final List<Integer> atoms = signal.match().atoms().stream().sorted().toList();
      if (depictions.computeIfAbsent(atoms, k -> depiction(molecule, k)) != null) {
        // assumption: signal m/z values are the plotted dataset values, so they match exactly
        found.put(signal.mz(), atoms);
      }
    }
    return found;
  }

  /**
   * @param molecule indexed parent structure
   * @param atoms    substructure atom indices
   * @return the substructure with 2D coordinates and its size, or null if it cannot be drawn
   */
  private @Nullable Depiction depiction(final @NotNull IAtomContainer molecule,
      final @NotNull List<Integer> atoms) {
    try {
      // decision: keep the parent coordinates so the fragment has the orientation of the parent
      final IAtomContainer fragment = AtomContainerManipulator.extractSubstructure(molecule,
          atoms.stream().mapToInt(Integer::intValue).toArray());
      if (!Structure2DRenderer.has2DCoordinates(fragment)) {
        renderer.prepareStructure2D(fragment);
      }
      hideCarbonSymbols(fragment);
      Structure2DRenderConfig config = new Structure2DRenderConfig(Sizing.FIXED_SIZES_ALWAYS, ZOOM,
          Structure2DRenderConfig.DEFAULT_BOND_LENGTH);
      Rectangle size = measure(fragment, config);
      final double scale = Math.min(MAX_WIDTH / size.getWidth(), MAX_HEIGHT / size.getHeight());
      if (scale < 1) {
        config = new Structure2DRenderConfig(Sizing.FIXED_SIZES_ALWAYS, ZOOM * scale,
            Structure2DRenderConfig.DEFAULT_BOND_LENGTH);
        size = measure(fragment, config);
      }
      return new Depiction(fragment, config, size.getWidth(), size.getHeight());
    } catch (CloneNotSupportedException | RuntimeException e) {
      logger.log(Level.FINE, "Cannot depict fragment substructure", e);
      return null;
    }
  }

  /**
   * Carbons at cleavage sites keep the hydrogen count of the parent but miss the cleaved bonds. CDK
   * draws carbons with an abnormal valence with their symbol and hydrogens, like C, CH or H2C.
   * Unsetting the hydrogen count of neutral carbons draws them as plain bond line vertices, like
   * the carbons of the parent structure. Heteroatoms keep their hydrogens.
   *
   * @param fragment extracted substructure, changed in place
   */
  static void hideCarbonSymbols(final @NotNull IAtomContainer fragment) {
    for (final IAtom atom : fragment.atoms()) {
      // decision: charged, isotope labeled and unbonded carbons stay drawn with their hydrogens
      final boolean charged = atom.getFormalCharge() != null && atom.getFormalCharge() != 0;
      if (atom.getAtomicNumber() == IElement.C && !charged && atom.getMassNumber() == null
          && fragment.getConnectedBondsCount(atom) > 0) {
        atom.setImplicitHydrogenCount(null);
      }
    }
  }

  /**
   * @param fragment structure with 2D coordinates
   * @param config   fixed size rendering
   * @return the drawn size including the margin
   */
  private @NotNull Rectangle measure(final @NotNull IAtomContainer fragment,
      final @NotNull Structure2DRenderConfig config) {
    final Graphics2D g2 = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
    try {
      return renderer.drawStructureNoBounds(g2, fragment, config);
    } finally {
      g2.dispose();
    }
  }

  /**
   * @param index subplot and layout half
   * @param area  its data area in canvas coordinates
   * @param peaks receives the peaks of this half that may carry a label: apex inside the data area
   *              and intensity of at least {@link #MIN_LABEL_INTENSITY} of the range axis upper
   *              bound
   * @return the visible peaks of this subplot for the layout
   */
  private @NotNull Half half(final int index, final @NotNull Rectangle2D area,
      final @NotNull List<Peak> peaks) {
    final XYPlot plot = plots.get(index);
    final var xAxis = plot.getDomainAxis();
    final var yAxis = plot.getRangeAxis();
    final double base = yAxis.valueToJava2D(0, area, plot.getRangeAxisEdge());
    final double minIntensity = Math.max(0, MIN_LABEL_INTENSITY * yAxis.getUpperBound());
    final List<Stick> sticks = new ArrayList<>();
    for (int d = 0; d < plot.getDatasetCount(); d++) {
      final XYDataset dataset = plot.getDataset(d);
      if (dataset == null) {
        continue;
      }
      for (int series = 0; series < dataset.getSeriesCount(); series++) {
        for (int item = 0; item < dataset.getItemCount(series); item++) {
          final double mz = dataset.getXValue(series, item);
          if (!xAxis.getRange().contains(mz)) {
            continue;
          }
          final double intensity = dataset.getYValue(series, item);
          final double x = xAxis.valueToJava2D(mz, area, plot.getDomainAxisEdge());
          final double apex = yAxis.valueToJava2D(intensity, area, plot.getRangeAxisEdge());
          final double clamped = Math.clamp(apex, area.getMinY(), area.getMaxY());
          sticks.add(new Stick(x, clamped, base));
          // no label for peaks cut off by the range zoom or too small at this range zoom
          if (intensity > 0 && intensity >= minIntensity && apex == clamped) {
            peaks.add(new Peak(index, mz, intensity, ConfigService.getGuiFormats().mz(mz),
                new Target(index, x, apex)));
          }
        }
      }
    }
    final double up = yAxis.isInverted() ? 1 : -1;
    return new Half(area, up, sticks);
  }

  /**
   * @param peaks   visible peaks of both halves
   * @param metrics font metrics of the m/z text
   * @return one request per substructure and one m/z request per peak, ordered by the intensity of
   * their most intense peak
   */
  private @NotNull List<Request<SpectralMatchLabelKey>> requests(final @NotNull List<Peak> peaks,
      final @NotNull FontMetrics metrics) {
    // decision: both halves are normalized to their base peak, so intensities compare across halves
    final List<Peak> sorted = peaks.stream().sorted(
        Comparator.comparingDouble((Peak p) -> -p.intensity()).thenComparingInt(Peak::half)
            .thenComparingDouble(Peak::mz)).toList();
    final Map<List<Integer>, List<Target>> structureTargets = new HashMap<>();
    // widest m/z text of the peaks of each substructure, the label may end up on any of them
    final Map<List<Integer>, Integer> structureTextWidths = new HashMap<>();
    for (final Peak peak : sorted) {
      final List<Integer> atoms = fragments.get(peak.half()).get(peak.mz());
      if (atoms != null) {
        structureTargets.computeIfAbsent(atoms, _ -> new ArrayList<>()).add(peak.target());
        structureTextWidths.merge(atoms, metrics.stringWidth(peak.text()), Math::max);
      }
    }
    final double textHeight = metrics.getAscent() + metrics.getDescent();
    final List<Request<SpectralMatchLabelKey>> requests = new ArrayList<>();
    for (final Peak peak : sorted) {
      final List<Integer> atoms = fragments.get(peak.half()).get(peak.mz());
      // a substructure is requested once, at the priority of its most intense peak
      final List<Target> targets = atoms == null ? null : structureTargets.remove(atoms);
      if (targets != null) {
        final Depiction depiction = depictions.get(atoms);
        final double width = Math.max(depiction.width(),
            structureTextWidths.get(atoms) + 2 * TEXT_PAD);
        final double height = TEXT_PAD + textHeight + depiction.height();
        requests.add(
            new Request<>(new SpectralMatchLabelKey.Structure(atoms), width, height, targets));
      }
      // decision: every peak without a structure label gets its m/z, also if its substructure is
      // drawn at another peak or does not fit. The layout skips peaks that carry a structure.
      requests.add(new Request<>(new SpectralMatchLabelKey.Mz(peak.half(), peak.mz()),
          metrics.stringWidth(peak.text()), textHeight, List.of(peak.target()), true));
    }
    return requests;
  }

  /**
   * @param g2      chart canvas graphics after the chart was drawn
   * @param font    m/z text font
   * @param metrics font metrics of the m/z text
   * @param peaks   visible peaks by their layout target
   */
  private void draw(final @NotNull Graphics2D g2, final @NotNull Font font,
      final @NotNull FontMetrics metrics, final @NotNull Map<Target, Peak> peaks) {
    final AffineTransform transform = g2.getTransform();
    final Shape clip = g2.getClip();
    final Paint paint = g2.getPaint();
    final Stroke stroke = g2.getStroke();
    final Font previousFont = g2.getFont();
    final Paint textPaint = textPaint();
    try {
      g2.setStroke(new BasicStroke(1f));
      for (final Placement<SpectralMatchLabelKey> placement : placements) {
        final Peak peak = peaks.get(placement.target());
        final Rectangle2D box = placement.box();
        switch (placement.key()) {
          case SpectralMatchLabelKey.Mz _ ->
              drawText(g2, font, metrics, textPaint, peak.text(), box.getCenterX(), box.getMinY());
          case SpectralMatchLabelKey.Structure(final List<Integer> atoms) ->
              drawStructure(g2, font, metrics, placement, depictions.get(atoms), peak.text());
        }
        g2.setTransform(transform);
      }
    } finally {
      g2.setTransform(transform);
      g2.setClip(clip);
      g2.setPaint(paint);
      g2.setStroke(stroke);
      g2.setFont(previousFont);
    }
  }

  /**
   * @param g2        chart canvas graphics
   * @param font      m/z text font
   * @param metrics   font metrics of the m/z text
   * @param placement structure label with its connector
   * @param depiction substructure drawing
   * @param text      formatted m/z of the peak the label points to
   */
  private void drawStructure(final @NotNull Graphics2D g2, final @NotNull Font font,
      final @NotNull FontMetrics metrics, final @NotNull Placement<SpectralMatchLabelKey> placement,
      final @NotNull Depiction depiction, final @NotNull String text) {
    final Rectangle2D box = placement.box();
    if (placement.connector() != null) {
      g2.setPaint(CONNECTOR);
      g2.draw(placement.connector());
    }
    final var background = new RoundRectangle2D.Double(box.getX(), box.getY(), box.getWidth(),
        box.getHeight(), 6, 6);
    g2.setPaint(BACKGROUND);
    g2.fill(background);
    g2.setPaint(BORDER);
    g2.draw(background);
    drawText(g2, font, metrics, STRUCTURE_TEXT, text, box.getCenterX(), box.getMinY() + TEXT_PAD);
    // the structure fills the label below the m/z
    final double top = box.getMinY() + TEXT_PAD + metrics.getAscent() + metrics.getDescent();
    g2.translate(box.getX() + (box.getWidth() - depiction.diagramWidth()) / 2,
        top + (box.getMaxY() - top - depiction.diagramHeight()) / 2);
    final AWTDrawVisitor visitor = new AWTDrawVisitor(g2);
    visitor.setRounding(false);
    renderer.drawStructure(visitor, (int) depiction.diagramWidth(), (int) depiction.diagramHeight(),
        depiction.molecule(), depiction.config());
  }

  /**
   * @param g2      chart canvas graphics
   * @param font    text font
   * @param metrics font metrics of the text
   * @param paint   text color
   * @param text    single line
   * @param centerX horizontal center of the text
   * @param top     upper edge of the text
   */
  private static void drawText(final @NotNull Graphics2D g2, final @NotNull Font font,
      final @NotNull FontMetrics metrics, final @NotNull Paint paint, final @NotNull String text,
      final double centerX, final double top) {
    g2.setFont(font);
    g2.setPaint(paint);
    g2.drawString(text, (float) (centerX - metrics.stringWidth(text) / 2d),
        (float) (top + metrics.getAscent()));
  }

  /**
   * @return item label font of the chart theme
   */
  private static @NotNull Font font() {
    final Font font = ConfigService.getConfiguration().getDefaultChartTheme().getItemLabelFont();
    return font == null ? FALLBACK_FONT : font;
  }

  /**
   * @return item label color of the chart theme
   */
  private static @NotNull Paint textPaint() {
    final Paint paint = ConfigService.getConfiguration().getDefaultChartTheme().getItemLabelPaint();
    return paint == null ? Color.BLACK : paint;
  }

  /**
   * @param half      layout half of the subplot
   * @param mz        peak m/z
   * @param intensity peak intensity as plotted
   * @param text      formatted m/z
   * @param target    peak in screen coordinates
   */
  private record Peak(int half, double mz, double intensity, @NotNull String text,
                      @NotNull Target target) {

  }

  /**
   * @param molecule      substructure with 2D coordinates
   * @param config        fixed size rendering
   * @param diagramWidth  drawn width in px
   * @param diagramHeight drawn height in px
   */
  private record Depiction(@NotNull IAtomContainer molecule,
                           @NotNull Structure2DRenderConfig config, double diagramWidth,
                           double diagramHeight) {

    /**
     * @return structure width in px
     */
    double width() {
      return Math.max(MIN_SIZE, diagramWidth);
    }

    /**
     * @return structure height in px
     */
    double height() {
      return Math.max(MIN_SIZE, diagramHeight);
    }
  }
}
