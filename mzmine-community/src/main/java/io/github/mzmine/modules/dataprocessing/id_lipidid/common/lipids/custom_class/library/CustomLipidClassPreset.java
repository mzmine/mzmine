package io.github.mzmine.modules.dataprocessing.id_lipidid.common.lipids.custom_class.library;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import io.github.mzmine.modules.dataprocessing.id_lipidid.common.lipids.custom_class.CustomLipidClass;
import io.github.mzmine.util.presets.KnownPresetGroup;
import io.github.mzmine.util.presets.Preset;
import io.github.mzmine.util.presets.PresetCategory;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.jetbrains.annotations.NotNull;

/**
 * A custom lipid class saved in the local lipid class library of the user.
 *
 * @param lipidClass the lipid class, stored in the same JSON format as the export
 */
public record CustomLipidClassPreset(
    @JsonSerialize(using = CustomLipidClassSerializer.class) //
    @JsonDeserialize(using = CustomLipidClassDeserializer.class) //
    @NotNull CustomLipidClass lipidClass) implements Preset {

  @Override
  public @NotNull String name() {
    return lipidClass.getAbbr() + " " + lipidClass.getName();
  }

  /**
   * The default file name replaces path characters with _ and the preset store removes everything
   * after the last dot as file extension. Both would let distinct classes like PE standard.1 and PE
   * standard.2 share one file. This encoding keeps the full class key.
   *
   * @return the percent encoded name, dots and path characters are encoded, spaces are kept
   */
  @Override
  public @NotNull String getFileName() {
    // URLEncoder keeps letters, digits, . - * _ and encodes a space as + and a literal + as %2B,
    // so mapping + back to a space stays unique
    return URLEncoder.encode(name(), StandardCharsets.UTF_8).replace(".", "%2E")
        .replace("*", "%2A").replace("+", " ");
  }

  @Override
  public @NotNull PresetCategory presetCategory() {
    return PresetCategory.LIBRARIES;
  }

  @Override
  public @NotNull String presetGroup() {
    return KnownPresetGroup.CUSTOM_LIPID_CLASS_PRESET.getUniqueID();
  }

  /**
   * The name of the preset is derived from the class abbreviation and name, so renaming changes
   * the class name.
   *
   * @param name the new preset name, like "PE standard". A leading abbreviation is removed so that
   *             {@link #name()} returns the given name again
   * @return a preset with the renamed class
   */
  @Override
  public @NotNull CustomLipidClassPreset withName(@NotNull String name) {
    final String prefix = lipidClass.getAbbr() + " ";
    // decision: name() prepends the abbreviation, so remove it from the new name
    final String className = name.startsWith(prefix) ? name.substring(prefix.length()) : name;
    return new CustomLipidClassPreset(
        new CustomLipidClass(className, lipidClass.getAbbr(), lipidClass.getCoreClass(),
            lipidClass.getMainClass(), lipidClass.getBackBoneFormula(), lipidClass.getChainTypes(),
            lipidClass.getFragmentationRules()));
  }
}
