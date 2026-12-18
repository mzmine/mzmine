package io.github.mzmine.modules.dataprocessing.id_spectral_library_analog_search;

import io.github.mzmine.modules.dataprocessing.group_spectral_networking.SpectralNetworkingOptions;
import io.github.mzmine.modules.dataprocessing.group_spectral_networking.cosine_no_precursor.NoPrecursorCosineSpectralNetworkingParameters;
import io.github.mzmine.modules.dataprocessing.group_spectral_networking.modified_cosine.ModifiedCosineSpectralNetworkingParameters;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.selectors.FeatureListsParameter;
import io.github.mzmine.parameters.parametertypes.selectors.SpectralLibrarySelection;
import io.github.mzmine.parameters.parametertypes.selectors.SpectralLibrarySelectionParameter;
import io.github.mzmine.parameters.parametertypes.selectors.SpectralLibrarySelectionType;
import io.github.mzmine.parameters.parametertypes.submodules.ModuleOptionsEnumComboParameter;
import java.util.ArrayList;
import java.util.List;
import javax.xml.parsers.DocumentBuilderFactory;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

class AnalogSpectralLibrarySearchParametersTest {

  private static @NotNull ParameterSet parameters() {
    return new AnalogSpectralLibrarySearchParameters().cloneParameterSet();
  }

  @Test
  void algorithmsKeepTheNetworkingNamesAndStableIds() {
    Assertions.assertEquals(SpectralNetworkingOptions.getSpectralSimAlgorithms().length,
        AnalogSearchAlgorithm.values().length, "no algorithm added");
    for (final AnalogSearchAlgorithm algorithm : AnalogSearchAlgorithm.values()) {
      final SpectralNetworkingOptions networking = algorithm.networkingOption();
      Assertions.assertEquals(networking.getStableId(), algorithm.getStableId());
      Assertions.assertEquals(networking.toString(), algorithm.toString());
      Assertions.assertEquals(networking.getModuleClass(), algorithm.getModuleClass());
    }
    // the cosines extend the networking parameters by the mzatlas databases
    Assertions.assertInstanceOf(AnalogModifiedCosineParameters.class,
        AnalogSearchAlgorithm.MODIFIED_COSINE.getModuleParameters());
    Assertions.assertInstanceOf(ModifiedCosineSpectralNetworkingParameters.class,
        AnalogSearchAlgorithm.MODIFIED_COSINE.getModuleParameters());
    Assertions.assertInstanceOf(AnalogNoPrecursorCosineParameters.class,
        AnalogSearchAlgorithm.COSINE_NO_PRECURSOR.getModuleParameters());
    Assertions.assertTrue(AnalogSearchAlgorithm.MODIFIED_COSINE.supportsMzatlas());
    Assertions.assertTrue(AnalogSearchAlgorithm.COSINE_NO_PRECURSOR.supportsMzatlas());
    Assertions.assertFalse(AnalogSearchAlgorithm.MS2_DEEPSCORE.supportsMzatlas());
    Assertions.assertFalse(AnalogSearchAlgorithm.DREAMS.supportsMzatlas());
  }

  @Test
  void molecularNetworkingKeepsItsParametersWithoutDatabases() {
    Assertions.assertTrue(new ModifiedCosineSpectralNetworkingParameters().cloneParameterSet()
        .tryGetParameter(AnalogModifiedCosineParameters.databases).isEmpty());
    Assertions.assertTrue(new NoPrecursorCosineSpectralNetworkingParameters().cloneParameterSet()
        .tryGetParameter(AnalogNoPrecursorCosineParameters.databases).isEmpty());
  }

  @Test
  void newParametersSearchMzatlasDatabases() {
    final ParameterSet parameters = parameters();
    Assertions.assertEquals(AnalogSearchAlgorithm.MODIFIED_COSINE,
        parameters.getValue(AnalogSpectralLibrarySearchParameters.algorithm));
    final ModuleOptionsEnumComboParameter<AnalogSearchAlgorithm> algorithm = parameters.getParameter(
        AnalogSpectralLibrarySearchParameters.algorithm);
    for (final AnalogSearchAlgorithm option : AnalogSearchAlgorithm.values()) {
      final boolean searched =
          option.selectedDatabases(algorithm.getEmbeddedParameters(option)) != null;
      Assertions.assertEquals(option.supportsMzatlas(), searched, option.toString());
    }
  }

