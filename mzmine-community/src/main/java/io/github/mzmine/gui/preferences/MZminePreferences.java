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

package io.github.mzmine.gui.preferences;

import static io.github.mzmine.util.files.ExtensionFilters.MSCONVERT;

import io.github.mzmine.datamodel.features.FeatureListRow;
import io.github.mzmine.gui.DesktopService;
import io.github.mzmine.gui.chartbasics.chartthemes.ChartThemeParameters;
import io.github.mzmine.gui.chartbasics.chartutils.paintscales.PaintScaleTransform;
import io.github.mzmine.javafx.dialogs.DialogLoggerUtil;
import io.github.mzmine.main.ConfigService;
import io.github.mzmine.main.KeepInMemory;
import io.github.mzmine.main.MZmineCore;
import io.github.mzmine.modules.io.download.AssetGroup;
import io.github.mzmine.modules.io.import_rawdata_bruker_tdf.datamodel.TdfPressureCompensation;
import io.github.mzmine.modules.visualization.molstructure.Structure2DRenderConfig;
import io.github.mzmine.modules.visualization.molstructure.StructureRenderModule;
import io.github.mzmine.modules.visualization.molstructure.StructureRenderParameters;
import io.github.mzmine.parameters.Parameter;
import io.github.mzmine.parameters.UserParameter;
import io.github.mzmine.parameters.dialogs.GroupedParameterSetupDialog;
import io.github.mzmine.parameters.dialogs.GroupedParameterSetupPane.GroupView;
import io.github.mzmine.parameters.dialogs.GroupedParameterSetupPane.ParameterGroup;
import io.github.mzmine.parameters.impl.SimpleParameterSet;
import io.github.mzmine.parameters.parametertypes.BooleanParameter;
import io.github.mzmine.parameters.parametertypes.ComboParameter;
import io.github.mzmine.parameters.parametertypes.combowithinput.ComboWithComboInputParameter;
import io.github.mzmine.parameters.parametertypes.FontSpecs;
import io.github.mzmine.parameters.parametertypes.HiddenParameter;
import io.github.mzmine.parameters.parametertypes.OptOutParameter;
import io.github.mzmine.parameters.parametertypes.OptionalParameter;
import io.github.mzmine.parameters.parametertypes.StringParameter;
import io.github.mzmine.parameters.parametertypes.WindowSettingsParameter;
import io.github.mzmine.parameters.parametertypes.colorpalette.ColorPaletteParameter;
import io.github.mzmine.parameters.parametertypes.filenames.DirectoryListParameter;
import io.github.mzmine.parameters.parametertypes.filenames.FileNameParameter;
import io.github.mzmine.parameters.parametertypes.filenames.FileNameWithDownloadParameter;
import io.github.mzmine.parameters.parametertypes.paintscale.PaintScalePaletteParameter;
import io.github.mzmine.parameters.parametertypes.proxy.ProxyConfigParameter;
import io.github.mzmine.parameters.parametertypes.submodules.OptionalModuleParameter;
import io.github.mzmine.parameters.parametertypes.submodules.ParameterSetParameter;
import io.github.mzmine.util.ExitCode;
import io.github.mzmine.util.FeatureUtils;
import io.github.mzmine.util.StringUtils;
import io.github.mzmine.util.color.ColorUtils;
import io.github.mzmine.util.color.SimpleColorPalette;
import io.github.mzmine.util.files.FileAndPathUtil;
import io.github.mzmine.util.web.ProxyDefinition;
import io.github.mzmine.util.web.ProxyType;
import io.github.mzmine.util.web.ProxyUtils;
import io.github.mzmine.util.web.proxy.FullProxyConfig;
import io.github.mzmine.util.web.proxy.ManualProxyConfig;
import io.github.mzmine.util.web.proxy.ProxyConfigOption;
import io.mzio.users.gui.fx.LoginBrowserOption;
import io.mzio.users.gui.fx.UsersController;
import java.io.File;
import java.text.DecimalFormat;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.stage.FileChooser.ExtensionFilter;
import org.jetbrains.annotations.Nullable;

public class MZminePreferences extends SimpleParameterSet {

  public static final NumberFormatParameter mzFormat = new NumberFormatParameter("m/z value format",
      "Format of m/z values", false, new DecimalFormat("0.0000"));

