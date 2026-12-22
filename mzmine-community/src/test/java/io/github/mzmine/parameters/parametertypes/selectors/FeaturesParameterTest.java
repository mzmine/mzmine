package io.github.mzmine.parameters.parametertypes.selectors;

import io.github.mzmine.datamodel.FeatureStatus;
import io.github.mzmine.datamodel.features.ModularFeature;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.ModularFeatureListRow;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.project.impl.RawDataFileImpl;
import io.github.mzmine.util.XMLUtils;
import java.util.ArrayList;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Element;

/**
 * The project is never set as the current project. All evaluations need to use the passed project.
 */
class FeaturesParameterTest {

  private final MZmineProjectImpl project = new MZmineProjectImpl();
  private final RawDataFileImpl target = new RawDataFileImpl("sample & reference", null, null);
  private final RawDataFileImpl other = new RawDataFileImpl("control", null, null);
  private final ModularFeatureList flist = new ModularFeatureList("features & matches", null,
      List.of(target, other));
  private final ModularFeature chosen = new ModularFeature(flist, target, FeatureStatus.DETECTED);
  private final ModularFeature alternate = new ModularFeature(flist, other, FeatureStatus.DETECTED);

  @BeforeEach
  void prepareProject() {
    Assertions.assertNotSame(project, ProjectService.getProject());
    project.addFile(target);
    project.addFile(other);
    flist.addRow(new ModularFeatureListRow(flist, 41));
    final var row = new ModularFeatureListRow(flist, 3);
    row.addFeature(target, chosen);
    row.addFeature(other, alternate);
    chosen.setMZ(100d);
    chosen.setRT(1f);
    alternate.setMZ(101d);
    alternate.setRT(1f);
    flist.addRow(row);
    project.addFeatureList(flist);
  }

  @Test
  void selectionIsEvaluatedOnThePassedProject() {
    final var parameter = new FeaturesParameter();
    parameter.setValue(FeaturesSelection.of(List.of(chosen)));
    assertSelected(parameter, chosen);

    // empty project
    final var otherProject = new MZmineProjectImpl();
    Assertions.assertTrue(parameter.getValue().getMatchingFeatures(otherProject).isEmpty());
    final var errors = new ArrayList<String>();
    Assertions.assertFalse(parameter.checkValue(otherProject, errors));
    Assertions.assertFalse(errors.isEmpty());

    // same names in another project resolve to the feature of that project
    final var otherFile = new RawDataFileImpl(target.getName(), null, null);
    final var otherList = new ModularFeatureList(flist.getName(), null, otherFile);
    final var otherFeature = new ModularFeature(otherList, otherFile, FeatureStatus.DETECTED);
    final var otherRow = new ModularFeatureListRow(otherList, 3);
    otherRow.addFeature(otherFile, otherFeature);
    otherList.addRow(otherRow);
    otherProject.addFile(otherFile);
    otherProject.addFeatureList(otherList);
    Assertions.assertSame(otherFeature,
        parameter.getValue().getMatchingFeatures(otherProject).getFirst());
    Assertions.assertSame(chosen, parameter.getValue().getMatchingFeatures(project).getFirst());

    parameter.setValue(new FeaturesSelection());
    Assertions.assertTrue(parameter.checkValue(new MZmineProjectImpl(), new ArrayList<>()));
  }

  @Test
  void selectionCanBeLoadedBeforeTheFeatureList() throws Exception {
    final var parameter = new FeaturesParameter();
    project.removeFeatureList(flist);

    parameter.loadValueFromXML(project, reference(3));
    final var copy = parameter.cloneParameter();
    Assertions.assertFalse(copy.checkValue(project, new ArrayList<>()));
    // unresolved references are kept
    Assertions.assertEquals("3", save(copy).getAttribute("peaklist_row_id"));

    project.addFeatureList(flist);
    assertSelected(copy, chosen);
    assertSelected(parameter, chosen);

    project.removeFeatureList(flist);
    Assertions.assertTrue(parameter.getValue().getMatchingFeatures(project).isEmpty());
    Assertions.assertFalse(parameter.checkValue(project, new ArrayList<>()));
  }

