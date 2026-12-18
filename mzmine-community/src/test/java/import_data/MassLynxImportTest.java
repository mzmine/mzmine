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

package import_data;

import io.github.mzmine.datamodel.MassSpectrum;
import io.github.mzmine.datamodel.MassSpectrumType;
import io.github.mzmine.datamodel.MobilityScan;
import io.github.mzmine.datamodel.features.ModularDataModel;
import io.github.mzmine.datamodel.features.SimpleModularDataModel;
import io.github.mzmine.datamodel.features.rawfiletypes.AcquisitionSoftwareType;
import io.github.mzmine.datamodel.features.rawfiletypes.AcquisitionSoftwareVersionType;
import io.github.mzmine.datamodel.features.rawfiletypes.InstrumentModelType;
import io.github.mzmine.datamodel.features.rawfiletypes.LcMethodNameType;
import io.github.mzmine.datamodel.features.rawfiletypes.OperatorNameType;
import io.github.mzmine.datamodel.features.rawfiletypes.SampleDescriptionType;
import io.github.mzmine.datamodel.features.rawfiletypes.SampleNameType;
import io.github.mzmine.datamodel.features.rawfiletypes.TuneMethodNameType;
import io.github.mzmine.datamodel.impl.SimpleFrame;
import io.github.mzmine.datamodel.impl.SimpleScan;
import io.github.mzmine.gui.preferences.MassLynxImportOptions;
import io.github.mzmine.gui.preferences.VendorImportParameters;
import io.github.mzmine.gui.preferences.WatersLockmassParameters;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.MassDetectors;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.auto.AutoMassDetectorParameters;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.exactmass.ExactMassDetectorParameters;
import io.github.mzmine.modules.io.import_rawdata_all.AdvancedSpectraImportParameters;
import io.github.mzmine.modules.io.import_rawdata_all.AllSpectralDataImportModule;
import io.github.mzmine.modules.io.import_rawdata_all.AllSpectralDataImportParameters;
import io.github.mzmine.modules.io.import_rawdata_all.spectral_processor.ScanImportProcessorConfig;
import io.github.mzmine.modules.io.import_rawdata_masslynx.MassLynxDataAccess;
import io.github.mzmine.parameters.ParameterSet;
import io.github.mzmine.parameters.parametertypes.selectors.ScanSelection;
import io.github.mzmine.project.impl.IMSRawDataFileImpl;
import io.github.mzmine.project.impl.RawDataFileImpl;
import java.io.File;
import java.time.LocalDateTime;
import java.util.Arrays;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import testutils.MZmineTestUtil;

@DisabledOnOs({OS.MAC, OS.LINUX})
public class MassLynxImportTest {

  @BeforeAll
  static void init() {
    MZmineTestUtil.startMzmineCore();
  }

  public AllSpectralDataImportParameters generateWatersCentroidingParam(File file) {
    VendorImportParameters vendorParam = VendorImportParameters.create(true,
        MassLynxImportOptions.NATIVE_WATERS_CENTROIDING, true,
        WatersLockmassParameters.createDefault(), true,
        VendorImportParameters.DEFAULT_AGILENT_OPTION,
        VendorImportParameters.DEFAULT_PRESSURE_COMPENSATION);
    return (AllSpectralDataImportParameters) AllSpectralDataImportParameters.create(vendorParam,
        new File[]{file}, null, null);
  }

  public AllSpectralDataImportParameters generateMzmineCentroidingParam(File file) {
    VendorImportParameters vendorParam = VendorImportParameters.create(true,
        MassLynxImportOptions.NATIVE_MZMINE_CENTROIDING, true,
        WatersLockmassParameters.createDefault(), true,
        VendorImportParameters.DEFAULT_AGILENT_OPTION,
        VendorImportParameters.DEFAULT_PRESSURE_COMPENSATION);
    return (AllSpectralDataImportParameters) AllSpectralDataImportParameters.create(vendorParam,
        new File[]{file}, null, null);
  }