  public static final NumberFormatParameter rtFormat = new NumberFormatParameter(
      "Retention time value format", "Format of retention time values", false,
      new DecimalFormat("0.00"));

  public static final NumberFormatParameter mobilityFormat = new NumberFormatParameter(
      "Mobility value format", "Format of mobility values", false, new DecimalFormat("0.000"));

  public static final NumberFormatParameter ccsFormat = new NumberFormatParameter(
      "CCS value format", "Format for collision cross section (CCS) values.", false,
      new DecimalFormat("0.0"));

  public static final NumberFormatParameter intensityFormat = new NumberFormatParameter(
      "Intensity format", "Format of intensity values", true, new DecimalFormat("0.0E0"));

  public static final NumberFormatParameter ppmFormat = new NumberFormatParameter("PPM format",
      "Format used for PPM values such as mass errors", true, new DecimalFormat("0.0"));

  public static final NumberFormatParameter scoreFormat = new NumberFormatParameter("Score format",
      "Format used for scores, e.g., Pearson correlation, cosine similarity etc.", false,
      new DecimalFormat("0.000"));

  public static final NumberFormatParameter percentFormat = new NumberFormatParameter(
      "Percent format", "Format used for percentages, e.g., relative errors (except ppm) etc.",
      false, new DecimalFormat("0.0%"), true);

  public static final ComboParameter<UnitFormat> unitFormat = new ComboParameter<>("Unit format",
      "The default unit format to format e.g. axis labels in mzmine.",
      FXCollections.observableArrayList(UnitFormat.values()), UnitFormat.DIVIDE);

  public static final NumOfThreadsParameter numOfThreads = new NumOfThreadsParameter();

  public static final BooleanParameter runGCafterBatchStep = new BooleanParameter(
      "Free memory in batch (experimental)", """
      This option runs garbage collection after every step in batch mode.
      This reclaims free memory, but may also reduce processing throughput slightly, although the impact should be small.
      Typically the Java Virtual Machine will hold on to RAM and manage it to achieve the highest throughput.
      The recommendation is to keep this setting turned off.""", false);

  public static final BooleanParameter deleteTempFiles = new BooleanParameter(
      "Fast temp files cleanup", """
      Cleanup temp files as soon as possible. This is the new default behavior. \
      This options is only added temporarily to allow using the old temp file cleanup, which should not be necessary.
      Default is true (checked).""", true);

  public static final ProxyConfigParameter proxyConfig = new ProxyConfigParameter();
  public static final ComboParameter<LoginBrowserOption> loginBrowser = new ComboParameter<>(
      "User login in", """
      Where the user sign in page opens.
      mzmine: internal browser, continues in the system browser if the page cannot be loaded or shows an error.
      System browser: always the default system browser.""", LoginBrowserOption.values(),
      LoginBrowserOption.MZMINE);
  public static final WindowSettingsParameter windowSettings = new WindowSettingsParameter();

  //  public static final BooleanParameter sendStatistics = new BooleanParameter(
//      "Send anonymous statistics", "Allow mzmine to send anonymous statistics on the module usage?",
//      true);
//  public static final OptionalModuleParameter sendErrorEMail = new OptionalModuleParameter(
//      "Send error e-Mail notifications", "Send error e-Mail notifications",
//      new ErrorMailSettings());
  public static final BooleanParameter useTabSubtitles = new BooleanParameter("Show tab sub titles",
      "If enabled, the name of feature lists or raw data files will be displayed in the tab header, e.g., in for the feature list tab.",
      true);
  public static final ColorPaletteParameter defaultColorPalette = new ColorPaletteParameter(
      "Default color palette",
      "Defines the default color palette used to create charts throughout mzmine");
  public static final PaintScalePaletteParameter defaultPaintScale = new PaintScalePaletteParameter(
      "Default paint scale",
      "Defines the default paint scale used to create charts throughout mzmine");
  public static final ParameterSetParameter<ChartThemeParameters> chartParam = new ParameterSetParameter<>(
      "Chart parameters", "The default chart parameters to be used throughout mzmine",
      new ChartThemeParameters());

  /*
   * ParameterSet for structure visualization preferences, e.g., sizes and substructure highlights.
   * Could add more parameters in the future like colors of element labels, line color, line
   * thickness...
   */
  public static final ParameterSetParameter<StructureRenderParameters> structureRendering = new ParameterSetParameter<>(
      "Molecular structure rendering",
      "Options to control the default rendering of molecular structures. Some views may add a separate zoom factor on top of the base zoom.",
      new StructureRenderParameters(), StructureRenderModule.class);

