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

import io.github.mzmine.modules.visualization.spectra.spectralmatchresults.MirrorLabelLayout.Half;
import io.github.mzmine.modules.visualization.spectra.spectralmatchresults.MirrorLabelLayout.Placement;
import io.github.mzmine.modules.visualization.spectra.spectralmatchresults.MirrorLabelLayout.Request;
import io.github.mzmine.modules.visualization.spectra.spectralmatchresults.MirrorLabelLayout.Stick;
import io.github.mzmine.modules.visualization.spectra.spectralmatchresults.MirrorLabelLayout.Target;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class MirrorLabelLayoutTest {

  private static final Rectangle2D TOP = new Rectangle2D.Double(0, 0, 600, 200);
  private static final Rectangle2D BOTTOM = new Rectangle2D.Double(0, 200, 600, 200);

  @Test
  void labelsAreClearOfEachOtherAndOfPeaksAndPlacedOnce() {
    final double[] xs = {50, 90, 130, 170, 210, 300, 330, 360, 450, 520};
    final double[] heights = {0.9, 0.3, 0.6, 0.1, 0.95, 0.4, 0.2, 0.7, 0.5, 0.15};
    final var mirror = new Mirror(xs, heights, 1, 0);
    final List<Request<Integer>> requests = new ArrayList<>(mirror.requests());
    // a duplicate key must not be placed twice
    requests.add(requests.getFirst());

    final var placements = new MirrorLabelLayout().place(mirror.halves(), requests);

    Assertions.assertTrue(placements.size() >= 4, () -> "placed " + placements.size());
    assertValid(mirror.halves(), placements);
  }

  @Test
  void labelUsesTheOtherHalfWhenItsPeakHasNoSpace() {
    // tall neighbours leave no room around the query peak, the library peak is free
    final List<Stick> topSticks = new ArrayList<>();
    for (double x = 100; x <= 500; x += 8) {
      topSticks.add(new Stick(x, 4, 200));
    }
    final var halves = List.of(new Half(TOP, -1, topSticks),
        new Half(BOTTOM, 1, List.of(new Stick(300, 260, 200))));
    final var request = new Request<>("fragment", 60, 40,
        List.of(new Target(0, 300, 4), new Target(1, 300, 260)));

    final var placements = new MirrorLabelLayout().place(halves, List.of(request));

    Assertions.assertEquals(1, placements.size());
    Assertions.assertEquals(1, placements.getFirst().target().half());
    assertValid(halves, placements);
  }

  @Test
  void labelsSpreadOverBothHalves() {
    final double[] xs = {60, 160, 260, 360, 460, 560};
    final double[] heights = {0.3, 0.3, 0.3, 0.3, 0.3, 0.3};
    final var mirror = new Mirror(xs, heights, 1, 0);

    final var placements = new MirrorLabelLayout().place(mirror.halves(), mirror.requests());

    Assertions.assertEquals(xs.length, placements.size());
    final long top = placements.stream().filter(p -> p.target().half() == 0).count();
    Assertions.assertTrue(top > 0 && top < xs.length, () -> top + " labels in the top half");
    assertValid(mirror.halves(), placements);
  }

  @Test
  void zoomingInShowsLabelsThatDidNotFit() {
    // 60 peaks across the full width leave room for only a part of the labels
    final double[] xs = IntStream.range(0, 60).mapToDouble(i -> 10 + i * 9.8).toArray();
    final double[] heights = IntStream.range(0, 60).mapToDouble(i -> i % 2 == 0 ? 0.5 : 0.7)
        .toArray();
    final var full = new Mirror(xs, heights, 1, 0);
    final var fullPlacements = new MirrorLabelLayout().place(full.halves(), full.requests());
    assertValid(full.halves(), fullPlacements);
    final Set<Integer> placed = fullPlacements.stream().map(Placement::key)
        .collect(Collectors.toSet());
    Assertions.assertTrue(placed.size() < xs.length);

    // zoom 10x into the region around peak 30
    final var zoomed = new Mirror(xs, heights, 10, xs[30]);
    final var zoomedPlacements = new MirrorLabelLayout().place(zoomed.halves(), zoomed.requests());
    assertValid(zoomed.halves(), zoomedPlacements);
    final Set<Integer> visible = zoomed.requests().stream().map(Request::key)
        .collect(Collectors.toSet());
    Assertions.assertEquals(visible,
        zoomedPlacements.stream().map(Placement::key).collect(Collectors.toSet()));
    Assertions.assertFalse(placed.containsAll(visible),
        "zooming in should show labels hidden in the full view");
  }

  @Test
  void anchoredLabelsSitDirectlyAboveQueryAndBelowLibraryPeaks() {
    final var mirror = new Mirror(new double[]{100, 300}, new double[]{0.5, 0.8}, 1, 0);
    final List<Request<String>> requests = new ArrayList<>();
    for (int half = 0; half < mirror.halves().size(); half++) {
      for (final Stick stick : mirror.halves().get(half).sticks()) {
        requests.add(new Request<>(half + "@" + stick.x(), 40, 12,
            List.of(new Target(half, stick.x(), stick.apex())), true));
      }
    }

    final var placements = new MirrorLabelLayout().place(mirror.halves(), requests);

    Assertions.assertEquals(requests.size(), placements.size());
    assertValid(mirror.halves(), placements);
    for (final var placement : placements) {
      final Target target = placement.target();
      Assertions.assertNull(placement.connector());
      Assertions.assertEquals(target.x(), placement.box().getCenterX(), 1e-9);
      if (target.half() == 0) {
        Assertions.assertEquals(target.apex() - 2, placement.box().getMaxY(), 1e-9);
      } else {
        Assertions.assertEquals(target.apex() + 2, placement.box().getMinY(), 1e-9);
      }
    }
  }

  @Test
  void anchoredLabelsAtTheBorderShiftInwardsOverTheirPeak() {
    final var mirror = new Mirror(new double[]{5, 595}, new double[]{0.5, 0.5}, 1, 0);
    final List<Request<String>> requests = new ArrayList<>();
    for (final Stick stick : mirror.halves().getFirst().sticks()) {
      requests.add(
          new Request<>("mz@" + stick.x(), 40, 12, List.of(new Target(0, stick.x(), stick.apex())),
              true));
    }

    final var placements = new MirrorLabelLayout().place(mirror.halves(), requests);

    Assertions.assertEquals(2, placements.size());
    assertValid(mirror.halves(), placements);
    for (final var placement : placements) {
      final double x = placement.target().x();
      Assertions.assertTrue(placement.box().getMinX() <= x && x <= placement.box().getMaxX());
      Assertions.assertNotEquals(x, placement.box().getCenterX(), 1);
    }
  }

  @Test
  void eachPeakCarriesOneLabelAndEarlierRequestsWin() {
    // the anchored labels of two close peaks overlap, only one of them fits
    final var left = new Stick(300, 100, 200);
    final var right = new Stick(330, 100, 200);
    final var halves = List.of(new Half(TOP, -1, List.of(left, right)),
        new Half(BOTTOM, 1, List.of()));
    final Target leftPeak = new Target(0, left.x(), left.apex());
    final Target rightPeak = new Target(0, right.x(), right.apex());
    final var structure = new Request<>("structure", 60, 40, List.of(leftPeak));
    final var leftMz = new Request<>("left", 40, 12, List.of(leftPeak), true);
    final var rightMz = new Request<>("right", 40, 12, List.of(rightPeak), true);

    final var placements = new MirrorLabelLayout().place(halves,
        List.of(structure, leftMz, rightMz));
    assertValid(halves, placements);
    final List<String> keys = placements.stream().map(Placement::key).toList();
    Assertions.assertEquals("structure", keys.getFirst());
    Assertions.assertFalse(keys.contains("left"), "peak labeled twice");

    Assertions.assertEquals(List.of("left"),
        new MirrorLabelLayout().place(halves, List.of(leftMz, rightMz)).stream().map(Placement::key)
            .toList());
    Assertions.assertEquals(List.of("right"),
        new MirrorLabelLayout().place(halves, List.of(rightMz, leftMz)).stream().map(Placement::key)
            .toList());
  }

  /**
   * @param halves     layout input
   * @param placements layout output
   */
  private static <K> void assertValid(final @NotNull List<Half> halves,
      final @NotNull List<Placement<K>> placements) {
    final var keys = new HashSet<K>();
    for (final Placement<K> placement : placements) {
      Assertions.assertTrue(keys.add(placement.key()), "placed twice: " + placement.key());
      final Half half = halves.get(placement.target().half());
      Assertions.assertTrue(half.area().contains(placement.box()));
      for (final Stick stick : half.sticks()) {
        final double top = Math.min(stick.apex(), stick.base());
        final double bottom = Math.max(stick.apex(), stick.base());
        Assertions.assertFalse(placement.box().intersectsLine(stick.x(), top, stick.x(), bottom),
            "label over peak at " + stick.x());
      }
      for (final Placement<K> other : placements) {
        if (other != placement) {
          Assertions.assertFalse(other.box().intersects(placement.box()), "overlapping labels");
        }
      }
    }
  }

  /**
   * Same peaks in both halves, one 60 x 40 px label request per visible peak keyed by its index.
   *
   * @param halves   query and library halves
   * @param requests labels in peak order
   */
  private record Mirror(@NotNull List<Half> halves, @NotNull List<Request<Integer>> requests) {

    /**
     * @param xs      peak screen x without zoom
     * @param heights relative peak heights
     * @param zoom    x zoom factor
     * @param center  screen x that is moved to the area center
     */
    Mirror(final double @NotNull [] xs, final double @NotNull [] heights, final double zoom,
        final double center) {
      this(new ArrayList<>(), new ArrayList<>());
      final List<Stick> top = new ArrayList<>();
      final List<Stick> bottom = new ArrayList<>();
      for (int i = 0; i < xs.length; i++) {
        final double x = zoom == 1 ? xs[i] : TOP.getCenterX() + (xs[i] - center) * zoom;
        if (x < TOP.getMinX() || x > TOP.getMaxX()) {
          continue;
        }
        final Stick upper = new Stick(x, TOP.getMaxY() - heights[i] * TOP.getHeight(),
            TOP.getMaxY());
        final Stick lower = new Stick(x, BOTTOM.getMinY() + heights[i] * BOTTOM.getHeight(),
            BOTTOM.getMinY());
        top.add(upper);
        bottom.add(lower);
        requests.add(new Request<>(i, 60, 40,
            List.of(new Target(0, x, upper.apex()), new Target(1, x, lower.apex()))));
      }
      halves.add(new Half(TOP, -1, top));
      halves.add(new Half(BOTTOM, 1, bottom));
    }
  }
}
