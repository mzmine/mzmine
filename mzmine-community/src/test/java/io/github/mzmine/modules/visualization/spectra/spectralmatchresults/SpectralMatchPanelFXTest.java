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

import io.github.mzmine.datamodel.DataPoint;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.datamodel.features.types.DataType;
import io.github.mzmine.datamodel.features.types.annotations.AnalogSpectralLibraryMatchesType;
import io.github.mzmine.datamodel.features.types.annotations.SpectralLibraryMatchesType;
import io.github.mzmine.datamodel.impl.SimpleDataPoint;
import io.github.mzmine.javafx.concurrent.threading.FxThread;
import io.github.mzmine.javafx.util.FxColorUtil;
import io.github.mzmine.modules.visualization.molstructure.Structure2DComponent;
import io.github.mzmine.util.FormulaUtils;
import io.github.mzmine.util.scans.similarity.SpectralSimilarity;
import io.github.mzmine.util.spectraldb.entry.DBEntryField;
import io.github.mzmine.util.spectraldb.entry.SpectralDBAnnotation;
import io.github.mzmine.util.spectraldb.entry.SpectralDBEntry;
import io.github.mzmine.util.spectraldb.entry.SpectralLibraryEntry;
import io.github.mzmine.util.spectraldb.entry.SpectralLibraryEntryFactory;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.VBox;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jfree.chart.plot.CombinedDomainXYPlot;
import org.jfree.chart.plot.XYPlot;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mockito;
import org.openscience.cdk.renderer.generators.standard.StandardGenerator;

@DisabledOnOs(value = OS.LINUX, disabledReason = "JavaFX requires a display on Linux CI")
class SpectralMatchPanelFXTest {

  /**
   * @param mz              observed precursor m/z for neutral pantothenic acid
   * @param polarity        library polarity
   * @param charge          signed charge, if recorded
   * @param expectedFormula expected ion composition, or null if no adduct fits
   * @param expectedCharge  expected ion charge, or zero when no ion is assigned
   */
  @ParameterizedTest
  @CsvSource({"242.09989, +,       , C9H17NNaO5,  1", "242.10479, +,       , C9H17NNaO5,  1",
      "237.14450, unknown, , C9H21N2O5,   1", "254.08007, -,     -1, C9H17ClNO5, -1",
      "219.11055, unknown, , C9H17NO5,    1", "219.11075, unknown, , C9H17NO5,   -1",
      "242.09989, -,       , , 0", "242.09989, +,     -1, , 0", "242.09989, +,      2, , 0",
      "242.10499, +,       , , 0"})
  void infersLibraryIonFromNeutralMass(final double mz, final @NotNull String polarity,
      final @Nullable Integer charge, final @Nullable String expectedFormula,
      final int expectedCharge) {
    final var entry = new SpectralDBEntry(null, new double[0], new double[0],
        Map.of(DBEntryField.FORMULA, "C9H17NO5", DBEntryField.PRECURSOR_MZ, mz,
            DBEntryField.POLARITY, polarity));
    entry.putIfNotNull(DBEntryField.CHARGE, charge);
    final var hit = new SpectralDBAnnotation(entry, Mockito.mock(SpectralSimilarity.class), null,
        null, null, null, null);
    final var ion = SpectralMatchPeakSelection.libraryIonFormula(hit);
    if (expectedFormula == null) {
      Assertions.assertNull(ion);
    } else {
      Assertions.assertEquals(expectedFormula, FormulaUtils.getFormulaString(ion, false));
      Assertions.assertEquals(expectedCharge, FormulaUtils.getCharge(ion));
    }
  }

