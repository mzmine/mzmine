package io.github.mzmine.modules.io.spectral_library_from_matches;

import io.github.mzmine.datamodel.DataPoint;
import io.github.mzmine.datamodel.features.compoundannotations.DatabaseReference;
import io.github.mzmine.datamodel.impl.SimpleDataPoint;
import io.github.mzmine.modules.dataprocessing.id_nist_mspepsearch.NistPepSearchTask;
import io.github.mzmine.util.spectraldb.entry.DBEntryField;
import io.github.mzmine.util.spectraldb.entry.SpectralDBEntry;
import io.github.mzmine.util.spectraldb.entry.SpectralLibrary;
import io.github.mzmine.util.spectraldb.entry.SpectralLibraryEntry;
import io.github.mzmine.util.spectraldb.entry.SpectralLibraryEntryFactory;
import java.io.File;
import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class MatchesSubsetLibraryTaskTest {

  private static final DataPoint[] PEAKS = {new SimpleDataPoint(100, 50)};

  @Test
  void mzatlasEntriesAreCommercial() {
    final SpectralLibraryEntry entry = SpectralLibraryEntryFactory.createForDatabase(null,
        Map.of(DBEntryField.NAME, "Example compound"), PEAKS,
        DatabaseReference.of("nist26", null, "2026.1"));

    Assertions.assertTrue(MatchesSubsetLibraryTask.isCommercial(entry));
  }

  @Test
  void nistMsPepSearchHitsAreCommercial() {
    final SpectralLibraryEntry entry = new SpectralDBEntry(null, new double[0], new double[0]);
    entry.putIfNotNull(DBEntryField.SOFTWARE, NistPepSearchTask.SEARCH_METHOD);

    Assertions.assertTrue(MatchesSubsetLibraryTask.isCommercial(entry));
  }

  @Test
  void importedLibraryEntriesAreNotCommercial() {
    final SpectralLibrary library = new SpectralLibrary(null, new File("open_library.mgf"));
    library.addEntry(new SpectralDBEntry(null, new double[]{100}, new double[]{50}));
    final SpectralLibraryEntry entry = library.getEntries().getFirst();

    Assertions.assertFalse(MatchesSubsetLibraryTask.isCommercial(entry));
  }

  @Test
  void subsetLibraryEntriesAreNotCommercial() {
    // the subset library of this task has an empty file path, not none
    final SpectralLibrary library = new SpectralLibrary(null, "subset_library", new File(""));
    library.addEntry(new SpectralDBEntry(null, new double[]{100}, new double[]{50}));
    final SpectralLibraryEntry entry = library.getEntries().getFirst();

    Assertions.assertFalse(MatchesSubsetLibraryTask.isCommercial(entry));
  }

  @Test
  void entriesWithoutSourceAreNotCommercial() {
    final SpectralLibraryEntry entry = new SpectralDBEntry(null, new double[]{100},
        new double[]{50});

    Assertions.assertFalse(MatchesSubsetLibraryTask.isCommercial(entry));
  }
}
