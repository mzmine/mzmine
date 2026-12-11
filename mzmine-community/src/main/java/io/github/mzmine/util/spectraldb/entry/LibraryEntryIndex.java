package io.github.mzmine.util.spectraldb.entry;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.Set;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Finds the entry of a spectral library that is identical to an entry loaded from elsewhere, like a
 * saved project, so the library instance can be used instead of a copy. Entries are identical if
 * they have the same fields and the same signals. Only the hash of each entry is kept, not a copy of
 * its fields.
 */
public final class LibraryEntryIndex {

  /**
   * {@link SpectralDBEntry#setStructure} fills or overwrites these fields when the structure is
   * harmonized on first use. A saved entry and a freshly imported library entry may differ only in
   * them.
   */
  private static final Set<DBEntryField> STRUCTURE_FIELDS = EnumSet.of(DBEntryField.SMILES,
      DBEntryField.ISOMERIC_SMILES, DBEntryField.INCHIKEY, DBEntryField.INCHI, DBEntryField.FORMULA,
      DBEntryField.EXACT_MASS);

  // first entry per hash, the others with the same hash go to collisions to keep the index small
  private final Int2ObjectMap<SpectralDBEntry> firstEntries;
  private final Int2ObjectMap<List<SpectralDBEntry>> collisions = new Int2ObjectOpenHashMap<>();

  /**
   * @param library all entries of this library are indexed
   */
  public LibraryEntryIndex(@NotNull SpectralLibrary library) {
    final List<SpectralLibraryEntry> entries = library.getEntries();
    firstEntries = new Int2ObjectOpenHashMap<>(entries.size());
    for (SpectralLibraryEntry entry : entries) {
      if (entry instanceof SpectralDBEntry dbEntry) {
        add(dbEntry);
      }
    }
  }

  private void add(@NotNull SpectralDBEntry entry) {
    final int hash = hash(entry);
    final SpectralDBEntry first = firstEntries.putIfAbsent(hash, entry);
    if (first != null) {
      collisions.computeIfAbsent(hash, _ -> new ArrayList<>(2)).add(entry);
    }
  }

  /**
   * Harmonizes the structure of a candidate entry if needed, which also happens on its first use.
   *
   * @param entry the entry to look for, usually not part of the library
   * @return the first identical entry of the library or null if there is none
   */
  public synchronized @Nullable SpectralDBEntry findIdentical(@NotNull SpectralDBEntry entry) {
    final int hash = hash(entry);
    final SpectralDBEntry first = firstEntries.get(hash);
    if (first == null) {
      return null;
    }
    if (isIdentical(first, entry)) {
      return first;
    }
    final List<SpectralDBEntry> others = collisions.get(hash);
    if (others == null) {
      return null;
    }
    for (SpectralDBEntry other : others) {
      if (isIdentical(other, entry)) {
        return other;
      }
    }
    return null;
  }

  /**
   * @return true if both entries have the same signals and fields
   */
  static boolean isIdentical(@NotNull SpectralDBEntry candidate, @NotNull SpectralDBEntry entry) {
    if (candidate.getClass() != entry.getClass()
        || candidate.getNumberOfDataPoints() != entry.getNumberOfDataPoints()
        || !hasSameFieldsExceptStructure(candidate, entry) || !hasSameSignals(candidate, entry)) {
      return false;
    }
    if (candidate.equals(entry)) {
      return true;
    }
    // the structure is harmonized lazily, so one of both may still hold the raw structure fields
    if (!candidate.isStructureHarmonized()) {
      candidate.getStructure();
    }
    if (!entry.isStructureHarmonized()) {
      entry.getStructure();
    }
    return candidate.equals(entry);
  }

  private static boolean hasSameSignals(@NotNull SpectralDBEntry a, @NotNull SpectralDBEntry b) {
    for (int i = 0; i < a.getNumberOfDataPoints(); i++) {
      // bit equality like Arrays.equals: the saved text of a double parses back to the same bits
      if (Double.doubleToLongBits(a.getMzValue(i)) != Double.doubleToLongBits(b.getMzValue(i))
          || Double.doubleToLongBits(a.getIntensityValue(i)) != Double.doubleToLongBits(
          b.getIntensityValue(i))) {
        return false;
      }
    }
    return true;
  }

  private static boolean hasSameFieldsExceptStructure(@NotNull SpectralDBEntry a,
      @NotNull SpectralDBEntry b) {
    return countComparedFields(a) == countComparedFields(b) && a.getFields().entrySet().stream()
        .filter(e -> isCompared(e.getKey())).allMatch(
            e -> b.getFields().containsKey(e.getKey()) && Objects.equals(e.getValue(),
                b.getFields().get(e.getKey())));
  }

  private static long countComparedFields(@NotNull SpectralDBEntry entry) {
    return entry.getFields().keySet().stream().filter(LibraryEntryIndex::isCompared).count();
  }

  private static boolean isCompared(@NotNull DBEntryField field) {
    return !field.isRuntimeOnly() && !STRUCTURE_FIELDS.contains(field);
  }

  /**
   * Same entries have the same hash before and after their structure is harmonized.
   */
  private static int hash(@NotNull SpectralDBEntry entry) {
    int hash = entry.getNumberOfDataPoints();
    for (Entry<DBEntryField, Object> field : entry.getFields().entrySet()) {
      if (isCompared(field.getKey())) {
        // order independent sum like Map#hashCode
        hash += (31 * field.getKey().ordinal()) ^ Objects.hashCode(field.getValue());
      }
    }
    return hash;
  }

  /**
   * @return number of indexed entries
   */
  public int size() {
    return firstEntries.size() + collisions.values().stream().mapToInt(List::size).sum();
  }
}
