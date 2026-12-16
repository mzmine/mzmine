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

package io.github.mzmine.parameters.impl;

import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.submodules.SubModuleParameter;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.util.XMLUtils;
import javax.xml.parsers.ParserConfigurationException;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * Embedded parameter sets are saved into the element of their parameter. They need their own
 * version attribute to tell old saved values from current ones during loading.
 */
class SimpleParameterSetVersionTest {

  private static final SubModuleParameter<VersionedTestParameters> embedded = new SubModuleParameter<>(
      "Embedded", "", new VersionedTestParameters());

  @Test
  void embeddedSetLoadsItsSavedVersion() throws ParserConfigurationException {
    final Element element = newElement();
    newOuter().saveValuesToXML(ProjectService.getProject(), element);

    final ParameterSet loaded = newOuter();
    loaded.loadValuesFromXML(ProjectService.getProject(), element);

    Assertions.assertEquals(VersionedTestParameters.VERSION,
        loaded.getParameter(embedded).getEmbeddedParameters().getLoadedVersion());
  }

  @Test
  void elementWithoutVersionLoadsAsVersionOne() throws ParserConfigurationException {
    final Element element = newElement();
    new VersionedTestParameters().saveValuesToXML(ProjectService.getProject(), element);
    // values saved before the version was stored
    element.removeAttribute(ParameterSet.MODULE_VERSION_ATTR);

    final VersionedTestParameters loaded = new VersionedTestParameters();
    loaded.loadValuesFromXML(ProjectService.getProject(), element);

    Assertions.assertEquals(1, loaded.getLoadedVersion());
  }

  private static @NotNull ParameterSet newOuter() {
    return new SimpleParameterSet(embedded).cloneParameterSet();
  }

  private static @NotNull Element newElement() throws ParserConfigurationException {
    final Document document = XMLUtils.newDocument();
    final Element element = document.createElement("parameterset");
    document.appendChild(element);
    return element;
  }
}