  @Test
  void bothMirrorSubplotsExplainTheirOwnDisplayedPeaks() throws Exception {
    FxThread.initJavaFx();
    final var panel = onFx(() -> {
      final var common = new SimpleDataPoint(168.9894, 100);
      final DataPoint[] query = {new SimpleDataPoint(91.722, 10), common};
      final DataPoint[] library = {new SimpleDataPoint(134.9875, 5), common};
      final var entry = SpectralLibraryEntryFactory.create(null, new HashMap<>(
          Map.of(DBEntryField.NAME, "PFOA", DBEntryField.ION_TYPE, "[M-H]-",
              DBEntryField.PRECURSOR_MZ, 412.9664, DBEntryField.SMILES,
              "OC(=O)C(F)(F)C(F)(F)C(F)(F)C(F)(F)C(F)(F)C(F)(F)C(F)(F)F")), library);
      return createPanel(entry, query, common);
    });
    final var label = onFx(() -> (Label) panel.lookup("#peak-info"));
    final var view = onFx(() -> (Structure2DComponent) panel.lookup("Structure2DComponent"));
    final var parent = onFx(view::getContainer);
    final String queryText = select(panel, label, 0, 150, 168.9894);
    Assertions.assertTrue(queryText.startsWith("Query"), queryText);
    Assertions.assertTrue(queryText.contains("Substructure [C3F7]-"), queryText);
    Assertions.assertTrue(onFx(() -> {
      for (final var atom : view.getContainer().atoms()) {
        if (atom.getProperty(StandardGenerator.HIGHLIGHT_COLOR) != null) {
          return true;
        }
      }
      return false;
    }));
    final String libraryText = select(panel, label, 1, 150, 134.9875);
    Assertions.assertTrue(libraryText.startsWith("Library"), libraryText);
    Assertions.assertTrue(libraryText.contains("Subformula [C2F5O]-"), libraryText);
    Assertions.assertSame(parent, onFx(view::getContainer));
    Assertions.assertTrue(select(panel, label, 1, 161, 168.9894).contains("Substructure [C3F7]-"));
    Assertions.assertTrue(select(panel, label, 0, 105, 91.722).contains("No fragment assignment"));
    Assertions.assertSame(parent, onFx(view::getContainer));
    onFx(() -> {
      final var chart = panel.getMirrorChart();
      chart.getChart().getXYPlot().getDomainAxis().setRange(100, 180);
      chart.getCanvas().draw();
      return true;
    });
    Assertions.assertTrue(select(panel, label, 0, 105, 168.9894).contains("Substructure [C3F7]-"));
  }

  @Test
  void pantothenicAcidWithoutAdductPaintsTheSelectedFragmentOnBothSides() throws Exception {
    FxThread.initJavaFx();
    final var panel = onFx(() -> {
      // MassBank MSBNK-SMB_Measured-HSA010R0220001, base peak and precursor.
      final var fragment = new SimpleDataPoint(90.054993, 999);
      final DataPoint[] peaks = {fragment, new SimpleDataPoint(220.117826, 735)};
      final var entry = SpectralLibraryEntryFactory.create(null, new HashMap<>(
          Map.of(DBEntryField.NAME, "Pantothenic acid", DBEntryField.FORMULA, "C9H17NO5",
              DBEntryField.SMILES, "CC(C)(CO)C(C(=O)NCCC(=O)O)O", DBEntryField.POLARITY, "+",
              DBEntryField.PRECURSOR_MZ, 220.117975)), peaks);
      return createPanel(entry, peaks, fragment);
    });
    final var label = onFx(() -> (Label) panel.lookup("#peak-info"));
    final var view = onFx(() -> (Structure2DComponent) panel.lookup("Structure2DComponent"));
    final Image before = onFx(() -> view.snapshot(null, null));
    for (final int side : List.of(0, 1)) {
      final String assignment = select(panel, label, side, 91, 90.054993);
      Assertions.assertTrue(assignment.contains("Substructure [C3H8NO2]+ · Loss C6H10O3"),
          assignment);
      onFx(() -> {
        final var after = view.snapshot(null, null);
        for (final var atom : view.getContainer().atoms()) {
          final java.awt.Color glow = atom.getProperty(StandardGenerator.HIGHLIGHT_COLOR);
          if (glow != null) {
            Assertions.assertTrue(pixels(after, glow.getRGB()) > pixels(before, glow.getRGB()) + 10,
                "The fragment glow must be visible on the rendered canvas");
            return true;
          }
        }
        throw new AssertionError("Missing atom highlight");
      });
    }
  }

