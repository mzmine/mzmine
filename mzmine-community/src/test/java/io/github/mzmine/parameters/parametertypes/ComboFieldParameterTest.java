package io.github.mzmine.parameters.parametertypes;

import io.github.mzmine.modules.visualization.msms.MsMsParameters;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.util.XMLUtils;
import java.util.ArrayList;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class ComboFieldParameterTest {

  @Test
  void clonedTextAndChoiceCompareByValue() {
    final var original = new ComboFieldParameter<>("Filter", "Fixture", Mode.class, false,
        new ComboFieldValue<>("95", Mode.PERCENT));
    final var cloned = original.cloneParameter();
    Assertions.assertTrue(original.valueEquals(cloned));

    cloned.getValue().setValueType(Mode.COUNT);
    Assertions.assertFalse(original.valueEquals(cloned));

    cloned.getValue().setValueType(Mode.PERCENT);
    cloned.getValue().setFieldText("75");
    Assertions.assertFalse(original.valueEquals(cloned));
  }

  @Test
  void loadingDraftAndEditingClonedValueDoNotChangeOriginal() throws Exception {
    final var original = new ComboFieldParameter<>("Filter", "Fixture", Mode.class, false,
        new ComboFieldValue<>("95", Mode.PERCENT));
    final var cloned = original.cloneParameter();
    cloned.loadValueFromXML(ProjectService.getProject(), XMLUtils.load("<parameter>75\tCOUNT</parameter>").getDocumentElement());

    Assertions.assertEquals("75", cloned.getValue().getFieldText());
    Assertions.assertEquals(Mode.COUNT, cloned.getValue().getValueType());
    Assertions.assertEquals("95", original.getValue().getFieldText());
    Assertions.assertEquals(Mode.PERCENT, original.getValue().getValueType());

    final var edited = original.cloneParameter();
    edited.getValue().setFieldText("20");
    Assertions.assertEquals("95", original.getValue().getFieldText());
  }

  @Test
  void loadsNonDefaultValueIntoAnUnsetParameter() throws Exception {
    final var original = new ComboFieldParameter<>("Filter", "Fixture", Mode.class, false, null);
    final var xml = XMLUtils.load("<parameter>75\tCOUNT</parameter>").getDocumentElement();
    original.loadValueFromXML(ProjectService.getProject(), xml);
    Assertions.assertEquals("75", original.getValue().getFieldText());
    Assertions.assertEquals(Mode.COUNT, original.getValue().getValueType());
  }

  @Test
  void emptyDisabledMsMsFilterKeepsItsDefault() throws Exception {
    final var parameters = new MsMsParameters().cloneParameterSet();
    final var filter = parameters.getParameter(MsMsParameters.intensityFiltering);
    final var xml = XMLUtils.load("<parameter selected=\"false\"/>").getDocumentElement();
    filter.loadValueFromXML(ProjectService.getProject(), xml);

    Assertions.assertFalse(filter.getValue());
    Assertions.assertEquals("95", filter.getEmbeddedParameter().getValue().getFieldText());
  }

  @Test
  void rejectsAnEnabledMsMsFilterWithoutAValue() throws Exception {
    final var parameters = new MsMsParameters().cloneParameterSet();
    final var filter = parameters.getParameter(MsMsParameters.intensityFiltering);
    final var xml = XMLUtils.load("<parameter selected=\"true\"/>").getDocumentElement();
    Assertions.assertThrows(IllegalArgumentException.class, () -> filter.loadValueFromXML(ProjectService.getProject(), xml));
    Assertions.assertFalse(filter.getValue());
    Assertions.assertEquals("95", filter.getEmbeddedParameter().getValue().getFieldText());
  }

  @Test
  void enabledMsMsFilterLoadsItsSavedValue() throws Exception {
    final var parameters = new MsMsParameters().cloneParameterSet();
    final var filter = parameters.getParameter(MsMsParameters.intensityFiltering);
    final var type = filter.getEmbeddedParameter().getValue().getValueType();
    final var xml = XMLUtils.newDocument().createElement("parameter");
    xml.setAttribute("selected", "true");
    xml.setTextContent("75\t" + type);
    filter.loadValueFromXML(ProjectService.getProject(), xml);

    Assertions.assertTrue(filter.checkValue(ProjectService.getProject(), new ArrayList<>()));
    Assertions.assertTrue(filter.getValue());
    Assertions.assertEquals("75", filter.getEmbeddedParameter().getValue().getFieldText());
  }

  private enum Mode {
    COUNT, PERCENT
  }
}
