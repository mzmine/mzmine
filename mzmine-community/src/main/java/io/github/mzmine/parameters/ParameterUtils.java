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

import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.datamodel.features.FeatureList.FeatureListAppliedMethod;
import io.github.mzmine.datamodel.features.FeatureList;
import io.github.mzmine.modules.MZmineModule;
import io.github.mzmine.modules.MZmineModuleCategory;
import io.github.mzmine.modules.MZmineProcessingModule;
import io.github.mzmine.modules.MZmineProcessingStep;
import io.github.mzmine.modules.batchmode.BatchQueueParameter;
import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.EmbeddedParameter;
import io.github.mzmine.parameters.parametertypes.EmbeddedParameterSet;
import io.github.mzmine.parameters.parametertypes.EncryptionKeyParameter;
import io.github.mzmine.parameters.parametertypes.HiddenParameter;
import io.github.mzmine.parameters.parametertypes.OptionalParameter;
import io.github.mzmine.parameters.parametertypes.OptionalParameterComponent;
import io.github.mzmine.parameters.parametertypes.combonested.NestedComboParameter;
import io.github.mzmine.parameters.parametertypes.combowithinput.ComboWithInputParameter;
import io.github.mzmine.parameters.parametertypes.filenames.FileNameSuffixExportParameter;
import io.github.mzmine.parameters.parametertypes.filenames.FileNamesParameter;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsParameter;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsSelection;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesParameter;
import io.github.mzmine.parameters.parametertypes.selectors.RawDataFilesSelection;
import io.github.mzmine.parameters.parametertypes.selectors.ScanSelectionParameter;
import io.github.mzmine.parameters.parametertypes.submodules.ModuleOptionsEnumComboParameter;
import io.github.mzmine.parameters.parametertypes.submodules.OptionalModuleComponent;
import io.github.mzmine.util.XMLUtils;
import io.github.mzmine.util.concurrent.CloseableReentrantReadWriteLock;
import io.github.mzmine.util.files.FileAndPathUtil;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javafx.beans.property.BooleanProperty;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleButton;
import javax.xml.parsers.ParserConfigurationException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

public class ParameterUtils {

  private static final Logger logger = Logger.getLogger(ParameterUtils.class.getName());

  private static final CloseableReentrantReadWriteLock parameterEditLock = new CloseableReentrantReadWriteLock();


  /**
   * @param before original parameter set, or null for a newly added set
   * @param after reviewed parameter set
   * @param nested compare active settings individually, including steps in a batch queue
   * @return changed values in display order, followed by removed settings
   */
  public static @NotNull List<ParameterChange> diff(final @Nullable ParameterSet before,
      final @NotNull ParameterSet after, final boolean nested) {
    final var original = before == null ? Map.<List<String>, ParameterValue>of()
        : parameterValues(before, nested);
    final var updated = parameterValues(after, nested);
    final var paths = new LinkedHashSet<>(updated.keySet());
    paths.addAll(original.keySet());
    final List<ParameterChange> changes = new ArrayList<>();
    for (final var path : paths) {
      final var oldValue = original.get(path);
      final var newValue = updated.get(path);
      if (newValue == null || oldValue == null || !sameValue(newValue, oldValue, nested)) {
        changes.add(new ParameterChange(path, oldValue, newValue));
      }
    }
    return List.copyOf(changes);
  }

  /**
   * @param updated new setting at this path
   * @param original prior setting at this path
   * @param nested compare effective input rules independently of their evaluation caches
   * @return whether the setting kept its value
   */
  private static boolean sameValue(final @NotNull ParameterValue updated,
      final @NotNull ParameterValue original, final boolean nested) {
    if (updated.choice() != null || original.choice() != null) {
      return Objects.equals(updated.choice(), original.choice());
    }
    final var after = updated.parameter();
    final var before = original.parameter();
    if (nested && after.getValue() instanceof RawDataFilesSelection a
        && before.getValue() instanceof RawDataFilesSelection b) {
      return a.getSelectionType() == b.getSelectionType() && switch (a.getSelectionType()) {
        case SPECIFIC_FILES -> {
          final var left = a.getSpecificFilesPlaceholders();
          final var right = b.getSpecificFilesPlaceholders();
          // A native editor can resolve a name-only placeholder into the same project file.
          yield Arrays.equals(left, right) || left != null && right != null && left.length == right.length
              && IntStream.range(0, left.length).allMatch(i ->
                  Objects.equals(left[i], right[i]) || left[i] != null && right[i] != null
                      && left[i].matches(right[i].getMatchingFile()));
        }
        case NAME_PATTERN -> Objects.equals(a.getNamePattern(), b.getNamePattern());
        case BY_METADATA -> Objects.equals(a.getIncludeMetadataSelection(), b.getIncludeMetadataSelection())
            && Objects.equals(a.getExcludeMetadataSelection(), b.getExcludeMetadataSelection());
        case ALL_FILES, GUI_SELECTED_FILES, BATCH_LAST_FILES -> true;
      };
    }
    if (nested && after.getValue() instanceof FeatureListsSelection a
        && before.getValue() instanceof FeatureListsSelection b) {
      return a.getSelectionType() == b.getSelectionType() && switch (a.getSelectionType()) {
        case SPECIFIC_FEATURELISTS -> Arrays.equals(a.getSpecificFeatureLists(), b.getSpecificFeatureLists());
        case NAME_PATTERN -> Objects.equals(a.getNamePattern(), b.getNamePattern());
        case ALL_FEATURELISTS, GUI_SELECTED_FEATURELISTS, BATCH_LAST_FEATURELISTS -> true;
      };
    }
    return after.valueEquals(before);
  }

