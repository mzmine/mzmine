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
import java.util.Comparator;
import java.util.HashMap;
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
public record SubstructureExplanation(@NotNull List<Signal> signals, int charge,
                                      double preExplainedIntensity, double substructureIntensity,
                                      double formulaIntensity, double totalIntensity,
                                      @Nullable StructureFragments fragments) {

  public SubstructureExplanation {
    signals = List.copyOf(signals);
  }

  /**
   * Explain the supplied spectrum using only fragment compositions compatible with observed peaks.
   *
   * @param smiles   parent structure; missing structures still allow sub-formula assignments
   * @param options  bond-cut and neutral-elimination settings
   * @param ringCuts allow boundary bonds within rings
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
    final List<Peak> peaks = candidates(mzs, intensities, precursorMz, ionFormula, preExplained,
        tolerance, filter);
    final Set<Map<String, Integer>> targets = new HashSet<>();
    peaks.forEach(p -> p.candidates.forEach(c -> targets.add(c.counts)));
    final StructureFragments index = targets.isEmpty() ? null : fragmenter.apply(targets);
    final List<Signal> signals = new ArrayList<>();
    double pre = 0, structure = 0, formula = 0, total = 0;
    for (final Peak peak : peaks) {
      total += peak.intensity;
      if (peak.preExplained) {
        pre += peak.intensity;
        signals.add(
            new Signal(peak.index, peak.mz, peak.intensity, Evidence.PRE_EXPLAINED, null, null,
                null));
      } else if (!peak.candidates.isEmpty()) {
        Candidate chosen = peak.candidates.getFirst();
        StructureFragments.Match match = null;
        for (final Candidate candidate : peak.candidates) {
          match = index.find(candidate.counts);
          if (match != null) {
            chosen = candidate;
            break;
          }
        }
        if (match == null) {
          formula += peak.intensity;
        } else {
          structure += peak.intensity;
        }
        signals.add(new Signal(peak.index, peak.mz, peak.intensity,
            match == null ? Evidence.SUB_FORMULA : Evidence.SUBSTRUCTURE, hill(chosen.counts),
            chosen.loss, match));
      }
    }
    return new SubstructureExplanation(signals, ionFormula.getCharge(), pre, structure, formula,
        total, index);
  }

  static @NotNull List<Peak> candidates(final double @NotNull [] mzs,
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
    final MolecularFormulaRange elements = new MolecularFormulaRange();
    for (final IIsotope isotope : ionFormula.isotopes()) {
      final IIsotope exact = FormulaUtils.getExactIsotope(isotope);
      final int previous = elements.contains(exact) ? elements.getIsotopeCountMax(exact) : 0;
      elements.addIsotope(exact, 0, previous + ionFormula.getIsotopeCount(isotope));
    }
    final Map<String, Integer> ionCounts = StructureFragments.elementCounts(ionFormula);
    final List<Peak> peaks = new ArrayList<>();
    for (int i = 0; i < mzs.length; i++) {
      if (!valid[i]) {
        continue;
      }
      final List<Candidate> formulas = new ArrayList<>();
      if (!preExplained.contains(i) && intensities[i] >= base * filter.minRelativeIntensity()) {
        final Range<Double> peak = tolerance.getToleranceRange(mzs[i]);
        final double low = Math.max(0, precursorMz - peak.upperEndpoint());
        final double high = precursorMz - peak.lowerEndpoint();
        if (high > low) {
          final MolecularFormulaGenerator generator = new MolecularFormulaGenerator(
              SilentChemObjectBuilder.getInstance(), low, high, elements);
          IMolecularFormula loss;
          while ((loss = generator.getNextFormula()) != null) {
            formulas.add(
                new Candidate(Map.copyOf(minus(ionCounts, StructureFragments.elementCounts(loss))),
                    FormulaUtils.getFormulaString(loss, false)));
          }
        }
      }
      peaks.add(
          new Peak(i, mzs[i], intensities[i], preExplained.contains(i), List.copyOf(formulas)));
    }
    return peaks;
  }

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
   * @return formula in Hill order, C and H first, e.g. C7F7
   */
  private static @NotNull String hill(final @NotNull Map<String, Integer> counts) {
    final StringBuilder formula = new StringBuilder();
    final boolean carbon = counts.getOrDefault("C", 0) > 0;
    counts.entrySet().stream().filter(e -> e.getValue() > 0).sorted(
            Comparator.comparing((Map.Entry<String, Integer> e) -> carbon ? hillRank(e.getKey()) : 2)
                .thenComparing(Map.Entry::getKey))
        .forEach(e -> formula.append(e.getKey()).append(e.getValue() > 1 ? e.getValue() : ""));
    return formula.toString();
  }

  private static int hillRank(final @NotNull String element) {
    return switch (element) {
      case "C" -> 0;
      case "H" -> 1;
      default -> 2;
    };
  }

  /**
   * @return element counts of a minus b
   */
  private static @NotNull Map<String, Integer> minus(final @NotNull Map<String, Integer> a,
      final @NotNull Map<String, Integer> b) {
    final Map<String, Integer> result = new HashMap<>(a);
    b.forEach((element, count) -> result.merge(element, -count, Integer::sum));
    return result;
  }

  /**
   * @return fraction of counted intensity covered by the selected evidence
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

  public enum Evidence {PRE_EXPLAINED, SUBSTRUCTURE, SUB_FORMULA}

  /**
   * Formulas omit charge. The optional match indexes atoms in fragments().molecule().
   */
  public record Signal(int peakIndex, double mz, double intensity, @NotNull Evidence evidence,
                       @Nullable String fragmentFormula, @Nullable String lossFormula,
                       @Nullable StructureFragments.Match match) {

  }

  record Candidate(@NotNull Map<String, Integer> counts, @NotNull String loss) {

  }

  record Peak(int index, double mz, double intensity, boolean preExplained,
              @NotNull List<Candidate> candidates) {

  }

}