  public AllSpectralDataImportParameters generateProfileImportParamMzmine(File file) {
    VendorImportParameters vendorParam = VendorImportParameters.create(false,
        MassLynxImportOptions.NATIVE_MZMINE_CENTROIDING, true,
        WatersLockmassParameters.createDefault(), true,
        VendorImportParameters.DEFAULT_AGILENT_OPTION,
        VendorImportParameters.DEFAULT_PRESSURE_COMPENSATION);
    return (AllSpectralDataImportParameters) AllSpectralDataImportParameters.create(vendorParam,
        new File[]{file}, null, null);
  }

  public AllSpectralDataImportParameters generateProfileImportParamWaters(File file) {
    VendorImportParameters vendorParam = VendorImportParameters.create(false,
        MassLynxImportOptions.NATIVE_WATERS_CENTROIDING, true,
        WatersLockmassParameters.createDefault(), true,
        VendorImportParameters.DEFAULT_AGILENT_OPTION,
        VendorImportParameters.DEFAULT_PRESSURE_COMPENSATION);
    return (AllSpectralDataImportParameters) AllSpectralDataImportParameters.create(vendorParam,
        new File[]{file}, null, null);
  }

  public AllSpectralDataImportParameters generateProfileImportAdvancedExactMass(File file) {
    VendorImportParameters vendorParam = VendorImportParameters.create(false,
        MassLynxImportOptions.NATIVE_MZMINE_CENTROIDING, true,
        WatersLockmassParameters.createDefault(), true,
        VendorImportParameters.DEFAULT_AGILENT_OPTION,
        VendorImportParameters.DEFAULT_PRESSURE_COMPENSATION);

    final var param = (ExactMassDetectorParameters) new ExactMassDetectorParameters().cloneParameterSet();
    param.setParameter(ExactMassDetectorParameters.noiseLevel, 0d);
    final var advancedParam = AdvancedSpectraImportParameters.create(MassDetectors.EXACT, param,
        MassDetectors.EXACT, param, null, ScanSelection.ALL_SCANS, false);
    return (AllSpectralDataImportParameters) AllSpectralDataImportParameters.create(vendorParam,
        new File[]{file}, null, null, advancedParam);
  }

  @Test
  public void testProfileNonIms() throws Exception {
    final File ddaNonIms = new File(
        "D:\\OneDrive - mzio GmbH\\Example data - Documents\\Waters\\LC-MS DDA\\pos\\050325_029.raw");
    Assumptions.assumeTrue(ddaNonIms.isDirectory(), "Requires a local Waters raw fixture");

    final AllSpectralDataImportParameters mzmineProfileParam = generateProfileImportParamMzmine(
        ddaNonIms);
    final ScanImportProcessorConfig processorMzmine = AllSpectralDataImportModule.createSpectralProcessors(
        mzmineProfileParam.getEmbeddedParametersIfSelectedOrElse(
            AllSpectralDataImportParameters.advancedImport, null));

    RawDataFileImpl file = new RawDataFileImpl(ddaNonIms.getName(), ddaNonIms.getAbsolutePath(),
        null);
    final double mzmineMz;
    try (final var access = new MassLynxDataAccess(ddaNonIms,
        (VendorImportParameters) mzmineProfileParam.getEmbeddedParameterValue(
            AllSpectralDataImportParameters.vendorOptions), null, processorMzmine)) {
      SimpleScan scan = access.readScan(file, 0, 30);
      Assertions.assertEquals(MassSpectrumType.PROFILE, scan.getSpectrumType());
      mzmineMz = scan.getMzValue(30);
    }

    final AllSpectralDataImportParameters watersProfileParam = generateProfileImportParamWaters(
        ddaNonIms);
    final ScanImportProcessorConfig processorWaters = AllSpectralDataImportModule.createSpectralProcessors(
        watersProfileParam.getEmbeddedParametersIfSelectedOrElse(
            AllSpectralDataImportParameters.advancedImport, null));

    final double watersMz;
    try (final var access = new MassLynxDataAccess(ddaNonIms,
        (VendorImportParameters) watersProfileParam.getEmbeddedParameterValue(
            AllSpectralDataImportParameters.vendorOptions), null, processorWaters)) {
      SimpleScan scan = access.readScan(file, 0, 30);
      Assertions.assertEquals(MassSpectrumType.PROFILE, scan.getSpectrumType());
      watersMz = scan.getMzValue(30);
    }

    Assertions.assertEquals(watersMz, mzmineMz);
  }

