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

package io.github.mzmine.modules.batchmode;

import io.github.mzmine.modules.dataprocessing.id_lipidid.common.lipids.custom_class.editor.CustomLipidClassEditorModule;
import io.github.mzmine.datamodel.identities.fx.GlobalIonLibrariesModule;
import io.github.mzmine.modules.MZmineProcessingModule;
import io.github.mzmine.modules.MZmineRunnableModule;
import io.github.mzmine.modules.batchmode.autosave.AutoSaveBatchModule;
import io.github.mzmine.modules.dataanalysis.compounddashboard.CompoundDashboardModule;
import io.github.mzmine.modules.dataanalysis.feat_ms2_similarity_intra.IntraFeatureRowMs2SimilarityModule;
import io.github.mzmine.modules.dataanalysis.pca_new.PCALoadingsExtractionModule;
import io.github.mzmine.modules.dataanalysis.pca_new.PCAModule;
import io.github.mzmine.modules.dataanalysis.spec_chimeric_precursor.PrecursorPurityCheckerModule;
import io.github.mzmine.modules.dataanalysis.statsdashboard.StatsDasboardModule;
import io.github.mzmine.modules.dataanalysis.volcanoplot.VolcanoPlotModule;
import io.github.mzmine.modules.dataanalysis.volcanoplot.VolcanoPlotRegionExtractionModule;
import io.github.mzmine.modules.dataprocessing.align_append_rows.MergeAlignerModule;
import io.github.mzmine.modules.dataprocessing.align_gc.GCAlignerModule;
import io.github.mzmine.modules.dataprocessing.align_join.JoinAlignerModule;
import io.github.mzmine.modules.dataprocessing.align_lcimage.LcImageAlignerModule;
import io.github.mzmine.modules.dataprocessing.align_path.PathAlignerModule;
import io.github.mzmine.modules.dataprocessing.align_ransac.RansacAlignerModule;
import io.github.mzmine.modules.dataprocessing.featdet_adap3d.ADAP3DModule;
import io.github.mzmine.modules.dataprocessing.featdet_adapchromatogrambuilder.ModularADAPChromatogramBuilderModule;
import io.github.mzmine.modules.dataprocessing.featdet_baselinecorrection.BaselineCorrectionModule;
import io.github.mzmine.modules.dataprocessing.featdet_chromatogramdeconvolution.minimumsearch.MinimumSearchFeatureResolverModule;
import io.github.mzmine.modules.dataprocessing.featdet_chromatogramdeconvolution.noiseamplitude.NoiseAmplitudeResolverModule;
import io.github.mzmine.modules.dataprocessing.featdet_chromatogramdeconvolution.savitzkygolay.SavitzkyGolayResolverModule;
import io.github.mzmine.modules.dataprocessing.featdet_denormalize_by_inject_time.DenormalizeScansMultiplyByInjectTimeModule;
import io.github.mzmine.modules.dataprocessing.featdet_gridmass.GridMassModule;
import io.github.mzmine.modules.dataprocessing.featdet_imagebuilder.ImageBuilderModule;
import io.github.mzmine.modules.dataprocessing.featdet_imsexpander.ImsExpanderModule;
import io.github.mzmine.modules.dataprocessing.featdet_ionmobilitytracebuilder.IonMobilityTraceBuilderModule;
import io.github.mzmine.modules.dataprocessing.featdet_maldispotfeaturedetection.MaldiSpotFeatureDetectionModule;
import io.github.mzmine.modules.dataprocessing.featdet_masscalibration.MassCalibrationModule;
import io.github.mzmine.modules.dataprocessing.featdet_massdetection.MassDetectionModule;
import io.github.mzmine.modules.dataprocessing.featdet_mobilityscanmerger.MobilityScanMergerModule;
import io.github.mzmine.modules.dataprocessing.featdet_msn_tree.MsnTreeFeatureDetectionModule;
import io.github.mzmine.modules.dataprocessing.featdet_recursiveimsbuilder.RecursiveIMSBuilderModule;
import io.github.mzmine.modules.dataprocessing.featdet_shoulderpeaksfilter.ShoulderPeaksFilterModule;
import io.github.mzmine.modules.dataprocessing.featdet_smoothing.SmoothingModule;
import io.github.mzmine.modules.dataprocessing.featdet_spectraldeconvolutiongc.SpectralDeconvolutionGCModule;
import io.github.mzmine.modules.dataprocessing.featdet_targeted.TargetedFeatureDetectionModule;
import io.github.mzmine.modules.dataprocessing.filter_alignscans.AlignScansModule;
import io.github.mzmine.modules.dataprocessing.filter_blanksubtraction.FeatureListBlankSubtractionModule;
import io.github.mzmine.modules.dataprocessing.filter_blanksubtraction_chromatograms.ChromatogramBlankSubtractionModule;
import io.github.mzmine.modules.dataprocessing.filter_clearannotations.ClearFeatureAnnotationsModule;
import io.github.mzmine.modules.dataprocessing.filter_cropfilter.CropFilterModule;
import io.github.mzmine.modules.dataprocessing.filter_diams2.DiaMs2CorrModule;
import io.github.mzmine.modules.dataprocessing.filter_duplicatefilter.DuplicateFilterModule;
import io.github.mzmine.modules.dataprocessing.filter_duplicatefilter_gc_ei.GcEiDuplicateFilterModule;
import io.github.mzmine.modules.dataprocessing.filter_extractscans.ExtractScansModule;
import io.github.mzmine.modules.dataprocessing.filter_featurefilter.FeatureFilterModule;
import io.github.mzmine.modules.dataprocessing.filter_featurelistpreferences.FeatureListPreferencesModule;
import io.github.mzmine.modules.dataprocessing.filter_groupms2.GroupMS2Module;
import io.github.mzmine.modules.dataprocessing.filter_groupms2_refine.GroupedMs2RefinementModule;
import io.github.mzmine.modules.dataprocessing.filter_ims_msms_refinement.ImsMs2RefinementModule;
import io.github.mzmine.modules.dataprocessing.filter_interestingfeaturefinder.AnnotateIsomersModule;
import io.github.mzmine.modules.dataprocessing.filter_isotopefinder.IsotopeFinderModule;
import io.github.mzmine.modules.dataprocessing.filter_isotopegrouper.IsotopeGrouperModule;
import io.github.mzmine.modules.dataprocessing.filter_lipidannotationcleanup.LipidAnnotationCleanupModule;
import io.github.mzmine.modules.dataprocessing.filter_lipidpreferredlevel.SetLipidAnnotationLevelModule;
import io.github.mzmine.modules.dataprocessing.filter_maldigroupms2.MaldiGroupMS2Module;
import io.github.mzmine.modules.dataprocessing.filter_maldipseudofilegenerator.MaldiPseudoFileGeneratorModule;
import io.github.mzmine.modules.dataprocessing.filter_merge.RawFileMergeModule;
import io.github.mzmine.modules.dataprocessing.filter_mobilitymzregionextraction.MobilityMzRegionExtractionModule;
import io.github.mzmine.modules.dataprocessing.filter_neutralloss.NeutralLossFilterModule;
import io.github.mzmine.modules.dataprocessing.filter_peakcomparisonrowfilter.PeakComparisonRowFilterModule;
import io.github.mzmine.modules.dataprocessing.filter_rowsfilter.RowsFilterModule;
import io.github.mzmine.modules.dataprocessing.filter_scan_signals.ScanSignalRemovalModule;
import io.github.mzmine.modules.dataprocessing.filter_scanfilters.ScanFiltersModule;
import io.github.mzmine.modules.dataprocessing.filter_scansmoothing.ScanSmoothingModule;
import io.github.mzmine.modules.dataprocessing.filter_sortannotations.PreferredAnnotationRankingModule;
import io.github.mzmine.modules.dataprocessing.filter_splitaligned.SplitAlignedFeatureListModule;
import io.github.mzmine.modules.dataprocessing.gapfill_gc_ei.GcEiGapFillingModule;
import io.github.mzmine.modules.dataprocessing.gapfill_peakfinder.PeakFinderModule;
import io.github.mzmine.modules.dataprocessing.gapfill_peakfinder.multithreaded.MultiThreadPeakFinderModule;
import io.github.mzmine.modules.dataprocessing.gapfill_samerange.SameRangeGapFillerModule;
import io.github.mzmine.modules.dataprocessing.group_compoundgrouper.CompoundGrouperModule;
import io.github.mzmine.modules.dataprocessing.group_compoundgrouper.intensityrepresentation.ConfigCompoundRepresentationModule;
import io.github.mzmine.modules.dataprocessing.group_imagecorrelate.ImageCorrelateGroupingModule;
import io.github.mzmine.modules.dataprocessing.group_metacorrelate.corrgrouping.CorrelateGroupingModule;
import io.github.mzmine.modules.dataprocessing.group_metacorrelate.export.ExportCorrAnnotationModule;
import io.github.mzmine.modules.dataprocessing.group_spectral_networking.MainSpectralNetworkingModule;
import io.github.mzmine.modules.dataprocessing.id_biotransformer.BioTransformerModule;
import io.github.mzmine.modules.dataprocessing.id_ccscalc.CCSCalcModule;
import io.github.mzmine.modules.dataprocessing.id_ccscalibration.external.ExternalCCSCalibrationModule;
import io.github.mzmine.modules.dataprocessing.id_ccscalibration.reference.ReferenceCCSCalibrationModule;
import io.github.mzmine.modules.dataprocessing.id_cliquems.CliqueMSModule;
import io.github.mzmine.modules.dataprocessing.id_formulapredictionfeaturelist.FormulaPredictionFeatureListModule;
import io.github.mzmine.modules.dataprocessing.id_gnpsresultsimport.GNPSResultsImportModule;
import io.github.mzmine.modules.dataprocessing.id_ion_identity_networking.addionannotations.AddIonNetworkingModule;
import io.github.mzmine.modules.dataprocessing.id_ion_identity_networking.checkmsms.IonNetworkMSMSCheckModule;
import io.github.mzmine.modules.dataprocessing.id_ion_identity_networking.clearionids.ClearIonIdentitiesModule;
import io.github.mzmine.modules.dataprocessing.id_ion_identity_networking.formula.createavgformulas.CreateAvgNetworkFormulasModule;
import io.github.mzmine.modules.dataprocessing.id_ion_identity_networking.formula.prediction.FormulaPredictionIonNetworkModule;
import io.github.mzmine.modules.dataprocessing.id_ion_identity_networking.ionidnetworking.IonNetworkingModule;
import io.github.mzmine.modules.dataprocessing.id_ion_identity_networking.refinement.IonNetworkRefinementModule;
import io.github.mzmine.modules.dataprocessing.id_isotopepeakscanner.IsotopePeakScannerModule;
import io.github.mzmine.modules.dataprocessing.id_lipidid.annotation_modules.LipidAnnotationModule;
import io.github.mzmine.modules.dataprocessing.id_localcsvsearch.LocalCSVDatabaseSearchModule;
import io.github.mzmine.modules.dataprocessing.id_ms2search.Ms2SearchModule;
import io.github.mzmine.modules.dataprocessing.id_mzatlas_search.UnifiedSpectralLibrarySearchModule;
import io.github.mzmine.modules.dataprocessing.id_nist.NistMsSearchModule;
import io.github.mzmine.modules.dataprocessing.id_online_reactivity.OnlineLcReactivityModule;
import io.github.mzmine.modules.dataprocessing.id_precursordbsearch.PrecursorDBSearchModule;
import io.github.mzmine.modules.dataprocessing.id_spectral_library_analog_search.AnalogSpectralLibrarySearchModule;
import io.github.mzmine.modules.dataprocessing.id_spectral_library_match.SpectralLibrarySearchModule;
import io.github.mzmine.modules.dataprocessing.id_spectral_library_match.library_to_featurelist.SpectralLibraryToFeatureListModule;
import io.github.mzmine.modules.dataprocessing.norm_intensity.IntensityNormalizerModule;
import io.github.mzmine.modules.dataprocessing.norm_remove_scanrtcal.RemoveScanRtCorrectionModule;
import io.github.mzmine.modules.dataprocessing.norm_ri.RICalculationModule;
import io.github.mzmine.modules.dataprocessing.norm_rtcalibration.RTCorrectionModule;
import io.github.mzmine.modules.dataprocessing.norm_rtcalibration2.ScanRtCorrectionModule;
import io.github.mzmine.modules.io.export_ccsbase.CcsBaseExportModule;
import io.github.mzmine.modules.io.export_compoundAnnotations_csv.CompoundAnnotationsCSVExportModule;
import io.github.mzmine.modules.io.export_features_all_speclib_matches.ExportAllIdsGraphicalModule;
import io.github.mzmine.modules.io.export_features_csv.CSVExportModularModule;
import io.github.mzmine.modules.io.export_features_csv_legacy.LegacyCSVExportModule;
import io.github.mzmine.modules.io.export_features_featureML.FeatureMLExportModularModule;
import io.github.mzmine.modules.io.export_features_gnps.fbmn.GnpsFbmnExportAndSubmitModule;
import io.github.mzmine.modules.io.export_features_gnps.gc.GnpsGcExportAndSubmitModule;
import io.github.mzmine.modules.io.export_features_metaboanalyst.MetaboAnalystExportModule;
import io.github.mzmine.modules.io.export_features_mgf.AdapMgfExportModule;
import io.github.mzmine.modules.io.export_features_msp.AdapMspExportModule;
import io.github.mzmine.modules.io.export_features_sirius.SiriusExportModule;
import io.github.mzmine.modules.io.export_features_xml.ExportFeaturesDataModule;
import io.github.mzmine.modules.io.export_library_analysis_csv.LibraryAnalysisCSVExportModule;
import io.github.mzmine.modules.io.export_library_gnps_batch.GNPSLibraryBatchExportModule;
import io.github.mzmine.modules.io.export_merge_libraries.MergeLibrariesModule;
import io.github.mzmine.modules.io.export_msmsquality.MsMsQualityExportModule;
import io.github.mzmine.modules.io.export_msn_tree.MSnTreeExportModule;
import io.github.mzmine.modules.io.export_network_graphml.NetworkGraphMlExportModule;
import io.github.mzmine.modules.io.export_rawdata_mzml.MzMLExportModule;
import io.github.mzmine.modules.io.export_rawdata_netcdf.NetCDFExportModule;
import io.github.mzmine.modules.io.export_scans.ExportScansFromRawFilesModule;
import io.github.mzmine.modules.io.export_scans_modular.ExportScansFeatureModule;
import io.github.mzmine.modules.io.import_feature_networks.ImportFeatureNetworksSimpleModule;
import io.github.mzmine.modules.io.import_features_mztabm.MZTabmImportModule;
import io.github.mzmine.modules.io.import_rawdata_all.AllSpectralDataImportModule;
import io.github.mzmine.modules.io.import_spectral_library.SpectralLibraryImportModule;
import io.github.mzmine.modules.io.projectload.ProjectLoadModule;
import io.github.mzmine.modules.io.projectsave.ProjectSaveAsModule;
import io.github.mzmine.modules.io.projectsave.ProjectSaveModule;
import io.github.mzmine.modules.io.spectral_library_from_matches.MatchesSubsetLibraryModule;
import io.github.mzmine.modules.io.spectraldbsubmit.batch.LibraryBatchGenerationModule;
import io.github.mzmine.modules.tools.batchwizard.BatchWizardModule;
import io.github.mzmine.modules.tools.clear_project.ClearProjectModule;
import io.github.mzmine.modules.tools.isotopepatternpreview.IsotopePatternPreviewModule;
import io.github.mzmine.modules.tools.output_analyze_logs.AnalyzeLogFileModule;
import io.github.mzmine.modules.tools.output_compare_csv.CompareModularCsvModule;
import io.github.mzmine.modules.tools.qualityparameters.QualityParametersModule;
import io.github.mzmine.modules.tools.siriusapi.modules.export.SiriusApiExportRowsModule;
import io.github.mzmine.modules.tools.siriusapi.modules.fingerid.SiriusApiFingerIdModule;
import io.github.mzmine.modules.tools.siriusapi.modules.import_annotations.SiriusApiResultsImportModule;
import io.github.mzmine.modules.tools.timstofmaldiacq.TimsTOFMaldiAcquisitionModule;
import io.github.mzmine.modules.tools.timstofmaldiacq.imaging.SimsefImagingSchedulerModule;
import io.github.mzmine.modules.tools.tools_autoparam.AutoParamDashboardModule;
import io.github.mzmine.modules.tools.tools_autoparam.statistics.AutoParamModule;
import io.github.mzmine.modules.visualization.chromatogram.ChromatogramVisualizerModule;
import io.github.mzmine.modules.visualization.dash_integration.IntegrationDashboardModule;
import io.github.mzmine.modules.visualization.dash_lipidqc.LipidAnnotationQCDashboardModule;
import io.github.mzmine.modules.visualization.equivalentcarbonnumberplot.EquivalentCarbonNumberModule;
import io.github.mzmine.modules.visualization.external_row_html.ExternalRowHtmlVisualizerModule;
import io.github.mzmine.modules.visualization.feat_histogram.FeatureHistogramPlotModule;
import io.github.mzmine.modules.visualization.frames.FrameVisualizerModule;
import io.github.mzmine.modules.visualization.histo_feature_correlation.FeatureCorrelationHistogramModule;
import io.github.mzmine.modules.visualization.injection_time.InjectTimeAnalysisModule;
import io.github.mzmine.modules.visualization.intensitymap.IntensityMap2DModule;
import io.github.mzmine.modules.visualization.intensitymap.IntensityMap3DModule;
import io.github.mzmine.modules.visualization.intensityplot.IntensityPlotModule;
import io.github.mzmine.modules.visualization.kendrickmassplot.KendrickMassPlotModule;
import io.github.mzmine.modules.visualization.kendrickmassplot.regionextraction.RegionExtractionModule;
import io.github.mzmine.modules.visualization.lipidannotationsummary.LipidAnnotationSummaryModule;
import io.github.mzmine.modules.visualization.massvoltammogram.MassvoltammogramFromFeatureListModule;
import io.github.mzmine.modules.visualization.massvoltammogram.MassvoltammogramFromFileModule;
import io.github.mzmine.modules.visualization.msms.MsMsVisualizerModule;
import io.github.mzmine.modules.visualization.network_overview.FeatureNetworkOverviewModule;
import io.github.mzmine.modules.visualization.otherdetectors.multidetector.MultidetectorVisualizerModule;
import io.github.mzmine.modules.visualization.projectmetadata.color.ColorByMetadataModule;
import io.github.mzmine.modules.visualization.projectmetadata.extract.SampleMetadataExtractionModule;
import io.github.mzmine.modules.visualization.projectmetadata.io.ProjectMetadataExportModule;
import io.github.mzmine.modules.visualization.projectmetadata.io.ProjectMetadataImportModule;
import io.github.mzmine.modules.visualization.raw_data_summary.RawDataSummaryModule;
import io.github.mzmine.modules.visualization.scan_histogram.CorrelatedFeaturesMzHistogramModule;
import io.github.mzmine.modules.visualization.scan_histogram.ScanHistogramModule;
import io.github.mzmine.modules.visualization.scatterplot.ScatterPlotVisualizerModule;
import io.github.mzmine.modules.visualization.spectra.msn_tree.MSnTreeVisualizerModule;
import io.github.mzmine.modules.visualization.spectra.simplespectra.SpectraVisualizerModule;
import io.github.mzmine.modules.visualization.vankrevelendiagram.VanKrevelenDiagramModule;
import io.github.mzmine.util.reporting.jasper.ReportingModule;
import java.util.ArrayList;
import java.util.List;