  /**
   * @param set source of the values
   * @param nested expand enabled settings and selected algorithms into qualified paths
   * @return ordered values referencing the supplied parameter set
   */
  public static @NotNull Map<List<String>, ParameterValue> parameterValues(
      final @NotNull ParameterSet set, final boolean nested) {
    final Map<List<String>, ParameterValue> result = new LinkedHashMap<>();
    for (final var parameter : set.getParameters()) {
      final var path = List.of(parameter.getName());
      if (nested) collectValue(result, path, parameter);
      else result.put(path, new ParameterValue(parameter, null));
    }
    return result;
  }

  /**
   * @param result receives leaves and choices in native display order
   * @param path qualified name of this setting
   * @param parameter active native setting
   */
  private static void collectValue(final @NotNull Map<List<String>, ParameterValue> result,
      final @NotNull List<String> path, final @NotNull Parameter<?> parameter) {
    if (parameter.isSensitive() || parameter instanceof HiddenParameter<?>) {
      result.put(path, new ParameterValue(parameter, null));
      return;
    }
    if (parameter instanceof BatchQueueParameter batch && batch.getValue() != null) {
      int index = 0;
      for (final var step : batch.getValue()) {
        final var stepPath = appendPath(path, "Step " + ++index);
        result.put(stepPath, new ParameterValue(parameter, step.getModule().getClass().getName()));
        collectSet(result, appendPath(stepPath, step.getModule().getName()), step.getParameterSet());
      }
      return;
    }
    if (parameter instanceof OptionalParameter<?> optional) {
      final boolean enabled = Boolean.TRUE.equals(optional.getValue());
      result.put(path, new ParameterValue(parameter, Boolean.toString(enabled)));
      if (enabled) collectValue(result, appendPath(path, optional.getEmbeddedParameter().getName()),
          optional.getEmbeddedParameter());
      return;
    }
    if (parameter instanceof ComboWithInputParameter<?, ?, ?> combo && combo.getValue() != null) {
      final String choice = combo.getValue().getSelectedOption().getUniqueID();
      result.put(path, new ParameterValue(parameter, choice));
      if (combo.useEmbeddedParameter()) collectValue(result, appendPath(path, choice), combo.getEmbeddedParameter());
      return;
    }
    if (parameter instanceof NestedComboParameter combo) {
      final String choice = combo.getSelectedChoice();
      result.put(path, new ParameterValue(parameter, choice));
      final var selected = combo.getChoices().get(choice);
      if (selected != null) collectSet(result, appendPath(path, choice), selected);
      return;
    }
    if (parameter instanceof EmbeddedParameterSet<?, ?> group) {
      final String choice = switch (parameter) {
        case ModuleOptionsEnumComboParameter<?> combo when combo.getValue() != null -> combo.getValue().getStableId();
        case ScanSelectionParameter scan -> Boolean.toString(scan.isActive());
        default -> parameter.getValue() instanceof Boolean flag ? flag.toString() : null;
      };
      if (choice != null) result.put(path, new ParameterValue(parameter, choice));
      if (!"false".equals(choice) && group.getEmbeddedParameters() != null) {
        collectSet(result, parameter instanceof ModuleOptionsEnumComboParameter<?> && choice != null
            ? appendPath(path, choice) : path, group.getEmbeddedParameters());
      }
      return;
    }
    result.put(path, new ParameterValue(parameter, null));
  }

