/*
 * Copyright (c) 2004-2024 The MZmine Development Team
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

package io.github.mzmine.modules.io.import_rawdata_mzml.spectral_processor;

import io.github.mzmine.datamodel.Scan;
import io.github.mzmine.modules.io.import_rawdata_all.spectral_processor.SimpleSpectralArrays;
import io.github.mzmine.modules.io.import_rawdata_all.spectral_processor.processors.CropMzMsProcessor;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CropMzMsProcessorTest {

  @Mock
  Scan scan;

  private final SimpleSpectralArrays input = new SimpleSpectralArrays(
      new double[]{0d, 5d, 10d, 11d}, new double[]{100d, 400d, 200d, 900d});

  @Test
  void cropsMs1AtInclusiveBoundsAndPreservesPairs() {
    Mockito.doReturn(1).when(scan).getMSLevel();

    final SimpleSpectralArrays result = new CropMzMsProcessor(5d, 10d).processScan(scan, input);

    Assertions.assertArrayEquals(new double[]{5d, 10d}, result.mzs());
    Assertions.assertArrayEquals(new double[]{400d, 200d}, result.intensities());
  }

  @Test
  void keepsOnlyOnePeakInsideTheRange() {
    Mockito.doReturn(1).when(scan).getMSLevel();

    final SimpleSpectralArrays result = new CropMzMsProcessor(4d, 6d).processScan(scan, input);

    Assertions.assertArrayEquals(new double[]{5d}, result.mzs());
    Assertions.assertArrayEquals(new double[]{400d}, result.intensities());
  }

  @Test
  void keepsAllMs1PeaksWhenTheRangeContainsTheEntireSpectrum() {
    Mockito.doReturn(1).when(scan).getMSLevel();

    for (final CropMzMsProcessor processor : new CropMzMsProcessor[]{
        new CropMzMsProcessor(0d, 11d), new CropMzMsProcessor(-1000d, 1000d)}) {
      final SimpleSpectralArrays result = processor.processScan(scan, input);
      // Preserve the no-copy path when all peaks are in range.
      Assertions.assertSame(input, result);
      Assertions.assertArrayEquals(input.mzs(), result.mzs());
      Assertions.assertArrayEquals(input.intensities(), result.intensities());
    }
  }

  @Test
  void cropsWithoutScanMetadata() {
    final SimpleSpectralArrays result = new CropMzMsProcessor(5d, 10d).processScan(null, input);

    Assertions.assertArrayEquals(new double[]{5d, 10d}, result.mzs());
    Assertions.assertArrayEquals(new double[]{400d, 200d}, result.intensities());
  }

  @Test
  void doesNotCropMs2() {
    Mockito.doReturn(2).when(scan).getMSLevel();

    final SimpleSpectralArrays result = new CropMzMsProcessor(5d, 10d).processScan(scan, input);

    Assertions.assertArrayEquals(new double[]{0d, 5d, 10d, 11d}, result.mzs());
    Assertions.assertArrayEquals(new double[]{100d, 400d, 200d, 900d}, result.intensities());
  }
}