  public static final ComboParameter<ThemeStyle> themeStyle = new ComboParameter<>("Theme style",
      "Select the structural UI style for controls, tabs, and layout.", ThemeStyle.values(),
      ThemeStyle.JABREF);
  public static final ComboParameter<ThemeColors> themeColors = new ComboParameter<>("Theme colors",
      "Select the color palette for the UI.", ThemeColors.values(), ThemeColors.LIGHT);
  public static final BooleanParameter presentationMode = new BooleanParameter("Presentation mode",
      "If checked, fonts in the mzmine gui will be enlarged. The chart fonts are still controlled by the chart theme.",
      false);
  public static final DirectoryListParameter tempDirectory = new DirectoryListParameter(
      "Temporary file directory", """
      Directories where temporary files will be stored, in priority order.
      Click the field to reorder or remove directories; use + to add a directory.
      Use drives with fast read and write access (e.g., SSDs). mzmine keeps using a directory while
      its drive has at least 10 GB of usable space beyond the new file. Otherwise, or if a file
      cannot be created, it checks the list from the beginning and uses the first working
      directory with enough space. Changes apply to newly created files.
      The mzmine settings folder (.mzmine in the user directory) cannot be used.
      The program argument --temp overrides this list, e.g., --temp D:\\temp --temp E:\\temp.
      You may repeat --temp or separate paths with ; (Windows) or : (Linux, macOS).
      Quote paths with spaces.""", FileAndPathUtil.getTempDirs());
  public static final ComboParameter<KeepInMemory> memoryOption = new ComboParameter<>(
      "Keep in memory", String.format(
      "Specifies the objects that are kept in memory rather than memory mapping "
          + "them into temp files in the temp directory. Parameter is overriden by the program "
          + "argument --memory. Depending on the read/write speed of the temp directory,"
          + " memory mapping is a fast and memory efficient way to handle data, therefore, the "
          + "default is to memory map all spectral data and feature data with the option %s. On "
          + "systems where memory (RAM) is no concern, viable options are %s and %s, to keep all in memory "
          + "or to keep mass lists and feauture data in memory, respectively.", KeepInMemory.NONE,
      KeepInMemory.ALL, KeepInMemory.MASSES_AND_FEATURES), KeepInMemory.values(),
      KeepInMemory.NONE);
  public static final ComboParameter<ImsOptimization> imsOptimization = new ComboParameter<>(
      "Optimize IMS processing", """
      Optimizes processing of IMS files for speed or memory efficiency. Changes to this parameter will affect
      feature lists created after the parameter was changed.
      Speed: References to the individual mobilograms of IMS features will be stored in RAM.
      Memory efficiency: References to the individual mobilograms of IMS features will be stored in a temporary file.""",
      ImsOptimization.values(), ImsOptimization.MEMORY_EFFICIENCY);
  public static final BooleanParameter showPrecursorWindow = new BooleanParameter(
      "Show precursor windows", "Show the isolation window instead of just the precursor m/z.",
      true);
  public static final ComboParameter<ImageNormalization> imageNormalization = new ComboParameter<ImageNormalization>(
      "Normalize images",
      "Specifies if displayed images shall be normalized to the average TIC or shown according to the raw data."
          + "only applies to newly generated plots.", ImageNormalization.values(),
      ImageNormalization.NO_NORMALIZATION);
  public static final ComboParameter<PaintScaleTransform> imageTransformation = new ComboParameter<>(
      "Image paint scale transformation", "Transforms the paint scale for images.",
      PaintScaleTransform.values(), PaintScaleTransform.LINEAR);
  public static final FileNameParameter msConvertPath = new FileNameWithDownloadParameter(
      "MSConvert path",
      "Set a path to MSConvert to automatically convert unknown vendor formats to mzML while importing.",
      List.of(MSCONVERT), AssetGroup.MSCONVERT);

