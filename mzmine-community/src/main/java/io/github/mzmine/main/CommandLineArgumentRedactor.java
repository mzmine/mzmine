package io.github.mzmine.main;

import java.util.regex.Pattern;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Masks secrets in mzmine command-line arguments before they are written to the log: the value of
 * {@code -cli-token} and user credentials in a {@code -proxy} URL.
 * <p>
 * The argument parser accepts {@code -name value}, {@code --name value} and {@code --name=value},
 * and also unambiguous prefixes of long option names (e.g. {@code --cli-tok}).
 */
public final class CommandLineArgumentRedactor {

  static final String MASK = "***";

  private static final String CLI_TOKEN = "cli-token";
  // assumption: no other option starts with "c", so every prefix of cli-token resolves to it
  private static final int MIN_CLI_TOKEN_PREFIX = 1;
  private static final String PROXY = "proxy";
  // "p" is the short option -pref and "pr" is ambiguous (pref, proxy), so prefixes start at "pro"
  private static final int MIN_PROXY_PREFIX = 3;

  // optional scheme followed by user info, e.g. "http://user:password@"
  private static final Pattern PROXY_USER_INFO = Pattern.compile(
      "^([a-zA-Z][a-zA-Z0-9+.-]*://)?[^/@]+@");

  private CommandLineArgumentRedactor() {
  }

  /**
   * Joins the arguments for logging and masks secrets.
   *
   * @param args the mzmine command-line arguments
   * @return the arguments joined by spaces, with secrets replaced by {@value #MASK}
   */
  public static @NotNull String redact(@Nullable final String[] args) {
    if (args == null || args.length == 0) {
      return "";
    }
    final String[] redacted = args.clone();
    for (int i = 0; i < redacted.length; i++) {
      final String arg = redacted[i];
      final String name = optionName(arg);
      if (name == null) {
        continue;
      }
      // decision: also mask option prefixes the parser would resolve. Masking too much only
      // reduces debug detail, masking too little leaks a secret.
      final boolean isToken = isPrefixOf(name, CLI_TOKEN, MIN_CLI_TOKEN_PREFIX);
      final boolean isProxy = !isToken && isPrefixOf(name, PROXY, MIN_PROXY_PREFIX);
      if (!isToken && !isProxy) {
        continue;
      }

      final int equals = arg.indexOf('=');
      if (equals >= 0) {
        final String value = arg.substring(equals + 1);
        redacted[i] = arg.substring(0, equals + 1) + maskValue(value, isToken);
      } else if (i + 1 < redacted.length) {
        // the value is the next argument; skip it so it is not read as an option name
        i++;
        redacted[i] = maskValue(redacted[i], isToken);
      }
    }
    return String.join(" ", redacted);
  }

  /**
   * @param value   the option value
   * @param isToken true for a CLI token, false for a proxy definition
   * @return the fully masked token or the proxy with masked credentials
   */
  private static @NotNull String maskValue(@NotNull final String value, final boolean isToken) {
    return isToken ? MASK : maskProxyCredentials(value);
  }

  /**
   * @param proxy a proxy definition, e.g. http://user:password@host:port
   * @return the proxy definition with user info replaced by {@value #MASK}
   */
  static @NotNull String maskProxyCredentials(@NotNull final String proxy) {
    return PROXY_USER_INFO.matcher(proxy).replaceFirst("$1" + MASK + "@");
  }

  /**
   * @param arg a command-line argument
   * @return the option name without leading dashes and without an "=value" part, or null if the
   * argument is not an option
   */
  private static @Nullable String optionName(@Nullable final String arg) {
    if (arg == null || arg.length() < 2 || arg.charAt(0) != '-') {
      return null;
    }
    final String withoutDashes = arg.startsWith("--") ? arg.substring(2) : arg.substring(1);
    final int equals = withoutDashes.indexOf('=');
    final String name = equals >= 0 ? withoutDashes.substring(0, equals) : withoutDashes;
    return name.isEmpty() ? null : name;
  }

  /**
   * @param name      the option name from the command line
   * @param option    the full long option name
   * @param minLength the shortest prefix the parser resolves to this option
   * @return true if the parser would read name as this option
   */
  private static boolean isPrefixOf(@NotNull final String name, @NotNull final String option,
      final int minLength) {
    return name.length() >= minLength && option.startsWith(name);
  }
}