  @Test
  void analogMatchesOnlyExplainTheLibrarySpectrum() throws Exception {
    FxThread.initJavaFx();
    final var panel = onFx(() -> {
      final var fragment = new SimpleDataPoint(90.054993, 999);
      final DataPoint[] peaks = {fragment, new SimpleDataPoint(220.117826, 735)};
      final var entry = SpectralLibraryEntryFactory.create(null, new HashMap<>(
          Map.of(DBEntryField.NAME, "Pantothenic acid", DBEntryField.FORMULA, "C9H17NO5",
              DBEntryField.SMILES, "CC(C)(CO)C(C(=O)NCCC(=O)O)O", DBEntryField.POLARITY, "+",
              DBEntryField.PRECURSOR_MZ, 220.117975)), peaks);
      return createPanel(entry, peaks, fragment, AnalogSpectralLibraryMatchesType.class);
    });
    final var label = onFx(() -> (Label) panel.lookup("#peak-info"));
    final var view = onFx(() -> (Structure2DComponent) panel.lookup("Structure2DComponent"));
    final var parent = onFx(view::getContainer);
    final String queryText = select(panel, label, 0, 91, 90.054993);
    Assertions.assertTrue(queryText.contains("only available for the library spectrum"), queryText);
    Assertions.assertSame(parent, onFx(view::getContainer));
    final String libraryText = select(panel, label, 1, 91, 90.054993);
    Assertions.assertTrue(libraryText.contains("Substructure [C3H8NO2]+"), libraryText);
  }

  @Test
  void neutralLossNoteBelowStructureFollowsThePeakSelection() throws Exception {
    FxThread.initJavaFx();
    final var panel = onFx(() -> {
      final var fragment = new SimpleDataPoint(29.03858, 100);
      final DataPoint[] peaks = {fragment, new SimpleDataPoint(49.044805, 20)};
      final var entry = SpectralLibraryEntryFactory.create(null, new HashMap<>(
          Map.of(DBEntryField.NAME, "Fluoroethane", DBEntryField.FORMULA, "C2H5F",
              DBEntryField.SMILES, "CCF", DBEntryField.ION_TYPE, "[M+H]+",
              DBEntryField.PRECURSOR_MZ, 49.044805)), peaks);
      return createPanel(entry, peaks, fragment);
    });
    final var info = onFx(() -> (Label) panel.lookup("#peak-info"));
    final var note = onFx(() -> (Label) panel.lookup("#fragment-match-note"));
    final var view = onFx(() -> (Structure2DComponent) panel.lookup("Structure2DComponent"));
    onFx(() -> {
      final var children = ((VBox) info.getParent()).getChildren();
      Assertions.assertEquals(children.indexOf(view.getParent()) + 1, children.indexOf(info));
      Assertions.assertEquals(children.indexOf(info) + 1, children.indexOf(note));
      Assertions.assertFalse(note.isManaged());
      return true;
    });
    final String assignment = select(panel, info, 0, 30, 29.03858);
    Assertions.assertTrue(assignment.contains("Substructure [C2H5]+"), assignment);
    onFx(() -> {
      Assertions.assertEquals("HF loss", note.getText());
      Assertions.assertTrue(note.isVisible());
      final java.awt.Color glow = view.getContainer().getAtom(0)
          .getProperty(StandardGenerator.HIGHLIGHT_COLOR);
      Assertions.assertNotNull(glow);
      Assertions.assertEquals(FxColorUtil.awtColorToFX(glow),
          note.getBackground().getFills().getFirst().getFill());
      return true;
    });
    select(panel, info, 1, 49, 49.044805);
    Assertions.assertFalse(onFx(note::isVisible));
    Assertions.assertFalse(onFx(note::isManaged));
  }

