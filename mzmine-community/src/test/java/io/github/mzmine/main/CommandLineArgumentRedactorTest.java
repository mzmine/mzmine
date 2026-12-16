package io.github.mzmine.main;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CommandLineArgumentRedactorTest {

  private static final String TOKEN = "secret-token-123";

  @ParameterizedTest
  @ValueSource(strings = {"-cli-token", "--cli-token", "--cli-tok", "-cli", "-c"})
  void masksTokenInNextArgument(final String option) {
    final String logged = CommandLineArgumentRedactor.redact(
        new String[]{option, TOKEN, "-batch", "method.mzbatch"});
    Assertions.assertEquals(option + " *** -batch method.mzbatch", logged);
  }

  @ParameterizedTest
  @ValueSource(strings = {"-cli-token", "--cli-token", "--cli-tok"})
  void masksTokenAfterEquals(final String option) {
    final String logged = CommandLineArgumentRedactor.redact(
        new String[]{option + "=" + TOKEN, "-batch", "method.mzbatch"});
    Assertions.assertEquals(option + "=*** -batch method.mzbatch", logged);
  }

  @Test
  void keepsTrailingOptionWithoutValue() {
    Assertions.assertEquals("-batch method.mzbatch -cli-token",
        CommandLineArgumentRedactor.redact(new String[]{"-batch", "method.mzbatch", "-cli-token"}));
  }

  @Test
  void neverLogsTheToken() {
    final String logged = CommandLineArgumentRedactor.redact(
        new String[]{"-cli-token", TOKEN, "-input", "a.mzML", "--cli-token=" + TOKEN});
    Assertions.assertFalse(logged.contains(TOKEN), logged);
  }

  @Test
  void masksProxyCredentialsOnly() {
    Assertions.assertEquals("-proxy http://***@proxy.example.org:3128 -batch b.mzbatch",
        CommandLineArgumentRedactor.redact(
            new String[]{"-proxy", "http://user:pw@proxy.example.org:3128", "-batch",
                "b.mzbatch"}));
    Assertions.assertEquals("--proxy=***@proxy.example.org:3128", CommandLineArgumentRedactor.redact(
        new String[]{"--proxy=user:pw@proxy.example.org:3128"}));
    Assertions.assertEquals("--prox http://***@host:8080",
        CommandLineArgumentRedactor.redact(new String[]{"--prox", "http://u:p@host:8080"}));
  }

  @Test
  void keepsProxyWithoutCredentials() {
    final String[] args = {"-proxy", "http://proxy.example.org:3128", "-proxy", "auto"};
    Assertions.assertEquals(String.join(" ", args), CommandLineArgumentRedactor.redact(args));
  }

  @Test
  void keepsOtherArguments() {
    // -p is the short option for -pref, not -proxy
    final String[] args = {"-b", "method.mzbatch", "-i", "data/*.mzML", "-p", "config.cfg",
        "-memory", "none", "-temp", "/scratch/tmp", "-threads", "4", "-user", "user.mzuser4"};
    Assertions.assertEquals(String.join(" ", args), CommandLineArgumentRedactor.redact(args));
  }

  @Test
  void handlesEmptyInput() {
    Assertions.assertEquals("", CommandLineArgumentRedactor.redact(null));
    Assertions.assertEquals("", CommandLineArgumentRedactor.redact(new String[0]));
  }
}