  /**
   * @param result ordered settings collected so far
   * @param path parent setting or batch step
   * @param set active branch
   */
  private static void collectSet(final @NotNull Map<List<String>, ParameterValue> result,
      final @NotNull List<String> path, final @NotNull ParameterSet set) {
    for (final var child : set.getParameters()) {
      collectValue(result, appendPath(path, child.getName()), child);
    }
  }

  /**
   * @param path parent path
   * @param name next parameter, option or step
   * @return immutable qualified path
   */
  private static @NotNull List<String> appendPath(final @NotNull List<String> path,
      final @NotNull String name) {
    return Stream.concat(path.stream(), Stream.of(name)).toList();
  }

  /**
   * Get the matching feature lists from {@link FeatureListsParameter}.
   *
   * @param parameters the parameters to search in
   * @return the matching featurelist selection
   * @throws IllegalStateException if there are != 1 FeatureListsParameters in the parameters
   */
  @NotNull
  public static FeatureList[] getMatchingFeatureListsFromParameter(
      final @NotNull ParameterSet parameters) throws IllegalStateException {
    // get parameters here only needed to run one task per featureList
    var featureListParameters = parameters.streamForClass(FeatureListsParameter.class).toList();
    int nFlistParams = featureListParameters.size();
    if (featureListParameters.isEmpty()) {
      throw new IllegalStateException(
          "There is no FeatureListsParameter (needs 1) in class " + parameters.getClass()
              .getName());
    }
    if (nFlistParams > 1) {
      throw new IllegalStateException(
          "There are too many (" + nFlistParams + ") FeatureListsParameter in class "
              + parameters.getClass().getName() + ". Can only have 1. Coding error.");
    }
    // exactly one parameter for feature lists found
    return parameters.getValue(featureListParameters.getFirst()).getMatchingFeatureLists();
  }

  /**
   * Get the matching raw data files from {@link RawDataFilesParameter}.
   *
   * @param parameters the parameters to search in
   * @return the matching RawDataFile selection
   * @throws IllegalStateException if there are != 1 RawDataFilesParameter in the parameters
   */
  @NotNull
  public static RawDataFile[] getMatchingRawDataFilesFromParameter(
      final @NotNull ParameterSet parameters) throws IllegalStateException {
    // get parameters here only needed to run one task per RawDataFile
    var rawFilesParameter = parameters.streamForClass(RawDataFilesParameter.class).toList();
    int nRawFiles = rawFilesParameter.size();
    if (rawFilesParameter.isEmpty()) {
      throw new IllegalStateException(
          "There is no RawDataFilesParameter (needs 1) in class " + parameters.getClass()
              .getName());
    }
    if (nRawFiles > 1) {
      throw new IllegalStateException(
          "There are too many (" + nRawFiles + ") RawDataFilesParameter in class "
              + parameters.getClass().getName() + ". Can only have 1. Coding error.");
    }
    // exactly one parameter for RawDataFiles found
    return parameters.getValue(rawFilesParameter.getFirst()).getMatchingRawDataFiles();
  }

  /**
   * @param parameters    input parameters
   * @param keepSelection keep the selection of raw data files and features lists
   * @return a new array with cloned parameters
   */
  public static Parameter<?> @NotNull [] cloneParameters(Parameter<?> @NotNull [] parameters,
      boolean keepSelection) {
    // Make a deep copy of the parameters
    Parameter<?>[] newParameters = new Parameter[parameters.length];
    for (int i = 0; i < parameters.length; i++) {
      if (parameters[i] instanceof RawDataFilesParameter rfp) {
        newParameters[i] = rfp.cloneParameter(keepSelection);
      } else if (parameters[i] instanceof FeatureListsParameter flp) {
        newParameters[i] = flp.cloneParameter(keepSelection);
      } else {
        newParameters[i] = parameters[i].cloneParameter();
      }
    }
    return newParameters;
  }

  /**
   * Attemp to copy parameters by name (this is how its usually done in MZmine). Exceptions because
   * of changed data types etc are caught and logged.
   *
   * @param source source parameters
   * @param target target parameters will receive values from the source
   */
  public static void copyParameters(final ParameterSet source, final ParameterSet target) {
    Map<String, ? extends Parameter<?>> sourceParams = Arrays.stream(source.getParameters())
        .collect(Collectors.toMap(Parameter::getName, key -> key));
    for (Parameter targetParam : target.getParameters()) {
      Parameter<?> sourceParam = sourceParams.getOrDefault(targetParam.getName(), null);
      if (sourceParam != null) {
        copyParameterValue(sourceParam, targetParam);
      }
    }
  }

