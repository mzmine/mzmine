package io.github.mzmine.modules.dataprocessing.filter_diams2.auto;

/**
 * MS2 acquisition mode of a raw data file as classified by {@link AcquisitionModeClassifier}
 */
enum AcquisitionMode {
  /**
   * No isolation windows repeating every cycle, e.g., DDA or MS1 only
   */
  NOT_DIA,
  /**
   * Fixed isolation windows repeating every cycle, e.g., SWATH or diaPASEF
   */
  DIA,
  /**
   * Many contiguous isolation windows sliding over the m/z range every cycle, e.g., ZT Scan DIA or
   * SONAR
   */
  SLIDING_DIA
}
