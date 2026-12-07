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

/**
 * Select the evidence contributing to an explained intensity fraction.
 */
public enum ExplainedSignalsMode {
  /**
   * explained intensity fraction already explained externally, e.g. by fragmentation rules.
   */
  PRE_EXPLAINED,

  /**
   * explained intensity fraction by pre-explained and substructure signals.
   */
  PRE_EXPLAINED_AND_SUBSTRUCTURES,

  /**
   * explained intensity fraction by pre-explained, substructure and sub formula signals.
   */
  ALL;

  /**
   * @param preExplainedIntensity intensity already explained by the caller
   * @param substructureIntensity additional intensity explained by substructures
   * @param formulaIntensity      additional intensity explained by formulas alone
   * @param totalIntensity        intensity of all counted peaks
   * @return fraction explained by this mode, or zero when the total is zero
   */
  public double explainedFraction(final double preExplainedIntensity,
      final double substructureIntensity, final double formulaIntensity,
      final double totalIntensity) {
    if (totalIntensity == 0) {
      return 0;
    }
    return switch (this) {
      case PRE_EXPLAINED -> preExplainedIntensity;
      case PRE_EXPLAINED_AND_SUBSTRUCTURES -> preExplainedIntensity + substructureIntensity;
      case ALL -> preExplainedIntensity + substructureIntensity + formulaIntensity;
    } / totalIntensity;
  }
}
