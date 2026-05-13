package org.jetbrains.tfsIntegration.core.tfs;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class TfsFileUtilShutdownGuardTestRunner {
  private static final String SOURCE = "src/main/java/org/jetbrains/tfsIntegration/core/tfs/TfsFileUtil.java";
  private static final String CHANGE_PROVIDER_SOURCE = "src/main/java/org/jetbrains/tfsIntegration/core/TFSChangeProvider.java";
  private static final String STATUS_PROVIDER_SOURCE = "src/main/java/org/jetbrains/tfsIntegration/core/tfs/StatusProvider.java";
  private static final String REQUEST_MANAGER_SOURCE = "src/main/java/org/jetbrains/tfsIntegration/webservice/TfsRequestManager.java";

  private TfsFileUtilShutdownGuardTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    String source = source();
    String changeProviderSource = source(CHANGE_PROVIDER_SOURCE);
    String statusProviderSource = source(STATUS_PROVIDER_SOURCE);
    String requestManagerSource = source(REQUEST_MANAGER_SOURCE);
    assertContains(source, "isVfsRefreshSafe", "VFS refresh safety helper");
    assertContains(source, "application == null", "missing application guard");
    assertContains(source, "application.isDisposed()", "application disposed guard");
    assertContains(source, "application.isDisposeInProgress()", "application dispose-in-progress guard");
    assertContains(source, "project == null || !project.isDisposed()", "project disposed guard");
    assertContains(source, "markEverythingDirty", "guarded mark-everything-dirty helper");
    assertContains(source, "validRefreshRoots", "refresh root filtering helper");
    assertContains(source, "isVirtualFileRefreshable", "virtual file validity guard");
    assertContains(source, "root != null && root.isValid()", "valid virtual file filtering");
    assertContains(source, "RefreshQueue.getInstance().refresh(async, true", "refresh queue remains routed through helper");
    assertContains(source, "validRoots", "refresh queue uses filtered roots");
    assertContains(source, "refreshAndFindFile(final Project project", "project-aware refresh-and-find helper");
    assertContains(source, "LocalFileSystem.getInstance().refreshAndFindFileByIoFile",
        "refreshAndFindFile should refresh filesystem paths through LocalFileSystem");
    assertDoesNotContain(source, "refreshAndFindFileByUrl(path.getPath())",
        "refreshAndFindFile must not pass raw filesystem paths to a VFS URL API");
    assertContains(source, "if (!isVfsRefreshSafe(project) || roots == null || roots.length == 0)", "refreshAndInvalidate wrapper guard");
    assertBefore(source, "if (!isVfsRefreshSafe(project))", "RefreshQueue.getInstance().refresh(async, true", "pre-schedule guard should run before RefreshQueue");
    assertBefore(source, "if (!isVfsRefreshSafe(project))", "VcsDirtyScopeManager.getInstance(project).dirDirtyRecursively(root)", "callback guard should run before dirty marking");
    assertBeforeAfter(source, "refreshAndFindFile(final Project project", "if (!isVfsRefreshSafe(project) || path == null)", "GuiUtils.runOrInvokeAndWait", "refreshAndFindFile guard should run before sync UI handoff");
    assertBeforeAfter(source, "refreshAndInvalidate(Project project", "if (!isVfsRefreshSafe(project) || roots == null || roots.length == 0)", "root.getVirtualFile()", "refreshAndInvalidate guard should run before VirtualFile lookup");
    assertContains(source, "try {\n        VirtualFile file = root.getVirtualFile();", "refreshAndInvalidate safe VirtualFile lookup");
    assertContains(source, "isVirtualFileRefreshable(file) && file.exists()", "local item existence uses valid virtual file guard");
    assertBefore(source, "if (!isVfsRefreshSafe(null))", "ApplicationManager.getApplication().runWriteAction", "setReadOnly guard should run before write action");
    assertDoesNotContain(source, "TFSVcs.error(\"Error in refresh delegate", "refresh delegate must not throw severe errors during shutdown");

    assertContains(changeProviderSource, "isRefreshSafe", "change provider refresh safety helper");
    assertContains(changeProviderSource, "application.isDisposeInProgress()", "change provider dispose-in-progress guard");
    assertContains(changeProviderSource, "getSafeVirtualFile", "change provider safe VirtualFile lookup");
    assertContains(changeProviderSource, "file != null && file.isValid()", "change provider virtual file validity guard");

    assertContains(statusProviderSource, "isVfsAccessSafe", "status provider VFS access safety helper");
    assertContains(statusProviderSource, "application.isDisposeInProgress()", "status provider dispose-in-progress guard");
    assertContains(statusProviderSource, "getSafeVirtualFile", "status provider safe VirtualFile lookup");
    assertContains(statusProviderSource, "isVirtualFileAccessible", "status provider virtual file validity helper");
    assertBefore(statusProviderSource, "if (!isVfsAccessSafe())", "root.getLocalPath()", "status provider should check shutdown before root VFS access");

    assertContains(requestManagerSource, "Future<?> requestTask", "foreground request cancellation handle");
    assertContains(requestManagerSource, "isForegroundRequestCanceled", "foreground request cancellation helper");
    assertContains(requestManagerSource, "application.isDisposeInProgress()", "foreground request dispose-in-progress guard");
    assertContains(requestManagerSource, "requestTask.cancel(true)", "foreground request task cancellation");
    System.out.println("All TFS file VFS shutdown guard tests passed");
  }

  private static String source() throws IOException {
    return source(SOURCE);
  }

  private static String source(String path) throws IOException {
    return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
  }

  private static void assertContains(String text, String expected, String label) {
    if (!text.contains(expected)) {
      throw new AssertionError(label + " missing expected text: " + expected);
    }
  }

  private static void assertDoesNotContain(String text, String unexpected, String label) {
    if (text.contains(unexpected)) {
      throw new AssertionError(label + " contains unexpected text: " + unexpected);
    }
  }

  private static void assertBefore(String text, String first, String second, String label) {
    int firstIndex = text.indexOf(first);
    int secondIndex = text.indexOf(second);
    if (firstIndex < 0 || secondIndex < 0 || firstIndex >= secondIndex) {
      throw new AssertionError(label + ": expected " + first + " before " + second);
    }
  }

  private static void assertBeforeAfter(String text, String after, String first, String second, String label) {
    int afterIndex = text.indexOf(after);
    if (afterIndex < 0) {
      throw new AssertionError(label + ": missing section marker " + after);
    }
    int firstIndex = text.indexOf(first, afterIndex);
    int secondIndex = text.indexOf(second, afterIndex);
    if (firstIndex < 0 || secondIndex < 0 || firstIndex >= secondIndex) {
      throw new AssertionError(label + ": expected " + first + " before " + second + " after " + after);
    }
  }
}