  /**
   * Set value of source to target. Also apply to nested parameters of {@link EmbeddedParameter} and
   * {@link EmbeddedParameterSet}
   *
   * @param sourceParam source parameter is set to target
   * @param targetParam target parameter
   */
  public static void copyParameterValue(final Parameter sourceParam, final Parameter targetParam) {
    try {
      targetParam.setValue(sourceParam.getValue());
      if (targetParam instanceof EmbeddedParameterSet<?, ?> targetEm
          && sourceParam instanceof EmbeddedParameterSet<?, ?> sourceEm) {
        copyParameters(sourceEm.getEmbeddedParameters(), targetEm.getEmbeddedParameters());
      }
      if (targetParam instanceof EmbeddedParameter<?, ?, ?> targetEm
          && sourceParam instanceof EmbeddedParameter<?, ?, ?> sourceEm) {
        copyParameterValue(sourceEm.getEmbeddedParameter(), targetEm.getEmbeddedParameter());
      }
      if (targetParam instanceof ScanSelectionParameter target
          && sourceParam instanceof ScanSelectionParameter source) {
        target.setValue(source.isActive(), source.getValue());
      }
    } catch (Exception e) {
      logger.warning(
          "Failed copy parameter value from " + targetParam.getName() + ". " + e.getMessage());
    }
  }

  /**
   * Checks if all parameters in a equal in value to b and vice versa. So the parameters need to
   * exactly match in name and value
   *
   * @param a parameters
   * @param b parameters
   * @return true only if all parameters in a and b equal in name and value
   */
  public static boolean equalValues(final ParameterSet a, final ParameterSet b) {
    return equalValues(a, b, true, true);
  }

  /**
   * Compares two processing steps by their module and parameter values.
   *
   * @param skipFileParameters        whether values of file-name parameters are ignored
   * @param skipRawDataFileParameters whether raw-data-file and file-name parameters are ignored
   */
  public static boolean equalValues(@NotNull final MZmineProcessingStep<?> a,
      @NotNull final MZmineProcessingStep<?> b, final boolean skipFileParameters,
      final boolean skipRawDataFileParameters) {
    return a == b || (a.getModule().equals(b.getModule()) && equalValues(a.getParameterSet(),
        b.getParameterSet(), skipFileParameters, skipRawDataFileParameters));
  }


  /**
   * Checks if all parameters in a equal in value to b and vice versa. So the parameters need to
   * exactly match in name and value
   *
   * @param skipFileParameters        If true, contents of {@link FileNamesParameter} are not
   *                                  compared.
   * @param skipRawDataFileParameters If true, values of {@link RawDataFilesParameter}s and
   *                                  {@link FileNamesParameter}s will be skipped.
   */
  public static boolean equalValues(ParameterSet a, ParameterSet b, boolean skipFileParameters,
      boolean skipRawDataFileParameters) {
    if (a == null || b == null || a.getClass() != b.getClass()) {
      logger.info(() -> "Cannot compare parameters. Either null or not the same class.");
      return false;
    }

    if (a.getParameters().length != b.getParameters().length) {
      return false;
    }

    // order of parameters might be different due to loading from file and change in order in java file
    for (final Parameter<?> param1 : a.getParameters()) {
      try {
        Parameter<?> param2 = b.getParameter(param1);

        if (param1.getClass() != param2.getClass()) {
          logger.finest(
              () -> "Parameters " + param1.getName() + "(" + param1.getClass().getName() + ") and "
                  + param2.getName() + " (" + param2.getClass().getName()
                  + ") are not of the same class.");
          return false;
        }

        if ((param1 instanceof FileNamesParameter && skipFileParameters)
            || (param1 instanceof RawDataFilesParameter) && skipRawDataFileParameters) {
          // it does not matter if the file or raw data selection was different, we need to know
          // if the other values were the same if we want to merge the steps.
          logger.finest(
              () -> "Skipping parameter " + param1.getName() + " of class " + param1.getClass()
                  .getName() + ".");
          continue;
        }

        if (param1 instanceof EmbeddedParameterSet embedded1
            && param2 instanceof EmbeddedParameterSet embedded2 && !equalValues(
            embedded1.getEmbeddedParameters(), embedded2.getEmbeddedParameters(),
            skipFileParameters, skipRawDataFileParameters)) {
          return false;
        }

        if (!param1.valueEquals(param2)) {
          logger.finest(
              () -> "Parameter \"" + param1.getName() + "\" of parameter set " + a.getClass()
                  .getName() + " has different values: " + param1.getValue() + " and "
                  + param2.getValue());
          return false;
        }

      } catch (Exception ex) {
        // parameter does not exist
        logger.log(Level.WARNING,
            "ParameterSet b does not have all parameters available in a. " + ex.getMessage(), ex);
        return false;
      }
    }

    return true;
  }