  @Test
  void fragmentStructuresPointToPeaksOnceWithoutOverlap() throws Exception {
    FxThread.initJavaFx();
    // pantothenic acid [M+H]+ with fragment ions from both sides of the amide bond
    final double[] mzs = {57.03349, 71.04914, 72.04438, 85.06479, 90.05495, 103.07536, 113.05971,
        131.07027, 184.09681, 202.10738, 220.11795};
    final double[] libraryIntensities = {15, 20, 35, 25, 100, 10, 12, 30, 8, 40, 60};
    final double[] queryIntensities = {10, 30, 25, 15, 80, 12, 20, 45, 5, 100, 70};
    final var panel = onFx(() -> {
      final DataPoint[] library = new DataPoint[mzs.length];
      final DataPoint[] query = new DataPoint[mzs.length];
      for (int i = 0; i < mzs.length; i++) {
        library[i] = new SimpleDataPoint(mzs[i], libraryIntensities[i]);
        query[i] = new SimpleDataPoint(mzs[i], queryIntensities[i]);
      }
      final var entry = SpectralLibraryEntryFactory.create(null, new HashMap<>(
          Map.of(DBEntryField.NAME, "Pantothenic acid", DBEntryField.FORMULA, "C9H17NO5",
              DBEntryField.SMILES, "CC(C)(CO)C(C(=O)NCCC(=O)O)O", DBEntryField.POLARITY, "+",
              DBEntryField.PRECURSOR_MZ, 220.117975)), library);
      return createPanel(entry, query, library[4]);
    });
    final var labels = onFx(() -> panel.getPeakSelection().getFragmentLabels());
    Assertions.assertNotNull(labels);
    // the overlay starts the calculation on the first redraw and redraws when it is done
    List<MirrorLabelLayout.Placement<SpectralMatchLabelKey>> placements = List.of();
    for (int i = 0; i < 150 && structures(placements).isEmpty(); i++) {
      Thread.sleep(100);
      placements = onFx(labels::placements);
    }
    final var structures = structures(placements);
    Assertions.assertTrue(structures.size() > 1, () -> "placed " + structures.size());
    final var keys = new HashSet<SpectralMatchLabelKey>();
    final var targets = new HashSet<MirrorLabelLayout.Target>();
    for (final var placement : placements) {
      Assertions.assertTrue(keys.add(placement.key()), "label shown twice");
      Assertions.assertTrue(targets.add(placement.target()), "peak labeled twice");
      for (final var other : placements) {
        Assertions.assertTrue(other == placement || !other.box().intersects(placement.box()),
            "overlapping labels");
      }
    }
    Assertions.assertTrue(structures.stream().anyMatch(p -> p.target().half() == 0));
    Assertions.assertTrue(structures.stream().anyMatch(p -> p.target().half() == 1));

    // m/z labels sit directly above query peaks and below library peaks
    final var mzLabels = placements.stream()
        .filter(p -> p.key() instanceof SpectralMatchLabelKey.Mz).toList();
    Assertions.assertFalse(mzLabels.isEmpty());
    for (final var placement : mzLabels) {
      final var peak = placement.target();
      Assertions.assertNull(placement.connector());
      Assertions.assertTrue(
          placement.box().getMinX() <= peak.x() && peak.x() <= placement.box().getMaxX());
      if (peak.half() == 0) {
        Assertions.assertTrue(placement.box().getMaxY() <= peak.apex(), "m/z below query apex");
      } else {
        Assertions.assertTrue(placement.box().getMinY() >= peak.apex(), "m/z above library apex");
      }
    }
    // the most intense peaks get their labels first: query 202.10738 and library 90.05495
    final var finalPlacements = placements;
    Assertions.assertTrue(onFx(() -> isLabeled(panel, finalPlacements, 0, 202.10738)));
    Assertions.assertTrue(onFx(() -> isLabeled(panel, finalPlacements, 1, 90.05495)));

    // a click on a structure selects the peak it points to
    final var target = structures.getFirst();
    final var label = onFx(() -> (Label) panel.lookup("#peak-info"));
    final String text = click(panel, label, target.box().getCenterX(), target.box().getCenterY());
    Assertions.assertTrue(text.startsWith(target.target().half() == 0 ? "Query" : "Library"), text);
    Assertions.assertTrue(text.contains("Substructure"), text);
  }

