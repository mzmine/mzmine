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
import java.util.List;
import javax.vecmath.Point2d;
import org.jetbrains.annotations.NotNull;
import org.openscience.cdk.interfaces.IAtomContainer;
import org.openscience.cdk.interfaces.IBond;
import org.openscience.cdk.renderer.RendererModel;
import org.openscience.cdk.renderer.elements.ElementGroup;
import org.openscience.cdk.renderer.elements.IRenderingElement;
import org.openscience.cdk.renderer.elements.LineElement;
import org.openscience.cdk.renderer.generators.IGenerator;
import org.openscience.cdk.renderer.generators.IGeneratorParameter;
import org.openscience.cdk.renderer.generators.standard.StandardGenerator;

/**
 * Draws an outer glow along marked bonds, like the {@link StandardGenerator} outer glow highlight
 * but independent of its highlight style, so that it also works with colored highlights. Add it as
 * an underlay of the {@link Structure2DRenderer} to paint it behind the structure. Mark a bond by
 * setting {@link #GLOW_COLOR} to the glow color.
 */
public final class CutBondGlowGenerator implements IGenerator<IAtomContainer> {

  /**
   * Bond property holding the {@link Color} of the glow.
   */
  public static final String GLOW_COLOR = CutBondGlowGenerator.class.getName() + ".glowColor";

  private final @NotNull Font font;

  /**
   * @param font atom label font of the {@link StandardGenerator}, defines the bond stroke
   */
  public CutBondGlowGenerator(final @NotNull Font font) {
    this.font = font;
  }

  /**
   * @param container structure with marked bonds and 2D coordinates
   * @param model     renderer model with the current scale
   * @return glow lines of all marked bonds
   */
  @Override
  public @NotNull IRenderingElement generate(final @NotNull IAtomContainer container,
      final @NotNull RendererModel model) {
    final ElementGroup group = new ElementGroup();
    final double stroke = BondDrawGeometry.stroke(font, model);
    // same width as the StandardGenerator outer glow
    final double width = stroke + 2 * model.get(StandardGenerator.OuterGlowWidth.class) * stroke;
    for (final IBond bond : container.bonds()) {
      if (!(bond.getProperty(GLOW_COLOR) instanceof Color color)) {
        continue;
      }
      final Point2d begin = bond.getBegin().getPoint2d();
      final Point2d end = bond.getEnd().getPoint2d();
      if (begin == null || end == null) {
        continue;
      }
      // follow the drawn bond line, which stops at atom labels
      final Point2d from = BondDrawGeometry.labelExit(bond.getBegin(), begin, end);
      final Point2d to = BondDrawGeometry.labelExit(bond.getEnd(), end, begin);
      group.add(new LineElement(from.x, from.y, to.x, to.y, width, color));
    }
    return group;
  }

  /**
   * @return no own parameters
   */
  @Override
  public @NotNull List<IGeneratorParameter<?>> getParameters() {
    return List.of();
  }
}
