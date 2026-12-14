package io.github.mzmine.parameters.parametertypes.selectors;

import io.github.mzmine.datamodel.MZmineProject;
import io.github.mzmine.datamodel.RawDataFile;
import io.github.mzmine.modules.visualization.projectmetadata.table.columns.StringMetadataColumn;
import io.github.mzmine.parameters.parametertypes.metadata.MetadataListGroupsSelection;
import io.github.mzmine.project.ProjectService;
import io.github.mzmine.project.impl.MZmineProjectImpl;
import io.github.mzmine.project.impl.RawDataFileImpl;
import io.github.mzmine.util.FeatureListTestUtils;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RawDataFilesMetadataSelectionTest {

  private static final MetadataListGroupsSelection NONE = MetadataListGroupsSelection.NONE;
  private static final MetadataListGroupsSelection QC =
      new MetadataListGroupsSelection("Group", List.of("qc"));
  private final RawDataFilesSelection selection =
      new RawDataFilesSelection(RawDataFilesSelectionType.BY_METADATA);
  private MZmineProject previous;
  private List<RawDataFileImpl> files;

  @BeforeEach
  void setUp() {
    previous = ProjectService.getProject();
    final var project = new MZmineProjectImpl();
    ProjectService.getProjectManager().setCurrentProject(project);
    files = FeatureListTestUtils.createRawFiles(2, "sample", LocalDateTime.of(2026, 1, 1, 0, 0),
        Duration.ofMinutes(1));
    files.forEach(project::addFile);
    final var column = new StringMetadataColumn("Group");
    final var metadata = project.getProjectMetadata();
    metadata.addColumn(column);
    metadata.setValue(column, files.getFirst(), "QC");
    metadata.setValue(column, files.getLast(), "Sample");
  }

  @AfterEach
  void tearDown() {
    ProjectService.getProjectManager().setCurrentProject(previous);
    files.forEach(RawDataFileImpl::close);
  }

  @Test
  void missingColumnOrGroupNeverWidensSelection() {
    final var parameter = new RawDataFilesParameter();
    parameter.setValue(selection);
    for (final var invalid : List.of(NONE, new MetadataListGroupsSelection("Missing", List.of("QC")),
        new MetadataListGroupsSelection("Group", List.of("Missing")))) {
      selection.setMetadataSelection(invalid, NONE);
      Assertions.assertFalse(parameter.checkValue(new ArrayList<>()));
      Assertions.assertEquals(0, selection.getMatchingRawDataFiles().length);
      selection.resetSelection();
    }
  }

  @Test
  void invalidExclusionNeverLeavesAnUnfilteredSet() {
    final var missing = new MetadataListGroupsSelection("Unknown", List.of("QC"));
    selection.setMetadataSelection(NONE, missing);
    Assertions.assertEquals(0, selection.getMatchingRawDataFiles().length);
    selection.resetSelection();
    selection.setMetadataSelection(QC, missing);
    Assertions.assertEquals(0, selection.getMatchingRawDataFiles().length);
  }

  @Test
  void supportsInclusionAndExclusionSeparatelyAndTogether() {
    selection.setMetadataSelection(QC, NONE);
    Assertions.assertArrayEquals(new RawDataFile[]{files.getFirst()}, selection.getMatchingRawDataFiles());
    selection.resetSelection();
    selection.setMetadataSelection(NONE, QC);
    Assertions.assertArrayEquals(new RawDataFile[]{files.getLast()}, selection.getMatchingRawDataFiles());
    selection.resetSelection();
    selection.setMetadataSelection(QC, QC);
    Assertions.assertEquals(0, selection.getMatchingRawDataFiles().length);
  }
}