  /**
   * Now returns the latest method call parameter. Similar to
   * {@link #getParameterOfLatestMethodCall(List, Class, Parameter)} but for ParameterSet matching
   * instead of module.
   *
   * @param appliedMethods all applied methods (newest last)
   * @param parameterClass the parameters to find in applied methods
   * @param parameter      the parameter to extract
   * @return latest method call parameter or empty
   */
  @NotNull
  public static <T> Optional<T> getValueFromAppliedMethods(
      List<FeatureListAppliedMethod> appliedMethods, Class<? extends ParameterSet> parameterClass,
      Parameter<T> parameter) {
    return getParameterFromAppliedMethods(appliedMethods, parameterClass, parameter).map(
        Parameter::getValue);
  }

  /**
   * Now returns the latest method call parameter. Similar to
   * {@link #getParameterOfLatestMethodCall(List, Class, Parameter)} but for ParameterSet matching
   * instead of module.
   *
   * @param appliedMethods all applied methods (newest last)
   * @param parameterClass the parameters to find in applied methods
   * @param parameter      the parameter to extract
   * @return latest method call parameter or empty
   */
  @NotNull
  public static <T extends Parameter<?>> Optional<T> getParameterFromAppliedMethods(
      List<FeatureListAppliedMethod> appliedMethods, Class<? extends ParameterSet> parameterClass,
      T parameter) {

    for (int i = appliedMethods.size() - 1; i >= 0; i--) {
      var appliedMethod = appliedMethods.get(i);

      final ParameterSet params = appliedMethod.getParameters();
      if (params.getClass().equals(parameterClass)) {
        return Optional.ofNullable(params.getParameter(parameter));
      }
    }
    return Optional.empty();
  }


  /**
   * Replaces a file in the first FileNamesParameter of the parameter set. Synchronized method in
   * case multiple tasks want to edit the same parameter set.
   */
  public static boolean replaceRawFileName(ParameterSet parameterSet, File oldPath, File newPath) {
    try (var lock = parameterEditLock.lockWrite()) {

      for (Parameter<?> parameter : parameterSet.getParameters()) {
        if (!(parameter instanceof FileNamesParameter fnp)) {
          continue;
        }
        final File[] files = fnp.getValue();
        for (int i = 0; i < files.length; i++) {
          File file = files[i];
          if (file.equals(oldPath)) {
            files[i] = newPath;
            return true;
          }
        }
      }
    }
    return false;
  }

  /**
   * Stream all parameters and embedded parameters depth first
   *
   * @param params input parameters
   * @return flat stream of parameters
   */
  public static Stream<Parameter<?>> streamParametersDeep(final ParameterSet params) {
    if (params == null) {
      return Stream.empty();
    }

    return Arrays.stream(params.getParameters()).flatMap(ParameterUtils::streamThisAndEmbeddedDeep);
  }

  /**
   * Stream all parameters and embedded parameters depth first
   *
   * @param params input parameters
   * @return flat stream of parameters of specific type
   */
  public static <T extends Parameter<?>> Stream<T> streamParametersDeep(final ParameterSet params,
      final Class<T> paramClass) {
    return streamParametersDeep(params).filter(paramClass::isInstance).map(paramClass::cast);
  }

  /**
   * Stream this parameter and its embedded parameters depth first
   *
   * @param parameter input parameter
   * @return flat stream of this parameter first followed by any embedded parameters
   */
  public static Stream<Parameter<?>> streamThisAndEmbeddedDeep(final Parameter<?> parameter) {
    if (parameter == null) {
      return Stream.empty();
    }
    Stream<Parameter<?>> paramStream = Stream.of(parameter);
    // search for embedded parameters
    switch (parameter) {
      case EmbeddedParameterSet<?, ?> parent -> {
        ParameterSet embedded = parent.getEmbeddedParameters();
        return Stream.concat(paramStream, streamParametersDeep(embedded));
      }
      // optional?
      case EmbeddedParameter<?, ?, ?> parent -> {
        UserParameter<?, ?> embedded = parent.getEmbeddedParameter();
        return Stream.concat(paramStream, streamThisAndEmbeddedDeep(embedded));
      }
      case HiddenParameter<?> parent -> {
        var embedded = parent.getEmbeddedParameter();
        return Stream.concat(paramStream, streamThisAndEmbeddedDeep(embedded));
      }
      default -> {
      }
    }
    return paramStream;
  }


