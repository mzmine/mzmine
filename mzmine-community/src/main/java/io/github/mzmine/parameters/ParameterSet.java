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

package io.github.mzmine.parameters;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.modules.MZmineProcessingStep;
import io.github.mzmine.modules.dataprocessing.filter_featurelistpreferences.FeatureListPreferencesParameters;
import io.github.mzmine.modules.presets.ModulePreset;
import io.github.mzmine.modules.presets.ModulePresetStore;
import io.github.mzmine.parameters.impl.IonMobilitySupport;
import io.github.mzmine.parameters.parametertypes.EmbeddedParameterSet;
import io.github.mzmine.parameters.parametertypes.HiddenParameter;
import io.github.mzmine.parameters.parametertypes.OptionalParameter;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsParameter;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesParameter;
import io.github.mzmine.parameters.parametertypes.submodules.OptionalModuleParameter;
import io.github.mzmine.util.ExitCode;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;
import javafx.beans.property.BooleanProperty;
import javafx.scene.layout.Region;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.w3c.dom.Element;

/**
 * This class represents a general parameter set of a module. Typical module will use a
 * SimpleParameterSet instance.
 */
public interface ParameterSet extends ParameterContainer {

  String MODULE_VERSION_ATTR = "parameter_version";

  /**
   * Version is saved to the batch file steps and compared when loaded. This version number should
   * change when parameter names change or if parameters are added or removed. Override the method
   * and increment the version.
   *
   * @return the parameter set version, 0 if unspecified (before MZmine 3.4.0)
   */
  default int getVersion() {
    return 1;
  }

  /**
   * Version specific messages that help understand version changes and how to address them / modify
   * parameters. If upgrading from version 1 to 3 all messages from 2-3 should be joined.
   *
   * @param version the version number
   * @return a message representing the change upgrading to attribute version
   */
  @Nullable
  default String getVersionMessage(int version) {
    return null;
  }

  Parameter<?>[] getParameters();

  /**
   * Get parameter with given {@link Parameter#getName()}
   *
   * @return the parameter or throws exception if parameter is missing
   */
  default @NotNull <T extends Parameter<?>> T getParameter(T parameter) {
    return tryGetParameter(parameter).orElseThrow(
        () -> new IllegalArgumentException("Parameter " + parameter.getName() + " does not exist"));
  }

  /**
   *
   * @return the optional parameter or empty if missing
   */
  <T extends Parameter<?>> @NotNull Optional<T> tryGetParameter(T parameter);

  default <V, T extends Parameter<V>> V getValue(T parameter) {
    final T actualParam = getParameter(parameter);
    return actualParam == null ? null : actualParam.getValue();
  }

  default <V, T extends UserParameter<V, ?>> V getEmbeddedParameterValue(
      OptionalParameter<T> parameter) {
    final UserParameter<V, ?> actualParam = getParameter(parameter).getEmbeddedParameter();
    return actualParam == null ? null : actualParam.getValue();
  }

  /**
   * @param defaultValueSupplier A supplier for the default value. may be null.
   */
  default <V, T extends UserParameter<V, ?>> V getEmbeddedParameterValueIfSelectedOrElseGet(
      OptionalParameter<T> parameter, @Nullable Supplier<V> defaultValueSupplier) {
    if (getValue(parameter)) {
      final UserParameter<V, ?> actualParam = getParameter(parameter).getEmbeddedParameter();
      return actualParam == null ? null : actualParam.getValue();
    }
    return defaultValueSupplier != null ? defaultValueSupplier.get() : null;
  }

  /**
   * @param defaultValue A default value. may be null.
   */
  default <V, T extends UserParameter<V, ?>> V getEmbeddedParameterValueIfSelectedOrElse(
      OptionalParameter<T> parameter, @Nullable V defaultValue) {
    if (getValue(parameter)) {
      final UserParameter<V, ?> actualParam = getParameter(parameter).getEmbeddedParameter();
      return actualParam == null ? null : actualParam.getValue();
    }
    return defaultValue;
  }

