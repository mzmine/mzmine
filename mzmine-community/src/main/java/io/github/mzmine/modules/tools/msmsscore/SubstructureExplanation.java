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

import com.google.common.collect.Range;
import io.github.mzmine.modules.tools.isotopeprediction.IsotopePatternCalculator;
import io.github.mzmine.parameters.parametertypes.tolerances.MZTolerance;
import io.github.mzmine.util.FormulaUtils;
import io.mzio.fragmenter.StructureFragmentOptions;
import io.mzio.fragmenter.StructureFragments;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.openscience.cdk.formula.MolecularFormulaGenerator;
import org.openscience.cdk.formula.MolecularFormulaRange;
import org.openscience.cdk.interfaces.IIsotope;
import org.openscience.cdk.interfaces.IMolecularFormula;
import org.openscience.cdk.silent.SilentChemObjectBuilder;

/**
 * Per-peak evidence and intensity sums for a singly charged precursor ion.
 */
public record SubstructureExplanation(@NotNull List<SubStructureSignal> signals, int charge,
                                      double preExplainedIntensity, double substructureIntensity,
                                      double formulaIntensity, double totalIntensity,
                                      @Nullable StructureFragments fragments) {

  public SubstructureExplanation {
    signals = List.copyOf(signals);
  }

  /**
   * Explain the supplied spectrum using only fragment compositions compatible with observed peaks.
   *
   * @param mzs          observed fragment m/z values in spectrum order
   * @param intensities  observed intensities paired with {@code mzs} by index
   * @param precursorMz  theoretical m/z of the precursor ion
   * @param ionFormula   singly charged precursor formula including its charge carrier
   * @param preExplained indices of peaks already explained by the caller
   * @param tolerance    fragment m/z tolerance
   * @param filter       criteria for peak eligibility and candidate generation
   * @param smiles       parent structure, or null for formula-only assignments
   * @param options      bond-cut and neutral-elimination settings
   * @param ringCuts     whether the fragmenter may cut ring bonds
   * @return peak assignments in the order of the input arrays
   */
  public static @NotNull SubstructureExplanation compute(final double @NotNull [] mzs,
      final double @NotNull [] intensities, final double precursorMz,
      final @NotNull IMolecularFormula ionFormula, final @NotNull Set<Integer> preExplained,
      final @NotNull MZTolerance tolerance, final @NotNull SignalFilter filter,
      final @Nullable String smiles, final @NotNull StructureFragmentOptions options,
      final boolean ringCuts) {
    return compute(mzs, intensities, precursorMz, ionFormula, preExplained, tolerance, filter,
        targets -> StructureFragments.forTargets(StructureFragments.parse(smiles), options, targets,
            ringCuts));
  }

  /**
   * @param mzs          observed m/z values, paired with intensities by index
   * @param intensities  observed intensities
   * @param precursorMz  theoretical m/z of ionFormula
   * @param ionFormula   singly charged precursor composition including its charge carrier
   * @param preExplained peaks already explained by the caller
   * @param tolerance    fragment mass tolerance
   * @param filter       signal eligibility criteria
   * @param fragmenter   builds an index for the distinct observed candidate formulas, on demand
   * @return evidence for each explained peak and intensity sums over eligible peaks
   */
  public static @NotNull SubstructureExplanation compute(final double @NotNull [] mzs,
      final double @NotNull [] intensities, final double precursorMz,
      final @NotNull IMolecularFormula ionFormula, final @NotNull Set<Integer> preExplained,
      final @NotNull MZTolerance tolerance, final @NotNull SignalFilter filter,
      final @NotNull Function<Set<Map<String, Integer>>, StructureFragments> fragmenter) {
    final List<SubStructurePeak> peaks = candidates(mzs, intensities, precursorMz, ionFormula,
        preExplained,
        tolerance, filter);
    final Set<Map<String, Integer>> targets = new HashSet<>();
    peaks.forEach(p -> p.candidates.forEach(c -> targets.add(c.counts())));
    final StructureFragments index = targets.isEmpty() ? null : fragmenter.apply(targets);
    final List<SubStructureSignal> signals = new ArrayList<>();
    final int charge = ionFormula.getCharge();
    double pre = 0, structure = 0, formula = 0, total = 0;
    for (final SubStructurePeak peak : peaks) {
      total += peak.intensity;
      if (peak.preExplained) {
        pre += peak.intensity;
        signals.add(new SubStructureSignal(peak.index, peak.mz, peak.intensity,
            FragmentEvidence.PRE_EXPLAINED, null, null,
                null));
      } else if (!peak.candidates.isEmpty()) {
        SubStructureCandidate chosen = peak.candidates.getFirst();
        StructureFragments.Match match = index.find(chosen.counts(), charge);
        for (int i = 1; i < peak.candidates.size(); i++) {
          final SubStructureCandidate candidate = peak.candidates.get(i);
          final StructureFragments.Match alternative = index.find(candidate.counts(), charge);
          if (candidate.preferredTo(chosen, alternative, match, charge, index)) {
            chosen = candidate;
            match = alternative;
          }
        }
        if (match == null) {
          formula += peak.intensity;
        } else {
          structure += peak.intensity;
        }
        signals.add(new SubStructureSignal(peak.index, peak.mz, peak.intensity,
            match == null ? FragmentEvidence.SUB_FORMULA : FragmentEvidence.SUBSTRUCTURE,
            FormulaUtils.getFormulaString(chosen.fragment(), false),
            FormulaUtils.getFormulaString(chosen.loss(), false), match));
      }
    }
    return new SubstructureExplanation(signals, ionFormula.getCharge(), pre, structure, formula,
        total, index);
  }

  /**
   * Enumerates fragment and neutral-loss formula candidates for eligible peaks.
   *
   * @param mzs          observed fragment m/z values in spectrum order
   * @param intensities  observed intensities paired with {@code mzs} by index
   * @param precursorMz  theoretical m/z of the precursor ion
   * @param ionFormula   singly charged precursor formula that bounds each loss isotope count
   * @param preExplained indices of peaks already explained by the caller
   * @param tolerance    fragment m/z tolerance for matching formulas and isotope peaks
   * @param filter       criteria for peak eligibility and candidate generation
   * @return eligible peaks in input order, each with a possibly empty list of candidates
   */
  static @NotNull List<SubStructurePeak> candidates(final double @NotNull [] mzs,
      final double @NotNull [] intensities, final double precursorMz,
      final @NotNull IMolecularFormula ionFormula, final @NotNull Set<Integer> preExplained,
      final @NotNull MZTolerance tolerance, final @NotNull SignalFilter filter) {
    if (mzs.length != intensities.length || ionFormula.getCharge() == null
        || Math.abs(ionFormula.getCharge()) != 1) {
      throw new IllegalArgumentException(
          "Expected paired spectral arrays and a singly charged precursor formula");
    }
    final boolean[] valid = new boolean[mzs.length];
    double base = 0;
    for (int i = 0; i < mzs.length; i++) {
      valid[i] = !filter.precursorTolerance().checkWithinTolerance(mzs[i], precursorMz) && (
          preExplained.contains(i) || precursorMz - mzs[i] >= filter.minLoss() && !(
              filter.skipCarbonIsotopes() && isIsotope(mzs, intensities, i, tolerance)));
      if (valid[i]) {
        base = Math.max(base, intensities[i]);
      }
    }
    // Use the same isotope identities for loss generation and subtraction, including unlabeled atoms.
    final IMolecularFormula precursor = FormulaUtils.replaceAllIsotopesWithoutExactMass(ionFormula);
    if (precursor == null) {
      throw new IllegalArgumentException("Expected a precursor formula with known elements");
    }
    final MolecularFormulaRange elements = new MolecularFormulaRange();
    for (final IIsotope isotope : precursor.isotopes()) {
      elements.addIsotope(isotope, 0, precursor.getIsotopeCount(isotope));
    }
    final List<SubStructurePeak> peaks = new ArrayList<>();
    for (int i = 0; i < mzs.length; i++) {
      if (!valid[i]) {
        continue;
      }
      final List<SubStructureCandidate> formulas = new ArrayList<>();
      if (!preExplained.contains(i) && intensities[i] >= base * filter.minRelativeIntensity()) {
        final Range<Double> peak = tolerance.getToleranceRange(mzs[i]);
        final double low = Math.max(0, precursorMz - peak.upperEndpoint());
        final double high = precursorMz - peak.lowerEndpoint();
        if (high > low) {
          final MolecularFormulaGenerator generator = new MolecularFormulaGenerator(
              SilentChemObjectBuilder.getInstance(), low, high, elements);
          IMolecularFormula loss;
          while ((loss = generator.getNextFormula()) != null) {
            formulas.add(SubStructureCandidate.fromLoss(precursor, loss, precursorMz - mzs[i]));
          }
        }
      }
      peaks.add(new SubStructurePeak(i, mzs[i], intensities[i], preExplained.contains(i),
          List.copyOf(formulas)));
    }
    return peaks;
  }

  /**
   * Checks whether the peak could be the carbon-13 isotope of a more intense peak.
   *
   * @param mzs         observed m/z values for the spectrum
   * @param intensities observed intensities paired with {@code mzs} by index
   * @param index       index of the possible isotope peak
   * @param tolerance   m/z tolerance around the expected monoisotopic peak position
   * @return true if a more intense peak lies one carbon-13 mass spacing below the indexed peak
   * within tolerance
   */
  private static boolean isIsotope(final double @NotNull [] mzs,
      final double @NotNull [] intensities, final int index, final @NotNull MZTolerance tolerance) {
    final double mono = mzs[index] - IsotopePatternCalculator.THIRTHEEN_C_DISTANCE;
    for (int i = 0; i < mzs.length; i++) {
      if (intensities[i] > intensities[index] && tolerance.checkWithinTolerance(mzs[i], mono)) {
        return true;
      }
    }
    return false;
  }

  /**
   * @param mode evidence categories to include in the explained intensity
   * @return fraction of counted intensity covered by the selected evidence, or zero if the total is
   * zero
   */
  public double explained(final @NotNull ExplainedSignalsMode mode) {
    if (totalIntensity == 0) {
      return 0;
    }
    return switch (mode) {
      case PRE_EXPLAINED -> preExplainedIntensity;
      case PRE_EXPLAINED_AND_SUBSTRUCTURES -> preExplainedIntensity + substructureIntensity;
      case ALL -> preExplainedIntensity + substructureIntensity + formulaIntensity;
    } / totalIntensity;
  }

  public enum FragmentEvidence {PRE_EXPLAINED, SUBSTRUCTURE, SUB_FORMULA}

  /**
   * Formulas omit charge. The optional match indexes atoms in fragments().molecule().
   */
  public record SubStructureSignal(int peakIndex, double mz, double intensity,
                                   @NotNull SubstructureExplanation.FragmentEvidence evidence,
                                   @Nullable String fragmentFormula, @Nullable String lossFormula,
                                   @Nullable StructureFragments.Match match) {

  }

  record SubStructurePeak(int index, double mz, double intensity, boolean preExplained,
                          @NotNull List<SubStructureCandidate> candidates) {

  }

}