  public static <M extends Class<? extends MZmineModule>> List<FeatureListAppliedMethod> getModuleCalls(
      @NotNull List<@Nullable FeatureListAppliedMethod> appliedMethods, @NotNull M module) {
    final List<FeatureListAppliedMethod> calls = new ArrayList<>();
    for (final FeatureListAppliedMethod method : appliedMethods) {
      if (method != null && module.isInstance(method.getModule())) {
        calls.add(method);
      }
    }
    return calls;
  }

  @Nullable
  public static <M extends Class<? extends MZmineModule>> FeatureListAppliedMethod getLatestModuleCall(
      @NotNull List<@Nullable FeatureListAppliedMethod> appliedMethods, @NotNull M module) {
    for (int i = appliedMethods.size() - 1; i >= 0; i--) {
      final FeatureListAppliedMethod method = appliedMethods.get(i);
      if (method != null && module.isInstance(method.getModule())) {
        return method;
      }
    }
    return null;
  }

  @Nullable
  public static <T, P extends Parameter<T>, M extends Class<? extends MZmineModule>> T getParameterValueOfLatestMethodCall(
      @NotNull List<@Nullable FeatureListAppliedMethod> methods, @NotNull M module,
      @NotNull P parameter) {
    final Parameter<T> param = getParameterOfLatestMethodCall(methods, module, parameter);
    return param != null ? param.getValue() : null;
  }

  @Nullable
  public static <T, M extends Class<? extends MZmineModule>> Parameter<T> getParameterOfLatestMethodCall(
      @NotNull List<@Nullable FeatureListAppliedMethod> methods, @NotNull M module,
      @NotNull Parameter<T> parameter) {
    final FeatureListAppliedMethod method = getLatestModuleCall(methods, module);
    if (method == null) {
      return null;
    }

    return method.getParameters().getParameter(parameter);
  }

  public static <T, M extends Class<MZmineModule>> Parameter<T> getEmbeddedParameterOfLatestMethodCall(
      @NotNull List<@Nullable FeatureListAppliedMethod> methods, @NotNull M module,
      EmbeddedParameterSet<ParameterSet, ?> embedded, @NotNull Parameter<T> parameter) {
    final FeatureListAppliedMethod method = getLatestModuleCall(methods, module);
    if (method == null) {
      return null;
    }
    final ParameterSet parameters = method.getParameters();
    final ParameterSet embeddedParameterValue = parameters.getEmbeddedParameterValue(embedded);
    if (embeddedParameterValue == null) {
      return null;
    }
    return embeddedParameterValue.getParameter(parameter);
  }

  public static <T, M extends Class<MZmineModule>> T getEmbeddedParameterValueOfLatestMethodCall(
      @NotNull List<@Nullable FeatureListAppliedMethod> methods, @NotNull M module,
      EmbeddedParameterSet<ParameterSet, ?> embedded, @NotNull Parameter<T> parameter) {
    final Parameter<T> param = getEmbeddedParameterOfLatestMethodCall(methods, module, embedded,
        parameter);
    if (param == null) {
      return null;
    }
    return param.getValue();
  }

  /**
   * @param batch A list of {@link MZmineProcessingStep}s, e.g.,
   *              {@link io.github.mzmine.modules.batchmode.BatchQueue} or a pre-filtered batch.
   * @return The most-used export path from the {@link FileNameSuffixExportParameter}s.
   */
  @Nullable
  public static <S extends MZmineProcessingStep<?>, T extends Collection<S>> File extractMajorityExportPath(
      T batch) {
    final List<File> allExportPaths = batch.stream().map(MZmineProcessingStep::getParameterSet)
        .<File>mapMulti((paramSet, c) -> streamParametersDeep(paramSet,
            FileNameSuffixExportParameter.class).forEach(fnp -> {
          if (fnp.getValue() != null) {
            c.accept(fnp.getValue().getParentFile());
          }
        })).filter(Objects::nonNull).toList();

    return FileAndPathUtil.getMajorityFilePath(allExportPaths);
  }