public class BatchModeModulesList {

  // must be modifiable so we can add more modules for mzminepro
  public static final List<Class<? extends MZmineProcessingModule>> MODULES = new ArrayList<>(
      List.of(
          // debugging
//          DebugCompareFeatureListsModule.class, //
          /*
           * {@link io.github.mzmine.modules.MZmineModuleCategory.MainCategory#PROJECT}
           */
          ProjectLoadModule.class, //
          ProjectSaveModule.class, //
          ProjectSaveAsModule.class, //
          ClearProjectModule.class, //
          AutoSaveBatchModule.class, //

          /*
           * {@link io.github.mzmine.modules.MZmineModuleCategory.MainCategory#SPECTRAL_DATA}
           * {@link io.github.mzmine.modules.MZmineModuleCategory#RAWDATAIMPORT}
           */
          AllSpectralDataImportModule.class, //
//          TDFImportModule.class, //
//          ImzMLImportModule.class, //
//          MzDataImportModule.class, //
//          MSDKmzMLImportModule.class, //
//          MzXMLImportModule.class, //
//          NetCDFImportModule.class, //
//          ThermoRawImportModule.class, //
//      WatersRawImportModule.class, //
//          ZipImportModule.class, //
          SpectralLibraryImportModule.class, //
          SpectralLibraryToFeatureListModule.class, //

          /*
           * {@link io.github.mzmine.modules.MZmineModuleCategory.MainCategory#PROJECT}
           * {@link io.github.mzmine.modules.MZmineModuleCategory#PROJECTMETADATA}
           */
          ProjectMetadataImportModule.class, //
          ProjectMetadataExportModule.class, //
          SampleMetadataExtractionModule.class, //
          ColorByMetadataModule.class, //

          /*
           * {@link io.github.mzmine.modules.MZmineModuleCategory.MainCategory#SPECTRAL_DATA}
           * {@link io.github.mzmine.modules.MZmineModuleCategory#RAWDATA}
           */
          MassDetectionModule.class, //
          MassCalibrationModule.class, //
          MobilityScanMergerModule.class, //
          RawFileMergeModule.class, //

          /*
           * {@link io.github.mzmine.modules.MZmineModuleCategory.MainCategory#SPECTRAL_DATA}
           * {@link io.github.mzmine.modules.MZmineModuleCategory#RAWDATAFILTERING}
           */
          AlignScansModule.class, //
          CropFilterModule.class, //
          ShoulderPeaksFilterModule.class, //
          ScanSignalRemovalModule.class, //
          ScanFiltersModule.class, //
          ScanSmoothingModule.class, //
          MaldiPseudoFileGeneratorModule.class, //
          DenormalizeScansMultiplyByInjectTimeModule.class, //

          /*
           * {@link io.github.mzmine.modules.MZmineModuleCategory.MainCategory#SPECTRAL_DATA}
           * {@link io.github.mzmine.modules.MZmineModuleCategory#RAWDATAEXPORT}
           */
          ExtractScansModule.class, //
          ExportScansFromRawFilesModule.class, //
          MzMLExportModule.class, //
          MSnTreeExportModule.class, //

          /*
           * {@link io.github.mzmine.modules.MZmineModuleCategory.MainCategory#FEATURE_DETECTION}
           * {@link io.github.mzmine.modules.MZmineModuleCategory#EIC_BUILDING}
           */
          ModularADAPChromatogramBuilderModule.class, //
          MsnTreeFeatureDetectionModule.class, //
          GridMassModule.class, //
          IonMobilityTraceBuilderModule.class, //
          RecursiveIMSBuilderModule.class, //
          ImageBuilderModule.class, //
          TargetedFeatureDetectionModule.class, //
//      ADAPHierarchicalClusteringModule.class, //
//      ADAPMultivariateCurveResolutionModule.class, //
          SpectralDeconvolutionGCModule.class, //
          ADAP3DModule.class, //
          ImsExpanderModule.class, //
          MaldiSpotFeatureDetectionModule.class, //
          BaselineCorrectionModule.class, //

          /*
           * {@link io.github.mzmine.modules.MZmineModuleCategory.MainCategory#FEATURE_DETECTION}
           * {@link io.github.mzmine.modules.MZmineModuleCategory#FEATURE_RESOLVING}
           */
          SmoothingModule.class, //
//      AdapResolverModule.class, //
          MinimumSearchFeatureResolverModule.class, //
          NoiseAmplitudeResolverModule.class, //
          SavitzkyGolayResolverModule.class, //

          /*
           * {@link io.github.mzmine.modules.MZmineModuleCategory.MainCategory#FEATURE_DETECTION}
           * {@link io.github.mzmine.modules.MZmineModuleCategory#ALIGNMENT}
           */
          JoinAlignerModule.class, //
          GCAlignerModule.class, //
//      ADAP3AlignerModule.class, //
//      HierarAlignerGcModule.class, // not MIT compatible license
          PathAlignerModule.class, //
          RansacAlignerModule.class, //
          LcImageAlignerModule.class, //
          MergeAlignerModule.class, //

          /*
           * {@link io.github.mzmine.modules.MZmineModuleCategory.MainCategory#FEATURE_DETECTION}
           * {@link io.github.mzmine.modules.MZmineModuleCategory#GAPFILLING}
           */
          PeakFinderModule.class, //
          MultiThreadPeakFinderModule.class, //
          SameRangeGapFillerModule.class, //
          GcEiGapFillingModule.class, //

          /*
           * {@link io.github.mzmine.modules.MZmineModuleCategory.MainCategory#FEATURE_FILTERING}
           */
          FeatureFilterModule.class, //
          RowsFilterModule.class, //
          IsotopeGrouperModule.class, //
          IsotopeFinderModule.class, //
          FeatureListBlankSubtractionModule.class, //
          ChromatogramBlankSubtractionModule.class, //
          DuplicateFilterModule.class, //
          GcEiDuplicateFilterModule.class, //
          MobilityMzRegionExtractionModule.class, //
          NeutralLossFilterModule.class, //
          PeakComparisonRowFilterModule.class, //
          RegionExtractionModule.class, //
          VolcanoPlotRegionExtractionModule.class, //
          PCALoadingsExtractionModule.class, //
          SplitAlignedFeatureListModule.class, //
          PreferredAnnotationRankingModule.class, //
          FeatureListPreferencesModule.class, //

          /*
           * {@link io.github.mzmine.modules.MZmineModuleCategory.MainCategory#FEATURE_PROCESSING}
           */
          ClearFeatureAnnotationsModule.class, //
          LipidAnnotationCleanupModule.class, //
          IntensityNormalizerModule.class, //
          RTCorrectionModule.class, //
          ScanRtCorrectionModule.class, //
          RemoveScanRtCorrectionModule.class, //
          RICalculationModule.class, //

          /*
           * {@link io.github.mzmine.modules.MZmineModuleCategory#FEATURE_GROUPING}
           */
          CorrelateGroupingModule.class, //
          CompoundGrouperModule.class, //
          ConfigCompoundRepresentationModule.class, //
          ImageCorrelateGroupingModule.class, //
          MainSpectralNetworkingModule.class, //
          AnnotateIsomersModule.class, //

          /*
           * {@link io.github.mzmine.modules.MZmineModuleCategory#ION_IDENTITY_NETWORKS}
           */
          IonNetworkingModule.class, //
          AddIonNetworkingModule.class, //
          IonNetworkRefinementModule.class, //
          IonNetworkMSMSCheckModule.class, //
          FormulaPredictionIonNetworkModule.class, //
          CreateAvgNetworkFormulasModule.class, //
          OnlineLcReactivityModule.class, //
          ClearIonIdentitiesModule.class, //

      /*
        {@link io.github.mzmine.modules.MZmineModuleCategory.MainCategory#FEATURE_ANNOTATION}
       */
          CCSCalcModule.class, //
          ExternalCCSCalibrationModule.class, //
          ReferenceCCSCalibrationModule.class, //
          CliqueMSModule.class, //
          GroupMS2Module.class, //
          GroupedMs2RefinementModule.class, //
          ImsMs2RefinementModule.class, //
          PrecursorPurityCheckerModule.class, //
          IntraFeatureRowMs2SimilarityModule.class, //
          DiaMs2CorrModule.class, //
          MaldiGroupMS2Module.class, //
          FormulaPredictionFeatureListModule.class, //
          IsotopePeakScannerModule.class, //
          LipidAnnotationModule.class, //
          SetLipidAnnotationLevelModule.class, //
          LocalCSVDatabaseSearchModule.class, //
          Ms2SearchModule.class, //
          NistMsSearchModule.class, //
          PrecursorDBSearchModule.class, //
          UnifiedSpectralLibrarySearchModule.class, //
          SpectralLibrarySearchModule.class, //
          AnalogSpectralLibrarySearchModule.class, //
          BioTransformerModule.class, //
          SiriusApiResultsImportModule.class, //
          SiriusApiFingerIdModule.class, //

          /*
           * {@link io.github.mzmine.modules.MZmineModuleCategory.MainCategory#FEATURE_IO}
           */
          GnpsFbmnExportAndSubmitModule.class, //
          GnpsGcExportAndSubmitModule.class, //
          ExportCorrAnnotationModule.class, //
          ImportFeatureNetworksSimpleModule.class, //
          NetworkGraphMlExportModule.class, //
          MetaboAnalystExportModule.class, //
          AdapMgfExportModule.class, //
          GNPSResultsImportModule.class, //
          AdapMspExportModule.class, //
          NetCDFExportModule.class, //
          SiriusExportModule.class, //
          SiriusApiExportRowsModule.class, //
          MZTabmImportModule.class, //
          CSVExportModularModule.class, //
          LegacyCSVExportModule.class, //
          CompoundAnnotationsCSVExportModule.class, //
          LibraryAnalysisCSVExportModule.class, //
          LibraryBatchGenerationModule.class, //
          GNPSLibraryBatchExportModule.class, //
          MatchesSubsetLibraryModule.class, //
          ExportScansFeatureModule.class, //
          FeatureMLExportModularModule.class, //
          MsMsQualityExportModule.class, //
          ExportAllIdsGraphicalModule.class, //
          CcsBaseExportModule.class, //
          ExportFeaturesDataModule.class, //

          /*
           * {@link io.github.mzmine.modules.MZmineModuleCategory.MainCategory#SPECLIBEXPORT}
           */
          MergeLibrariesModule.class, //

          /*
           * {@link io.github.mzmine.modules.MZmineModuleCategory.MainCategory#OTHER}
           */
          TimsTOFMaldiAcquisitionModule.class, //
          SimsefImagingSchedulerModule.class, //

          /**
           * {@link io.github.mzmine.modules.MZmineModuleCategory.MainCategory#TOOLS}
           */
          ReportingModule.class //
      ));