  // ---------------------------------------------- Data import parameters
  public static final BooleanParameter keepConvertedFile = new BooleanParameter(
      "Keep files converted by MSConvert",
      "Store the files after conversion by MSConvert to an mzML file.\n"
          + "This will reduce the import time when re-processing, but require more disc space.",
      false);
  public static final OptionalParameter<FileNameWithDownloadParameter> thermoRawFileParserPath = new OptionalParameter<>(
      new FileNameWithDownloadParameter("Thermo raw file parser location",
          "This is the optional external location to overwrite the internal thermo raw file parsing default. Disable to use the internal parser. macOS currently requires mono installed and the external raw file parser (see download button on the right).",
          List.of(new ExtensionFilter("Executable or zip", "ThermoRawFileParser.exe",
                  "ThermoRawFileParser", "ThermoRawFileParser.zip"),
              new ExtensionFilter("zip", "ThermoRawFileParser.zip"),
              new ExtensionFilter("Windows executable", "ThermoRawFileParser.exe"),
              new ExtensionFilter("Linux / macOS executable", "ThermoRawFileParser")),
          AssetGroup.ThermoRawFileParser));
  public static final BooleanParameter applyVendorCentroiding = new BooleanParameter(
      "Apply vendor centroiding (recommended)", """
      Vendor centroiding will be applied to the imported raw data if this option is selected and centroiding is supported.
      Using the vendor peak picking during conversion usually leads to better results that using a generic algorithm.
      """, true);
  public static final OptionalModuleParameter<WatersLockmassParameters> watersLockmass = VendorImportParameters.watersLockmass.getEmbeddedParameter()
      .cloneParameter();
  public static final ComboParameter<MassLynxImportOptions> massLynxImportChoice = VendorImportParameters.massLynxImportChoice.getEmbeddedParameter()
      .cloneParameter();
  public static final ComboWithComboInputParameter<AgilentImportOptions, AgilentCentroidingOption> agilentImportChoice = VendorImportParameters.agilentImportChoice.getEmbeddedParameter()
      .cloneParameter();
  public static final BooleanParameter excludeThermoExceptionMasses = VendorImportParameters.excludeThermoExceptionMasses.getEmbeddedParameter()
      .cloneParameter();
  public static final ComboParameter<TdfPressureCompensation> brukerPressureComp = VendorImportParameters.applyTimsPressureCompensation.getEmbeddedParameter()
      .cloneParameter();


  public static final HiddenParameter<Boolean> showTempFolderAlert = new HiddenParameter<>(
      new BooleanParameter("Show temp alert", "Show temp folder alert", true));
  public static final HiddenParameter<String> username = new HiddenParameter<>(
      new StringParameter("username", "last active username", "", false, true));
  public static final HiddenParameter<Boolean> showQuickStart = new HiddenParameter<>(
      new BooleanParameter("Show quick start video", "", true));
  public static final HiddenParameter<Map<String, Boolean>> imsModuleWarnings = new HiddenParameter<>(
      new OptOutParameter("Ion mobility compatibility warnings",
          "Shows a warning message when a module without explicit ion mobility support is "
              + "used to process ion mobility data."));
  public static final HiddenParameter<Map<String, Boolean>> siriusCountWarningOptOut = new HiddenParameter<>(
      new OptOutParameter("Sirius feature count warning", ""));
  /**
   * If this map holds true, the user opted out of showing the message.
   */
  public static final HiddenParameter<Map<String, Boolean>> otherOptOutWarnings = new HiddenParameter<>(
      new OptOutParameter("Message opt out", "Collects opt out choices other than IMS and Sirius"));

  // ---------------------------------------------- Hidden parameters
  private static final NumberFormats exportFormat = new NumberFormats(new DecimalFormat("0.#####"),
      new DecimalFormat("0.####"), new DecimalFormat("0.####"), new DecimalFormat("0.##"),
      new DecimalFormat("0.###E0"), new DecimalFormat("0.##"), new DecimalFormat("0.####"),
      new DecimalFormat("0.###"), UnitFormat.DIVIDE);
  /**
   * Set of formats that will never be changed. For example to generate stable row IDs with a fixed
   * precision for mz etc. See {@link FeatureUtils#rowToFullId(FeatureListRow)}
   */
  private static final NumberFormats stableFormat = new NumberFormats(new DecimalFormat("0.000000"),
      new DecimalFormat("0.0000"), new DecimalFormat("0.0000"), new DecimalFormat("0.000"),
      new DecimalFormat("0.0000E0"), new DecimalFormat("0.00"), new DecimalFormat("0.0000"),
      new DecimalFormat("0.0000"), UnitFormat.DIVIDE);
  // OLD PARAMETER THAT IS NOW MAPPED
  private final OptionalModuleParameter<ProxyParameters> LEGACY_PROXY_SETTINGS = new OptionalModuleParameter<>(
      "Use proxy", "Use proxy for internet connection?", new ProxyParameters(), false);
  private final BooleanProperty darkModeProperty = new SimpleBooleanProperty(false);
  private NumberFormats guiFormat = exportFormat; // default value