  /**
   * @param batch A list of {@link MZmineProcessingStep}s, e.g.,
   *              {@link io.github.mzmine.modules.batchmode.BatchQueue} or a pre-filtered batch.
   * @return The most-used raw file import path. The batch is searched for modules where the
   * {@link MZmineProcessingModule#getModuleCategory()}  is
   * {@link MZmineModuleCategory#RAWDATAIMPORT} is used.
   */
  public static <M extends MZmineProcessingModule, S extends MZmineProcessingStep<M>, T extends List<S>> File extractMajorityRawFileImportFilePath(
      T batch) {
    final List<File> allImportedFiles = batch.stream()
        .filter(step -> step.getModule().getModuleCategory() == MZmineModuleCategory.RAWDATAIMPORT)
        .map(MZmineProcessingStep::getParameterSet).<File>mapMulti((paramSet, c) -> {
          streamParametersDeep(paramSet, FileNamesParameter.class).flatMap(
                  p -> Arrays.stream(p.getValue() != null ? p.getValue() : new File[0]))
              .filter(Objects::nonNull).forEach(c);
        }).toList();
    return FileAndPathUtil.getMajorityFilePath(
        allImportedFiles.stream().map(File::getParentFile).toList());
  }


  /**
   * Maps the names of parameters to the parameter for
   * {@link #loadValuesFromXML(Class, Element, Map)}.
   * <p>
   * Extend this method to map old parameter names (maybe saved to batch files) to the parameter.
   * Only works if the old and new parameters are of the same type (save and load the parameter
   * values the same way).
   * <p></p>
   * Intended usage is: <p></p>
   * {@code nameParameterMap.put("m/z tolerance", getParameter(mzTolerance));}
   * <p>
   * It is important to use {@link ParameterSet#getParameter(Parameter)} instead of directly passing
   * the static final parameter. Otherwise, new parameter set instances will always use the same
   * instance of the parameter.
   *
   * @return map of name to parameter
   */
  public static Map<String, Parameter<?>> getNameParameterMap(Parameter<?>... parameters) {
    Map<String, Parameter<?>> nameParameterMap = HashMap.newHashMap(parameters.length);
    for (final Parameter<?> p : parameters) {
      nameParameterMap.put(p.getName(), p);
    }
    return nameParameterMap;
  }

  /**
   * Load all parameters in name map from xmlElement.
   *
   * @param callerClass      for logging
   * @param nameParameterMap parameter name -> parameter; make sure to use the correct parameters
   *                         here and not the static instance
   * @return A map of loaded parameters with name, parameter
   */
  @NotNull
  public static Map<String, Parameter<?>> loadValuesFromXML(@NotNull Class<?> callerClass,
      @NotNull Element xmlElement, @NotNull Map<String, Parameter<?>> nameParameterMap) {
    // cannot use getElementsByTagName, this goes recursively through all levels
    // finding nested ParameterSets
//    NodeList list = xmlElement.getElementsByTagName(parameterElement);

    Map<String, Parameter<?>> loadedParameters = HashMap.newHashMap(nameParameterMap.size());

    var childNodes = xmlElement.getChildNodes();
    for (int i = 0; i < childNodes.getLength(); i++) {
      if (!(childNodes.item(i) instanceof Element nextElement)
          || !SimpleParameterSet.parameterElement.equals(nextElement.getTagName())) {
        continue;
      }

      String paramName = nextElement.getAttribute(SimpleParameterSet.nameAttribute);
      Parameter<?> param = nameParameterMap.get(paramName);
      if (param != null) {
        try {
          param.loadValueFromXML(nextElement);
          // keep track of all parameters that were actually loaded - this means that some may be missing
          loadedParameters.put(param.getName(), param);
        } catch (Exception e) {
          logger.log(Level.WARNING, "Error while loading parameter values for " + param.getName(),
              e);
        }
      } else {
        // load config reads the EncryptionKeyParameter in a second go
        if (nameParameterMap.values().stream()
            .noneMatch(p -> p instanceof EncryptionKeyParameter)) {
          logger.warning(
              "Cannot find parameter of name %s in ParameterSet %s. This might indicate changes of the parameterset and parameter types".formatted(
                  paramName, callerClass.getName()));
        }
      }
    }
    return loadedParameters;
  }

  public static void saveValuesToXML(Element xmlElement, boolean skipSensitiveParameters,
      Parameter<?>... parameters) {
    Document parentDocument = xmlElement.getOwnerDocument();
    for (Parameter<?> param : parameters) {
      if (skipSensitiveParameters && param.isSensitive()) {
        continue;
      }
      Element paramElement = parentDocument.createElement(SimpleParameterSet.parameterElement);
      paramElement.setAttribute(SimpleParameterSet.nameAttribute, param.getName());
      xmlElement.appendChild(paramElement);
      param.saveValueToXML(paramElement);

    }
  }

