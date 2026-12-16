/*
 * Copyright (c) 2004-2024 The MZmine Development Team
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

package io.github.mzmine.parameters.parametertypes.selectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.collect.Range;
import io.github.mzmine.datamodel.MassSpectrumType;
import io.github.mzmine.datamodel.PolarityType;
import io.github.mzmine.parameters.parametertypes.combowithinput.MsLevelFilter;
import org.junit.jupiter.api.Test;

class ScanSelectionTest {

  @Test
  void isActiveFilter() {
    assertFalse(ScanSelection.ALL_SCANS.isActiveFilter());
    assertFalse(new ScanSelection(MsLevelFilter.ALL_LEVELS).isActiveFilter());
    assertTrue(new ScanSelection(1).isActiveFilter());
    assertTrue(new ScanSelection(Range.closed(2d, 4d), 2).isActiveFilter());
    assertTrue(ScanSelection.MS1.isActiveFilter());
  }

  /**
   * The scan selection component creates an empty scan definition for an empty text field.
   */
  @Test
  void blankScanDefinitionIsNoFilter() {
    final ScanSelection blank = new ScanSelection(null, null, null, null, PolarityType.ANY,
        MassSpectrumType.ANY, MsLevelFilter.ALL_LEVELS, " ");
    final ScanSelection none = new ScanSelection(null, null, null, null, PolarityType.ANY,
        MassSpectrumType.ANY, MsLevelFilter.ALL_LEVELS, null);
    assertEquals("", blank.getScanDefinition());
    assertEquals("", none.getScanDefinition());
    assertEquals(ScanSelection.ALL_SCANS, blank);
    assertEquals(ScanSelection.ALL_SCANS, none);
    assertFalse(blank.isActiveFilter());
  }
}