  @Test
  void peaksWithoutLibraryStructureShowTheirMz() throws Exception {
    FxThread.initJavaFx();
    final var panel = onFx(() -> {
      final var common = new SimpleDataPoint(90.054993, 100);
      final DataPoint[] peaks = {common, new SimpleDataPoint(150.5, 40)};
      final var entry = SpectralLibraryEntryFactory.create(null, new HashMap<>(
          Map.of(DBEntryField.NAME, "Unknown", DBEntryField.PRECURSOR_MZ, 220.117975)), peaks);
      return createPanel(entry, peaks, common);
    });
    final var labels = onFx(() -> panel.getPeakSelection().getFragmentLabels());
    Assertions.assertNotNull(labels);
    final var placements = onFx(labels::placements);
    Assertions.assertFalse(placements.isEmpty());
    Assertions.assertTrue(
        placements.stream().allMatch(p -> p.key() instanceof SpectralMatchLabelKey.Mz));
    for (final int side : List.of(0, 1)) {
      Assertions.assertTrue(onFx(() -> isLabeled(panel, placements, side, 90.054993)));
      Assertions.assertTrue(onFx(() -> isLabeled(panel, placements, side, 150.5)));
    }
  }

  @Test
  void peaksBelowOnePercentOfTheIntensityRangeHaveNoLabel() throws Exception {
    FxThread.initJavaFx();
    final var panel = onFx(() -> {
      final var common = new SimpleDataPoint(90.054993, 100);
      final DataPoint[] peaks = {common, new SimpleDataPoint(120.3, 0.5),
          new SimpleDataPoint(150.5, 40)};
      final var entry = SpectralLibraryEntryFactory.create(null, new HashMap<>(
          Map.of(DBEntryField.NAME, "Unknown", DBEntryField.PRECURSOR_MZ, 220.117975)), peaks);
      return createPanel(entry, peaks, common);
    });
    final var labels = onFx(() -> panel.getPeakSelection().getFragmentLabels());
    Assertions.assertNotNull(labels);

    // default range up to about 115%: the 0.5% peak is below the 1% limit
    final var full = onFx(labels::placements);
    Assertions.assertTrue(onFx(() -> isLabeled(panel, full, 0, 150.5)));
    Assertions.assertFalse(onFx(() -> isLabeled(panel, full, 0, 120.3)));

    // zoomed out to 5000%: only peaks from 50% keep their label
    final var zoomedOut = zoomQueryIntensity(panel, labels, 5000);
    Assertions.assertTrue(onFx(() -> isLabeled(panel, zoomedOut, 0, 90.054993)));
    Assertions.assertFalse(onFx(() -> isLabeled(panel, zoomedOut, 0, 150.5)));

    // zoomed in to 10%: the small peak is labeled, the cut off peaks are not
    final var zoomedIn = zoomQueryIntensity(panel, labels, 10);
    Assertions.assertTrue(onFx(() -> isLabeled(panel, zoomedIn, 0, 120.3)));
    Assertions.assertFalse(onFx(() -> isLabeled(panel, zoomedIn, 0, 150.5)));
  }

