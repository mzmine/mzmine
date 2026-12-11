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

import io.mzio.fragmenter.StructureFragmentOptions;
import io.mzio.fragmenter.StructureFragments;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import javax.vecmath.Point2d;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.openscience.cdk.interfaces.IAtom;
import org.openscience.cdk.interfaces.IAtomContainer;
import org.openscience.cdk.interfaces.IBond;
import org.openscience.cdk.renderer.generators.standard.StandardGenerator;

class StructureHighlightsTest {

  private static final Color MARK = new Color(220, 30, 30);
  private static final Color RETAINED = Color.BLUE;

  /**
   * @param substructure substructure highlight style
   * @param cutBonds     cut bond highlight style
   */
  @ParameterizedTest
  @CsvSource({"GREY_OUT_LOSSES, CLEAVAGE_MARKS", "GREY_OUT_LOSSES, HIGHLIGHT_BONDS",
      "HIGHLIGHT_REMAINING, CLEAVAGE_MARKS", "HIGHLIGHT_REMAINING, HIGHLIGHT_BONDS"})
  void highlightsFollowTheConfig(final @NotNull SubstructureHighlight substructure,
      final @NotNull CutBondHighlight cutBonds) {
    final var index = StructureFragments.of("CC(C)(CO)C(C(=O)NCCC(=O)O)O",
        StructureFragmentOptions.DEFAULT);
    final var renderer = StructureHighlights.createFragmentRenderer();
    renderer.prepareStructure2D(index.molecule());
    // amide bond cleavage, the cut bond is a single bond without labels in its middle
    final var match = index.find("C3H8NO2");
    Assertions.assertNotNull(match);
    Assertions.assertEquals(1, match.cutBonds().size());
    final var config = Structure2DRenderConfig.DEFAULT_CONFIG.multiplyZoom(2)
        .withHighlights(substructure, cutBonds);

    final var highlighted = StructureHighlights.highlight(index.molecule(), match, config,
        RETAINED);
    final Color glow = StructureHighlights.glowColor(RETAINED);
    for (int i = 0; i < highlighted.getAtomCount(); i++) {
      Assertions.assertEquals(expected(substructure, match.atoms().contains(i), glow),
          highlighted.getAtom(i).getProperty(StandardGenerator.HIGHLIGHT_COLOR));
    }
    for (final IBond bond : highlighted.bonds()) {
      final boolean retained =
          match.atoms().contains(highlighted.indexOf(bond.getBegin())) && match.atoms()
              .contains(highlighted.indexOf(bond.getEnd()));
      Assertions.assertEquals(expected(substructure, retained, glow),
          bond.getProperty(StandardGenerator.HIGHLIGHT_COLOR));
    }

    final IBond cut = highlighted.getBond(match.cutBonds().getFirst());
    final IAtom kept = cut.getProperty(CleavageMarkGenerator.RETAINED_ATOM);
    final Color cutGlow = cut.getProperty(CutBondGlowGenerator.GLOW_COLOR);
    switch (cutBonds) {
      case CLEAVAGE_MARKS -> {
        Assertions.assertNotNull(kept);
        Assertions.assertTrue(match.atoms().contains(highlighted.indexOf(kept)));
        Assertions.assertNull(cutGlow);
      }
      case HIGHLIGHT_BONDS -> {
        Assertions.assertNull(kept);
        Assertions.assertNotNull(cutGlow);
      }
    }

    final BufferedImage image = render(renderer, highlighted, config);
    Assertions.assertEquals(cutBonds == CutBondHighlight.CLEAVAGE_MARKS, pixels(image, MARK) > 20);
    final Color substructureColor = switch (substructure) {
      case GREY_OUT_LOSSES -> StructureHighlights.LOST_COLOR;
      case HIGHLIGHT_REMAINING -> glow;
    };
    Assertions.assertTrue(pixels(image, substructureColor) > 10);
    if (cutGlow != null) {
      Assertions.assertTrue(pixels(image, cutGlow) > 50);
      // the glow is painted behind the bond
      final Point2d begin = cut.getBegin().getPoint2d();
      final Point2d end = cut.getEnd().getPoint2d();
      final Point2d middle = renderer.toScreenCoordinates((begin.x + end.x) / 2,
          (begin.y + end.y) / 2);
      final Color bondColor = switch (substructure) {
        case GREY_OUT_LOSSES -> StructureHighlights.LOST_COLOR;
        case HIGHLIGHT_REMAINING -> Color.BLACK;
      };
      Assertions.assertEquals(bondColor.getRGB(),
          image.getRGB((int) Math.round(middle.x), (int) Math.round(middle.y)));
    }
  }

  /**
   * @param substructure substructure highlight style
   * @param retained     whether the atom or bond is part of the substructure
   * @param glow         glow color of the remaining substructure
   * @return the expected highlight color
   */
  private static @Nullable Color expected(final @NotNull SubstructureHighlight substructure,
      final boolean retained, final @NotNull Color glow) {
    return switch (substructure) {
      case GREY_OUT_LOSSES -> retained ? null : StructureHighlights.LOST_COLOR;
      case HIGHLIGHT_REMAINING -> retained ? glow : null;
    };
  }

  /**
   * @param renderer fragment renderer
   * @param molecule highlighted structure with 2D coordinates
   * @param config   render config with the highlight styles
   * @return the depiction without anti-aliasing
   */
  private static @NotNull BufferedImage render(final @NotNull Structure2DRenderer renderer,
      final @NotNull IAtomContainer molecule, final @NotNull Structure2DRenderConfig config) {
    final var image = new BufferedImage(500, 300, BufferedImage.TYPE_INT_RGB);
    final Graphics2D g2 = image.createGraphics();
    renderer.drawStructure(g2, image.getWidth(), image.getHeight(), molecule, config);
    g2.dispose();
    return image;
  }

  /**
   * @param image rendered structure
   * @param color requested pixel color
   * @return number of pixels in that color
   */
  private static int pixels(final @NotNull BufferedImage image, final @NotNull Color color) {
    int count = 0;
    for (final int rgb : image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0,
        image.getWidth())) {
      if (rgb == color.getRGB()) {
        count++;
      }
    }
    return count;
  }
}
