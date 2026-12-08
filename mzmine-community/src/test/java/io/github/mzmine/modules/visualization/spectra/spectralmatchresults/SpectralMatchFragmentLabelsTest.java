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

import io.github.mzmine.modules.visualization.molstructure.StructureRenderService;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.openscience.cdk.interfaces.IAtom;
import org.openscience.cdk.interfaces.IAtomContainer;
import org.openscience.cdk.interfaces.IElement;
import org.openscience.cdk.layout.StructureDiagramGenerator;
import org.openscience.cdk.renderer.RendererModel;
import org.openscience.cdk.renderer.SymbolVisibility;
import org.openscience.cdk.renderer.generators.standard.StandardGenerator;
import org.openscience.cdk.silent.SilentChemObjectBuilder;
import org.openscience.cdk.smiles.SmilesParser;
import org.openscience.cdk.tools.manipulator.AtomContainerManipulator;

class SpectralMatchFragmentLabelsTest {

  @Test
  void cleavedCarbonsAreDrawnAsPlainVertices() throws Exception {
    // pantothenic acid, fragment left of the bond to the amide carbonyl
    final IAtomContainer parent = new SmilesParser(
        SilentChemObjectBuilder.getInstance()).parseSmiles("CC(C)(CO)C(C(=O)NCCC(=O)O)O");
    new StructureDiagramGenerator().generateCoordinates(parent);
    final IAtomContainer fragment = AtomContainerManipulator.extractSubstructure(parent, 0, 1, 2, 3,
        4, 5, 14);
    final RendererModel model = StructureRenderService.createRenderer(StructureRenderService.FONT)
        .getRenderer2DModel();
    final SymbolVisibility visibility = model.get(StandardGenerator.Visibility.class);
    // the cleaved carbon keeps its parent hydrogen and shows as CH
    Assertions.assertEquals(1, visibleCarbons(fragment, visibility, model));

    SpectralMatchFragmentLabels.hideCarbonSymbols(fragment);

    Assertions.assertEquals(0, visibleCarbons(fragment, visibility, model));
    // both hydroxy groups keep their hydrogen
    Assertions.assertEquals(2, fragment.getAtomCount() - countCarbons(fragment));
    for (final IAtom atom : fragment.atoms()) {
      if (atom.getAtomicNumber() == IElement.O) {
        Assertions.assertEquals(1, atom.getImplicitHydrogenCount());
      }
    }
  }

  /**
   * @param fragment   substructure with 2D coordinates
   * @param visibility symbol visibility of the structure renderer
   * @param model      renderer settings
   * @return number of carbons drawn with their symbol
   */
  private static int visibleCarbons(final @NotNull IAtomContainer fragment,
      final @NotNull SymbolVisibility visibility, final @NotNull RendererModel model) {
    int count = 0;
    for (final IAtom atom : fragment.atoms()) {
      if (atom.getAtomicNumber() == IElement.C && visibility.visible(atom,
          fragment.getConnectedBondsList(atom), model)) {
        count++;
      }
    }
    return count;
  }

  /**
   * @param fragment substructure
   * @return number of carbon atoms
   */
  private static int countCarbons(final @NotNull IAtomContainer fragment) {
    int count = 0;
    for (final IAtom atom : fragment.atoms()) {
      if (atom.getAtomicNumber() == IElement.C) {
        count++;
      }
    }
    return count;
  }
}