  public MZminePreferences() {
    super(// start with performance
        new Parameter[]{numOfThreads, memoryOption, imsOptimization, tempDirectory,
            runGCafterBatchStep, deleteTempFiles, proxyConfig, loginBrowser,
            /*applyTimsPressureCompensation,*/
            // visuals
            // number formats
            mzFormat, rtFormat, mobilityFormat, ccsFormat, intensityFormat, ppmFormat, scoreFormat,
            percentFormat,
            // how to format unit strings
            unitFormat,
            // other preferences
            defaultColorPalette, defaultPaintScale, chartParam, structureRendering, themeStyle,
            themeColors, presentationMode, imageNormalization, imageTransformation,
            showPrecursorWindow,
            imsModuleWarnings, windowSettings, useTabSubtitles,
            // silent parameters without controls
            showTempFolderAlert, username, showQuickStart, siriusCountWarningOptOut,
            otherOptOutWarnings,
            // conversion, data handling
            applyVendorCentroiding, watersLockmass, massLynxImportChoice, agilentImportChoice,
            msConvertPath, keepConvertedFile, thermoRawFileParserPath, excludeThermoExceptionMasses,
            brukerPressureComp},
        "https://mzmine.github.io/mzmine_documentation/performance.html#preferences");

    darkModeProperty.subscribe(state -> {
      final var oldColors = getValue(themeColors);
      if (oldColors.isDark() != state) {
        final Themes oldTheme = getThemeConfig();
        // decision: switch to default light/dark when toggling dark mode
        setParameter(MZminePreferences.themeColors, state ? ThemeColors.DARK : ThemeColors.LIGHT);
        applyConfig(oldTheme);
      }
    });
  }

  @Override
  public ExitCode showSetupDialog(boolean valueCheckRequired) {
    return showSetupDialog(valueCheckRequired, "");
  }

  public ExitCode showSetupDialog(boolean valueCheckRequired, String filterParameters) {
    assert Platform.isFxApplicationThread();
    final Themes previousTheme = getThemeConfig();

    final List<UserParameter<?, ? extends Region>> fixed = List.of();

    final List<ParameterGroup> groups = List.of( //
        new ParameterGroup("General", numOfThreads, memoryOption, imsOptimization, tempDirectory,
            runGCafterBatchStep, deleteTempFiles, proxyConfig, loginBrowser
            /*, applyTimsPressureCompensation*/), //
        new ParameterGroup("Formats", mzFormat, rtFormat, mobilityFormat, ccsFormat,
            intensityFormat, ppmFormat, scoreFormat, percentFormat, unitFormat), //
        new ParameterGroup("Visuals", useTabSubtitles, defaultColorPalette, defaultPaintScale,
            chartParam, structureRendering, themeStyle, themeColors, presentationMode,
            showPrecursorWindow, imageTransformation, imageNormalization, windowSettings), //
        new ParameterGroup("MS data import", applyVendorCentroiding, massLynxImportChoice,
            agilentImportChoice, watersLockmass, msConvertPath, keepConvertedFile,
            thermoRawFileParserPath, excludeThermoExceptionMasses, brukerPressureComp) //
    );
    // imsModuleWarnings, showTempFolderAlert, showQuickStart  are hidden parameters

    GroupedParameterSetupDialog dialog = new GroupedParameterSetupDialog(valueCheckRequired, this,
        false, fixed, groups, GroupView.GROUPED);
    dialog.setTitle("mzmine preferences");
    dialog.setFilterText(filterParameters);

    dialog.setWidth(800);
    dialog.setHeight(800);

    // check
    dialog.showAndWait();
    final ExitCode retVal = dialog.getExitCode();
    if (retVal != ExitCode.OK) {
      return retVal;
    }

    applyConfig(previousTheme);

    return retVal;
  }

  public void applyConfig() {
    applyConfig(null);
  }

