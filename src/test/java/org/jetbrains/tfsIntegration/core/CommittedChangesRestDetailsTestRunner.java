package org.jetbrains.tfsIntegration.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class CommittedChangesRestDetailsTestRunner {
  private CommittedChangesRestDetailsTestRunner() {
  }

  public static void main(String[] args) {
    assertAnnotationAffectedPathsUsesChangesBrowserSource();
    assertAnnotationAffectedPathsUsesChangesBrowserBytecode();
    System.out.println("All TFS committed changes REST details tests passed");
  }

  private static void assertAnnotationAffectedPathsUsesChangesBrowserSource() {
    String annotation = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSFileAnnotation.java");
    assertContains(annotation, "loadAndShowCommittedChangesDetails", "annotation affected paths should delegate to IntelliJ committed-details loader");
    assertContains(annotation, "revision.getRevisionNumber()", "annotation affected paths should pass clicked revision number");
    assertContains(annotation, "TFSVcs.getKey()", "annotation affected paths should pass TFVC VCS key");
    assertContains(annotation, "false);", "annotation affected paths should load details for a local annotated file");
    assertContains(annotation, "myServerPath", "annotation affected paths server path");
    assertNotContains(annotation, "RestChangesetDetailsDialog", "annotation affected paths should not open metadata-only fallback dialog");
    assertNotContains(annotation, "new TFSChangeList", "annotation affected paths should not manually construct committed lists");
    assertNotContains(annotation, "showChangesListBrowser", "annotation affected paths should not use fallback changes-list browser directly");
    assertNotContains(annotation, "runProcessWithProgressSynchronously", "annotation affected paths should let IntelliJ own background loading");
    assertNotContains(annotation, "TFSContentRevision", "annotation affected paths must not create content revisions");
    assertNotContains(annotation, "TFSDiffProvider", "annotation affected paths must not use diff provider");
    assertNotContains(annotation, "queryChangeset", "annotation affected paths must not call old queryChangeset");
    assertNotContains(annotation, "queryHistory", "annotation affected paths must not call old queryHistory");
    assertNotContains(annotation, "downloadItem", "annotation affected paths must not download content");
    assertNotContains(annotation, "getItemContent", "annotation affected paths must not fetch content");
    assertNotContains(annotation, "tf.exe", "annotation affected paths must not reference tf.exe");

    String provider = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSAnnotationProvider.java");
    assertContains(provider, "annotationVersion.getServerPath()", "annotation provider should keep safe server path");
    assertContains(provider, "new TFSFileAnnotation(myVcs, workspace, serverPath,",
        "annotation provider should pass server path into affected-path details");
  }

  private static void assertAnnotationAffectedPathsUsesChangesBrowserBytecode() {
    String outer = classBytes(TFSFileAnnotation.class);
    String aspect = classResource("org/jetbrains/tfsIntegration/core/TFSFileAnnotation$TFSAnnotationAspect.class");
    String text = outer + aspect;
    assertContains(text, "loadAndShowCommittedChangesDetails", "annotation affected paths bytecode committed-details loader");
    assertContains(text, "getRevisionNumber", "annotation affected paths bytecode clicked revision number");
    assertNotContains(text, "RestChangesetDetailsDialog", "annotation affected paths bytecode should not open metadata-only fallback dialog");
    assertNotContains(aspect, "TFSChangeList", "annotation affected paths bytecode must not manually construct committed lists");
    assertNotContains(aspect, "showChangesListBrowser", "annotation affected paths bytecode must not use fallback browser directly");
    assertNotContains(aspect, "TFSContentRevision", "annotation affected paths bytecode must not create content revisions");
    assertNotContains(aspect, "TFSDiffProvider", "annotation affected paths bytecode must not use diff provider");
    assertNotContains(aspect, "queryChangeset", "annotation affected paths bytecode must not call old queryChangeset");
    assertNotContains(aspect, "queryHistory", "annotation affected paths bytecode must not call old queryHistory");
    assertNotContains(aspect, "downloadItem", "annotation affected paths bytecode must not download content");
    assertNotContains(aspect, "getItemContent", "annotation affected paths bytecode must not fetch content");
    assertNotContains(aspect, "tf.exe", "annotation affected paths bytecode must not reference tf.exe");
  }

  private static String source(String path) {
    try {
      return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new AssertionError("failed to read source file " + path, e);
    }
  }

  private static String classBytes(Class<?> type) {
    return classResource(type.getName().replace('.', '/') + ".class");
  }

  private static String classResource(String resource) {
    try (InputStream input = CommittedChangesRestDetailsTestRunner.class.getClassLoader().getResourceAsStream(resource);
         ByteArrayOutputStream output = new ByteArrayOutputStream()) {
      if (input == null) {
        throw new AssertionError("class resource missing: " + resource);
      }
      byte[] buffer = new byte[4096];
      int read;
      while ((read = input.read(buffer)) != -1) {
        output.write(buffer, 0, read);
      }
      return new String(output.toByteArray(), StandardCharsets.ISO_8859_1);
    } catch (IOException e) {
      throw new AssertionError("failed to read class resource " + resource, e);
    }
  }

  private static void assertContains(String text, String expected, String label) {
    if (text == null || !text.contains(expected)) {
      throw new AssertionError(label + " missing expected token: " + expected);
    }
  }

  private static void assertNotContains(String text, String forbidden, String label) {
    if (text != null && text.contains(forbidden)) {
      throw new AssertionError(label + " contains forbidden token: " + forbidden);
    }
  }
}