  /**
   * @param panel  displayed match
   * @param labels peak labels of the mirror chart
   * @param upper  upper bound of the query intensity axis
   * @return the labels after redrawing with the new intensity range
   */
  private static @NotNull List<MirrorLabelLayout.Placement<SpectralMatchLabelKey>> zoomQueryIntensity(
      final @NotNull SpectralMatchPanelFX panel, final @NotNull SpectralMatchFragmentLabels labels,
      final double upper) throws Exception {
    return onFx(() -> {
      final var chart = panel.getMirrorChart();
      final var combined = (CombinedDomainXYPlot) chart.getChart().getPlot();
      ((XYPlot) combined.getSubplots().getFirst()).getRangeAxis().setRange(0, upper);
      chart.getCanvas().draw();
      return labels.placements();
    });
  }

  /**
   * @param placements labels of a redraw
   * @return the fragment structure labels
   */
  private static @NotNull List<MirrorLabelLayout.Placement<SpectralMatchLabelKey>> structures(
      final @NotNull List<MirrorLabelLayout.Placement<SpectralMatchLabelKey>> placements) {
    return placements.stream().filter(p -> p.key() instanceof SpectralMatchLabelKey.Structure)
        .toList();
  }

  /**
   * Call on the FX thread.
   *
   * @param panel      displayed match
   * @param placements labels of the last redraw
   * @param side       subplot index
   * @param mz         displayed peak
   * @return true if a label points to this peak
   */
  private static boolean isLabeled(final @NotNull SpectralMatchPanelFX panel,
      final @NotNull List<MirrorLabelLayout.Placement<SpectralMatchLabelKey>> placements,
      final int side, final double mz) {
    final var chart = panel.getMirrorChart();
    final var combined = (CombinedDomainXYPlot) chart.getChart().getPlot();
    final var area = chart.getCanvas().getRenderingInfo().getPlotInfo().getSubplotInfo(side)
        .getDataArea();
    final double x = combined.getDomainAxis().valueToJava2D(mz, area, combined.getDomainAxisEdge());
    return placements.stream()
        .anyMatch(p -> p.target().half() == side && Math.abs(p.target().x() - x) < 1e-6);
  }

  /**
   * @param image rendered structure
   * @param argb  requested pixel color
   * @return number of pixels with that color
   */
  private static int pixels(final @NotNull Image image, final int argb) {
    int count = 0;
    for (int y = 0; y < (int) image.getHeight(); y++) {
      for (int x = 0; x < (int) image.getWidth(); x++) {
        if (image.getPixelReader().getArgb(x, y) == argb) {
          count++;
        }
      }
    }
    return count;
  }

  /**
   * @param entry  library spectrum and compound metadata
   * @param query  query peaks
   * @param common aligned peak shared by the two spectra
   * @return a laid-out panel with a rendered mirror plot
   */
  private static @NotNull SpectralMatchPanelFX createPanel(
      final @NotNull SpectralLibraryEntry entry, final DataPoint @NotNull [] query,
      final @NotNull DataPoint common) {
    return createPanel(entry, query, common, SpectralLibraryMatchesType.class);
  }

  /**
   * @param entry     library spectrum and compound metadata
   * @param query     query peaks
   * @param common    aligned peak shared by the two spectra
   * @param matchType regular or analog library match type
   * @return a laid-out panel with a rendered mirror plot
   */
  private static @NotNull SpectralMatchPanelFX createPanel(
      final @NotNull SpectralLibraryEntry entry, final DataPoint @NotNull [] query,
      final @NotNull DataPoint common, final @NotNull Class<? extends DataType> matchType) {
    final var scan = Mockito.mock(Scan.class, Mockito.RETURNS_DEEP_STUBS);
    Mockito.when(scan.getDataFile().getName()).thenReturn("query");
    Mockito.when(scan.getMassList().getDataPoints()).thenReturn(query);
    final var similarity = new SpectralSimilarity("cosine", 0.9, 1, entry.getDataPoints(), query,
        List.<DataPoint[]>of(new DataPoint[]{common, common}));
    final var panel = new SpectralMatchPanelFX(
        new SpectralDBAnnotation(entry, similarity, scan, null, null, null, null, matchType));
    new Scene(panel, 1200, 550);
    panel.applyCss();
    panel.layout();
    panel.getMirrorChart().getCanvas().draw();
    return panel;
  }

