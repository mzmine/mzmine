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

package io.github.mzmine.modules.dataprocessing.norm_intensity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mzmine.parameters.ParameterUtils;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilePlaceholder;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.util.XMLUtils;
import java.nio.ByteBuffer;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

class FeatureRowNormalizationFunctionTest {

  @Test
  void packedXmlPreservesExactFactorsAndReasonsInOnePayload() throws Exception {
    final FeatureRowNormalizationFunction function = new FeatureRowNormalizationFunction(
        Map.of(9, Double.longBitsToDouble(0x3ff0000000000001L), 4, 2.5d),
        Map.of(3, "insufficient QC", 8, "insufficient QC", 12, "missing measurement"));
    final Document document = XMLUtils.newDocument();
    final Element element = document.createElement("function");
    document.appendChild(element);

    function.saveToXML(element);

    assertEquals(1, XMLUtils.streamChildElementsByTagName(element, "packedRowFactors").count());
    assertEquals(function, FeatureRowNormalizationFunction.loadFromXML(element));
    assertEquals(Double.doubleToRawLongBits(function.factors().get(9)),
        Double.doubleToRawLongBits(FeatureRowNormalizationFunction.loadFromXML(element).factors().get(9)));
  }

  @Test
  void rejectsMissingOrDuplicatePackedPayloads() throws Exception {
    final Document document = XMLUtils.newDocument();
    final Element element = document.createElement("function");
    document.appendChild(element);
    assertThrows(IllegalArgumentException.class,
        () -> FeatureRowNormalizationFunction.loadFromXML(element));

    final FeatureRowNormalizationFunction function = new FeatureRowNormalizationFunction(
        Map.of(7, 1.25d), Map.of(8, "missing QC"));
    function.saveToXML(element);
    element.appendChild(element.getFirstChild().cloneNode(true));
    assertThrows(IllegalArgumentException.class,
        () -> FeatureRowNormalizationFunction.loadFromXML(element));
  }

  @Test
  void rejectsOverlappingFactorsAndUnavailableReasons() {
    assertThrows(IllegalArgumentException.class,
        () -> new FeatureRowNormalizationFunction(Map.of(7, 1.25d), Map.of(7, "missing QC")));
  }

  @Test
  void rejectsPackedCountsThatCannotFitInTheDecodedPayload() throws Exception {
    final Document document = XMLUtils.newDocument();
    final Element function = document.createElement("function");
    document.appendChild(function);
    final Element payload = document.createElement("packedRowFactors");
    payload.setAttribute("version", "1");
    payload.setAttribute("encoding", "base64-binary");
    payload.setAttribute("factorCount", "0");
    payload.setAttribute("unavailableCount", "2147483647");
    payload.setTextContent(Base64.getEncoder().encodeToString(ByteBuffer.allocate(8)
        .putInt(0).putInt(Integer.MAX_VALUE).array()));
    function.appendChild(payload);

    assertThrows(IllegalArgumentException.class,
        () -> FeatureRowNormalizationFunction.loadFromXML(function));
  }

  @Test
  void rowDependenceAndRemappingPropagateThroughNestedFunctions() {
    final FeatureRowNormalizationFunction rowFunction = new FeatureRowNormalizationFunction(
        Map.of(5, 2d, 6, 4d), Map.of(7, "missing QC"));
    final NormalizationFunction nested = new InterpolatedNormalizationFunction(
        new CompositeNormalizationFunction(List.of(new FactorNormalizationFunction(1d), rowFunction)),
        .5d, new FactorNormalizationFunction(1d), .5d);

    assertTrue(nested.isRowDependent());
    assertFalse(new FactorNormalizationFunction(1d).isRowDependent());

    // row 6 was removed, 5 and 7 renumbered
    final NormalizationFunction remapped = nested.remapRowIds(Map.of(5, 1, 7, 2));
    final InterpolatedNormalizationFunction interpolated = (InterpolatedNormalizationFunction) remapped;
    final CompositeNormalizationFunction composite = (CompositeNormalizationFunction) interpolated.previousFunction();
    // the composite moves factor functions to the end, so search the row function
    final FeatureRowNormalizationFunction remappedRows = composite.functions().stream()
        .filter(FeatureRowNormalizationFunction.class::isInstance)
        .map(FeatureRowNormalizationFunction.class::cast).findFirst().orElseThrow();
    assertEquals(Map.of(1, 2d), remappedRows.factors());
    assertEquals(Map.of(2, "missing QC"), remappedRows.unavailableReasons());
    assertEquals(.5d, interpolated.previousWeight());

    final FactorNormalizationFunction constant = new FactorNormalizationFunction(1d);
    assertSame(constant, constant.remapRowIds(Map.of()));
  }

  @Test
  void saveLoadThroughAppliedSummaryRetainsPartialAvailability() throws Exception {
    final FeatureRowNormalizationFunction function = new FeatureRowNormalizationFunction(
        Map.of(1, 1.5d), Map.of(2, "missing QC"));
    final NormalizationFunctionsParameter parameter = new NormalizationFunctionsParameter();
    parameter.setValue(new IntensityNormalizationSummary(List.of(new RawFileNormalizationFunction(
        new RawDataFilePlaceholder("sample", null), LocalDateTime.of(2026, 1, 1, 0, 0),
        function))));

    final String xml = ParameterUtils.saveParameterToXMLString(ProjectService.getProject(),
        parameter);
    final NormalizationFunctionsParameter loaded = new NormalizationFunctionsParameter();
    ParameterUtils.loadParameterFromString(ProjectService.getProject(), loaded, xml);

    assertEquals(function, loaded.getValue().getRawFileFunction(0).function());
  }
}
