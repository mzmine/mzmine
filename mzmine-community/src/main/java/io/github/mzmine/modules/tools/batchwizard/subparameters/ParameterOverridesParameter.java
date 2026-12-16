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

package io.github.mzmine.modules.tools.batchwizard.subparameters;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.utils.UniqueIdSupplier;
import io.github.mzmine.main.ConfigService;
import io.github.mzmine.main.MZmineCore;
import io.github.mzmine.modules.MZmineModule;
import io.github.mzmine.modules.tools.batchwizard.ParameterCustomizationPane;
import io.github.mzmine.parameters.Parameter;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.UserParameter;
import io.github.mzmine.project.ProjectService;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.logging.Logger;
import javafx.scene.layout.Priority;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Parameter that stores a list of parameter overrides for batch wizard modules. The UI component is
 * a ParameterCustomizationPane that allows users to select modules and customize their parameters.
 */
public class ParameterOverridesParameter implements
    UserParameter<List<ParameterOverride>, ParameterCustomizationPane> {

  private static final Logger logger = Logger.getLogger(
      ParameterOverridesParameter.class.getName());

  private static final String OVERRIDE_ELEMENT = "override";
  private static final String MODULE_CLASS_ATTR = "moduleClass";
  private static final String MODULE_UNIQUE_ID_ATTR = "moduleUniqueId";
  private static final String PARAM_NAME_ATTR = "parameterName";
  private static final String SCOPE_ATTR = "scope";
  private final String name;

  private List<ParameterOverride> value;

  public ParameterOverridesParameter() {
    this.value = new ArrayList<>();
    name = "Customization";
  }

  @Override
  public String getName() {
    return name;
  }

  @Override
  public List<ParameterOverride> getValue() {
    return value;
  }

  @Override
  public void setValue(List<ParameterOverride> newValue) {
    this.value = newValue == null ? new ArrayList<>() : new ArrayList<>(newValue);
  }

  @Override
  public boolean checkValue(@NotNull MZmineProject project,
      @NotNull Collection<String> errorMessages) {

    boolean check = true;
    final List<String> myErrors = new ArrayList<>();
    for (ParameterOverride override : value) {
      check =
          check && override.parameterWithValue().checkValue(ProjectService.getProject(), myErrors);
    }
    myErrors.stream().map("Parameter override: %s"::formatted).forEach(errorMessages::add);
    return check;
  }

  @Override
  public void loadValueFromXML(@NotNull MZmineProject project, @NotNull Element xmlElement) {
    List<ParameterOverride> overrides = new ArrayList<>();
    NodeList nodes = xmlElement.getElementsByTagName(OVERRIDE_ELEMENT);

    for (int i = 0; i < nodes.getLength(); i++) {
      Element overrideElement = (Element) nodes.item(i);
      String moduleClass = overrideElement.getAttribute(MODULE_CLASS_ATTR);
      String moduleUniqueId = overrideElement.getAttribute(MODULE_UNIQUE_ID_ATTR);
      String paramName = overrideElement.getAttribute(PARAM_NAME_ATTR);

      // Load scope with backwards compatibility - default to ALL if not present
      String scopeStr = overrideElement.getAttribute(SCOPE_ATTR);
      final ApplicationScope scope = UniqueIdSupplier.parseOrElse(scopeStr,
          ApplicationScope.values(), ApplicationScope.ALL);

      final MZmineModule module = MZmineCore.getModuleInstance(moduleClass);
      if (module == null) {
        logger.warning("Module class for module " + moduleClass
            + " does not exist. Batch will not be reproducible.");
        continue;
      }

      final ParameterSet moduleParameters = ConfigService.getConfiguration()
          .getModuleParameters(module.getClass());
      // clone the parameter
      Parameter<?> parameter = Arrays.stream(moduleParameters.getParameters())
          .filter(p -> p.getName().equals(paramName)).findFirst().map(Parameter::cloneParameter)
          .orElse(null);
      parameter.loadValueFromXML(project, overrideElement);

      overrides.add(ParameterOverride.fromParameter(moduleClass, moduleUniqueId, parameter, scope));
    }

    this.value = overrides;
  }

  @Override
  public void saveValueToXML(@NotNull MZmineProject project, @NotNull Element xmlElement) {
    if (value == null || value.isEmpty()) {
      return;
    }

    Document doc = xmlElement.getOwnerDocument();

    for (ParameterOverride override : value) {
      Element overrideElement = doc.createElement(OVERRIDE_ELEMENT);
      overrideElement.setAttribute(MODULE_CLASS_ATTR, override.moduleClassName());
      overrideElement.setAttribute(MODULE_UNIQUE_ID_ATTR, override.moduleUniqueId());
      overrideElement.setAttribute(PARAM_NAME_ATTR, override.parameterWithValue().getName());
      overrideElement.setAttribute(SCOPE_ATTR, override.scope().name());
      override.parameterWithValue().saveValueToXML(project, overrideElement);
      xmlElement.appendChild(overrideElement);
    }
  }

  @Override
  public UserParameter<List<ParameterOverride>, ParameterCustomizationPane> cloneParameter() {
    ParameterOverridesParameter clone = new ParameterOverridesParameter();
    clone.setValue(this.getValue());
    return clone;
  }

  @Override
  public String getDescription() {
    return "Customize specific parameters of individual batch modules. "
        + "Select a module, choose a parameter, and set a custom value.";
  }

  @Override
  public ParameterCustomizationPane createEditingComponent() {
    return new ParameterCustomizationPane();
  }

  @Override
  public void setValueFromComponent(ParameterCustomizationPane component) {
    this.value = component.getParameterOverrides();
  }

  @Override
  public void setValueToComponent(ParameterCustomizationPane component,
      @Nullable List<ParameterOverride> newValue) {
    component.setParameterOverrides(newValue == null ? new ArrayList<>() : newValue);
  }

  @Override
  public Priority getComponentVgrowPriority() {
    return Priority.ALWAYS;
  }

}
