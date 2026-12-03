package io.github.mzmine.modules.io.download;

import com.sun.net.httpserver.HttpServer;
import io.github.mzmine.modules.io.download.DownloadAsset.Builder;
import io.github.mzmine.taskcontrol.TaskStatus;
import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Uses a local HTTP server and a zenodo record without links.archive, as returned by the current
 * zenodo API.
 */
class FileDownloadTaskZenodoTest {

  private HttpServer server;
  private String baseUrl;
  private final CountDownLatch releaseSlow = new CountDownLatch(1);

  /**
   * Starts the local HTTP server that serves the fake zenodo record and its files.
   *
   * @throws IOException if the server cannot be started
   */
  @BeforeEach
  void startServer() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
    for (final String name : List.of("model.pt", "settings.json")) {
      server.createContext("/files/" + name, exchange -> {
        final byte[] content = ("content of " + name).getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(200, content.length);
        exchange.getResponseBody().write(content);
        exchange.close();
      });
    }
    server.createContext("/files/broken.bin", exchange -> {
      exchange.sendResponseHeaders(500, -1);
      exchange.close();
    });
    server.createContext("/files/slow.bin", exchange -> {
      // start the response and hold it open until the test releases it
      exchange.sendResponseHeaders(200, 1000);
      exchange.getResponseBody().write(new byte[10]);
      exchange.getResponseBody().flush();
      try {
        releaseSlow.await(10, TimeUnit.SECONDS);
      } catch (InterruptedException ignored) {
      }
      exchange.close();
    });
    server.start();
    baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
  }

  /**
   * Releases the slow endpoint and stops the local HTTP server.
   */
  @AfterEach
  void stopServer() {
    releaseSlow.countDown();
    server.stop(0);
  }

  /**
   * Downloads a record without links.archive and verifies that every file is fetched individually.
   *
   * @param tmpDir temporary target directory for the downloaded files
   * @throws IOException if reading a downloaded file fails
   */
  @Test
  void downloadsAllFilesIndividuallyWithoutArchiveLink(@TempDir @NotNull Path tmpDir) throws IOException {
    final String json = """
        {"recid": "1", "title": "test model", "revision": 1,
         "links": {"self": "%1$s/api/records/1", "self_html": "%1$s/records/1"},
         "files": [
           {"id": "a", "key": "model.pt", "size": 20, "checksum": "x",
            "links": {"self": "%1$s/files/model.pt"}},
           {"id": "b", "key": "settings.json", "size": 25, "checksum": "y",
            "links": {"self": "%1$s/files/settings.json"}}]}
        """.formatted(baseUrl);
    final ZenodoRecord record = ZenodoService.getJsonMapper().readValue(json, ZenodoRecord.class);

    // no file name pattern means all files, this was the archive download path
    var asset = Builder.ofZenodo(AssetGroup.MS2DEEPSCORE, "12628368").create();
    Assertions.assertTrue(asset.isAllFiles());

    var task = new FileDownloadTask(asset, tmpDir.toFile());
    final List<File> files = task.downloadZenodoRecordFiles(asset, record);

    Assertions.assertEquals(2, files.size());
    Assertions.assertEquals("content of model.pt", Files.readString(tmpDir.resolve("model.pt")));
    Assertions.assertEquals("content of settings.json", Files.readString(tmpDir.resolve("settings.json")));
  }

  /**
   * Verifies that a failing file download sets the task status to error and leaves no partial file.
   *
   * @param tmpDir temporary target directory for the downloaded files
   * @throws IOException if file access fails
   */
  @Test
  void failedFileDownloadIsReportedAsError(@TempDir @NotNull Path tmpDir) throws IOException {
    final String json = """
        {"recid": "1", "title": "test model", "revision": 1,
         "links": {"self": "%1$s/api/records/1", "self_html": "%1$s/records/1"},
         "files": [
           {"id": "a", "key": "broken.bin", "size": 20, "checksum": "x",
            "links": {"self": "%1$s/files/broken.bin"}},
           {"id": "b", "key": "settings.json", "size": 25, "checksum": "y",
            "links": {"self": "%1$s/files/settings.json"}}]}
        """.formatted(baseUrl);
    final ZenodoRecord record = ZenodoService.getJsonMapper().readValue(json, ZenodoRecord.class);
    var asset = Builder.ofZenodo(AssetGroup.MS2DEEPSCORE, "12628368").create();

    var task = new FileDownloadTask(asset, tmpDir.toFile());
    final List<File> files = task.downloadZenodoRecordFiles(asset, record);

    Assertions.assertTrue(files.isEmpty());
    Assertions.assertEquals(TaskStatus.ERROR, task.getStatus());
    Assertions.assertFalse(Files.exists(tmpDir.resolve("broken.bin")));
  }

  /**
   * Verifies that canceling during a later file download removes the files already completed.
   *
   * @param tmpDir temporary target directory for the downloaded files
   * @throws Exception if the test setup or task execution fails
   */
  @Test
  void cancelDuringLaterDownloadRemovesCompletedFiles(@TempDir @NotNull Path tmpDir)
      throws Exception {
    final String json = """
        {"recid": "1", "title": "test model", "revision": 1,
         "links": {"self": "%1$s/api/records/1", "self_html": "%1$s/records/1"},
         "files": [
           {"id": "a", "key": "model.pt", "size": 20, "checksum": "x",
            "links": {"self": "%1$s/files/model.pt"}},
           {"id": "b", "key": "slow.bin", "size": 1000, "checksum": "y",
            "links": {"self": "%1$s/files/slow.bin"}}]}
        """.formatted(baseUrl);
    final ZenodoRecord record = ZenodoService.getJsonMapper().readValue(json, ZenodoRecord.class);
    final var asset = Builder.ofZenodo(AssetGroup.MS2DEEPSCORE, "12628368").create();
    final var task = new FileDownloadTask(asset, tmpDir.toFile());

    final Thread worker = new Thread(() -> task.downloadZenodoRecordFiles(asset, record));
    worker.start();
    // wait until the second file is in flight
    final long deadline = System.currentTimeMillis() + 10_000;
    while (!Files.exists(tmpDir.resolve("slow.bin")) && System.currentTimeMillis() < deadline) {
      Thread.sleep(20);
    }
    Assertions.assertTrue(Files.exists(tmpDir.resolve("model.pt")));

    task.cancelDownloadAndRemoveFile();
    releaseSlow.countDown();
    worker.join(10_000);

    Assertions.assertFalse(Files.exists(tmpDir.resolve("model.pt")));
    Assertions.assertFalse(Files.exists(tmpDir.resolve("slow.bin")));
  }
}
