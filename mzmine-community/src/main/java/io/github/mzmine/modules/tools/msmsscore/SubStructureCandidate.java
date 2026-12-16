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

import io.github.mzmine.util.FormulaUtils;
import io.mzio.fragmenter.StructureFragments;
import java.util.Map;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.openscience.cdk.interfaces.IMolecularFormula;

record SubStructureCandidate(@NotNull Map<String, Integer> counts,
                             @NotNull IMolecularFormula fragment, @NotNull IMolecularFormula loss,
                             double massError) {

  /**
   * @param precursor    precursor ion with exact isotopes
   * @param loss         candidate neutral loss with exact isotope masses from the formula
   *                     generator
   * @param observedLoss difference between theoretical precursor m/z and measured fragment m/z
   * @return fragment composition, neutral-loss formula and absolute mass error in Da
   */
  static @NotNull SubStructureCandidate fromLoss(final @NotNull IMolecularFormula precursor,
      final @NotNull IMolecularFormula loss, final double observedLoss) {
    // The generator bounds every loss isotope by its count in this precursor.
    final IMolecularFormula fragment = FormulaUtils.subtractFormula(precursor, loss, true)
        .orElseThrow();
    return new SubStructureCandidate(Map.copyOf(StructureFragments.elementCounts(fragment)),
        fragment, loss, Math.abs(observedLoss - FormulaUtils.getMonoisotopicMass(loss)));
  }

  /**
   * @param other      competing formula for the same peak
   * @param match      structural evidence for this formula
   * @param otherMatch structural evidence for the competing formula
   * @param charge     signed precursor charge
   * @param index      parent structure used to compare the matched bond cuts
   * @return whether this formula is preferred within the peak's mass tolerance
   */
  boolean preferredTo(final @NotNull SubStructureCandidate other,
      final StructureFragments.@Nullable Match match,
      final StructureFragments.@Nullable Match otherMatch, final int charge,
      final @NotNull StructureFragments index) {
    if ((match == null) != (otherMatch == null)) {
      return match != null;
    }
    // decision: prefer fewer eliminations and ordinary charge transfer within the mass window.
    if (match != null && otherMatch != null) {
      final int losses = Integer.compare(match.losses(), otherMatch.losses());
      if (losses != 0) {
        return losses < 0;
      }
      final boolean rearranged = match.isHydrogenRearrangement(charge);
      if (rearranged != otherMatch.isHydrogenRearrangement(charge)) {
        return !rearranged;
      }
    }
    final int error = Double.compare(massError, other.massError);
    if (error != 0) {
      return error < 0;
    }
    if (match != null && otherMatch != null) {
      final int cuts = index.compareCuts(match, otherMatch);
      if (cuts != 0) {
        return cuts < 0;
      }
    }
    return FormulaUtils.getFormulaString(loss, false)
        .compareTo(FormulaUtils.getFormulaString(other.loss, false)) < 0;
  }
}
