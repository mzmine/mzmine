package io.github.mzmine.modules.io.projectload;

import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.util.XMLUtils;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

class ProjectLoaderParametersTest {

  @Test
  void importOfProjectLibrariesIsOffByDefault() {
    final ParameterSet defaults = new ProjectLoaderParameters().cloneParameterSet();
    Assertions.assertFalse(defaults.getValue(ProjectLoaderParameters.importProjectLibraries));

    final ProjectLoaderParameters created = ProjectLoaderParameters.create(new File("p.mzmine"));
    Assertions.assertFalse(created.getValue(ProjectLoaderParameters.importProjectLibraries));
  }

  @Test
  void oldParameterSetWithoutTheOptionLoadsItAsOff() throws Exception {
    // a version 1 parameter set, saved before the option existed
    final Document document = XMLUtils.newDocument();
    final Element root = document.createElement("parameterset");
    document.appendChild(root);
    ProjectLoaderParameters.create(new File("old.mzmine"), false, true, true)
        .saveValuesToXML(root);
    removeParameterElement(root, ProjectLoaderParameters.importProjectLibraries.getName());
    root.setAttribute(ParameterSet.MODULE_VERSION_ATTR, "1");

    // start from true to see that loading sets the missing option
    final ParameterSet loaded = ProjectLoaderParameters.create(new File("new.mzmine"), false, true,
        true);
    loaded.loadValuesFromXML(root);

    Assertions.assertFalse(loaded.getValue(ProjectLoaderParameters.importProjectLibraries));
    // the other values are loaded from the old parameter set
    Assertions.assertEquals("old.mzmine",
        loaded.getValue(ProjectLoaderParameters.projectFile).getName());
    Assertions.assertTrue(loaded.getLoadingVersionMessages()
        .contains(ProjectLoaderParameters.importProjectLibraries.getName()));
  }

  @Test
  void currentParameterSetKeepsTheSavedOption() throws Exception {
    final Document document = XMLUtils.newDocument();
    final Element root = document.createElement("parameterset");
    document.appendChild(root);
    ProjectLoaderParameters.create(new File("current.mzmine"), false, true, true)
        .saveValuesToXML(root);

    final ParameterSet loaded = new ProjectLoaderParameters().cloneParameterSet();
    loaded.loadValuesFromXML(root);

    Assertions.assertTrue(loaded.getValue(ProjectLoaderParameters.importProjectLibraries));
    Assertions.assertTrue(loaded.getLoadingVersionMessages().isBlank());
  }

  /**
   * Removes the direct child parameter element with the given name.
   *
   * @param root the parameter set element
   * @param name the parameter name
   */
  private static void removeParameterElement(final Element root, final String name) {
    final NodeList children = root.getChildNodes();
    final List<Element> toRemove = new ArrayList<>();
    for (int i = 0; i < children.getLength(); i++) {
      if (children.item(i) instanceof Element element && name.equals(
          element.getAttribute("name"))) {
        toRemove.add(element);
      }
    }
    Assertions.assertEquals(1, toRemove.size());
    toRemove.forEach(root::removeChild);
  }
}
