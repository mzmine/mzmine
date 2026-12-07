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

import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
import javax.vecmath.Point2d;
import org.jetbrains.annotations.NotNull;
import org.openscience.cdk.CDKConstants;
import org.openscience.cdk.interfaces.IAtom;
import org.openscience.cdk.renderer.RendererModel;
import org.openscience.cdk.renderer.elements.Bounds;
import org.openscience.cdk.renderer.generators.BasicSceneGenerator;
import org.openscience.cdk.renderer.generators.standard.StandardGenerator;

/**
 * Bond geometry of the {@link StandardGenerator} depiction for generators that draw on bonds.
 */
final class BondDrawGeometry {

  private static final double EPSILON = 1e-6;

  private BondDrawGeometry() {
  }

  /**
   * @param atom atom at {@code from}
   * @param from atom position
   * @param to   position of the other bond atom
   * @return where the bond leaves the atom label box, or the atom position if it has no label
   */
  static @NotNull Point2d labelExit(final @NotNull IAtom atom, final @NotNull Point2d from,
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
   * @param font  atom label font of the {@link StandardGenerator}
   * @param model renderer model with the current scale
   * @return the bond stroke of the {@link StandardGenerator} in model units
   */
  static double stroke(final @NotNull Font font, final @NotNull RendererModel model) {
    final double scale = model.get(BasicSceneGenerator.Scale.class);
    // same as StandardGenerator: the width of the pipe glyph times the stroke ratio
    final double fontStroke =
        font.createGlyphVector(new FontRenderContext(new AffineTransform(), true, true), "|")
            .getOutline().getBounds2D().getWidth() / scale;
    return model.get(StandardGenerator.StrokeRatio.class) * fontStroke;
  }
}
