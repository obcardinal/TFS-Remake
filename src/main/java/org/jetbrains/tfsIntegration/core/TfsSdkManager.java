package org.jetbrains.tfsIntegration.core;

import com.intellij.ide.plugins.IdeaPluginDescriptor;
import com.intellij.ide.plugins.PluginManagerCore;
import com.intellij.openapi.application.PluginPathManager;
import com.intellij.openapi.components.ServiceManager;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.extensions.PluginId;
import com.intellij.util.ObjectUtils;
import java.io.File;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class TfsSdkManager {
  private static final Logger LOG = Logger.getInstance(TfsSdkManager.class);
  private static final String REMAKE_PLUGIN_ID = "TFS.Remake";
  private static final String LEGACY_PLUGIN_ID = "TFS";

  private TfsSdkManager() {
  }

  @NotNull
  public Path getCacheFile() {
    return resolveCacheFilePath(
        System.getenv("TEE_PROFILE_DIRECTORY"),
        System.getProperty("os.name"),
        System.getProperty("user.home"),
        System.getenv("LOCALAPPDATA"),
        System.getenv("APPDATA"),
        System.getenv("PROGRAMDATA"));
  }

  @NotNull
  public static Path resolveCacheFilePath(@Nullable String teeProfileDirectory,
                                          @Nullable String osName,
                                          @Nullable String userHome,
                                          @Nullable String localAppData,
                                          @Nullable String appData,
                                          @Nullable String programData) {
    Path baseDirectory = resolveBaseDirectory(
        teeProfileDirectory,
        osName,
        userHome,
        localAppData,
        appData,
        programData);
    return baseDirectory.resolve("Cache").resolve("VersionControl.config");
  }

  @NotNull
  private static Path resolveBaseDirectory(@Nullable String teeProfileDirectory,
                                           @Nullable String osName,
                                           @Nullable String userHome,
                                           @Nullable String localAppData,
                                           @Nullable String appData,
                                           @Nullable String programData) {
    Path explicitProfileDirectory = resolveExplicitProfileDirectory(teeProfileDirectory);
    if (explicitProfileDirectory != null) {
      return explicitProfileDirectory;
    }

    String os = osName == null ? "" : osName.toLowerCase(Locale.ROOT);
    Path vendorBase;
    if (os.contains("win")) {
      String windowsBase = firstNonBlank(localAppData, appData, programData, userHome);
      vendorBase = Paths.get(windowsBase == null ? "." : windowsBase).resolve("Microsoft");
    } else if (os.contains("mac")) {
      vendorBase = Paths.get(requireUserHome(userHome))
          .resolve("Library")
          .resolve("Application Support")
          .resolve("Microsoft");
    } else {
      vendorBase = Paths.get(requireUserHome(userHome)).resolve(".microsoft");
    }
    return vendorBase.resolve("Team Foundation").resolve("4.0");
  }

  @Nullable
  private static Path resolveExplicitProfileDirectory(@Nullable String teeProfileDirectory) {
    if (teeProfileDirectory == null) {
      return null;
    }
    String trimmed = teeProfileDirectory.trim();
    if (trimmed.isEmpty()) {
      return null;
    }
    Path path = Paths.get(trimmed);
    return path.isAbsolute() ? path.normalize() : null;
  }

  @NotNull
  private static String requireUserHome(@Nullable String userHome) {
    if (userHome == null || userHome.trim().isEmpty()) {
      return ".";
    }
    return userHome;
  }

  @Nullable
  private static String firstNonBlank(@Nullable String first,
                                      @Nullable String second,
                                      @Nullable String third,
                                      @Nullable String fourth) {
    if (first != null && !first.trim().isEmpty()) {
      return first;
    }
    if (second != null && !second.trim().isEmpty()) {
      return second;
    }
    if (third != null && !third.trim().isEmpty()) {
      return third;
    }
    if (fourth != null && !fourth.trim().isEmpty()) {
      return fourth;
    }
    return null;
  }

  @NotNull
  public static TfsSdkManager getInstance() {
    TfsSdkManager result = ServiceManager.getService(TfsSdkManager.class);
    if (result == null) {
      reportNotNullReturn("getInstance");
    }
    return result;
  }

  public static void activate() {
    getInstance();
  }

  @NotNull
  private static File getPluginDirectory() {
    IdeaPluginDescriptor descriptor = PluginManagerCore.getPlugin(PluginId.getId(REMAKE_PLUGIN_ID));
    if (descriptor == null) {
      LOG.warn("TFS Remake plugin descriptor was not found; falling back to legacy TFS plugin id.");
      descriptor = PluginManagerCore.getPlugin(PluginId.getId(LEGACY_PLUGIN_ID));
    } else if (LOG.isDebugEnabled()) {
      LOG.debug("TFS Remake plugin descriptor resolved.");
    }
    descriptor = ObjectUtils.assertNotNull(descriptor);
    File result = descriptor.isBundled()
        ? PluginPathManager.getPluginHome("tfsIntegration")
        : ObjectUtils.assertNotNull(descriptor.getPath());
    if (result == null) {
      reportNotNullReturn("getPluginDirectory");
    }
    return result;
  }

  private static void reportNotNullReturn(String methodName) {
    throw new IllegalStateException(String.format(
        "@NotNull method %s.%s must not return null",
        "org/jetbrains/tfsIntegration/core/TfsSdkManager",
        methodName));
  }
}
