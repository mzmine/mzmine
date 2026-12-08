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

package io.github.mzmine.modules.io.projectsave;

import static java.nio.charset.StandardCharsets.UTF_8;

import com.sun.xml.txw2.output.IndentingXMLStreamWriter;
import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.modules.io.projectload.version_3_0.CONST;
import io.github.mzmine.modules.io.projectload.version_3_0.SharedSpectraLoader;
import io.github.mzmine.util.spectraldb.entry.SpectralLibraryEntry;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;
import org.jetbrains.annotations.NotNull;

/**
 * Writes spectra that carry their own data points once per project save. Merged and pseudo spectra
 * and spectral library entries are often referenced many times: the query spectrum of a row by
 * every library match of that row, a library entry by every row it matched, and all of them again
 * by every feature list that copied the rows. The feature list data only gets an empty element with
 * a reference id, the spectra themselves are written to {@link #FILE_NAME} after all feature lists.
 * See {@link SharedSpectraLoader} for the load side.
 * <p>
 * Spectra are matched by object identity, so loading resolves all references to the same single
 * instance again. Raw scans are not shared, they are already saved as a file name and scan index.
 * <p>
 * Ids are ints: each id belongs to a distinct object in memory and the identity map is capped at
 * 2^29 entries.
 */
public final class SharedSpectraSaver {

  public static final String FILE_NAME = FeatureListSaveTask.FLIST_FOLDER + "shared_spectra.xml";

  private static final Logger logger = Logger.getLogger(SharedSpectraSaver.class.getName());

  private final Map<Object, Integer> ids = new IdentityHashMap<>();
  private final List<Object> spectra = new ArrayList<>();

  /**
   * Writes an empty element with a reference to the spectrum if the writer was created by
   * {@link #createWriter(XMLStreamWriter)}. Any other writer, e.g., for the XML export of features
   * or annotations stored in parameters, gets the spectrum inline from the caller.
   *
   * @param elementName the element name the spectrum is written with inline, so the loaders find
   *                    the reference in the same place
   * @param spectrum    a {@link Scan} or {@link SpectralLibraryEntry}
   * @return true if a reference was written, false if the caller needs to write the spectrum
   */
  public static boolean writeReference(@NotNull XMLStreamWriter writer, @NotNull String elementName,
      @NotNull Object spectrum) throws XMLStreamException {
    if (!(writer instanceof SharingXMLStreamWriter sharing)) {
      return false;
    }
    final int id = sharing.saver.register(spectrum);
    writer.writeStartElement(elementName);
    writer.writeAttribute(CONST.XML_SHARED_SPECTRUM_REF_ATTR, String.valueOf(id));
    writer.writeEndElement();
    return true;
  }

  /**
   * @param writer the underlying writer
   * @return an indenting writer that writes shared spectra as references into this saver
   */
  public @NotNull XMLStreamWriter createWriter(@NotNull XMLStreamWriter writer) {
    return new SharingXMLStreamWriter(writer, this);
  }

  private synchronized int register(@NotNull Object spectrum) {
    return ids.computeIfAbsent(spectrum, s -> {
      spectra.add(s);
      return spectra.size() - 1;
    });
  }

  public synchronized int size() {
    return spectra.size();
  }

  public synchronized boolean isEmpty() {
    return spectra.isEmpty();
  }

  /**
   * Writes all registered spectra. Each spectrum is rendered to a buffer first, so one spectrum that
   * fails does not break the file. It is left out, and its references resolve to null on load.
   * Does not close the stream.
   */
  public synchronized void write(@NotNull OutputStream os) throws IOException {
    final XMLOutputFactory xof = XMLOutputFactory.newInstance();
    final ByteArrayOutputStream buffer = new ByteArrayOutputStream();

    os.write("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<%s>\n".formatted(
        CONST.XML_SHARED_SPECTRA_ELEMENT).getBytes(UTF_8));

    int failed = 0;
    for (int id = 0; id < spectra.size(); id++) {
      buffer.reset();
      try {
        // a plain writer: the spectrum and everything inside is written inline
        final XMLStreamWriter writer = new IndentingXMLStreamWriter(
            xof.createXMLStreamWriter(buffer, UTF_8.name()));
        writer.writeStartElement(CONST.XML_SHARED_SPECTRUM_ELEMENT);
        writer.writeAttribute(CONST.XML_SHARED_SPECTRUM_ID_ATTR, String.valueOf(id));
        writeSpectrum(writer, spectra.get(id));
        writer.writeEndElement();
        writer.flush();
        writer.close();
      } catch (Exception e) {
        failed++;
        final int finalId = id;
        logger.log(Level.WARNING, e, () -> "Cannot save shared spectrum %d of type %s".formatted(
            finalId, spectra.get(finalId).getClass().getName()));
        continue;
      }
      buffer.writeTo(os);
      os.write('\n');
    }

    os.write("</%s>\n".formatted(CONST.XML_SHARED_SPECTRA_ELEMENT).getBytes(UTF_8));
    os.flush();

    final int finalFailed = failed;
    logger.info(() -> "Saved %d shared spectra, %d failed".formatted(spectra.size() - finalFailed,
        finalFailed));
  }

  private static void writeSpectrum(@NotNull XMLStreamWriter writer, @NotNull Object spectrum)
      throws XMLStreamException {
    switch (spectrum) {
      case Scan scan -> Scan.saveScanToXML(writer, scan);
      case SpectralLibraryEntry entry -> entry.saveToXML(writer);
      default -> throw new IllegalStateException(
          "Unsupported shared spectrum type " + spectrum.getClass().getName());
    }
  }

  /**
   * Feature list writer of a project save. Only marks the stream, so the spectrum save methods know
   * that they can write a reference into {@link #saver}.
   */
  private static final class SharingXMLStreamWriter extends IndentingXMLStreamWriter {

    private final SharedSpectraSaver saver;

    private SharingXMLStreamWriter(@NotNull XMLStreamWriter writer,
        @NotNull SharedSpectraSaver saver) {
      super(writer);
      this.saver = saver;
    }
  }
}
