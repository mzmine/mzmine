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

package io.github.mzmine.modules.visualization.molstructure;

import io.github.mzmine.modules.visualization.molstructure.Structure2DRenderConfig.Sizing;
import io.github.mzmine.parameters.ParameterUtils;
import io.github.mzmine.util.XMLUtils;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

class StructureRenderParametersTest {

  private static final Structure2DRenderConfig CUSTOM = new Structure2DRenderConfig(
      Sizing.FIT_TO_SIZE, 1.5, 15, SubstructureHighlight.HIGHLIGHT_REMAINING,
      CutBondHighlight.HIGHLIGHT_BONDS);

  /**
   * @return a clone so that mutations do not change the shared static parameters
   */
  private static @NotNull StructureRenderParameters cloned() {
    return (StructureRenderParameters) new StructureRenderParameters().cloneParameterSet();
  }

  @Test
  void defaultsEqualTheDefaultConfig() {
    // preferences saved before structure rendering was added fall back to these defaults
    Assertions.assertEquals(Structure2DRenderConfig.DEFAULT_CONFIG, cloned().createConfig());
  }

  @Test
  void configSurvivesSaveAndLoad() throws Exception {
    final var params = cloned().setAll(CUSTOM, false);
    Assertions.assertEquals(CUSTOM, params.createConfig());

    final String xml = ParameterUtils.saveValuesToXMLString(params);
    Assertions.assertTrue(xml.contains("HIGHLIGHT_REMAINING"), xml);
    Assertions.assertTrue(xml.contains("HIGHLIGHT_BONDS"), xml);
    final var loaded = cloned();
    ParameterUtils.loadValuesFromXMLString(loaded, xml);
    Assertions.assertEquals(CUSTOM, loaded.createConfig());
  }

  @Test
  void settingsWithoutHighlightsLoadTheDefaults() throws Exception {
    // settings saved before the highlights were added
    final Document doc = XMLUtils.newDocument();
    final Element root = doc.createElement("parameters");
    doc.appendChild(root);
    final Element mode = doc.createElement("parameter");
    mode.setAttribute("name", StructureRenderParameters.mode.getName());
    mode.setTextContent(Sizing.FIT_TO_SIZE.getUniqueID());
    root.appendChild(mode);

    final var loaded = cloned().setAll(CUSTOM, false);
    loaded.loadValuesFromXML(root);

    Assertions.assertEquals(Sizing.FIT_TO_SIZE, loaded.getValue(StructureRenderParameters.mode));
    Assertions.assertEquals(SubstructureHighlight.getDefault(),
        loaded.getValue(StructureRenderParameters.substructureHighlight));
    Assertions.assertEquals(CutBondHighlight.getDefault(),
        loaded.getValue(StructureRenderParameters.cutBondHighlight));
  }
}
