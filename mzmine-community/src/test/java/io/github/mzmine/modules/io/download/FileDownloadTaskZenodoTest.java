package io.github.mzmine.modules.io.download;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import io.github.mzmine.modules.io.download.DownloadAsset.Builder;
import java.io.File;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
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

  @BeforeEach
  void startServer() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    for (String name : List.of("model.pt", "settings.json")) {
      server.createContext("/files/" + name, exchange -> {
        byte[] content = ("content of " + name).getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(200, content.length);
        exchange.getResponseBody().write(content);
        exchange.close();
      });
    }
    server.start();
    baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
  }

  @AfterEach
  void stopServer() {
    server.stop(0);
  }

  @Test
  void downloadsAllFilesIndividuallyWithoutArchiveLink(@TempDir Path tmpDir) throws IOException {
    String json = """
        {"recid": "1", "title": "test model", "revision": 1,
         "links": {"self": "%1$s/api/records/1", "self_html": "%1$s/records/1"},
         "files": [
           {"id": "a", "key": "model.pt", "size": 20, "checksum": "x",
            "links": {"self": "%1$s/files/model.pt"}},
           {"id": "b", "key": "settings.json", "size": 25, "checksum": "y",
            "links": {"self": "%1$s/files/settings.json"}}]}
        """.formatted(baseUrl);
    ZenodoRecord record = ZenodoService.getJsonMapper().readValue(json, ZenodoRecord.class);

    // no file name pattern means all files, this was the archive download path
    var asset = Builder.ofZenodo(AssetGroup.MS2DEEPSCORE, "12628368").create();
    assertTrue(asset.isAllFiles());

    var task = new FileDownloadTask(asset, tmpDir.toFile());
    List<File> files = task.downloadZenodoRecordFiles(asset, record);

    assertEquals(2, files.size());
    assertEquals("content of model.pt", Files.readString(tmpDir.resolve("model.pt")));
    assertEquals("content of settings.json", Files.readString(tmpDir.resolve("settings.json")));
  }
}