  public void applyConfig(final @Nullable Themes previousTheme) {
    // Update proxy settings
    updateSystemProxySettings();
    UsersController.setLoginBrowser(getValue(MZminePreferences.loginBrowser));

    // enforce memory option (only applies to new data)
    final KeepInMemory keepInMemory = getValue(MZminePreferences.memoryOption);
    keepInMemory.enforceToMemoryMapping();

    final Themes currentTheme = getThemeConfig();
    if (previousTheme != null) {
      showDialogToAdjustColorsToTheme(previousTheme, currentTheme);
    }
    // need to check as MZmineCore.getDesktop() throws exception if not initialized
    // if apply is called before window is opened the new settings will by taken up during window creation
    if (DesktopService.isGUI()) {
      currentTheme.apply(MZmineCore.getDesktop().getMainWindow().getScene().getStylesheets());
      darkModeProperty.set(currentTheme.isDark());

      Boolean presentation = getValue(MZminePreferences.presentationMode);
      if (presentation) {
        MZmineCore.getDesktop().getMainWindow().getScene().getStylesheets()
            .add("themes/MZmine_default_presentation.css");
      } else {
        MZmineCore.getDesktop().getMainWindow().getScene().getStylesheets()
            .removeIf(e -> e.contains("MZmine_default_presentation"));
      }
    }

    updateGuiFormat();

    final File[] tempDirs = getValue(MZminePreferences.tempDirectory);
    // removes the .mzmine dir, returns without disk access if the list did not change
    final File[] actuallySetTemp = FileAndPathUtil.setTempDirs(tempDirs);
    setParameter(MZminePreferences.tempDirectory, actuallySetTemp);

    // delete temp files as soon as possible
    FileAndPathUtil.setEarlyTempFileCleanup(getValue(MZminePreferences.deleteTempFiles));

    ConfigService.getConfiguration()
        .setCachedImsOptimization(getValue(MZminePreferences.imsOptimization));
  }

  private void showDialogToAdjustColorsToTheme(Themes previousTheme, Themes theme) {
    if (previousTheme.isDark() != theme.isDark()) {
      final ChartThemeParameters chartParams = getValue(MZminePreferences.chartParam);
      final Color bgColor = chartParams.getValue(ChartThemeParameters.color);
      final FontSpecs axisFont = chartParams.getValue(ChartThemeParameters.axisLabelFont);
      final FontSpecs itemFont = chartParams.getValue(ChartThemeParameters.itemLabelFont);
      final FontSpecs titleFont = chartParams.getValue(ChartThemeParameters.titleFont);
      final FontSpecs subTitleFont = chartParams.getValue(ChartThemeParameters.subTitleFont);

      boolean changeColors = false;
      if (theme.isDark() && (ColorUtils.isDark(bgColor) || ColorUtils.isDark(axisFont.getColor())
          || ColorUtils.isDark(itemFont.getColor()) || ColorUtils.isDark(titleFont.getColor())
          || ColorUtils.isDark(subTitleFont.getColor()))) {
        if (DialogLoggerUtil.showDialogYesNo("Change theme?", """
            mzmine detected that you changed the GUI theme.
            The current chart theme colors might not be readable.
            Would you like to adapt them?
            """)) {
          changeColors = true;
        }
      } else if (!theme.isDark() && (ColorUtils.isLight(bgColor) || ColorUtils.isLight(
          axisFont.getColor()) || ColorUtils.isLight(itemFont.getColor()) || ColorUtils.isLight(
          titleFont.getColor()) || ColorUtils.isLight(subTitleFont.getColor()))) {
        if (DialogLoggerUtil.showDialogYesNo("Change theme?", """
            mzmine detected that you changed the GUI theme.
            The current chart theme colors might not be readable.
            Would you like to adapt them?
            """)) {
          changeColors = true;
        }
      }

      if (!changeColors) {
        return;
      }

      adjustColorsToThemeDarkMode(theme);
    }
  }

