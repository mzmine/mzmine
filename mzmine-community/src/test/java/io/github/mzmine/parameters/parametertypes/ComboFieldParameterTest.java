package io.github.mzmine.parameters.parametertypes;

import io.github.mzmine.util.XMLUtils;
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
    cloned.loadValueFromXML(XMLUtils.load("<parameter>75\tCOUNT</parameter>").getDocumentElement());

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
    original.loadValueFromXML(xml);
    Assertions.assertEquals("75", original.getValue().getFieldText());
    Assertions.assertEquals(Mode.COUNT, original.getValue().getValueType());
  }

  private enum Mode {
    COUNT, PERCENT
  }
}
