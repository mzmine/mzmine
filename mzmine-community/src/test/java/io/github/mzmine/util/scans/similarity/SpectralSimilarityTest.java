/*
 * Copyright (c) 2004-2026 The mzmine Development Team
 *
 * Permission is hereby granted, free of charge, to any person
 * obtaining a copy of this software and associated documentation
 * files (the "Software"), to deal in the Software without
 * restriction, including without limitation the rights to use,
 * copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the
 * Software is furnished to do so, subject to the following
 * conditions:
 *
 * The above copyright notice and this permission notice shall be
 * included in all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
 * EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES
 * OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT
 * HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
 * WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING
 * FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR
 * OTHER DEALINGS IN THE SOFTWARE.
 */

package io.github.mzmine.util.scans.similarity;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.mzmine.datamodel.DataPoint;
import io.github.mzmine.datamodel.impl.SimpleDataPoint;
import io.github.mzmine.util.spectraldb.entry.DBEntryField;
import io.github.mzmine.util.spectraldb.entry.DataPointsTag;
import io.github.mzmine.util.spectraldb.entry.SpectralDBAnnotation;
import io.github.mzmine.util.spectraldb.entry.SpectralLibraryEntry;
import io.github.mzmine.util.spectraldb.entry.SpectralLibraryEntryFactory;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;
import java.util.Map;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.XMLStreamWriter;
import org.junit.jupiter.api.Test;

class SpectralSimilarityTest {

  // a library spectrum at integer m/z, out of m/z order
  private static final DataPoint LIB_57 = new SimpleDataPoint(57, 30);
  private static final DataPoint LIB_43 = new SimpleDataPoint(43, 100);
  private static final DataPoint LIB_71 = new SimpleDataPoint(71, 20);
  // an accurate-mass query whose first two signals a scorer sums into integer m/z 43
  private static final DataPoint QUERY_43A = new SimpleDataPoint(43.0178, 80);
  private static final DataPoint QUERY_43B = new SimpleDataPoint(43.0542, 20);
  private static final DataPoint QUERY_57 = new SimpleDataPoint(57.0699, 40);
  private static final DataPoint QUERY_85 = new SimpleDataPoint(85.1012, 10);

  /**
   * A scorer's result where both query signals summed into m/z 43 pair with library signal 43.
   */
  private static SpectralSimilarity summedMatch() {
    final List<DataPoint[]> pairs = List.of(new DataPoint[]{LIB_43, QUERY_43A},
        new DataPoint[]{LIB_43, QUERY_43B}, new DataPoint[]{LIB_57, QUERY_57});
    return new SpectralSimilarity("external", 0.9, 2, 0.75,
        new DataPoint[]{LIB_57, LIB_43, LIB_71},
        new DataPoint[]{QUERY_57, QUERY_85, QUERY_43B, QUERY_43A}, pairs);
  }

  @Test
  void scorerReportedValuesAndRepeatedPairsAreKept() {
    final SpectralSimilarity similarity = summedMatch();
    assertEquals(0.9, similarity.getScore());
    assertEquals(2, similarity.getOverlap());
    // not recomputed from the pairs, which name library signal 43 twice
    assertEquals(0.75, similarity.getExplainedLibraryIntensity());
    assertArrayEquals(new DataPoint[]{LIB_43, LIB_57, LIB_71}, similarity.getLibrary());
    assertArrayEquals(new DataPoint[]{QUERY_43A, QUERY_43B, QUERY_57, QUERY_85},
        similarity.getQuery());
    final DataPoint[][] aligned = similarity.getAlignedDataPoints();
    assertArrayEquals(new DataPoint[]{LIB_43, LIB_43, LIB_57}, aligned[0]);
    assertArrayEquals(new DataPoint[]{QUERY_43A, QUERY_43B, QUERY_57}, aligned[1]);
  }

  @Test
  void repeatedPairsSurviveTheProjectFile() throws XMLStreamException {
    final SpectralSimilarity similarity = summedMatch();
    final StringWriter xml = new StringWriter();
    final XMLStreamWriter writer = XMLOutputFactory.newInstance().createXMLStreamWriter(xml);
    similarity.saveToXML(writer);
    writer.close();

    final XMLStreamReader reader = XMLInputFactory.newInstance()
        .createXMLStreamReader(new StringReader(xml.toString()));
    reader.nextTag();
    final SpectralSimilarity loaded = SpectralSimilarity.loadFromXML(reader);
    assertEquals(similarity, loaded);
    assertEquals(0.75, loaded.getExplainedLibraryIntensity());
  }

  @Test
  void unalignedSignalsOfRepeatedPairs() {
    final SpectralLibraryEntry entry = SpectralLibraryEntryFactory.create(null,
        Map.of(DBEntryField.NAME, "summed"), new DataPoint[]{LIB_43, LIB_57, LIB_71});
    final SpectralDBAnnotation annotation = new SpectralDBAnnotation(entry, summedMatch(), null,
        null, null, null, null);
    assertArrayEquals(new DataPoint[]{LIB_71},
        annotation.getLibraryDataPoints(DataPointsTag.UNALIGNED));
    assertArrayEquals(new DataPoint[]{QUERY_85},
        annotation.getQueryDataPoints(DataPointsTag.UNALIGNED));
  }
}
