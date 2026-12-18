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
 * Fragment depiction on a copy of the indexed parent structure, see {@link SubstructureHighlight}
 * and {@link CutBondHighlight} for the styles.
 */
public final class StructureHighlights {

  /**
   * Atom and bond color of the lost part for {@link SubstructureHighlight#GREY_OUT_LOSSES}.
   */
  public static final Color LOST_COLOR = new Color(0xBDBDBD);
  private static final Color CUT_BOND_COLOR = new Color(220, 30, 30);
  private static final double GLOW_OPACITY = 0.45;
  private static final double GLOW_WIDTH = 4;

  private StructureHighlights() {
  }

  /**
   * @return an independent renderer for a Structure2DComponent that draws all highlight styles of
   * {@link #highlight(IAtomContainer, StructureFragments.Match, Structure2DRenderConfig, Color)}
   */
  public static @NotNull Structure2DRenderer createFragmentRenderer() {
    final Structure2DRenderer renderer = new Structure2DRenderer(StructureRenderService.FONT,
        List.of(new CutBondGlowGenerator(StructureRenderService.FONT)),
        List.of(new CleavageMarkGenerator(StructureRenderService.FONT, CUT_BOND_COLOR)));
    renderer.getRenderer2DModel().set(StandardGenerator.OuterGlowWidth.class, GLOW_WIDTH);
    return renderer;
  }

  /**
   * @param molecule      structure the match indices refer to, see
   *                      {@link StructureFragments#molecule()}
   * @param match         substructure of a peak
   * @param config        highlight styles. assumption: the structure is drawn with the same
   *                      {@link Structure2DRenderConfig#substructureHighlight()}, which sets the
   *                      matching CDK highlight style
   * @param retainedColor glow color for {@link SubstructureHighlight#HIGHLIGHT_REMAINING}, e.g.,
   *                      the color of the selected peak's dataset
   * @return a copy of the structure with the highlight colors set and the cut bonds marked for the
   * {@link CleavageMarkGenerator} or the {@link CutBondGlowGenerator}
   */
  public static @NotNull IAtomContainer highlight(final @NotNull IAtomContainer molecule,
      final @NotNull StructureFragments.Match match, final @NotNull Structure2DRenderConfig config,
      final @NotNull Color retainedColor) {
    final IAtomContainer copy;
    try {
      copy = molecule.clone();
    } catch (CloneNotSupportedException e) {
      return molecule;
    }
    final Set<IAtom> atoms = new HashSet<>();
    for (final int index : match.atoms()) {
      atoms.add(copy.getAtom(index));
    }
    switch (config.substructureHighlight()) {
      case GREY_OUT_LOSSES -> {
        for (final IAtom atom : copy.atoms()) {
          if (!atoms.contains(atom)) {
            atom.setProperty(StandardGenerator.HIGHLIGHT_COLOR, LOST_COLOR);
          }
        }
        for (final IBond bond : copy.bonds()) {
          // decision: cut bonds belong to the lost part
          if (!atoms.contains(bond.getBegin()) || !atoms.contains(bond.getEnd())) {
            bond.setProperty(StandardGenerator.HIGHLIGHT_COLOR, LOST_COLOR);
          }
        }
      }
      case HIGHLIGHT_REMAINING -> {
        final Color glow = glowColor(retainedColor);
        for (final IAtom atom : atoms) {
          atom.setProperty(StandardGenerator.HIGHLIGHT_COLOR, glow);
        }
        for (final IBond bond : copy.bonds()) {
          if (atoms.contains(bond.getBegin()) && atoms.contains(bond.getEnd())) {
            bond.setProperty(StandardGenerator.HIGHLIGHT_COLOR, glow);
          }
        }
      }
    }
    final Color cutGlow = glowColor(CUT_BOND_COLOR);
    for (final int index : match.cutBonds()) {
      final IBond bond = copy.getBond(index);
      switch (config.cutBondHighlight()) {
        // cut bonds link one fragment atom to the lost part
        case CLEAVAGE_MARKS -> bond.setProperty(CleavageMarkGenerator.RETAINED_ATOM,
            atoms.contains(bond.getBegin()) ? bond.getBegin() : bond.getEnd());
        case HIGHLIGHT_BONDS -> bond.setProperty(CutBondGlowGenerator.GLOW_COLOR, cutGlow);
      }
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

