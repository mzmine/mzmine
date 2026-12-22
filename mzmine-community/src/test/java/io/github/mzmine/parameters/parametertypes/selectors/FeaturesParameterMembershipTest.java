package io.github.mzmine.parameters.parametertypes.selectors;

import io.github.mzmine.datamodel.FeatureStatus;
import io.github.mzmine.datamodel.features.ModularFeature;
import io.github.mzmine.datamodel.features.ModularFeatureList;
import io.github.mzmine.datamodel.features.ModularFeatureListRow;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.project.impl.RawDataFileImpl;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class FeaturesParameterMembershipTest {

  @Test
  void manualSelectionRequiresTheOriginalTableInTheCurrentProject() {
    final var manager = ProjectService.getProjectManager();
    final var previous = manager.getCurrentProject();
    try {
      final var project = new MZmineProjectImpl();
      manager.setCurrentProject(project);
      final var file = new RawDataFileImpl("sample", null, null);
      final var table = new ModularFeatureList("features", null, file);
      final var feature = new ModularFeature(table, file, FeatureStatus.DETECTED);
      final var row = new ModularFeatureListRow(table, 1);
      row.addFeature(file, feature);
      table.addRow(row);
      project.addFile(file);
      project.addFeatureList(table);
      final var selection = new FeaturesParameter();
      selection.setValue(List.of(feature));
      Assertions.assertTrue(selection.checkValue(ProjectService.getProject(), new ArrayList<>()));
      Assertions.assertEquals(List.of(feature), selection.getValue());

      final var other = new MZmineProjectImpl();
      manager.setCurrentProject(other);
      final var otherFile = new RawDataFileImpl(file.getName(), null, null);
      final var otherTable = new ModularFeatureList(table.getName(), null, otherFile);
      final var otherRow = new ModularFeatureListRow(otherTable, row.getID());
      otherRow.addFeature(otherFile, new ModularFeature(otherTable, otherFile, FeatureStatus.DETECTED));
      otherTable.addRow(otherRow);
      other.addFile(otherFile);
      other.addFeatureList(otherTable);
      final var errors = new ArrayList<String>();
      Assertions.assertFalse(selection.checkValue(ProjectService.getProject(), errors));
      Assertions.assertFalse(errors.isEmpty());
      Assertions.assertTrue(selection.getValue().isEmpty());
      Assertions.assertFalse(selection.cloneParameter().checkValue(ProjectService.getProject(), new ArrayList<>()));

      selection.setValue(List.of());
      Assertions.assertTrue(selection.checkValue(ProjectService.getProject(), new ArrayList<>()));
    } finally {
      manager.setCurrentProject(previous);
    }
  }
}