  @Test
  void renamedFeatureListIsStillSelectedAndSavedWithItsCurrentName() throws Exception {
    final var parameter = new FeaturesParameter();
    parameter.setValue(FeaturesSelection.of(List.of(chosen)));
    flist.setName("renamed");
    assertSelected(parameter, chosen);

    final var saved = save(parameter);
    Assertions.assertEquals("renamed", saved.getAttribute("peaklist_name"));
    final var loaded = new FeaturesParameter();
    loaded.loadValueFromXML(project, (Element) saved.getParentNode());
    assertSelected(loaded, chosen);
  }

  @Test
  void roundTripKeepsOrderAndEquality() throws Exception {
    final var configured = new FeaturesParameter();
    configured.setValue(FeaturesSelection.of(List.of(alternate, chosen)));
    final var xml = (Element) save(configured).getParentNode();

    final var loaded = new FeaturesParameter();
    loaded.loadValueFromXML(project,
        XMLUtils.load(XMLUtils.saveToString(xml)).getDocumentElement());
    assertSelected(loaded, alternate, chosen);
    Assertions.assertTrue(configured.valueEquals(loaded));

    loaded.setValue(FeaturesSelection.of(List.of(chosen)));
    Assertions.assertFalse(configured.valueEquals(loaded));
  }

  @Test
  void missingReferenceFailsTheCheck() throws Exception {
    final var parameter = new FeaturesParameter();
    final var saved = reference(999);
    saved.appendChild(saved.getOwnerDocument().importNode(reference(3).getFirstChild(), true));
    parameter.loadValueFromXML(project, saved);
    Assertions.assertEquals(List.of(chosen), parameter.getValue().getMatchingFeatures(project));
    Assertions.assertFalse(parameter.checkValue(project, new ArrayList<>()));
    Assertions.assertFalse(parameter.cloneParameter().checkValue(project, new ArrayList<>()));
  }

  @Test
  void malformedEntryRejectsTheSelectionAsAWhole() throws Exception {
    final var parameter = new FeaturesParameter();
    final var saved = reference(3);
    XMLUtils.appendElement(saved, "feature").setAttribute("peaklist_name", flist.getName());

    Assertions.assertThrows(IllegalArgumentException.class,
        () -> parameter.loadValueFromXML(project, saved));
    Assertions.assertTrue(parameter.getValue().references().isEmpty());
    Assertions.assertFalse(parameter.checkValue(project, new ArrayList<>()));
    Assertions.assertFalse(parameter.cloneParameter().checkValue(project, new ArrayList<>()));
  }

  private void assertSelected(final @NotNull FeaturesParameter parameter,
      final @NotNull ModularFeature... expected) {
    Assertions.assertEquals(List.of(expected), parameter.getValue().getMatchingFeatures(project));
    Assertions.assertTrue(parameter.checkValue(project, new ArrayList<>()));
  }

  /**
   * @return the first saved feature element
   */
  private @NotNull Element save(final @NotNull FeaturesParameter parameter) throws Exception {
    final var xml = XMLUtils.newDocument().createElement("parameter");
    parameter.saveValueToXML(project, xml);
    return (Element) xml.getFirstChild();
  }

  /**
   * @param rowId persisted row ID
   * @return feature selection XML
   */
  private @NotNull Element reference(final int rowId) throws Exception {
    final var root = XMLUtils.newDocument().createElement("parameter");
    final var feature = XMLUtils.appendElement(root, "feature");
    feature.setAttribute("peaklist_name", flist.getName());
    feature.setAttribute("peaklist_row_id", Integer.toString(rowId));
    feature.setAttribute("rawdatafile_name", target.getName());
    return root;
  }
}