  /**
   * can be used to map the resulting value
   */
  default <V, T extends UserParameter<V, ?>> Optional<V> getOptionalValue(
      OptionalParameter<T> parameter) {
    if (getValue(parameter)) {
      final UserParameter<V, ?> actualParam = getParameter(parameter).getEmbeddedParameter();
      return actualParam == null ? Optional.empty() : Optional.ofNullable(actualParam.getValue());
    }
    return Optional.empty();
  }

  /**
   * @param defaultValue A default value. may be null.
   */
  default <T extends ParameterSet> T getEmbeddedParametersIfSelectedOrElse(
      OptionalModuleParameter<T> parameter, @Nullable T defaultValue) {
    if (getValue(parameter)) {
      return getParameter(parameter).getEmbeddedParameters();
    }
    return defaultValue;
  }


  default <T extends ParameterSet, V> ParameterSet getEmbeddedParameterValue(
      EmbeddedParameterSet<T, V> parameter) {
    return getParameter(parameter).getEmbeddedParameters();
  }

  /**
   * This method loads parameters from xml and uses the names and old names in
   * {@link #getNameParameterMap()}. After loading the method
   * {@link #handleLoadedParameters(Map, int)} is called with the actually loaded parameters.
   *
   * @return a Map of parameter name to parameters that were actually loaded from XML - parameters
   * missing from this set were not in the loaded from XML. Key is the name of the current parameter
   * otherwise the retrieval is hard because the static instances of parameters are not the actually
   * loaded instances in this parameterset (usually {@link #cloneParameterSet()} is called at some
   * point).
   *
   * @param project relative file paths are resolved against the file of this project
   */
  Map<String, Parameter<?>> loadValuesFromXML(@NotNull MZmineProject project,
      @NotNull Element element);

  /**
   * This method is called after successfully loading parameters (e.g., from xml). This allows to
   * load old legacy parameters and map their values to new parameters or load parameters and apply
   * their value also to other parameters that were added later. Use
   * {@link #setParameter(Parameter, Object)} to map old to new parameter values.
   *
   * @param loadedParams  map of parameter name to actually loaded parameters
   * @param loadedVersion the version of the loaded parameter set
   */
  default void handleLoadedParameters(Map<String, Parameter<?>> loadedParams,
      final int loadedVersion) {
  }


  /**
   * @param project file paths are also saved relative to the file of this project
   */
  void saveValuesToXML(@NotNull MZmineProject project, @NotNull Element element);


  /**
   * Maps the names of parameters to the parameter for
   * {@link #loadValuesFromXML(MZmineProject, Element)}.
   * <p>
   * Extend this method to map old parameter names (maybe saved to batch files) to the parameter.
   * Only works if the old and new parameter are of the same type (save and load the parameter
   * values the same way).
   * <p></p>
   * Intended usage is: <p></p>
   * {@code nameParameterMap.put("m/z tolerance", getParameter(mzTolerance));}
   * <p></p>
   * <p>
   * It is important to use {@link ParameterSet#getParameter(Parameter)} instead of directly passing
   * the static final parameter. Otherwise, new parameter set instances will always use the same
   * instance of the parameter.
   *
   * @return map of name to parameter
   */
  default Map<String, Parameter<?>> getNameParameterMap() {
    return ParameterUtils.getNameParameterMap(getParameters());
  }

  /**
   * check all parameters. Also {@link FeatureListsParameter} and {@link RawDataFilesParameter}.
   * Those parameters cannot be checked in batch mode. Then use
   * {@link #checkParameterValues(MZmineProject, Collection, boolean)}
   *
   * @param project       project dependent parameters are evaluated against this project
   * @param errorMessages will add error messages for each parameter here
   * @return true if all parameters are set correctly
   */
  default boolean checkParameterValues(@NotNull MZmineProject project,
      @NotNull Collection<String> errorMessages) {
    return checkParameterValues(project, errorMessages, false);
  }

  /**
   * check all parameters with the option to skip {@link FeatureListsParameter} and
   * {@link RawDataFilesParameter}. Those parameters cannot be checked in batch mode.
   *
   * @param project                             project dependent parameters are evaluated
   *                                            against this project
   * @param errorMessages                       will add error messages for each parameter here
   * @param skipRawDataAndFeatureListParameters skip RawDataFile and FeatureList selections if true
   * @return true if all parameters are set correctly
   */
  boolean checkParameterValues(@NotNull MZmineProject project,
      @NotNull Collection<String> errorMessages, boolean skipRawDataAndFeatureListParameters);