  @Test
  void noLibraryIsRequired() {
    // the task fails if neither libraries nor mzatlas databases can be searched
    final ParameterSet parameters = parameters();
    parameters.setParameter(AnalogSpectralLibrarySearchParameters.libraries,
        new SpectralLibrarySelection(SpectralLibrarySelectionType.SPECIFIC, List.of()));
    final List<String> errors = new ArrayList<>();
    final boolean valid = parameters.getParameter(AnalogSpectralLibrarySearchParameters.libraries)
        .checkValue(errors);
    Assertions.assertTrue(valid, errors.toString());
  }

  @Test
  void batchesSavedWithTheNetworkingOptionsLoadWithoutDatabases() throws Exception {
    // the analog search parameters before the mzatlas databases
    final ModuleOptionsEnumComboParameter<SpectralNetworkingOptions> oldAlgorithm = new ModuleOptionsEnumComboParameter<>(
        AnalogSpectralLibrarySearchParameters.algorithm.getName(), "",
        SpectralNetworkingOptions.getSpectralSimAlgorithms(),
        SpectralNetworkingOptions.MODIFIED_COSINE);
    final ParameterSet old = new SimpleParameterSet(new FeatureListsParameter(),
        new SpectralLibrarySelectionParameter(), oldAlgorithm);
    old.getParameter(oldAlgorithm)
        .setOptionGetParameters(SpectralNetworkingOptions.COSINE_NO_PRECURSOR)
        .setParameter(NoPrecursorCosineSpectralNetworkingParameters.MIN_MATCH, 5);
    old.getParameter(oldAlgorithm).getEmbeddedParameters(SpectralNetworkingOptions.MODIFIED_COSINE)
        .setParameter(ModifiedCosineSpectralNetworkingParameters.MIN_MATCH, 7);

    final ParameterSet loaded = parameters();
    loaded.loadValuesFromXML(toXml(old));
    final ModuleOptionsEnumComboParameter<AnalogSearchAlgorithm> algorithm = loaded.getParameter(
        AnalogSpectralLibrarySearchParameters.algorithm);
    Assertions.assertEquals(AnalogSearchAlgorithm.COSINE_NO_PRECURSOR, algorithm.getValue());
    final ParameterSet noPrecursor = algorithm.getEmbeddedParameters(
        AnalogSearchAlgorithm.COSINE_NO_PRECURSOR);
    final ParameterSet modifiedCosine = algorithm.getEmbeddedParameters(
        AnalogSearchAlgorithm.MODIFIED_COSINE);
    Assertions.assertEquals(5,
        noPrecursor.getValue(NoPrecursorCosineSpectralNetworkingParameters.MIN_MATCH));
    Assertions.assertEquals(7,
        modifiedCosine.getValue(ModifiedCosineSpectralNetworkingParameters.MIN_MATCH));
    // old batches keep searching the imported libraries only
    Assertions.assertNull(
        AnalogSearchAlgorithm.COSINE_NO_PRECURSOR.selectedDatabases(noPrecursor));
    Assertions.assertNull(AnalogSearchAlgorithm.MODIFIED_COSINE.selectedDatabases(modifiedCosine));

    // a batch saved with the databases keeps them on
    final ParameterSet reloaded = parameters();
    reloaded.loadValuesFromXML(toXml(parameters()));
    Assertions.assertNotNull(AnalogSearchAlgorithm.MODIFIED_COSINE.selectedDatabases(
        reloaded.getEmbeddedParameterValue(AnalogSpectralLibrarySearchParameters.algorithm)));
  }

  private static @NotNull Element toXml(@NotNull final ParameterSet parameters)
      throws Exception {
    final Document document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        .newDocument();
    final Element element = document.createElement("parameters");
    document.appendChild(element);
    parameters.saveValuesToXML(element);
    return element;
  }
}
