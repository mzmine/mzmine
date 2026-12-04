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

package io.github.mzmine.datamodel.features.compoundannotations.pfas;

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

class PfasExplainedSignalsTest {

  private static final PfasMatchSettings SETTINGS = new PfasMatchSettings(
      new MZTolerance(0.003, 10), new MZTolerance(0.005, 5), 0.01);

  private static final String PFOA = "OC(=O)C(F)(F)C(F)(F)C(F)(F)C(F)(F)C(F)(F)C(F)(F)C(F)(F)F";

  /**
   * PFOA [M-H]-: the chain ion is rule-matched, C3F7- is a substructure, C2F5O- only a sub-formula
   * (no oxygen next to the CF2CF3 end), the 13C isotope of the chain ion is ignored and a noise
   * peak stays unexplained.
   */
  @Test
  void substructuresArePreferredAndCountedByMode() {
    final double[] mzs = {91.7220, 134.9875, 168.9894, 368.9766, 369.9800, 412.9664};
    final double[] intensities = {10, 5, 20, 100, 8, 500};
    final PfasExplainedSignals signals = PfasExplainedSignals.compute(mzs, intensities, 412.9664,
        FormulaUtils.parse("[C8F15O2]-"), Set.of(3), SETTINGS,
        targets -> StructureFragments.forTargets(StructureFragments.parse(PFOA),
            StructureFragmentOptions.PFAS, targets, true));
    final List<PfasExplainedSignals.SubFormulaPeak> peaks = signals.subFormulaPeaks();
    Assertions.assertEquals(List.of(1, 2),
        peaks.stream().map(PfasExplainedSignals.SubFormulaPeak::peakIndex).toList());
    Assertions.assertEquals(List.of("C6F10O", "C5F8O2"),
        peaks.stream().map(PfasExplainedSignals.SubFormulaPeak::lossFormula).toList());
    Assertions.assertEquals(List.of("C2F5O", "C3F7"),
        peaks.stream().map(PfasExplainedSignals.SubFormulaPeak::fragmentFormula).toList());
    Assertions.assertEquals(-1, peaks.getFirst().charge());
    Assertions.assertFalse(peaks.getFirst().isSubstructure());
    // C3F7: the CF3-CF2-CF2 end, cut off by one bond
    final StructureFragments.Match c3f7 = peaks.get(1).substructure();
    Assertions.assertNotNull(c3f7);
    Assertions.assertEquals(10, c3f7.atoms().size());
    Assertions.assertEquals(1, c3f7.cutBonds().size());
    Assertions.assertEquals(135, signals.totalIntensity());
    Assertions.assertEquals(100d / 135, signals.explained(PfasExplainedSignalsMode.RULES), 1e-9);
    Assertions.assertEquals(120d / 135,
        signals.explained(PfasExplainedSignalsMode.RULES_AND_SUBSTRUCTURES), 1e-9);
    Assertions.assertEquals(125d / 135, signals.explained(PfasExplainedSignalsMode.ALL), 1e-9);
  }

  /**
   * Rules-only mode uses the same peak exclusions and total intensity but never enumerates
   * formulas or builds the substructure index.
   */
  @Test
  void rulesOnlyModeSkipsTheSubFormulaSearch() {
    final double[] mzs = {91.7220, 134.9875, 168.9894, 368.9766, 369.9800, 412.9664};
    final double[] intensities = {10, 5, 20, 100, 8, 500};
    final PfasExplainedSignals signals = PfasExplainedSignals.compute(mzs, intensities, 412.9664,
        FormulaUtils.parse("[C8F15O2]-"), Set.of(3), SETTINGS, PfasExplainedSignalsMode.RULES,
        targets -> {
          throw new AssertionError("rules-only mode must not search substructures");
        });
    Assertions.assertTrue(signals.subFormulaPeaks().isEmpty());
    Assertions.assertEquals(135, signals.totalIntensity());
    Assertions.assertEquals(100d / 135, signals.explained(PfasExplainedSignalsMode.RULES), 1e-9);
  }

  @Test
  void nonPositiveTotalExplainsZeroInEveryMode() {
    for (final double total : new double[]{0, -1}) {
      final var signals = new PfasExplainedSignals(List.of(), 1, 0, 0, total, null);
      for (final PfasExplainedSignalsMode mode : PfasExplainedSignalsMode.values()) {
        Assertions.assertEquals(0d, signals.explained(mode));
      }
    }
  }

  @Test
  void hfEliminationOnlyAtFluorotelomerJunctions() {
    final StructureFragments pfoa = StructureFragments.of(PFOA, StructureFragmentOptions.PFAS);
    Assertions.assertNotNull(pfoa.find(Map.of("C", 3, "F", 7)));
    // no CH next to CF, so no HF elimination
    Assertions.assertNull(pfoa.find(Map.of("C", 3, "F", 5)));
    final StructureFragments fts = StructureFragments.of(
        "OS(=O)(=O)CCC(F)(F)C(F)(F)C(F)(F)C(F)(F)C(F)(F)C(F)(F)F", StructureFragmentOptions.PFAS);
    // One retained CH–CF junction supports one HF elimination.
    Assertions.assertNull(fts.find(Map.of("C", 8, "F", 9)));
    // [M-H-HF]- of the HF ladder: the intact molecule without a cut, minus HF and the acidic H
    final StructureFragments.Match ladder = fts.find(
        Map.of("C", 8, "H", 3, "F", 12, "O", 3, "S", 1));
    Assertions.assertNotNull(ladder);
    Assertions.assertTrue(ladder.cutBonds().isEmpty());
    Assertions.assertEquals(1, ladder.eliminated().get(NeutralElimination.HF));
    Assertions.assertEquals(1, ladder.hydrogenShift());
    Assertions.assertFalse(ladder.isHydrogenRearrangement(-1));
    Assertions.assertTrue(ladder.isHydrogenRearrangement(1));
  }

  @Test
  void structureIsOnlyParsedForSubFormulas() {
    final double[] mzs = {368.9766, 412.9664};
    final double[] intensities = {100, 500};
    PfasExplainedSignals.compute(mzs, intensities, 412.9664, FormulaUtils.parse("[C8F15O2]-"),
        Set.of(0), SETTINGS, targets -> {
          throw new AssertionError("no sub-formula, so no substructures needed");
        });
  }

  @Test
  void lossLabelsInsertTheLossAfterM() {
    Assertions.assertEquals("[M-CO2-H]⁻", PfasIonLabels.loss("[M-H]-", "CO2"));
    Assertions.assertEquals("[M-C2H7N]⁺", PfasIonLabels.loss("[M]+", "C2H7N"));
  }
}