  ParameterSet cloneParameterSet();

  ParameterSet cloneParameterSet(boolean keepSelection);

  /**
   * This method specifies the fitness of a module to process data acquired on a ion mobility
   * spectrometry (IMS)-mass spectrometer. The default implementation returns
   * {@link IonMobilitySupport#UNTESTED}. However, overriding this method is encouraged to clarify
   * it's fitness for ion mobility data, even if it will still return
   * {@link IonMobilitySupport#UNTESTED}.
   *
   * @return true if module supports IMS
   */
  @NotNull
  default IonMobilitySupport getIonMobilitySupport() {
    return IonMobilitySupport.UNTESTED;
  }

  /**
   * Represent method's parameters and their values in human-readable format
   */
  @Override
  String toString();

  ExitCode showSetupDialog(boolean valueCheckRequired);

  /**
   * Called when this parameter set becomes the configuration of a batch queue step
   * {@link MZmineProcessingStep}, either by adding the step, by loading a queue, or by copying a
   * step. So it is false before the step was added and true afterwards.
   *
   * See example of use in {@link FeatureListPreferencesParameters#showSetupDialog(boolean)}
   */
  void setAsBatchStepParameters();

  /**
   * @return true if this set is the stored configuration of a batch step in
   * {@link MZmineProcessingStep}
   */
  boolean isBatchStepParameters();

  /**
   * Set the value of a parameter
   *
   * @param parameter the parameter to change
   * @param value     the new value
   * @param <T>       Value type
   */
  default <T> void setParameter(Parameter<T> parameter, T value) {
    getParameter(parameter).setValue(value);
  }

  default <V, T extends UserParameter<V, ?>> void setParameter(OptionalParameter<T> optParam,
      boolean enabled, V value) {
    getParameter(optParam).setValue(enabled);
    getParameter(optParam).getEmbeddedParameter().setValue(value);
  }

  /**
   * Returns BooleanProperty which value is changed when some parameter of this ParameterSet is
   * changed. It is useful to perform operations directly dependant on the components corresponding
   * to this ParameterSet (e.g. TextField of a parameter is changed -> preview plot is updated).
   *
   * @return BooleanProperty signalizing a change of any parameter of this ParameterSet
   */
  BooleanProperty parametersChangeProperty();

  @Nullable String getOnlineHelpUrl();

  String getModuleNameAttribute();

  void setModuleNameAttribute(String moduleName);

  /**
   * Defines if user has to setup parameters
   *
   * @return true if there are user options
   */
  default boolean hasUserParameters() {
    return Arrays.stream(getParameters())
        .anyMatch(p -> p instanceof UserParameter<?, ?> && !(p instanceof HiddenParameter));
  }

  /**
   * @return true if parameter name is in list of parameter
   */
  default boolean hasParameter(Parameter<?> p) {
    return Arrays.stream(getParameters()).map(Parameter::getName)
        .anyMatch(name -> Objects.equals(p.getName(), name));
  }

  default <V, T extends Parameter<V>> Stream<T> streamForClass(Class<T> parameterClass) {
    return Arrays.stream(getParameters()).filter(parameterClass::isInstance)
        .map(parameterClass::cast);
  }

  /**
   *
   * @return A message that is displayed in an accordion at the top of a parameter dialog.
   */
  default @Nullable Region getMessage() {
    return null;
  }

  /**
   * Presets that are shown in the {@link io.github.mzmine.modules.presets.ModulePresetStore} unless
   * no user presets are available.
   *
   * @return List of presets.
   * @see ModulePresetStore#createDefaults()
   */
  default @NotNull List<ModulePreset> createDefaultPresets() {
    return List.of();
  }

  /**
   * A string containing all messages/hints for old parameters while loading this module from xml.
   * This message is discarded on clone.
   * <p>
   * This also contains all messages from internal embedded {@link EmbeddedParameterSet}.
   *
   * @return A string containing all messages/hints for old parameters while loading this module
   * from xml. Empty if no messages, not null.
   */
  @NotNull String getLoadingVersionMessages();
}
