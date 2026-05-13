package org.jetbrains.tfsIntegration.wit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import org.jetbrains.tfsIntegration.tfvc.Json;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;

public final class WitRelationFixtureSupport {
  private static final Path FIXTURE_ROOT = Paths.get("src", "test", "fixtures", "wit", "relations");

  private WitRelationFixtureSupport() {
  }

  public static String text(String relativePath) throws IOException {
    return Files.readString(fixturePath(relativePath), StandardCharsets.UTF_8);
  }

  public static Object json(String relativePath) throws IOException, TfvcException {
    return Json.parse(text(relativePath));
  }

  public static WitQueryResult queryResult(String relativePath) throws IOException, TfvcException {
    return WitQueryResult.fromJson(json(relativePath));
  }

  public static List<WitWorkItem> workItemsBatch(String relativePath) throws IOException, TfvcException {
    Map<String, Object> root = Json.asObject(json(relativePath));
    return Json.mapList(root.get("value"), WitWorkItem::fromJson);
  }

  private static Path fixturePath(String relativePath) {
    return Paths.get(System.getProperty("user.dir")).resolve(FIXTURE_ROOT).resolve(relativePath);
  }
}