  /**
   * Creates XML string from parameters
   *
   * @param parameterSet
   * @return
   */
  public static String saveValuesToXMLString(ParameterSet parameterSet) {
    try {
      final Document document = XMLUtils.newDocument();
      final Element element = document.createElement("parameterset");
      document.appendChild(element);
      // without the version, loading assumes version 1 and reports all version changes since
      // this was the case in the ModulePresets
      element.setAttribute(ParameterSet.MODULE_VERSION_ATTR,
          String.valueOf(parameterSet.getVersion()));

      parameterSet.saveValuesToXML(element);
      return XMLUtils.saveToString(document);
    } catch (Exception exception) {
      logger.log(Level.SEVERE,
          "Error while creating XML string for parameter set " + parameterSet.getClass().getName(),
          exception);
      return null;
    }
  }

  /**
   * Creates XML string from single parameter. Useful in test scenarios
   *
   * @return
   */
  public static String saveParameterToXMLString(Parameter<?> parameter) {
    try {
      final Document document = XMLUtils.newDocument();

      Element paramElement = document.createElement(SimpleParameterSet.parameterElement);
      paramElement.setAttribute(SimpleParameterSet.nameAttribute, parameter.getName());
      document.appendChild(paramElement);
      parameter.saveValueToXML(paramElement);
      return XMLUtils.saveToString(document);
    } catch (Exception exception) {
      logger.log(Level.SEVERE,
          "Error while creating XML string for single parameter " + parameter.getClass().getName(),
          exception);
      return null;
    }
  }

  /**
   * Loads paramter value from xml into the same instance input parameter. Useful in test scenarios
   *
   * @return the input parameter
   */
  @Nullable
  public static <T extends Parameter<?>> T loadParameterFromString(@NotNull T parameter,
      String xml) {
    try {
      final Document document = XMLUtils.load(xml);
      final Element paramElement = (Element) document.getElementsByTagName(
          SimpleParameterSet.parameterElement).item(0);
      parameter.loadValueFromXML(paramElement);
    } catch (Exception exception) {
      logger.log(Level.SEVERE,
          "Error while creating XML string for single parameter " + parameter.getClass().getName(),
          exception);
      return null;
    }
    return parameter;
  }

  public static void loadValuesFromXMLString(ParameterSet parameterSet, String xml)
      throws ParserConfigurationException, IOException, SAXException {
    final Document document = XMLUtils.load(xml);
    final NodeList stepParameters = document.getElementsByTagName("parameterset");
    if (stepParameters.getLength() == 0) {
      throw new IllegalArgumentException("No step_parameters element found in xml string.");
    }
    final org.w3c.dom.Node element = stepParameters.item(0);
    parameterSet.loadValuesFromXML((Element) element);
  }

  /**
   * Useful to check if all parameters are {@link UserParameter} with an editing component.
   */
  public static void assertAllUserParameters(Parameter<?>... parameters) {
    for (Parameter<?> parameter : parameters) {
      if (!(parameter instanceof UserParameter<?, ?>)) {
        throw new IllegalArgumentException(
            "All parameters must be of type UserParameter. Parameter " + parameter.getName()
                + " is of type " + parameter.getClass().getName());
      }
    }
  }

  public static @Nullable BooleanProperty getSelectedProperty(Node comp) {
    return switch (comp) {
      case CheckBox c -> c.selectedProperty();
      case OptionalParameterComponent<?> c -> c.selectedProperty();
      case OptionalModuleComponent c -> c.selectedProperty();
      case RadioButton c -> c.selectedProperty();
      case ToggleButton c -> c.selectedProperty();
      case null, default -> null;
    };
  }

  public static List<? extends Parameter<?>> mapToActualParameters(ParameterSet parameterSet,
      List<? extends Parameter<?>> searchParameters) {
    List<Parameter<?>> actualParameters = new ArrayList<>();
    for (Parameter<?> searchParameter : searchParameters) {
      final Parameter<?> parameter = parameterSet.getParameter(searchParameter);
      if (parameter == null) {
        throw new IllegalArgumentException(
            "Parameter " + searchParameter.getName() + " not found in parameter set "
                + parameterSet.getClass().getName());
      }
      actualParameters.add(parameter);
    }
    return actualParameters;
  }

  public static boolean skipForBatchModeValidation(Parameter<?> param) {
    return param instanceof RawDataFilesParameter || param instanceof FeatureListsParameter;
  }
}