  private void adjustColorsToThemeDarkMode(final Themes theme) {
    final ChartThemeParameters chartParams = getValue(MZminePreferences.chartParam);
    final Color bgColor = chartParams.getValue(ChartThemeParameters.color);
    final FontSpecs axisFont = chartParams.getValue(ChartThemeParameters.axisLabelFont);
    final FontSpecs itemFont = chartParams.getValue(ChartThemeParameters.itemLabelFont);
    final FontSpecs titleFont = chartParams.getValue(ChartThemeParameters.titleFont);
    final FontSpecs subTitleFont = chartParams.getValue(ChartThemeParameters.subTitleFont);
    if (theme.isDark()) {
      if (ColorUtils.isLight(bgColor)) {
        chartParams.setParameter(ChartThemeParameters.color, Color.TRANSPARENT);
      }
      if (ColorUtils.isDark(axisFont.getColor())) {
        chartParams.setParameter(ChartThemeParameters.axisLabelFont,
            new FontSpecs(Color.WHITE, axisFont.getFont()));
      }
      if (ColorUtils.isDark(itemFont.getColor())) {
        chartParams.setParameter(ChartThemeParameters.itemLabelFont,
            new FontSpecs(Color.WHITE, itemFont.getFont()));
      }
      if (ColorUtils.isDark(titleFont.getColor())) {
        chartParams.setParameter(ChartThemeParameters.titleFont,
            new FontSpecs(Color.WHITE, titleFont.getFont()));
      }
      if (ColorUtils.isDark(subTitleFont.getColor())) {
        chartParams.setParameter(ChartThemeParameters.subTitleFont,
            new FontSpecs(Color.WHITE, subTitleFont.getFont()));
      }

    } else {
      if (ColorUtils.isDark(bgColor)) {
        chartParams.setParameter(ChartThemeParameters.color, Color.WHITE);
      }
      if (ColorUtils.isLight(axisFont.getColor())) {
        chartParams.setParameter(ChartThemeParameters.axisLabelFont,
            new FontSpecs(Color.BLACK, axisFont.getFont()));
      }
      if (ColorUtils.isLight(itemFont.getColor())) {
        chartParams.setParameter(ChartThemeParameters.itemLabelFont,
            new FontSpecs(Color.BLACK, itemFont.getFont()));
      }
      if (ColorUtils.isLight(titleFont.getColor())) {
        chartParams.setParameter(ChartThemeParameters.titleFont,
            new FontSpecs(Color.BLACK, titleFont.getFont()));
      }
      if (ColorUtils.isLight(subTitleFont.getColor())) {
        chartParams.setParameter(ChartThemeParameters.subTitleFont,
            new FontSpecs(Color.BLACK, subTitleFont.getFont()));
      }
    }

    // invert the dark or light colors of the palette
    final SimpleColorPalette currentPalette = getValue(MZminePreferences.defaultColorPalette);
    final SimpleColorPalette cloned = currentPalette.clone(true);
    cloned.setName(cloned.getName() + " inverted");
    for (int i = 0; i < cloned.size(); i++) {
      final Color color = cloned.get(i);
      if ((ColorUtils.isDark(color) && theme.isDark()) //
          || (ColorUtils.isLight(color) && !theme.isDark())) {
        final var inverted = ColorUtils.invert(color);
        cloned.set(i, inverted);
      }
    }

    final List<SimpleColorPalette> palettes = getParameter(
        MZminePreferences.defaultColorPalette).getPalettes();
    // check if an inverted palette already exists. if not, use the inverted one.
    final Optional<SimpleColorPalette> match = palettes.stream()
        .filter(p -> p.equals(cloned, false)).findFirst();
    setParameter(MZminePreferences.defaultColorPalette, match.orElse(cloned));
  }

  private void updateGuiFormat() {
    guiFormat = new NumberFormats(getValue(MZminePreferences.mzFormat),
        getValue(MZminePreferences.rtFormat), getValue(MZminePreferences.mobilityFormat),
        getValue(MZminePreferences.ccsFormat), getValue(MZminePreferences.intensityFormat),
        getValue(MZminePreferences.ppmFormat), getValue(MZminePreferences.percentFormat),
        getValue(MZminePreferences.scoreFormat), getValue(MZminePreferences.unitFormat));
  }

