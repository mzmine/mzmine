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

import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Places labels next to peaks in the halves of a mirror plot, in screen coordinates. Labels do not
 * overlap each other, peak sticks or connector lines, each key is placed at most once, on one of
 * its targets in either half, and each target carries at most one label. Requests that do not fit
 * are left out, so zooming in shows more.
 */
final class MirrorLabelLayout {

  // grid step of candidate label positions in px
  private static final double STEP = 6;
  // connector length range in px
  private static final double MIN_CONNECTOR = 6;
  private static final double MAX_CONNECTOR = 150;
  // free space around sticks, labels and the data area border in px
  private static final double STICK_PAD = 3;
  private static final double LABEL_GAP = 4;
  private static final double EDGE = 2;
  // space between a peak apex and its anchored label in px
  private static final double ANCHOR_GAP = 2;
  // decision: cost in px per connected label already placed in a half, spreads them over both halves
  private static final double BALANCE = 8;
  // cost in px per peak stick crossed by a connector
  private static final double CROSSING = 25;

  private final Map<Long, List<Offset>> offsets = new HashMap<>();

  /**
   * @param halves   mirror plot halves addressed by {@link Target#half()}
   * @param requests labels in descending priority
   * @param <K>      label key, equal keys are placed once
   * @return placements in request order
   */
  <K> @NotNull List<Placement<K>> place(final @NotNull List<Half> halves,
      final @NotNull List<Request<K>> requests) {
    final List<List<Stick>> sticks = new ArrayList<>();
    final List<List<Placement<K>>> placed = new ArrayList<>();
    for (final Half half : halves) {
      sticks.add(half.sticks().stream().sorted(Comparator.comparingDouble(Stick::x)).toList());
      placed.add(new ArrayList<>());
    }
    // connected labels per half, anchored labels do not count for the balance
    final int[] connected = new int[halves.size()];
    final Set<K> keys = new HashSet<>();
    final Set<Target> labeled = new HashSet<>();
    final List<Placement<K>> result = new ArrayList<>();
    for (final Request<K> request : requests) {
      if (keys.contains(request.key())) {
        continue;
      }
      final Placement<K> best =
          request.anchored() ? anchor(request, halves, sticks, placed, labeled)
              : connect(request, halves, sticks, placed, labeled, connected);
      if (best != null) {
        keys.add(request.key());
        labeled.add(best.target());
        placed.get(best.target().half()).add(best);
        if (best.connector() != null) {
          connected[best.target().half()]++;
        }
        result.add(best);
      }
    }
    return result;
  }

  /**
   * @param request anchored label
   * @param halves  mirror plot halves
   * @param sticks  peaks per half sorted by x
   * @param placed  labels already placed per half
   * @param labeled targets that already carry a label
   * @return the label directly beyond the apex of its first free target, shifted inwards at the
   * data area border, null if none fits
   */
  private static <K> @Nullable Placement<K> anchor(final @NotNull Request<K> request,
      final @NotNull List<Half> halves, final @NotNull List<List<Stick>> sticks,
      final @NotNull List<List<Placement<K>>> placed, final @NotNull Set<Target> labeled) {
    for (final Target target : request.targets()) {
      if (labeled.contains(target)) {
        continue;
      }
      final Half half = halves.get(target.half());
      final Rectangle2D area = half.area();
      final double centerY = target.apex() + half.up() * (ANCHOR_GAP + request.height() / 2);
      // decision: shift labels at the data area border inwards, as long as they span their peak
      final double minX = Math.max(area.getMinX() + EDGE,
          Math.min(target.x() - request.width() / 2, area.getMaxX() - EDGE - request.width()));
      if (minX > target.x() || minX + request.width() < target.x()) {
        continue;
      }
      final Rectangle2D box = new Rectangle2D.Double(minX, centerY - request.height() / 2,
          request.width(), request.height());
      if (fits(box, half, sticks.get(target.half()), placed.get(target.half()), target)) {
        return new Placement<>(request.key(), target, box, null);
      }
    }
    return null;
  }

