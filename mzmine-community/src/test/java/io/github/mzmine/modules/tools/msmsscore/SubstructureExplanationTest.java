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
import io.mzio.fragmenter.NeutralElimination;
import io.mzio.fragmenter.StructureFragmentOptions;
import io.mzio.fragmenter.StructureFragments;
import java.util.List;
import java.util.Map;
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
  void ambiguousPeakUsesStructuralEvidenceThenMassError() {
    // MassBank_NIST record 1471. Both compositions are inside 2 mDa at either m/z.
    final String smiles = "CCOC(=O)C1=CC=C(C=C1)OC(=O)CCCCCN=C(N)N";
    final var ion = FormulaUtils.parse("[C16H24N3O4]+");
    final double precursor = FormulaUtils.calculateMzRatio(ion);
    final double[] mzs = {86.07098, 86.07260};
    final double[] intensities = {2, 3};
    final var tolerance = new MZTolerance(.002, 10);
    final var structural = SubstructureExplanation.compute(mzs, intensities, precursor, ion,
        Set.of(), tolerance, FILTER, smiles, StructureFragmentOptions.DEFAULT, true);
    for (final var signal : structural.signals()) {
      Assertions.assertEquals("C3H8N3", signal.fragmentFormula());
      Assertions.assertEquals("C13H16O4", signal.lossFormula());
      Assertions.assertEquals(0, signal.match().hydrogenShift());
      Assertions.assertEquals(1, signal.match().cutBonds().size());
    }
    Assertions.assertEquals(5, structural.substructureIntensity());

    final var formulaOnly = SubstructureExplanation.compute(mzs, intensities, precursor, ion,
        Set.of(), tolerance, FILTER, null, StructureFragmentOptions.DEFAULT, true);
    Assertions.assertEquals(List.of("C3H8N3", "C5H10O"),
        formulaOnly.signals().stream().map(SubstructureExplanation.Signal::fragmentFormula)
            .toList());
    Assertions.assertEquals(5, formulaOnly.formulaIntensity());
  }

  @Test
  void isotopeLabelsFollowTheAtomsRetainedAndLost() {
    final var ion = FormulaUtils.parse("[C[13C]H7O]+");
    final double precursor = FormulaUtils.calculateMzRatio(ion);
    final double[] mzs = {precursor - FormulaUtils.calculateExactMass("CH4"),
        precursor - FormulaUtils.calculateExactMass("[13C]H4")};
    final var result = SubstructureExplanation.compute(mzs, new double[]{1, 1}, precursor, ion,
        Set.of(), TOL, FILTER, "C[13CH2]O", StructureFragmentOptions.DEFAULT, false);
    Assertions.assertEquals(List.of("[13]CH3O", "CH3O"),
        result.signals().stream().map(SubstructureExplanation.Signal::fragmentFormula).toList());
    Assertions.assertEquals(List.of("CH4", "[13]CH4"),
        result.signals().stream().map(SubstructureExplanation.Signal::lossFormula).toList());
    Assertions.assertEquals(2, result.substructureIntensity());
    Assertions.assertEquals(precursor, FormulaUtils.calculateMzRatio(ion));
  }

  @Test
  void eliminationCountPrecedesHydrogenRearrangementAndMassError() {
    final var fragment = FormulaUtils.parse("C");
    final var closer = new SubstructureExplanation.Candidate(Map.of("C", 1), fragment,
        FormulaUtils.parse("H2O"), 0);
    final var farther = new SubstructureExplanation.Candidate(Map.of("C", 1), fragment,
        FormulaUtils.parse("HF"), .001);
    final var oneLoss = new StructureFragments.Match(List.of(), List.of(),
        Map.of(NeutralElimination.HF, 1), 2);
    final var twoLosses = new StructureFragments.Match(List.of(), List.of(),
        Map.of(NeutralElimination.H2O, 2), 0);
    final var index = StructureFragments.of("C", StructureFragmentOptions.DEFAULT);
    Assertions.assertTrue(farther.preferredTo(closer, oneLoss, twoLosses, 1, index));
    Assertions.assertFalse(closer.preferredTo(farther, twoLosses, oneLoss, 1, index));
  }

  @Test
  void equallyPlausibleStructuresUseMassErrorBeforeCutCount() {
    final var fragment = FormulaUtils.parse("C");
    final var closer = new SubstructureExplanation.Candidate(Map.of("C", 1), fragment,
        FormulaUtils.parse("CH4"), .0001);
    final var farther = new SubstructureExplanation.Candidate(Map.of("C", 1), fragment,
        FormulaUtils.parse("O"), .001);
    final var protonated = new StructureFragments.Match(List.of(), List.of(0, 1), Map.of(), -1);
    final var unshifted = new StructureFragments.Match(List.of(), List.of(0), Map.of(), 0);
    final var index = StructureFragments.of("CCC", StructureFragmentOptions.DEFAULT);
    Assertions.assertTrue(closer.preferredTo(farther, protonated, unshifted, 1, index));
    Assertions.assertFalse(farther.preferredTo(closer, unshifted, protonated, 1, index));
  }

  @Test
  void equalMassErrorAndCutCountPreferIntactRing() {
    final var parent = StructureFragments.parse("C1CCCCC1OC");
    final var ringFormula = Map.of("C", 1, "H", 2);
    final var chainFormula = Map.of("O", 1);
    final var index = StructureFragments.forTargets(parent, StructureFragmentOptions.DEFAULT,
        Set.of(ringFormula, chainFormula), true);
    final var ring = index.find(ringFormula);
    final var chain = index.find(chainFormula);
    Assertions.assertNotNull(ring);
    Assertions.assertNotNull(chain);
    Assertions.assertEquals(ring.cutBonds().size(), chain.cutBonds().size());
    final var ringCandidate = new SubstructureExplanation.Candidate(ringFormula,
        FormulaUtils.parse("CH2"), FormulaUtils.parse("CH4"), 0);
    final var chainCandidate = new SubstructureExplanation.Candidate(chainFormula,
        FormulaUtils.parse("O"), FormulaUtils.parse("O2"), 0);
    Assertions.assertTrue(chainCandidate.preferredTo(ringCandidate, chain, ring, 1, index));
    Assertions.assertFalse(ringCandidate.preferredTo(chainCandidate, ring, chain, 1, index));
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