  // must be modifiable so we can add more modules for mzminepro
  /**
   * Those modules are not available from batch mode but from quick start. Change against automatic
   * way?
   */
  public static final List<Class<? extends MZmineRunnableModule>> TOOLS_AND_VISUALIZERS = new ArrayList<>(
      List.of(
          // tools
          GlobalIonLibrariesModule.class, //
          CustomLipidClassEditorModule.class, //
          IsotopePatternPreviewModule.class, //
          QualityParametersModule.class, //
          LibraryAnalysisCSVExportModule.class, //
          MsMsQualityExportModule.class, //
          BatchWizardModule.class, //
          CompareModularCsvModule.class, //
          AnalyzeLogFileModule.class, //

          // visualizers
          SpectraVisualizerModule.class, //
          FrameVisualizerModule.class, //
          ChromatogramVisualizerModule.class, //
          IntensityMap2DModule.class, //
          IntensityMap3DModule.class, //
          MassvoltammogramFromFileModule.class, //
          MassvoltammogramFromFeatureListModule.class, //
          MSnTreeVisualizerModule.class, //
          MsMsVisualizerModule.class, //
          FeatureNetworkOverviewModule.class, //
          CorrelatedFeaturesMzHistogramModule.class, //
          FeatureCorrelationHistogramModule.class, //
          RawDataSummaryModule.class, //
          ScanHistogramModule.class, //
          FeatureHistogramPlotModule.class, //
          InjectTimeAnalysisModule.class, //
          ScatterPlotVisualizerModule.class, //
          IntensityPlotModule.class, //
          KendrickMassPlotModule.class, //
          VanKrevelenDiagramModule.class, //
          EquivalentCarbonNumberModule.class, //
          LipidAnnotationSummaryModule.class, //
          CompoundDashboardModule.class, //
          IntegrationDashboardModule.class, //
          LipidAnnotationQCDashboardModule.class, //
          MultidetectorVisualizerModule.class, //

          // stats
          StatsDasboardModule.class, //
          ExternalRowHtmlVisualizerModule.class, //
          PCAModule.class, //
          VolcanoPlotModule.class, //
//          AutoParamModule.class, //
          AutoParamDashboardModule.class //

//      , CodingDemoModule.class // only test purpose
      ));


  private BatchModeModulesList() {
  }
}