  @Test
  public void testCentroidNonIms() throws Exception {
    final File ddaNonIms = new File(
        "D:\\OneDrive - mzio GmbH\\Example data - Documents\\Waters\\LC-MS DDA\\pos\\050325_029.raw");
    Assumptions.assumeTrue(ddaNonIms.isDirectory(), "Requires a local Waters raw fixture");

    final AllSpectralDataImportParameters mzmineCentroidParam = generateMzmineCentroidingParam(
        ddaNonIms);
    final ScanImportProcessorConfig processorMzmine = AllSpectralDataImportModule.createSpectralProcessors(
        mzmineCentroidParam.getEmbeddedParametersIfSelectedOrElse(
            AllSpectralDataImportParameters.advancedImport, null));

    RawDataFileImpl file = new RawDataFileImpl(ddaNonIms.getName(), ddaNonIms.getAbsolutePath(),
        null);
    final double mzmineMz;
    try (final var access = new MassLynxDataAccess(ddaNonIms,
        (VendorImportParameters) mzmineCentroidParam.getEmbeddedParameterValue(
            AllSpectralDataImportParameters.vendorOptions), null, processorMzmine)) {
      SimpleScan scan = access.readScan(file, 0, 30);
      Assertions.assertEquals(MassSpectrumType.CENTROIDED, scan.getSpectrumType());
      mzmineMz = scan.getBasePeakMz();
    }

    final AllSpectralDataImportParameters watersCentroidParam = generateWatersCentroidingParam(
        ddaNonIms);
    final ScanImportProcessorConfig processorWaters = AllSpectralDataImportModule.createSpectralProcessors(
        watersCentroidParam.getEmbeddedParametersIfSelectedOrElse(
            AllSpectralDataImportParameters.advancedImport, null));

    final double watersMz;
    try (final var access = new MassLynxDataAccess(ddaNonIms,
        (VendorImportParameters) watersCentroidParam.getEmbeddedParameterValue(
            AllSpectralDataImportParameters.vendorOptions), null, processorWaters)) {
      SimpleScan scan = access.readScan(file, 0, 30);
      Assertions.assertEquals(MassSpectrumType.CENTROIDED, scan.getSpectrumType());
      watersMz = scan.getBasePeakMz();
    }

    Assertions.assertEquals(watersMz, mzmineMz, 0.0005);
  }

