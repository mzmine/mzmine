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
import java.util.stream.StreamSupport;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openscience.cdk.interfaces.IAtom;
import org.openscience.cdk.interfaces.IAtomContainer;
import org.openscience.cdk.renderer.generators.standard.StandardGenerator;

class CleavageMarkGeneratorTest {

  private static final Color MARK = new Color(220, 30, 30);

  /**
   * @param fragment ion formula of either side of the pantothenic acid amide bond
   */
  @ParameterizedTest
  @ValueSource(strings = {"C3H8NO2", "C6H11O3"})
  void cutBondsAreDrawnAsCleavageMarks(final @NotNull String fragment) {
    final var index = StructureFragments.of("CC(C)(CO)C(C(=O)NCCC(=O)O)O",
        StructureFragmentOptions.DEFAULT);
    final var renderer = StructureHighlights.createGlowRenderer();
    renderer.prepareStructure2D(index.molecule());
    final var match = index.find(fragment);
    Assertions.assertNotNull(match);
    Assertions.assertFalse(match.cutBonds().isEmpty());

    final var highlighted = StructureHighlights.highlight(index.molecule(), match, Color.BLUE);
    for (final int bondIndex : match.cutBonds()) {
      final var bond = highlighted.getBond(bondIndex);
      final IAtom retained = bond.getProperty(CleavageMarkGenerator.RETAINED_ATOM);
      Assertions.assertTrue(match.atoms().contains(highlighted.indexOf(retained)));
      Assertions.assertNull(bond.getProperty(StandardGenerator.HIGHLIGHT_COLOR));
    }
    Assertions.assertEquals(match.cutBonds().size(),
        StreamSupport.stream(highlighted.bonds().spliterator(), false)
            .filter(b -> b.getProperty(CleavageMarkGenerator.RETAINED_ATOM) != null).count());

    Assertions.assertTrue(markPixels(renderer, highlighted) > 20);
    Assertions.assertEquals(0, markPixels(renderer, index.molecule()));
  }

  /**
   * @param renderer renderer with the cleavage mark generator
   * @param molecule structure with 2D coordinates
   * @return number of pixels in the mark color
   */
  private static int markPixels(final @NotNull Structure2DRenderer renderer,
      final @NotNull IAtomContainer molecule) {
    final var image = new BufferedImage(500, 300, BufferedImage.TYPE_INT_RGB);
    final Graphics2D g2 = image.createGraphics();
    renderer.drawStructure(g2, image.getWidth(), image.getHeight(), molecule,
        Structure2DRenderConfig.DEFAULT_CONFIG.multiplyZoom(2));
    g2.dispose();
    int count = 0;
    for (int y = 0; y < image.getHeight(); y++) {
      for (int x = 0; x < image.getWidth(); x++) {
        if (image.getRGB(x, y) == MARK.getRGB()) {
          count++;
        }
      }
    }
    return count;
  }
}