  /**
   * @param panel      displayed match
   * @param label      selection status
   * @param side       subplot index
   * @param clickMz    m/z between peaks
   * @param expectedMz nearest displayed peak in this subplot
   * @return the completed assignment after the chart redraws and snaps its crosshair
   */
  private static @NotNull String select(final @NotNull SpectralMatchPanelFX panel,
      final @NotNull Label label, final int side, final double clickMz, final double expectedMz)
      throws Exception {
    final double[] position = onFx(() -> {
      final var chart = panel.getMirrorChart();
      final var canvas = chart.getCanvas();
      final var combined = (CombinedDomainXYPlot) chart.getChart().getPlot();
      final var plot = (XYPlot) combined.getSubplots().get(side);
      final var area = canvas.getRenderingInfo().getPlotInfo().getSubplotInfo(side).getDataArea();
      final double x = combined.getDomainAxis()
          .valueToJava2D(clickMz, area, combined.getDomainAxisEdge());
      final double y = plot.getRangeAxis().valueToJava2D(80, area, plot.getRangeAxisEdge());
      return new double[]{x, y};
    });
    final String result = click(panel, label, position[0], position[1]);
    onFx(() -> {
      final var combined = (CombinedDomainXYPlot) panel.getMirrorChart().getChart().getPlot();
      final var plot = (XYPlot) combined.getSubplots().get(side);
      Assertions.assertEquals(expectedMz, plot.getDomainCrosshairValue(), 1e-8);
      Assertions.assertTrue(plot.isDomainCrosshairVisible());
      final var other = (XYPlot) combined.getSubplots().get(1 - side);
      Assertions.assertFalse(other.isDomainCrosshairVisible());
      return true;
    });
    return result;
  }

  /**
   * @param panel displayed match
   * @param label selection status
   * @param x     canvas x of the click
   * @param y     canvas y of the click
   * @return the completed assignment after the chart redraws and snaps its crosshair
   */
  private static @NotNull String click(final @NotNull SpectralMatchPanelFX panel,
      final @NotNull Label label, final double x, final double y) throws Exception {
    final var completed = new CompletableFuture<String>();
    final var listener = onFx(() -> {
      final var canvas = panel.getMirrorChart().getCanvas();
      final var point = canvas.localToScene(x, y);
      final var subscription = label.textProperty().subscribe((old, text) -> {
        if (!text.endsWith("Finding fragment…")) {
          completed.complete(text);
        }
      });
      for (final var type : List.of(MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED,
          MouseEvent.MOUSE_CLICKED)) {
        canvas.fireEvent(
            new MouseEvent(type, point.getX(), point.getY(), point.getX(), point.getY(),
                MouseButton.PRIMARY, 1, false, false, false, false,
                type == MouseEvent.MOUSE_PRESSED, false, false, false, false, true,
                new PickResult(canvas, point.getX(), point.getY())));
      }
      return subscription;
    });
    try {
      return completed.get(15, TimeUnit.SECONDS);
    } finally {
      onFx(() -> {
        listener.unsubscribe();
        return true;
      });
    }
  }

  /**
   * @param action operation on JavaFX state
   * @param <T>    result type
   * @return the operation result
   */
  private static <T> T onFx(final @NotNull Callable<T> action) throws Exception {
    final var task = new FutureTask<>(action);
    Platform.runLater(task);
    return task.get(30, TimeUnit.SECONDS);
  }
}