  @Test
  public void testProfileIms() throws Exception {
    final File mseIms = new File(
        "D:\\OneDrive - mzio GmbH\\Example data - Documents\\Waters\\LC-IMS-MS MSe\\20250303_FuncTest2_SST_POS_006R.raw");
    Assumptions.assumeTrue(mseIms.isDirectory(), "Requires a local Waters raw fixture");

    final AllSpectralDataImportParameters mzmineProfileParam = generateProfileImportParamMzmine(
        mseIms);
    final ScanImportProcessorConfig mzmineProcessor = AllSpectralDataImportModule.createSpectralProcessors(
        mzmineProfileParam.getEmbeddedParametersIfSelectedOrElse(
            AllSpectralDataImportParameters.advancedImport, null));

    IMSRawDataFileImpl file = new IMSRawDataFileImpl(mseIms.getName(), mseIms.getAbsolutePath(),
        null);
    final double mzmineMz;
    final double mobScanMzmine;
    try (final var access = new MassLynxDataAccess(mseIms,
        (VendorImportParameters) mzmineProfileParam.getEmbeddedParameterValue(
            AllSpectralDataImportParameters.vendorOptions), null, mzmineProcessor)) {
      SimpleFrame scan = access.readFrame(file, 0, 30);
      mzmineMz = scan.getMzValue(30);
      MobilityScan mobScan = scan.getMobilityScan(30);
      mobScanMzmine = mobScan.getMzValue(1);

      Assertions.assertEquals(MassSpectrumType.PROFILE, scan.getSpectrumType());
      Assertions.assertEquals(MassSpectrumType.PROFILE, mobScan.getSpectrumType());
    }

    final AllSpectralDataImportParameters watersProfileParam = generateProfileImportParamWaters(
        mseIms);
    final ScanImportProcessorConfig processorWaters = AllSpectralDataImportModule.createSpectralProcessors(
        watersProfileParam.getEmbeddedParametersIfSelectedOrElse(
            AllSpectralDataImportParameters.advancedImport, null));

    final double watersMz;
    final double mobScanWaters;
    try (final var access = new MassLynxDataAccess(mseIms,
        (VendorImportParameters) watersProfileParam.getEmbeddedParameterValue(
            AllSpectralDataImportParameters.vendorOptions), null, processorWaters)) {
      SimpleFrame scan = access.readFrame(file, 0, 30);
      watersMz = scan.getMzValue(30);
      MobilityScan mobScan = scan.getMobilityScan(30);
      mobScanWaters = mobScan.getMzValue(1);

      Assertions.assertEquals(MassSpectrumType.PROFILE, scan.getSpectrumType());
      Assertions.assertEquals(MassSpectrumType.PROFILE, mobScan.getSpectrumType());
    }

    Assertions.assertEquals(watersMz, mzmineMz);
    Assertions.assertEquals(mobScanWaters, mobScanMzmine);
  }

  @Test
  public void testCentroidIms() throws Exception {
    final File mseIms = new File(
        "D:\\OneDrive - mzio GmbH\\Example data - Documents\\Waters\\LC-IMS-MS MSe\\20250303_FuncTest2_SST_POS_006R.raw");
    Assumptions.assumeTrue(mseIms.isDirectory(), "Requires a local Waters raw fixture");

    final AllSpectralDataImportParameters mzmineCentroidParam = generateMzmineCentroidingParam(
        mseIms);
    final ScanImportProcessorConfig mzmineTopLevelProcessor = AllSpectralDataImportModule.createSpectralProcessors(
        mzmineCentroidParam.getEmbeddedParametersIfSelectedOrElse(
            AllSpectralDataImportParameters.advancedImport, null));

    IMSRawDataFileImpl file = new IMSRawDataFileImpl(mseIms.getName(), mseIms.getAbsolutePath(),
        null);
    final double mzmineMz;
    final double mobScanMzmine;
    try (final var access = new MassLynxDataAccess(mseIms,
        (VendorImportParameters) mzmineCentroidParam.getEmbeddedParameterValue(
            AllSpectralDataImportParameters.vendorOptions), null, mzmineTopLevelProcessor)) {
      SimpleFrame scan = access.readFrame(file, 0, 77);
      mzmineMz = scan.getBasePeakMz();
      MobilityScan mobScan = scan.getMobilityScan(44);
      mobScanMzmine = mobScan.getBasePeakMz();

      Assertions.assertEquals(MassSpectrumType.CENTROIDED, scan.getSpectrumType());
      Assertions.assertEquals(MassSpectrumType.CENTROIDED, mobScan.getSpectrumType());
    }

    final AllSpectralDataImportParameters watersProfileParam = generateWatersCentroidingParam(
        mseIms);
    final ScanImportProcessorConfig watersTopLevelProcessor = AllSpectralDataImportModule.createSpectralProcessors(
        watersProfileParam.getEmbeddedParametersIfSelectedOrElse(
            AllSpectralDataImportParameters.advancedImport, null));

    final double watersMz;
    final double mobScanWaters;
    try (final var access = new MassLynxDataAccess(mseIms,
        (VendorImportParameters) watersProfileParam.getEmbeddedParameterValue(
            AllSpectralDataImportParameters.vendorOptions), null, watersTopLevelProcessor)) {
      SimpleFrame scan = access.readFrame(file, 0, 77);
      watersMz = scan.getBasePeakMz();
      MobilityScan mobScan = scan.getMobilityScan(44);
      mobScanWaters = mobScan.getBasePeakMz();

      Assertions.assertEquals(MassSpectrumType.CENTROIDED, scan.getSpectrumType());
      Assertions.assertEquals(MassSpectrumType.CENTROIDED, mobScan.getSpectrumType());
    }

    Assertions.assertEquals(watersMz, mzmineMz, 0.0005);
    Assertions.assertEquals(mobScanWaters, mobScanMzmine, 0.0015);
  }