  @Override
  public void handleLoadedParameters(final Map<String, Parameter<?>> loadedParams,
      final int loadedVersion) {
    updateSystemProxySettings();
    // set before the stored user is loaded, which may start a sign-in
    UsersController.setLoginBrowser(getValue(MZminePreferences.loginBrowser));
    updateGuiFormat();
    darkModeProperty.set(getThemeConfig().isDark());
    String username = ConfigService.getPreference(MZminePreferences.username);
    // this will set the current user to CurrentUserService
    // loads all users already logged in from the user folder
    if (StringUtils.hasValue(username)) {
      UsersController.getInstance().setCurrentUserByName(username);
    }

    // no way to know if the parameter was actively deselected by user
    // therefore no way to activate this parameter automatically
    // only activate for macOS as macOS needs external for now
    if (com.sun.jna.Platform.isMac()) {
      final OptionalParameter<FileNameWithDownloadParameter> parserPath = (OptionalParameter<FileNameWithDownloadParameter>) loadedParams.get(
          thermoRawFileParserPath.getName());
      if (parserPath != null) {
        final File path = parserPath.getEmbeddedParameter().getValue();
        if (path != null && path.getPath().endsWith("ThermoRawFileParserMac")) {
          setParameter(thermoRawFileParserPath, true);
        }
      }
    }

    // set old manual proxy to config
    final var oldProxy = (OptionalModuleParameter<ProxyParameters>) loadedParams.get(
        LEGACY_PROXY_SETTINGS.getName());
    if (oldProxy != null && oldProxy.getValue()) {
      String address = oldProxy.getEmbeddedParameters().getValue(ProxyParameters.proxyAddress);
      int port = 80;
      try {
        final String portStr = oldProxy.getEmbeddedParameters().getValue(ProxyParameters.proxyPort);
        if (portStr != null) {
          port = Integer.parseInt(portStr);
        }
      } catch (Exception e) {
      }
      final ProxyType type = oldProxy.getEmbeddedParameters().getValue(ProxyParameters.proxyType);
      final FullProxyConfig config = new FullProxyConfig(ProxyConfigOption.MANUAL_PROXY,
          new ManualProxyConfig(type, address, port, List.of()));
      ProxyUtils.applyConfig(config);
    }

    if (!loadedParams.containsKey(brukerPressureComp.getName())) {
      getParameter(brukerPressureComp).setValue(
          VendorImportParameters.DEFAULT_PRESSURE_COMPENSATION);
    }

    // structure rendering was added later, keep the former fixed render config
    if (!loadedParams.containsKey(structureRendering.getName())) {
      getValue(structureRendering).setAll(Structure2DRenderConfig.DEFAULT_CONFIG, false);
    }
  }

  private void updateSystemProxySettings() {
    // Update system proxy settings
    final FullProxyConfig config = getValue(proxyConfig);
    ProxyUtils.applyConfig(config);
  }


  public NumberFormats getExportFormats() {
    return exportFormat;
  }

  /**
   * Set of formats that will never be changed. For example to generate stable row IDs with a fixed
   * precision for mz etc. See {@link FeatureUtils#rowToFullId(FeatureListRow)}
   */
  public NumberFormats getStableFormats() {
    return stableFormat;
  }

  public NumberFormats getGuiFormats() {
    return guiFormat;
  }

  /**
   * @return the combined theme configuration from the selected style and color palette.
   */
  public Themes getThemeConfig() {
    return new Themes(getValue(themeStyle), getValue(themeColors));
  }

  public boolean isDarkMode() {
    return darkModeProperty.getValue();
  }

  public void setDarkMode(final boolean dark) {
    darkModeProperty.set(dark);
  }

  public BooleanProperty darkModeProperty() {
    return darkModeProperty;
  }

  /**
   * Set system proxy in preferences and {@link ProxyUtils#setManualProxy(ProxyDefinition)}
   */
  public void setProxy(final FullProxyConfig proxy) {
    setParameter(proxyConfig, proxy);
    ProxyUtils.applyConfig(proxy);
  }

  @Override
  public boolean checkParameterValues(Collection<String> errorMessages,
      boolean skipRawDataAndFeatureListParameters) {
    boolean valid = super.checkParameterValues(errorMessages, skipRawDataAndFeatureListParameters);

    for (File dir : getValue(MZminePreferences.tempDirectory)) {
      if (FileAndPathUtil.isInMzmineDir(dir)) {
        errorMessages.add(
            "The mzmine settings folder cannot be used as temporary file directory: " + dir);
        valid = false;
      }
    }
    return valid;
  }

  @Override
  public Map<String, Parameter<?>> getNameParameterMap() {
    final var map = super.getNameParameterMap();
    map.put("Apply peak picking (recommended)",
        getParameter(MZminePreferences.applyVendorCentroiding));
    return map;
  }

  /**
   * Creates a copy of the currently selected vendor parameters in the preferences. Used for drag &
   * drop and wizard import.
   */
  public VendorImportParameters getVendorImportParameters() {
    return VendorImportParameters.createFromPreferences();
  }
}
