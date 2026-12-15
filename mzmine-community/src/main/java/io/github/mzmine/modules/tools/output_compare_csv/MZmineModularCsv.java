package io.github.mzmine.modules.tools.output_compare_csv;

import com.opencsv.exceptions.CsvException;
import io.github.mzmine.datamodel.features.types.DataType;
import io.github.mzmine.datamodel.features.types.DataTypes;
import io.github.mzmine.util.CSVParsingUtils;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public record MZmineModularCsv(Map<Column, ColumnData> data, int numRows) {

  private static final Logger logger = Logger.getLogger(MZmineModularCsv.class.getName());

  public int numColumns() {
    return data.size();
  }

  public List<String> getUniqueRawFiles() {
    return data.keySet().stream().map(Column::rawFile).filter(Objects::nonNull).distinct().toList();
  }

  public List<DataType> getRowTypes() {
    return extractUniqueDataTypes(getRowTypeColumns());
  }

  public List<DataType> getFeatureTypes() {
    return extractUniqueDataTypes(getFeatureTypeColumns());
  }

  public static @NotNull List<DataType> extractUniqueDataTypes(
      final Collection<ColumnData> columns) {
    return columns.stream().map(col -> col.col().type()).filter(Objects::nonNull).distinct()
        .toList();
  }

  public List<ColumnData> getRowTypeColumns() {
    return data.values().stream().filter(cd -> cd.col().rawFile() == null).toList();
  }

  public List<ColumnData> getFeatureTypeColumns() {
    return data.values().stream().filter(cd -> cd.col().rawFile() != null).toList();
  }

  public Collection<Column> columns() {
    return data.keySet();
  }

  /**
   * Reads a rectangular modular CSV with unique headers.
   *
   * @param file the file to read
   * @return the parsed data, or null if the file cannot be read as a modular export
   */
  public static @Nullable MZmineModularCsv parseFile(final @NotNull File file) {
    try {
      return readFile(file);
    } catch (IOException | CsvException e) {
      logger.log(Level.WARNING, "Issue parsing modular csv file from " + file.getAbsolutePath(), e);
      return null;
    }
  }

  /**
   * Reads a modular CSV and preserves the reason for an invalid input.
   *
   * @param file the file to read
   * @return the parsed data
   * @throws IOException if the file cannot be read
   * @throws CsvException if the file contents are invalid
   */
  static @NotNull MZmineModularCsv readFile(final @NotNull File file)
      throws IOException, CsvException {
    final List<String[]> rows = CSVParsingUtils.readDataAutoSeparator(file);
    if (rows.isEmpty()) {
      throw new CsvException("Missing header");
    }
    final String[] headers = rows.getFirst();
    final List<String[]> dataRows = rows.subList(1, rows.size());
    for (int row = 0; row < dataRows.size(); row++) {
      final int cellCount = dataRows.get(row).length;
      if (cellCount != headers.length) {
        throw new CsvException("Data row %d has %d cells but the header has %d columns"
            .formatted(row + 1, cellCount, headers.length));
      }
    }

    final Map<Column, ColumnData> data = HashMap.newHashMap(headers.length);
    for (int i = 0; i < headers.length; i++) {
      final int index = i;
      final Column col = Column.forHeader(headers[index]);
      if (data.containsKey(col)) {
        throw new CsvException("Duplicate header '%s'".formatted(col.header()));
      }
      final List<String> cells = dataRows.stream().map(row -> row[index]).toList();
      data.put(col, ColumnData.create(col, cells));
    }
    return new MZmineModularCsv(data, dataRows.size());
  }

  /**
   * Pair all row columns from this and other table.
   *
   * @return the list of {@link ColumnData} pairs
   */
  public List<ColumnData[]> pairRowColumns(final MZmineModularCsv other) {
    return pairColumns(getRowTypeColumns(), other.getRowTypeColumns());
  }

  /**
   * Pair all feature columns from this and other table.
   *
   * @return the list of {@link ColumnData} pairs
   */
  public List<ColumnData[]> pairFeatureColumns(final MZmineModularCsv other) {
    return pairColumns(getFeatureTypeColumns(), other.getFeatureTypeColumns());
  }


  /**
   * Pair all columns from two lists
   *
   * @return the list of {@link ColumnData} pairs
   */
  public static List<ColumnData[]> pairColumns(final List<ColumnData> first,
      final List<ColumnData> second) {
    final Map<Column, ColumnData> firstMap = first.stream()
        .collect(Collectors.toMap(ColumnData::col, cd -> cd));
    final Map<Column, ColumnData> secondMap = second.stream()
        .collect(Collectors.toMap(ColumnData::col, cd -> cd));

    // collect all columns first
    final HashSet<Column> columns = new HashSet<>(firstMap.keySet());
    columns.addAll(secondMap.keySet());

    return columns.stream().map(col -> new ColumnData[]{firstMap.get(col), secondMap.get(col)})
        .toList();
  }


  /**
   * Column can act as a key in a map to map the data
   *
   * @param header       as in file
   * @param uniqueTypeId the first type ID
   * @param type         the first type
   * @param rawFile      a datafile if this is a feature type
   */
  record Column(@NotNull String header, @NotNull String uniqueTypeId, @Nullable DataType type,
                @Nullable String rawFile) {

    public static Column forHeader(final String header) {
      final String[] parts = header.split(":", -1);

      // need to find last data type for actual data type
      // ion_identity:size size is int
      DataType type = null;
      for (int i = parts.length - 1; i >= 0; i--) {
        type = DataTypes.getTypeForId(parts[i]);
        if (type != null) {
          break;
        }
      }

      if (parts.length >= 3 && "datafile".equals(parts[0])) {
        // parts 0 is datafile
        // parts 1 is the file name
        // rest is uniqueID
        final String uniqueID = Arrays.stream(parts, 2, parts.length)
            .collect(Collectors.joining(":"));
        return new Column(header, uniqueID, type, parts[1]);
      }
      // rows data
      else {
        return new Column(header, header, type, null);
      }
    }

    boolean isFeatureType() {
      return rawFile != null;
    }

    boolean isRowType() {
      return rawFile == null;
    }

    @NotNull String getTypeClassName() {
      return type == null ? "null" : type.getClass().getSimpleName();
    }
  }
}