  @Test
  public void testAdvancedCentroiding() throws Exception {
    final File mseIms = new File(
        "D:\\OneDrive - mzio GmbH\\Example data - Documents\\Waters\\LC-IMS-MS MSe\\20250303_FuncTest2_SST_POS_006R.raw");
    Assumptions.assumeTrue(mseIms.isDirectory(), "Requires a local Waters raw fixture");

    IMSRawDataFileImpl file = new IMSRawDataFileImpl(mseIms.getName(), mseIms.getAbsolutePath(),
        null);
    final AllSpectralDataImportParameters exactParam = generateProfileImportAdvancedExactMass(
        mseIms);
    final ScanImportProcessorConfig watersTopLevelProcessor = AllSpectralDataImportModule.createSpectralProcessors(
        exactParam.getEmbeddedParametersIfSelectedOrElse(
            AllSpectralDataImportParameters.advancedImport, null));

    final double watersMz;
    final double mobScanWaters;
    try (final var access = new MassLynxDataAccess(mseIms,
        (VendorImportParameters) exactParam.getEmbeddedParameterValue(
            AllSpectralDataImportParameters.vendorOptions), null, watersTopLevelProcessor)) {
      SimpleFrame scan = access.readFrame(file, 0, 77);
      watersMz = scan.getBasePeakMz();
      MobilityScan mobScan = scan.getMobilityScan(44);
      mobScanWaters = mobScan.getBasePeakMz();

      Assertions.assertEquals(MassSpectrumType.CENTROIDED, scan.getSpectrumType());
      Assertions.assertEquals(MassSpectrumType.CENTROIDED, mobScan.getSpectrumType());
    }

    Assertions.assertEquals(380.2170104980469, watersMz, 0.005);
    Assertions.assertEquals(380.21661376953125, mobScanWaters, 0.0015);
  }