  /**
   * @param request   label with a connector to one of its targets
   * @param halves    mirror plot halves
   * @param sticks    peaks per half sorted by x
   * @param placed    labels already placed per half
   * @param labeled   targets that already carry a label
   * @param connected number of connected labels per half
   * @return the cheapest position over all free targets, null if none fits
   */
  private <K> @Nullable Placement<K> connect(final @NotNull Request<K> request,
      final @NotNull List<Half> halves, final @NotNull List<List<Stick>> sticks,
      final @NotNull List<List<Placement<K>>> placed, final @NotNull Set<Target> labeled,
      final int @NotNull [] connected) {
    final List<Offset> candidates = offsets(request.width(), request.height());
    Placement<K> best = null;
    double bestCost = Double.POSITIVE_INFINITY;
    for (final Target target : request.targets()) {
      if (labeled.contains(target)) {
        continue;
      }
      final Half half = halves.get(target.half());
      final List<Placement<K>> others = placed.get(target.half());
      final double balance = BALANCE * connected[target.half()];
      // offsets are sorted by connector length, the lowest cost is at most the first fit
      for (final Offset offset : candidates) {
        if (offset.distance() + balance >= bestCost) {
          break;
        }
        final Rectangle2D box = new Rectangle2D.Double(
            target.x() + offset.dx() - request.width() / 2,
            target.apex() + half.up() * offset.dy() - request.height() / 2, request.width(),
            request.height());
        if (!fits(box, half, sticks.get(target.half()), others, null)) {
          continue;
        }
        final Line2D connector = connector(target, half, box);
        if (crosses(connector, others)) {
          continue;
        }
        final double cost =
            offset.distance() + balance + CROSSING * crossedSticks(connector, target,
                sticks.get(target.half()));
        if (cost < bestCost) {
          best = new Placement<>(request.key(), target, box, connector);
          bestCost = cost;
        }
      }
    }
    return best;
  }

  /**
   * @param box    candidate label
   * @param half   half containing the label
   * @param sticks peaks of this half sorted by x
   * @param others labels already placed in this half
   * @param own    peak of an anchored label, its stick is ignored, or null
   * @return true if the label is inside the data area and clear of sticks and other labels
   */
  private static <K> boolean fits(final @NotNull Rectangle2D box, final @NotNull Half half,
      final @NotNull List<Stick> sticks, final @NotNull List<Placement<K>> others,
      final @Nullable Target own) {
    final Rectangle2D area = half.area();
    if (box.getMinX() < area.getMinX() + EDGE || box.getMaxX() > area.getMaxX() - EDGE
        || box.getMinY() < area.getMinY() + EDGE || box.getMaxY() > area.getMaxY() - EDGE) {
      return false;
    }
    for (int i = firstStick(sticks, box.getMinX() - STICK_PAD);
        i < sticks.size() && sticks.get(i).x() <= box.getMaxX() + STICK_PAD; i++) {
      final Stick stick = sticks.get(i);
      // an anchored label sits closer to its own apex than the stick padding
      if (own != null && stick.x() == own.x() && stick.apex() == own.apex()) {
        continue;
      }
      final double top = Math.min(stick.apex(), stick.base()) - STICK_PAD;
      final double bottom = Math.max(stick.apex(), stick.base()) + STICK_PAD;
      if (top < box.getMaxY() && bottom > box.getMinY()) {
        return false;
      }
    }
    for (final Placement<K> other : others) {
      final Rectangle2D padded = new Rectangle2D.Double(other.box().getX() - LABEL_GAP,
          other.box().getY() - LABEL_GAP, other.box().getWidth() + 2 * LABEL_GAP,
          other.box().getHeight() + 2 * LABEL_GAP);
      if (padded.intersects(box) || (other.connector() != null && other.connector()
          .intersects(box))) {
        return false;
      }
    }
    return true;
  }

  /**
   * @param connector new connector line
   * @param others    labels already placed in this half
   * @return true if the line passes through another label
   */
  private static <K> boolean crosses(final @NotNull Line2D connector,
      final @NotNull List<Placement<K>> others) {
    for (final Placement<K> other : others) {
      if (other.box().intersectsLine(connector)) {
        return true;
      }
    }
    return false;
  }

  /**
   * @param connector line from the target apex to its label
   * @param target    peak of the label, not counted
   * @param sticks    peaks of this half sorted by x
   * @return number of other peaks the connector crosses
   */
  private static int crossedSticks(final @NotNull Line2D connector, final @NotNull Target target,
      final @NotNull List<Stick> sticks) {
    final double minX = Math.min(connector.getX1(), connector.getX2());
    final double maxX = Math.max(connector.getX1(), connector.getX2());
    int count = 0;
    for (int i = firstStick(sticks, minX); i < sticks.size() && sticks.get(i).x() <= maxX; i++) {
      final Stick stick = sticks.get(i);
      if (stick.x() != target.x() && connector.intersectsLine(stick.x(), stick.apex(), stick.x(),
          stick.base())) {
        count++;
      }
    }
    return count;
  }

