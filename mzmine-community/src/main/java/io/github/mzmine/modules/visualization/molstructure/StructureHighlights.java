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

import io.mzio.fragmenter.StructureFragments;
import java.awt.Color;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jetbrains.annotations.NotNull;
import org.openscience.cdk.interfaces.IAtom;
import org.openscience.cdk.interfaces.IAtomContainer;
import org.openscience.cdk.interfaces.IBond;
import org.openscience.cdk.renderer.generators.standard.StandardGenerator;

/**
 * Fragment depiction on a copy of the indexed parent structure.
 */
public final class StructureHighlights {

  private static final Color CUT_BOND_COLOR = new Color(220, 30, 30);
  private static final double GLOW_OPACITY = 0.45;

  private StructureHighlights() {
  }

  /**
   * @return an independent renderer for a Structure2DComponent that draws highlights as outer
   * glow and cut bonds as cleavage marks
   */
  public static @NotNull Structure2DRenderer createGlowRenderer() {
    final Structure2DRenderer renderer = new Structure2DRenderer(StructureRenderService.FONT,
        List.of(new CleavageMarkGenerator(StructureRenderService.FONT, CUT_BOND_COLOR)));
    renderer.getRenderer2DModel()
        .set(StandardGenerator.Highlighting.class, StandardGenerator.HighlightStyle.OuterGlow);
    renderer.getRenderer2DModel().set(StandardGenerator.OuterGlowWidth.class, 4d);
    return renderer;
  }

  /**
   * @param molecule structure the match indices refer to, see
   *                 {@link StructureFragments#molecule()}
   * @param match    substructure of a peak
   * @param color    color of the selected peak's dataset
   * @return a copy of the structure with the substructure highlighted and the cut bonds marked for
   * the {@link CleavageMarkGenerator}
   */
  public static @NotNull IAtomContainer highlight(final @NotNull IAtomContainer molecule,
      final @NotNull StructureFragments.Match match, final @NotNull Color color) {
    final IAtomContainer copy;
    try {
      copy = molecule.clone();
    } catch (CloneNotSupportedException e) {
      return molecule;
    }
    final Color glow = glowColor(color);
    final Set<IAtom> atoms = new HashSet<>();
    for (final int index : match.atoms()) {
      final IAtom atom = copy.getAtom(index);
      atom.setProperty(StandardGenerator.HIGHLIGHT_COLOR, glow);
      atoms.add(atom);
    }
    for (final IBond bond : copy.bonds()) {
      if (atoms.contains(bond.getBegin()) && atoms.contains(bond.getEnd())) {
        bond.setProperty(StandardGenerator.HIGHLIGHT_COLOR, glow);
      }
    }
    for (final int index : match.cutBonds()) {
      final IBond bond = copy.getBond(index);
      // cut bonds link one fragment atom to the lost part
      bond.setProperty(CleavageMarkGenerator.RETAINED_ATOM,
          atoms.contains(bond.getBegin()) ? bond.getBegin() : bond.getEnd());
    }
    return copy;
  }

  /**
   * @param color highlight color
   * @return the color blended with the white background. decision: no alpha, the glow shapes of
   * atoms and bonds overlap and would darken at every junction
   */
  public static @NotNull Color glowColor(final @NotNull Color color) {
    return new Color(blend(color.getRed()), blend(color.getGreen()), blend(color.getBlue()));
  }

  /**
   * @param channel color channel 0-255
   * @return the channel blended with white
   */
  private static int blend(final int channel) {
    return (int) Math.round(channel * GLOW_OPACITY + 255 * (1 - GLOW_OPACITY));
  }
}