  @Test
  public void testAlreadyCentroided() throws Exception {
    final File alreadyCentroided = new File(
        "D:\\OneDrive - mzio GmbH\\Example data - Documents\\Waters\\mse_20180205_0125.raw");
    Assumptions.assumeTrue(alreadyCentroided.isDirectory(), "Requires a local Waters raw fixture");

    final AllSpectralDataImportParameters mzmineCentroidParam = generateMzmineCentroidingParam(
        alreadyCentroided);
    final ScanImportProcessorConfig processorMzmine = AllSpectralDataImportModule.createSpectralProcessors(
        mzmineCentroidParam.getEmbeddedParametersIfSelectedOrElse(
            AllSpectralDataImportParameters.advancedImport, null));

    RawDataFileImpl file = new RawDataFileImpl(alreadyCentroided.getName(),
        alreadyCentroided.getAbsolutePath(), null);
    final double mzmineMz;
    try (final var access = new MassLynxDataAccess(alreadyCentroided,
        (VendorImportParameters) mzmineCentroidParam.getEmbeddedParameterValue(
            AllSpectralDataImportParameters.vendorOptions), null, processorMzmine)) {
      SimpleScan scan = access.readScan(file, 0, 30);
      Assertions.assertEquals(MassSpectrumType.CENTROIDED, scan.getSpectrumType());
      mzmineMz = scan.getMzValue(30);
    }

    final AllSpectralDataImportParameters profileImport = generateProfileImportParamMzmine(
        alreadyCentroided);
    final ScanImportProcessorConfig profileProcessor = AllSpectralDataImportModule.createSpectralProcessors(
        profileImport.getEmbeddedParametersIfSelectedOrElse(
            AllSpectralDataImportParameters.advancedImport, null));

    final double rawMz;
    try (final var access = new MassLynxDataAccess(alreadyCentroided,
        (VendorImportParameters) profileImport.getEmbeddedParameterValue(
            AllSpectralDataImportParameters.vendorOptions), null, profileProcessor)) {
      SimpleScan scan = access.readScan(file, 0, 30);
      Assertions.assertEquals(MassSpectrumType.CENTROIDED, scan.getSpectrumType());
      rawMz = scan.getMzValue(30);
    }

    Assertions.assertEquals(rawMz, mzmineMz);
  }

  /**
   * mzmine centroiding with advanced AUTO mass detection (noise level 0)
   */
  public AllSpectralDataImportParameters generateMzmineCentroidingAdvancedAutoParam(File file) {
    final VendorImportParameters vendorParam = VendorImportParameters.create(true,
        MassLynxImportOptions.NATIVE_MZMINE_CENTROIDING, true,
        WatersLockmassParameters.createDefault(), true,
        VendorImportParameters.DEFAULT_AGILENT_OPTION,
        VendorImportParameters.DEFAULT_PRESSURE_COMPENSATION);

    final ParameterSet autoParam = MassDetectors.AUTO.getModuleParameters().cloneParameterSet();
    autoParam.setParameter(AutoMassDetectorParameters.noiseLevel, 0d);
    final var advancedParam = AdvancedSpectraImportParameters.create(MassDetectors.AUTO, autoParam,
        MassDetectors.AUTO, autoParam, null, ScanSelection.ALL_SCANS, false);
    return (AllSpectralDataImportParameters) AllSpectralDataImportParameters.create(vendorParam,
        new File[]{file}, null, null, advancedParam);
  }

  private static @NotNull MassLynxDataAccess createAccess(@NotNull final File raw,
      @NotNull final AllSpectralDataImportParameters param) {
    final ScanImportProcessorConfig processor = AllSpectralDataImportModule.createSpectralProcessors(
        param.getEmbeddedParametersIfSelectedOrElse(AllSpectralDataImportParameters.advancedImport,
            null));
    return new MassLynxDataAccess(raw, (VendorImportParameters) param.getEmbeddedParameterValue(
        AllSpectralDataImportParameters.vendorOptions), null, processor);
  }

  private static void assertSameMzs(@NotNull final MassSpectrum expected,
      @NotNull final MassSpectrum actual) {
    Assertions.assertEquals(MassSpectrumType.CENTROIDED, actual.getSpectrumType());
    Assertions.assertArrayEquals(
        Arrays.copyOf(expected.getMzValues(new double[0]), expected.getNumberOfDataPoints()),
        Arrays.copyOf(actual.getMzValues(new double[0]), actual.getNumberOfDataPoints()));
  }

