package org.jetbrains.tfsIntegration.core.tfs;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class TfIgnoreSupportTestRunner {
  private TfIgnoreSupportTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    Path root = Files.createTempDirectory("tfignore-test");
    try {
      Files.write(root.resolve(".tfignore"),
          ("\\build\n" +
              "\\plugins\\Gosu\\idea-gclasses\n" +
              "*.tmp\n" +
              "!\\keep.tmp\n").getBytes(StandardCharsets.UTF_8));
      assertTrue(TfIgnore.isIgnored(root.resolve("build/generated.txt").toString(), false),
          "rooted folder rule should ignore children directly under .tfignore folder");
      assertTrue(TfIgnore.isIgnored(root.resolve("plugins/Gosu/idea-gclasses/pcfc/generated.class").toString(), false),
          "Visual Studio style rooted backslash rules should ignore generated Guidewire output");
      assertFalse(TfIgnore.isIgnored(root.resolve("src/build/generated.txt").toString(), false),
          "rooted folder rule should not ignore nested folders with the same name");
      assertTrue(TfIgnore.isIgnored(root.resolve("src/output.tmp").toString(), false),
          "recursive wildcard should ignore descendants");
      assertFalse(TfIgnore.isIgnored(root.resolve("keep.tmp").toString(), false),
          "rooted negation should re-include the matching file");
      assertTrue(TfIgnore.isIgnored(root.resolve("$tf").toString(), true),
          "$tf control directory should be ignored by default");
      assertTrue(TfIgnore.isIgnored(root.resolve("$tf/cache.dat").toString(), false),
          "$tf control directory children should be ignored by default");
      assertTrue(TfIgnore.isIgnored(root.resolve("nested/$TF/cache.dat").toString(), false),
          "$tf default ignore should be case-insensitive and recursive");
      assertFalse(TfIgnore.isIgnored(root.resolve("$tfs/cache.dat").toString(), false),
          "similar non-$tf directory names should not be ignored by the built-in rule");

      Path child = Files.createDirectories(root.resolve("child"));
      Files.write(child.resolve(".tfignore"), "\\childOnly\n".getBytes(StandardCharsets.UTF_8));
      assertTrue(TfIgnore.isIgnored(child.resolve("childOnly/file.txt").toString(), false),
          "nearest child .tfignore should apply under its own folder");
      assertFalse(TfIgnore.isIgnored(root.resolve("childOnly/file.txt").toString(), false),
          "child .tfignore should not apply above its folder");

      Path late = Files.createDirectories(root.resolve("late"));
      TfIgnore.Context context = TfIgnore.createContext();
      assertFalse(context.isIgnored(late.resolve("before.dat").toString(), false),
          "per-refresh context should honor current non-ignored files");
      Files.write(late.resolve(".tfignore"), "*.dat\n".getBytes(StandardCharsets.UTF_8));
      assertFalse(context.isIgnored(late.resolve("after.dat").toString(), false),
          "per-refresh context should not rescan newly-created .tfignore files mid-refresh");
      assertTrue(TfIgnore.createContext().isIgnored(late.resolve("after.dat").toString(), false),
          "new per-refresh context should see updated .tfignore files");

      String changeProvider = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSChangeProvider.java");
      String statusProvider = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/StatusProvider.java");
      String scheduleForAddition = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/operations/ScheduleForAddition.java");
      String updateEnvironment = source("src/main/java/org/jetbrains/tfsIntegration/core/TFSUpdateEnvironment.java");
      String tfIgnore = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/TfIgnore.java");
      assertContains(changeProvider, "final TfIgnore.Context tfIgnore = TfIgnore.createContext()",
          "TFSChangeProvider should create one .tfignore context per refresh");
      assertContains(changeProvider, "tfIgnore.isIgnored(filePath)",
          "TFSChangeProvider should filter dirty paths through the refresh .tfignore context");
      assertContains(changeProvider, "StatusProvider.visitByStatus(workspace, paths, recursive, progress, new ChangelistBuilderStatusVisitor(TFSChangeProvider.this.myProject, builder, workspace), TFSChangeProvider.this.myProject, tfIgnore)",
          "TFSChangeProvider should pass the same .tfignore context into StatusProvider");
      assertContains(statusProvider, "TfIgnore.createContext()",
          "StatusProvider should create a per-refresh .tfignore context");
      assertContains(statusProvider, "tfIgnore.isIgnored(filePath)",
          "StatusProvider recursive traversal should filter local children through the per-refresh .tfignore context");
      assertContains(updateEnvironment, "TfIgnore.Context tfIgnore = TfIgnore.createContext()",
          "Update Project split expansion should create one .tfignore context per split build");
      assertContains(updateEnvironment, "tfIgnore.isIgnored(childPath)",
          "Update Project split expansion should filter generated local children through .tfignore before server-path synthesis");
      assertContains(scheduleForAddition, "TfIgnore.createContext()",
          "directory Add to VCS should reuse a per-operation .tfignore context");
      assertContains(tfIgnore, "TFVC_PRIVATE_DIRECTORY = \"$tf\"",
          "TfIgnore should keep a built-in ignore rule for TFVC $tf control folders");
      assertContains(tfIgnore, "public static Context createContext()",
          "TfIgnore should expose an explicit per-refresh context");
      assertContains(tfIgnore, "rules.containsKey(ignoreFile)",
          "TfIgnore context should cache missing and present .tfignore files during one refresh");
      assertNotContains(tfIgnore, "RULE_CACHE",
          "TfIgnore should not keep a process-wide .tfignore cache");
      assertNotContains(tfIgnore, "MAX_CACHE_SIZE",
          "TfIgnore should not keep process-wide .tfignore cache sizing");
      assertNotContains(tfIgnore, "Collections.synchronizedMap",
          "TfIgnore should not rely on a shared global .tfignore cache");
      System.out.println("All .tfignore support tests passed");
    } finally {
      deleteRecursively(root);
    }
  }

  private static String source(String path) throws IOException {
    return new String(Files.readAllBytes(Path.of(path)), StandardCharsets.UTF_8);
  }

  private static void deleteRecursively(Path root) throws IOException {
    if (!Files.exists(root)) {
      return;
    }
    Files.walk(root)
        .sorted((left, right) -> right.compareTo(left))
        .forEach(path -> {
          try {
            Files.deleteIfExists(path);
          } catch (IOException e) {
            throw new RuntimeException(e);
          }
        });
  }

  private static void assertContains(String text, String expected, String message) {
    if (!text.contains(expected)) {
      throw new AssertionError(message + ": missing <" + expected + ">");
    }
  }

  private static void assertNotContains(String text, String forbidden, String message) {
    if (text.contains(forbidden)) {
      throw new AssertionError(message + ": found <" + forbidden + ">");
    }
  }

  private static void assertTrue(boolean condition, String message) {
    if (!condition) {
      throw new AssertionError(message);
    }
  }

  private static void assertFalse(boolean condition, String message) {
    if (condition) {
      throw new AssertionError(message);
    }
  }
}
