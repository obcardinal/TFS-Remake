package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.LocalFilePath;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

public final class RestTfvcLocalVersionBootstrapTestRunner {
  private RestTfvcLocalVersionBootstrapTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    assertReaderParsesLocalVersionTable();
    assertBootstrapSeedsBaselinesAndTransientMarkers();
    assertSourceGuards();
    System.out.println("All REST TFVC $tf local-version bootstrap tests passed");
  }

  private static void assertReaderParsesLocalVersionTable() throws Exception {
    File root = createTempRoot();
    File file = new File(root, "gsrc/A.txt");
    writeFile(file, "abc");
    File table = writeLocalVersionTable(root, file);

    final List<RestTfvcLocalVersionTableReader.Entry> entries =
        new ArrayList<RestTfvcLocalVersionTableReader.Entry>();
    int count = RestTfvcLocalVersionTableReader.read(table, new RestTfvcLocalVersionTableReader.EntryConsumer() {
      public void accept(RestTfvcLocalVersionTableReader.Entry entry) {
        entries.add(entry);
      }
    });

    assertEquals(2, count, "row count");
    assertEquals(2, entries.size(), "parsed entries");
    RestTfvcLocalVersionTableReader.Entry fileEntry = entries.get(1);
    assertEquals("$/Project/Root/gsrc/A.txt", fileEntry.getServerPath(), "server path");
    assertEquals(file.getPath(), fileEntry.getLocalPath(), "local path");
    assertEquals(101, fileEntry.getVersion(), "version");
    assertEquals(11, fileEntry.getItemId(), "item id");
    assertEquals(65001, fileEntry.getEncoding(), "encoding");
    assertEquals(3L, fileEntry.getLength(), "length");
    assertTrue(fileEntry.isFile(), "file row");
    assertTrue(fileEntry.hasUsableContentHash(), "file row hash");
  }

  private static void assertBootstrapSeedsBaselinesAndTransientMarkers() throws Exception {
    File root = createTempRoot();
    File file = new File(root, "gsrc/A.txt");
    writeFile(file, "abc");
    writeLocalVersionTable(root, file);

    Bean bean = new Bean();
    List<RestTfvcLocalVersionBootstrap.Root> roots = new ArrayList<RestTfvcLocalVersionBootstrap.Root>();
    roots.add(new RestTfvcLocalVersionBootstrap.Root("$/Project/Root", root.getPath()));
    RestTfvcLocalVersionBootstrap.Snapshot snapshot = RestTfvcLocalVersionBootstrap.loadAndSeed(
        bean,
        "https://dev.azure.com/org",
        "workspace",
        "owner",
        roots);

    assertEquals(1, bean.REST_UPDATE_BASELINES.size(), "one immediate-child baseline should be seeded");
    RestTfvcUpdateBaselineEntry baseline = bean.REST_UPDATE_BASELINES.get(0);
    assertEquals("$/Project/Root/gsrc", baseline.getRootServerPath(), "baseline server path");
    assertEquals(new File(root, "gsrc").getPath(), baseline.getRootLocalPath(), "baseline local path");
    assertEquals(100, baseline.getLatestChangesetId(), "baseline should use conservative minimum local version");
    assertEquals(0, bean.REST_VERIFIED_LOCAL_VERSIONS.size(),
        "bootstrap must not persist all $tf file markers into workspace XML");

    FilePath filePath = new LocalFilePath(file.getPath(), false);
    RestTfvcVerifiedLocalVersionEntry marker = snapshot.findVerified(filePath, "$/Project/Root/gsrc/A.txt");
    assertTrue(marker != null, "transient marker should be available");
    assertEquals(11, marker.getItemId(), "marker item id");
    assertEquals(101, marker.getLocalVersion(), "marker version");
    assertEquals(RestTfvcVerifiedLocalVersionStore.sha256("abc".getBytes(StandardCharsets.UTF_8)),
        marker.getLocalContentSha256(), "marker sha256");
  }

  private static void assertSourceGuards() throws IOException {
    String bootstrap = source("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcLocalVersionBootstrap.java");
    String reader = source("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcLocalVersionTableReader.java");
    String update = source("src/main/java/org/jetbrains/tfsIntegration/core/RestTfvcLocalWorkspaceUpdateService.java");
    String combined = bootstrap + reader;

    assertContains(update, "RestTfvcLocalVersionBootstrap.loadAndSeed(project, workspace, bootstrapRoots(roots))",
        "Update Project should bootstrap from $tf before loading REST local state");
    assertOrder(update,
        "RestTfvcLocalVersionBootstrap.loadAndSeed(project, workspace, bootstrapRoots(roots))",
        "VerifiedLocalVersionSnapshot.load(project, workspace, tfLocalVersionBootstrap)",
        "$tf bootstrap should run before verified local-version snapshot load");
    assertContains(update, "tfLocalVersionBootstrap.findVerified(localPath, expectedServerPath)",
        "verified snapshot should fall back to transient $tf markers");
    assertContains(bootstrap, "RestTfvcUpdateBaselineStore.saveToStateObject(state, baselines)",
        "$tf bootstrap should seed compact REST directory watermarks");
    assertNotContains(bootstrap, "REST_VERIFIED_LOCAL_VERSIONS",
        "$tf bootstrap must not bulk-persist per-file verified markers");
    assertNotContains(combined, "com.microsoft.tfs.core",
        "$tf bootstrap must not use the Microsoft SDK");
    assertNotContains(combined, "TfsRequestManager",
        "$tf bootstrap must not use SOAP");
    assertNotContains(combined, "tf.exe",
        "$tf bootstrap must not shell out to tf.exe");
    assertNotContains(combined, "FileOutputStream",
        "$tf bootstrap must not write local $tf metadata");
    assertNotContains(combined, "RandomAccessFile",
        "$tf bootstrap must not mutate local $tf metadata");
  }

  private static File writeLocalVersionTable(File root, File file) throws Exception {
    File tableDirectory = new File(root, "$tf");
    if (!tableDirectory.mkdirs() && !tableDirectory.isDirectory()) {
      throw new IOException("Cannot create " + tableDirectory);
    }
    File table = new File(tableDirectory, "localversion.tf1");
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    writeInt16(out, -22580);
    writeInt32(out, 2);
    out.write(0);
    writeInt32(out, 2);
    writeRow(out, 8, "$/Project/Root/gsrc", new File(root, "gsrc").getPath(),
        100, 10, RestTfvcLocalVersionTableReader.DIRECTORY_ENCODING, 0L, new byte[0]);
    writeRow(out, 8, "$/Project/Root/gsrc/A.txt", file.getPath(),
        101, 11, 65001, file.length(), md5("abc".getBytes(StandardCharsets.UTF_8)));
    Files.write(table.toPath(), out.toByteArray());
    return table;
  }

  private static void writeRow(ByteArrayOutputStream out,
                               int flags,
                               String serverPath,
                               String localPath,
                               int version,
                               int itemId,
                               int encoding,
                               long length,
                               byte[] hash) throws IOException {
    out.write(flags);
    writeString(out, serverPath);
    writeString(out, localPath);
    writeInt32(out, version);
    writeInt32(out, itemId);
    writeInt64(out, 0L);
    writeInt32(out, encoding);
    writeInt64(out, 0L);
    if (encoding != RestTfvcLocalVersionTableReader.DIRECTORY_ENCODING) {
      writeInt64(out, length);
      out.write(hash);
      out.write(0);
    }
  }

  private static void writeString(ByteArrayOutputStream out, String value) throws IOException {
    byte[] bytes = value.getBytes(StandardCharsets.UTF_16LE);
    writeCompressedInt(out, bytes.length);
    out.write(bytes);
  }

  private static void writeCompressedInt(ByteArrayOutputStream out, int value) {
    int remaining = value;
    while (remaining >= 128) {
      out.write((remaining & 127) | 128);
      remaining >>>= 7;
    }
    out.write(remaining);
  }

  private static void writeInt16(ByteArrayOutputStream out, int value) {
    out.write(value & 255);
    out.write((value >>> 8) & 255);
  }

  private static void writeInt32(ByteArrayOutputStream out, int value) {
    out.write(value & 255);
    out.write((value >>> 8) & 255);
    out.write((value >>> 16) & 255);
    out.write((value >>> 24) & 255);
  }

  private static void writeInt64(ByteArrayOutputStream out, long value) {
    out.write((int)(value & 255));
    out.write((int)((value >>> 8) & 255));
    out.write((int)((value >>> 16) & 255));
    out.write((int)((value >>> 24) & 255));
    out.write((int)((value >>> 32) & 255));
    out.write((int)((value >>> 40) & 255));
    out.write((int)((value >>> 48) & 255));
    out.write((int)((value >>> 56) & 255));
  }

  private static byte[] md5(byte[] bytes) throws Exception {
    MessageDigest digest = MessageDigest.getInstance("MD5");
    return digest.digest(bytes);
  }

  private static File createTempRoot() throws IOException {
    File root = Files.createTempDirectory("tfvc-bootstrap").toFile();
    root.deleteOnExit();
    return root;
  }

  private static void writeFile(File file, String content) throws IOException {
    File parent = file.getParentFile();
    if (parent != null && !parent.mkdirs() && !parent.isDirectory()) {
      throw new IOException("Cannot create " + parent);
    }
    Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
  }

  private static String source(String path) throws IOException {
    return new String(Files.readAllBytes(new File(path).toPath()), StandardCharsets.UTF_8);
  }

  private static void assertContains(String text, String expected, String message) {
    if (!text.contains(expected)) {
      throw new AssertionError(message + ": missing <" + expected + ">");
    }
  }

  private static void assertNotContains(String text, String expected, String message) {
    if (text.contains(expected)) {
      throw new AssertionError(message + ": unexpected <" + expected + ">");
    }
  }

  private static void assertOrder(String text, String first, String second, String message) {
    int firstIndex = text.indexOf(first);
    int secondIndex = text.indexOf(second);
    if (firstIndex < 0 || secondIndex < 0 || firstIndex > secondIndex) {
      throw new AssertionError(message + ": expected <" + first + "> before <" + second + ">");
    }
  }

  private static void assertEquals(Object expected, Object actual, String message) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      throw new AssertionError(message + ": expected <" + expected + "> but got <" + actual + ">");
    }
  }

  private static void assertTrue(boolean value, String message) {
    if (!value) {
      throw new AssertionError(message);
    }
  }

  public static final class Bean {
    public List<RestTfvcVerifiedLocalVersionEntry> REST_VERIFIED_LOCAL_VERSIONS =
        new ArrayList<RestTfvcVerifiedLocalVersionEntry>();
    public List<RestTfvcUpdateBaselineEntry> REST_UPDATE_BASELINES =
        new ArrayList<RestTfvcUpdateBaselineEntry>();
  }
}