  /**
   * Data centroided by mzmine must be passed to advanced mass detection as centroided. Otherwise
   * the auto mass detector centroids the centroids again and loses most signals.
   */
  @Test
  public void testMzmineCentroidingWithAdvancedMassDetection() throws Exception {
    final File mseIms = new File(
        "D:\\OneDrive - mzio GmbH\\Example data - Documents\\Waters\\LC-IMS-MS MSe\\20250303_FuncTest2_SST_POS_006R.raw");
    final File ddaNonIms = new File(
        "D:\\OneDrive - mzio GmbH\\Example data - Documents\\Waters\\LC-MS DDA\\pos\\050325_029.raw");
    Assumptions.assumeTrue(mseIms.isDirectory() && ddaNonIms.isDirectory(),
        "Requires both local IMS and non-IMS Waters raw fixtures");

    // frames and mobility scans
    final IMSRawDataFileImpl imsFile = new IMSRawDataFileImpl(mseIms.getName(),
        mseIms.getAbsolutePath(), null);
    final SimpleFrame centroidedFrame;
    final SimpleFrame detectedFrame;
    try (final var access = createAccess(mseIms, generateMzmineCentroidingParam(mseIms))) {
      centroidedFrame = access.readFrame(imsFile, 0, 77);
    }
    try (final var access = createAccess(mseIms,
        generateMzmineCentroidingAdvancedAutoParam(mseIms))) {
      detectedFrame = access.readFrame(imsFile, 0, 77);
    }
    assertSameMzs(centroidedFrame, detectedFrame);
    assertSameMzs(centroidedFrame.getMobilityScan(44), detectedFrame.getMobilityScan(44));

    // scans of non ims files
    final RawDataFileImpl ddaFile = new RawDataFileImpl(ddaNonIms.getName(),
        ddaNonIms.getAbsolutePath(), null);
    final SimpleScan centroidedScan;
    final SimpleScan detectedScan;
    try (final var access = createAccess(ddaNonIms, generateMzmineCentroidingParam(ddaNonIms))) {
      centroidedScan = access.readScan(ddaFile, 0, 30);
    }
    try (final var access = createAccess(ddaNonIms,
        generateMzmineCentroidingAdvancedAutoParam(ddaNonIms))) {
      detectedScan = access.readScan(ddaFile, 0, 30);
    }
    assertSameMzs(centroidedScan, detectedScan);
  }

  @Test
  public void testFileMetadata() throws Exception {
    final File raw = new File(
        "D:\\OneDrive - mzio GmbH\\Example data - Documents\\Waters\\LC-MS DDA\\pos\\050325_029.raw");
    Assumptions.assumeTrue(raw.isDirectory(), "Requires a local Waters raw fixture");
    final AllSpectralDataImportParameters param = generateProfileImportParamMzmine(raw);
    final ScanImportProcessorConfig processor = AllSpectralDataImportModule.createSpectralProcessors(
        param.getEmbeddedParametersIfSelectedOrElse(AllSpectralDataImportParameters.advancedImport,
            null));

    final ModularDataModel metadata = new SimpleModularDataModel();
    final LocalDateTime acquisitionDate;
    try (final var access = new MassLynxDataAccess(raw,
        (VendorImportParameters) param.getEmbeddedParameterValue(
            AllSpectralDataImportParameters.vendorOptions), null, processor)) {
      access.applyToFileMetadata(metadata);
      acquisitionDate = access.getAcqDate();
    }

    // values from _header.txt of the file
    Assertions.assertEquals(LocalDateTime.of(2025, 3, 5, 15, 43, 52), acquisitionDate);
    Assertions.assertEquals("Cyclic-IMS", metadata.get(InstrumentModelType.class));
    Assertions.assertEquals("MassLynx", metadata.get(AcquisitionSoftwareType.class));
    Assertions.assertEquals("04.20", metadata.get(AcquisitionSoftwareVersionType.class));
    Assertions.assertEquals("Raw output", metadata.get(SampleDescriptionType.class));
    // HPLC method is empty, the inlet method is used as LC method
    Assertions.assertEquals(
        "D:\\Projects\\CJH Feb25.PRO\\ACQUDB\\small_mols_prem_5min_13total_10_50pc_55",
        metadata.get(LcMethodNameType.class));
    // empty in the header
    Assertions.assertNull(metadata.get(OperatorNameType.class));
    Assertions.assertNull(metadata.get(SampleNameType.class));
    Assertions.assertNull(metadata.get(TuneMethodNameType.class));
  }
}
