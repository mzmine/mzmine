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

package io.github.mzmine.modules.tools.msmsscore;

import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.util.FormulaUtils;
import io.mzio.fragmenter.StructureFragmentOptions;
import io.mzio.fragmenter.StructureFragments;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class SubstructureExplanationTest {

  private static final String PFOA = "OC(=O)C(F)(F)C(F)(F)C(F)(F)C(F)(F)C(F)(F)C(F)(F)C(F)(F)F";
  private static final MZTolerance TOL = new MZTolerance(.003, 10);
  private static final SignalFilter FILTER = new SignalFilter(new MZTolerance(.005, 5), .01, 5,
      true);

  @Test
  void explanatorySignalsKeepPeakIndicesAndIntensity() {
    final var result = SubstructureExplanation.compute(
        new double[]{91.7220, 134.9875, 168.9894, 368.9766, 369.9800, 412.9664},
        new double[]{10, 5, 20, 100, 8, 500}, 412.9664, FormulaUtils.parse("[C8F15O2]-"), Set.of(3),
        TOL, FILTER, PFOA, StructureFragmentOptions.DEFAULT, false);
    Assertions.assertEquals(List.of(1, 2, 3),
        result.signals().stream().map(SubstructureExplanation.Signal::peakIndex).toList());
    Assertions.assertEquals("C2F5O", result.signals().getFirst().fragmentFormula());
    Assertions.assertNull(result.signals().getFirst().match());
    final var chain = result.signals().get(1);
    Assertions.assertEquals("C3F7", chain.fragmentFormula());
    Assertions.assertEquals("C5F8O2", chain.lossFormula());
    Assertions.assertEquals(1, chain.match().cutBonds().size());
    Assertions.assertEquals(10, chain.match().atoms().size());
    Assertions.assertEquals(135, result.totalIntensity());
    Assertions.assertEquals(120d / 135,
        result.explained(ExplainedSignalsMode.PRE_EXPLAINED_AND_SUBSTRUCTURES));
    Assertions.assertEquals(125d / 135, result.explained(ExplainedSignalsMode.ALL));
  }

  @Test
  void noCandidateNeedsNoStructure() {
    final var result = SubstructureExplanation.compute(new double[]{368.9766, 412.9664},
        new double[]{100, 500}, 412.9664, FormulaUtils.parse("[C8F15O2]-"), Set.of(0), TOL, FILTER,
        _ -> {
          throw new AssertionError("Unexpected structure lookup");
        });
    Assertions.assertNull(result.fragments());
    Assertions.assertEquals(1d, result.explained(ExplainedSignalsMode.PRE_EXPLAINED));
    Assertions.assertNull(
        StructureFragments.of("C(", StructureFragmentOptions.DEFAULT).find("CH3"));
  }
}
