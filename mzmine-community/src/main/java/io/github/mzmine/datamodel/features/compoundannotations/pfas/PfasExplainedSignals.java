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

import io.github.mzmine.modules.tools.msmsscore.ExplainedSignalsMode;
import io.github.mzmine.modules.tools.msmsscore.SignalFilter;
import io.github.mzmine.modules.tools.msmsscore.SubstructureExplanation;
import io.github.mzmine.modules.tools.msmsscore.SubstructureExplanation.FragmentEvidence;
import io.github.mzmine.util.FormulaUtils;
import io.mzio.fragmenter.StructureFragments;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.openscience.cdk.interfaces.IMolecularFormula;

/**
 * Intensity of an MS2 spectrum explained by rule-matched peaks and by sub-formulas of the precursor
 * ion. Sub-formulas are only searched for the peaks that rules left unexplained, as a neutral loss
 * from the precursor ion; a sub-formula that is also a substructure of the structure is preferred.
 * Peaks in the precursor window, peaks less than 5 Da below the precursor and 13C isotope peaks
 * count neither as explained nor in the total, unless a rule matched them.
 *
 * @param subFormulaPeaks       peaks explained by a sub-formula of the precursor ion
 * @param ruleIntensity         intensity of rule-matched peaks
 * @param substructureIntensity intensity of sub-formula peaks that are a substructure
 * @param formulaIntensity      intensity of sub-formula peaks without a fitting substructure
 * @param totalIntensity        intensity of all counted peaks
 * @param fragments             substructure index, null if no peak needed it
 */
public record PfasExplainedSignals(@NotNull List<SubFormulaPeak> subFormulaPeaks,
                                   double ruleIntensity, double substructureIntensity,
                                   double formulaIntensity, double totalIntensity,
                                   @Nullable StructureFragments fragments) {

  private static final double MIN_LOSS = 5;

  public PfasExplainedSignals {
    subFormulaPeaks = List.copyOf(subFormulaPeaks);
  }

  /**
   * A peak explained by a neutral loss from the precursor ion.
   *
   * @param peakIndex    index of the peak in the spectrum
   * @param mz           observed m/z
   * @param intensity    observed intensity
   * @param fragmentFormula fragment ion formula without charge, precursor ion minus the loss
   * @param charge          fragment ion charge, the precursor ion charge
   * @param lossFormula     neutral loss from the precursor ion
   * @param substructure    substructure of the annotated structure that explains the fragment, or
   *                        null
   */
  public record SubFormulaPeak(int peakIndex, double mz, double intensity,
                               @NotNull String fragmentFormula, int charge,
                               @NotNull String lossFormula,
                               StructureFragments.@Nullable Match substructure) {

    /**
     * @return true if a substructure explains the fragment
     */
    public boolean isSubstructure() {
      return substructure != null;
    }
  }

  /**
   * @param mode signals that count as explained
   * @return explained fraction of the total intensity
   */
  public double explained(final @NotNull PfasExplainedSignalsMode mode) {
    final ExplainedSignalsMode sharedMode = switch (mode) {
      case RULES -> ExplainedSignalsMode.PRE_EXPLAINED;
      case RULES_AND_SUBSTRUCTURES -> ExplainedSignalsMode.PRE_EXPLAINED_AND_SUBSTRUCTURES;
      case ALL -> ExplainedSignalsMode.ALL;
    };
    return sharedMode.explainedFraction(ruleIntensity, substructureIntensity, formulaIntensity,
        Math.max(0, totalIntensity));
  }

  /**
   * @param mzs         observed m/z values
   * @param intensities observed intensities
   * @param precursorMz calculated precursor m/z
   * @param ionFormula  precursor ion formula with charge
   * @param rulePeaks   indices of peaks matched by rules
   * @param settings    matching settings of the annotation run
   * @param fragments   builds the index for the observed candidate compositions on demand
   * @return explained intensity of rules, substructures and sub-formulas
   */
  public static @NotNull PfasExplainedSignals compute(final double @NotNull [] mzs,
      final double @NotNull [] intensities, final double precursorMz,
      final @NotNull IMolecularFormula ionFormula, final @NotNull Set<Integer> rulePeaks,
      final @NotNull PfasMatchSettings settings,
      final @NotNull Function<Set<Map<String, Integer>>, StructureFragments> fragments) {
    return compute(mzs, intensities, precursorMz, ionFormula, rulePeaks, settings,
        PfasExplainedSignalsMode.ALL, fragments);
  }

  /**
   * @param mzs         observed m/z values
   * @param intensities observed intensities
   * @param precursorMz calculated precursor m/z
   * @param ionFormula  precursor ion formula with charge
   * @param rulePeaks   indices of peaks matched by rules
   * @param settings    matching settings of the annotation run
   * @param mode        signals that are needed; {@link PfasExplainedSignalsMode#RULES} skips the
   *                    sub-formula and substructure search, only the rule share is computed
   * @param fragments   builds the index for the observed candidate compositions on demand
   * @return explained intensity of rules and, unless only rules are needed, substructures and
   * sub-formulas
   */
  public static @NotNull PfasExplainedSignals compute(final double @NotNull [] mzs,
      final double @NotNull [] intensities, final double precursorMz,
      final @NotNull IMolecularFormula ionFormula, final @NotNull Set<Integer> rulePeaks,
      final @NotNull PfasMatchSettings settings, final @NotNull PfasExplainedSignalsMode mode,
      final @NotNull Function<Set<Map<String, Integer>>, StructureFragments> fragments) {
    final var filter = new SignalFilter(settings.precursorTolerance(),
        settings.minRelativeIntensity(), MIN_LOSS, true);
    // Loss mass from a precursor/fragment m/z difference is defined here for singly charged ions.
    if (mode == PfasExplainedSignalsMode.RULES || Math.abs(FormulaUtils.getCharge(ionFormula)) != 1) {
      double total = 0;
      double rules = 0;
      for (int i = 0; i < mzs.length; i++) {
        final boolean matched = rulePeaks.contains(i);
        if (filter.includesPeak(mzs, intensities, i, precursorMz, matched,
            settings.fragmentTolerance())) {
          total += intensities[i];
          if (matched) {
            rules += intensities[i];
          }
        }
      }
      return new PfasExplainedSignals(List.of(), rules, 0, 0, total, null);
    }
    final var result = SubstructureExplanation.compute(mzs, intensities, precursorMz, ionFormula,
        rulePeaks, settings.fragmentTolerance(), filter, fragments);
    final var peaks = result.signals().stream()
        .filter(s -> s.evidence() != FragmentEvidence.PRE_EXPLAINED)
        .map(s -> new SubFormulaPeak(s.peakIndex(), s.mz(), s.intensity(), s.fragmentFormula(),
            result.charge(), s.lossFormula(), s.match())).toList();
    return new PfasExplainedSignals(peaks, result.preExplainedIntensity(),
        result.substructureIntensity(), result.formulaIntensity(), result.totalIntensity(),
        result.fragments());
  }
}