  /**
   * @param sticks sorted by x
   * @param x      lower x bound
   * @return index of the first stick at or right of x
   */
  private static int firstStick(final @NotNull List<Stick> sticks, final double x) {
    int low = 0;
    int high = sticks.size();
    while (low < high) {
      final int mid = (low + high) >>> 1;
      if (sticks.get(mid).x() < x) {
        low = mid + 1;
      } else {
        high = mid;
      }
    }
    return low;
  }

  /**
   * @param target peak apex
   * @param half   half of the target
   * @param box    placed label
   * @return line from just beyond the apex to the closest point of the label
   */
  private static @NotNull Line2D connector(final @NotNull Target target, final @NotNull Half half,
      final @NotNull Rectangle2D box) {
    final double x = Math.clamp(target.x(), box.getMinX(), box.getMaxX());
    final double y = Math.clamp(target.apex(), box.getMinY(), box.getMaxY());
    return new Line2D.Double(target.x(), target.apex() + half.up() * 2, x, y);
  }

  /**
   * @param width  label width
   * @param height label height
   * @return label center offsets from a peak apex, closest first and preferring positions above
   */
  private @NotNull List<Offset> offsets(final double width, final double height) {
    final int w = (int) Math.ceil(width);
    final int h = (int) Math.ceil(height);
    return offsets.computeIfAbsent(((long) w << 32) | h, _ -> {
      final double halfWidth = w / 2d;
      final double halfHeight = h / 2d;
      final int nx = (int) Math.ceil((MAX_CONNECTOR + halfWidth) / STEP);
      final int ny = (int) Math.ceil((MAX_CONNECTOR + halfHeight) / STEP);
      final List<Offset> result = new ArrayList<>();
      for (int i = -nx; i <= nx; i++) {
        for (int j = -ny; j <= ny; j++) {
          final double dx = i * STEP;
          final double dy = j * STEP;
          final double distance = Math.hypot(Math.max(0, Math.abs(dx) - halfWidth),
              Math.max(0, Math.abs(dy) - halfHeight));
          if (distance >= MIN_CONNECTOR && distance <= MAX_CONNECTOR) {
            result.add(new Offset(dx, dy, distance));
          }
        }
      }
      result.sort(Comparator.comparingDouble(Offset::distance).thenComparingDouble(o -> -o.dy())
          .thenComparingDouble(o -> Math.abs(o.dx())));
      return result;
    });
  }

  /**
   * @param area   data area in screen coordinates
   * @param up     -1 if peaks grow to smaller screen y, +1 for an inverted range axis
   * @param sticks visible peaks of this half
   */
  record Half(@NotNull Rectangle2D area, double up, @NotNull List<Stick> sticks) {

  }

  /**
   * @param x    screen x
   * @param apex screen y of the peak top
   * @param base screen y of the zero intensity baseline
   */
  record Stick(double x, double apex, double base) {

  }

  /**
   * @param half index of the half
   * @param x    screen x of the peak
   * @param apex screen y of the peak top
   */
  record Target(int half, double x, double apex) {

  }

  /**
   * @param key      label identity, placed once
   * @param width    label width in px
   * @param height   label height in px
   * @param targets  peaks the label may point to, in either half
   * @param anchored true to place the label directly beyond the apex, away from the baseline and
   *                 without a connector, false to search a free position with a connector
   */
  record Request<K>(@NotNull K key, double width, double height, @NotNull List<Target> targets,
                    boolean anchored) {

    /**
     * Label with a connector to the free position closest to one of its targets.
     *
     * @param key     label identity, placed once
     * @param width   label width in px
     * @param height  label height in px
     * @param targets peaks the label may point to, in either half
     */
    Request(final @NotNull K key, final double width, final double height,
        final @NotNull List<Target> targets) {
      this(key, width, height, targets, false);
    }
  }

  /**
   * @param key       label identity
   * @param target    peak the label points to
   * @param box       label bounds
   * @param connector line from the peak to the label, null for anchored labels
   */
  record Placement<K>(@NotNull K key, @NotNull Target target, @NotNull Rectangle2D box,
                      @Nullable Line2D connector) {

    /**
     * @param x screen x
     * @param y screen y
     * @return true if the point is on the label
     */
    boolean contains(final double x, final double y) {
      return box.contains(x, y);
    }
  }

  /**
   * @param dx       label center offset in x
   * @param dy       label center offset away from the baseline
   * @param distance shortest distance from the apex to the label
   */
  private record Offset(double dx, double dy, double distance) {

  }
}
