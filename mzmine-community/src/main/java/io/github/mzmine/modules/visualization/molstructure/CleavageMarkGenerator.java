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

import java.awt.Color;
import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
import java.util.List;
import javax.vecmath.Point2d;
import org.jetbrains.annotations.NotNull;
import org.openscience.cdk.CDKConstants;
import org.openscience.cdk.interfaces.IAtom;
import org.openscience.cdk.interfaces.IAtomContainer;
import org.openscience.cdk.interfaces.IBond;
import org.openscience.cdk.renderer.RendererModel;
import org.openscience.cdk.renderer.elements.Bounds;
import org.openscience.cdk.renderer.elements.ElementGroup;
import org.openscience.cdk.renderer.elements.IRenderingElement;
import org.openscience.cdk.renderer.elements.LineElement;
import org.openscience.cdk.renderer.generators.BasicSceneGenerator;
import org.openscience.cdk.renderer.generators.IGenerator;
import org.openscience.cdk.renderer.generators.IGeneratorParameter;
import org.openscience.cdk.renderer.generators.standard.StandardGenerator;

/**
 * Draws the cleavage notation of mass spectrometry figures across broken bonds: a dashed line
 * through the bond midpoint with a hook pointing to the retained fragment. Mark a bond by setting
 * {@link #RETAINED_ATOM} to its atom on the retained side.
 */
public final class CleavageMarkGenerator implements IGenerator<IAtomContainer> {

  /**
   * Bond property holding the bond's atom on the retained fragment side.
   */
  public static final String RETAINED_ATOM =
      CleavageMarkGenerator.class.getName() + ".retainedAtom";

  // relative to the bond length
  private static final double HALF_LENGTH = 0.5;
  private static final double HOOK_LENGTH = 0.25;
  // dash and gap ratio, a dash is about this many bond strokes long
  private static final double DASH = 3;
  private static final double GAP = 2;
  private static final double EPSILON = 1e-6;

  private final @NotNull Font font;
  private final @NotNull Color color;

  /**
   * @param font  atom label font of the {@link StandardGenerator}, defines the bond stroke
   * @param color mark color
   */
  public CleavageMarkGenerator(final @NotNull Font font, final @NotNull Color color) {
    this.font = font;
    this.color = color;
  }

  /**
   * @param container structure with marked bonds and 2D coordinates
   * @param model     renderer model with the current scale
   * @return dash and hook lines of all marked bonds
   */
  @Override
  public @NotNull IRenderingElement generate(final @NotNull IAtomContainer container,
      final @NotNull RendererModel model) {
    final ElementGroup group = new ElementGroup();
    final double stroke = stroke(model);
    for (final IBond bond : container.bonds()) {
      final Object retained = bond.getProperty(RETAINED_ATOM);
      if (retained instanceof IAtom atom && bond.contains(atom)) {
        addMark(group, atom, bond.getOther(atom), stroke);
      }
    }
    return group;
  }

  /**
   * @param group    receives the lines
   * @param keptAtom retained end of the bond
   * @param lostAtom lost end of the bond
   * @param stroke   line width in model units
   */
  private void addMark(final @NotNull ElementGroup group, final @NotNull IAtom keptAtom,
      final @NotNull IAtom lostAtom, final double stroke) {
    final Point2d kept = keptAtom.getPoint2d();
    final Point2d lost = lostAtom.getPoint2d();
    if (kept == null || lost == null) {
      return;
    }
    final double length = kept.distance(lost);
    if (length < EPSILON) {
      return;
    }
    // unit vector along the bond to the retained side and its normal along the mark
    final double ux = (kept.x - lost.x) / length;
    final double uy = (kept.y - lost.y) / length;
    double nx = -uy;
    double ny = ux;
    // decision: put the hook on the upper end, or the right end for vertical bonds.
    if (ny < -EPSILON || (Math.abs(ny) <= EPSILON && nx < 0)) {
      nx = -nx;
      ny = -ny;
    }
    // center on the drawn bond line, which stops at atom labels
    final Point2d keptEnd = labelExit(keptAtom, kept, lost);
    final Point2d lostEnd = labelExit(lostAtom, lost, kept);
    final double mx = (keptEnd.x + lostEnd.x) / 2;
    final double my = (keptEnd.y + lostEnd.y) / 2;

    final double total = 2 * HALF_LENGTH * length;
    int count = (int) Math.round((total / stroke + GAP) / (DASH + GAP));
    // decision: odd count so that the middle dash crosses the bond line, at least 3 to read as
    // dashed in small depictions
    if (count % 2 == 0) {
      count++;
    }
    count = Math.max(3, count);
    // scale the dash pattern to fill the mark length exactly
    final double unit = total / (count * DASH + (count - 1) * GAP);
    final double dash = DASH * unit;
    final double gap = GAP * unit;
    for (int i = 0; i < count; i++) {
      final double start = -total / 2 + i * (dash + gap);
      // round caps add half a stroke at each end
      final double from = start + stroke / 2;
      final double to = Math.max(from, start + dash - stroke / 2);
      group.add(new LineElement(mx + nx * from, my + ny * from, mx + nx * to, my + ny * to, stroke,
          color));
    }
    final double end = total / 2 - stroke / 2;
    final double hook = HOOK_LENGTH * length;
    final double ex = mx + nx * end;
    final double ey = my + ny * end;
    group.add(new LineElement(ex, ey, ex + ux * hook, ey + uy * hook, stroke, color));
  }

  /**
   * @param atom atom at {@code from}
   * @param from atom position
   * @param to   position of the other bond atom
   * @return where the bond leaves the atom label box, or the atom position if it has no label
   */
  private static @NotNull Point2d labelExit(final @NotNull IAtom atom, final @NotNull Point2d from,
      final @NotNull Point2d to) {
    // assumption: the StandardGenerator ran first and stored the label bounds in model units
    final Object value = atom.getProperty(CDKConstants.RENDER_BOUNDS);
    if (!(value instanceof Bounds bounds) || bounds.isEmpty()) {
      return from;
    }
    final double dx = to.x - from.x;
    final double dy = to.y - from.y;
    double t = 1;
    if (dx > EPSILON) {
      t = Math.min(t, (bounds.maxX - from.x) / dx);
    } else if (dx < -EPSILON) {
      t = Math.min(t, (bounds.minX - from.x) / dx);
    }
    if (dy > EPSILON) {
      t = Math.min(t, (bounds.maxY - from.y) / dy);
    } else if (dy < -EPSILON) {
      t = Math.min(t, (bounds.minY - from.y) / dy);
    }
    t = Math.max(0, t);
    return new Point2d(from.x + t * dx, from.y + t * dy);
  }

  /**
   * @param model renderer model with the current scale
   * @return the bond stroke of the {@link StandardGenerator} in model units
   */
  private double stroke(final @NotNull RendererModel model) {
    final double scale = model.get(BasicSceneGenerator.Scale.class);
    // same as StandardGenerator: the width of the pipe glyph times the stroke ratio
    final double fontStroke =
        font.createGlyphVector(new FontRenderContext(new AffineTransform(), true, true), "|")
            .getOutline().getBounds2D().getWidth() / scale;
    return model.get(StandardGenerator.StrokeRatio.class) * fontStroke;
  }

  /**
   * @return no own parameters
   */
  @Override
  public @NotNull List<IGeneratorParameter<?>> getParameters() {
    return List.of();
  }
}
