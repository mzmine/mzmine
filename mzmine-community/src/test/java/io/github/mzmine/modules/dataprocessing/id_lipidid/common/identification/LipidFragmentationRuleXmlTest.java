package io.github.mzmine.modules.dataprocessing.id_lipidid.common.identification;

import io.github.mzmine.datamodel.IonizationType;
import io.github.mzmine.modules.dataprocessing.id_lipidid.common.lipids.LipidAnnotationLevel;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.XMLStreamWriter;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class LipidFragmentationRuleXmlTest {

  @Test
  void ms1OnlyAndMs2RulesRoundTrip() throws XMLStreamException {
    final LipidFragmentationRule ms1Only = new LipidFragmentationRule(
        IonizationType.AMMONIUM.getPolarity(), IonizationType.AMMONIUM);
    final LipidFragmentationRule ms2 = new LipidFragmentationRule(
        IonizationType.NEGATIVE_HYDROGEN.getPolarity(), IonizationType.NEGATIVE_HYDROGEN,
        LipidFragmentationRuleType.ACYLCHAIN_PLUS_FORMULA_FRAGMENT,
        LipidAnnotationLevel.MOLECULAR_SPECIES_LEVEL, "+O2-H2", LipidFragmentationRuleRating.MAJOR,
        20);

    final List<LipidFragmentationRule> loaded = roundTrip(List.of(ms1Only, ms2));

    Assertions.assertEquals(2, loaded.size());
    final LipidFragmentationRule loadedMs1 = loaded.get(0);
    Assertions.assertEquals(IonizationType.AMMONIUM, loadedMs1.getIonizationType());
    Assertions.assertNull(loadedMs1.getLipidFragmentationRuleType());
    Assertions.assertNull(loadedMs1.getLipidFragmentInformationLevelType());

    final LipidFragmentationRule loadedMs2 = loaded.get(1);
    Assertions.assertEquals(ms2.getIonizationType(), loadedMs2.getIonizationType());
    Assertions.assertEquals(ms2.getLipidFragmentationRuleType(),
        loadedMs2.getLipidFragmentationRuleType());
    Assertions.assertEquals(ms2.getLipidFragmentInformationLevelType(),
        loadedMs2.getLipidFragmentInformationLevelType());
    Assertions.assertEquals(ms2.getLipidFragmentationRuleRating(),
        loadedMs2.getLipidFragmentationRuleRating());
    Assertions.assertEquals(ms2.getMolecularFormula(), loadedMs2.getMolecularFormula());
    Assertions.assertEquals(ms2.getRelativeIntensityWeight(),
        loadedMs2.getRelativeIntensityWeight());
  }

  @Test
  void precursorAtMolecularSpeciesLevelIsInvalid() {
    final LipidFragmentationRule precursor = new LipidFragmentationRule(
        IonizationType.POSITIVE_HYDROGEN.getPolarity(), IonizationType.POSITIVE_HYDROGEN,
        LipidFragmentationRuleType.PRECURSOR, LipidAnnotationLevel.MOLECULAR_SPECIES_LEVEL);
    Assertions.assertFalse(LipidFragmentationRule.validate(precursor).isOk());

    final LipidFragmentationRule chain = new LipidFragmentationRule(
        IonizationType.NEGATIVE_HYDROGEN.getPolarity(), IonizationType.NEGATIVE_HYDROGEN,
        LipidFragmentationRuleType.ACYLCHAIN_FRAGMENT,
        LipidAnnotationLevel.MOLECULAR_SPECIES_LEVEL);
    Assertions.assertTrue(LipidFragmentationRule.validate(chain).isOk());
  }

  /**
   * @param rules saved inside one root element
   * @return the rules loaded from the written XML
   */
  private static @NotNull List<LipidFragmentationRule> roundTrip(
      @NotNull List<LipidFragmentationRule> rules) throws XMLStreamException {
    final StringWriter out = new StringWriter();
    final XMLStreamWriter writer = XMLOutputFactory.newInstance().createXMLStreamWriter(out);
    writer.writeStartDocument();
    writer.writeStartElement("rules");
    for (final LipidFragmentationRule rule : rules) {
      rule.saveToXML(writer);
    }
    writer.writeEndElement();
    writer.writeEndDocument();
    writer.close();

    final XMLStreamReader reader = XMLInputFactory.newInstance()
        .createXMLStreamReader(new StringReader(out.toString()));
    final List<LipidFragmentationRule> loaded = new ArrayList<>();
    while (reader.hasNext()) {
      reader.next();
      if (reader.isStartElement() && reader.getLocalName().equals("lipidfragmentationrule")) {
        loaded.add(LipidFragmentationRule.loadFromXML(reader));
      }
    }
    return loaded;
  }
}
