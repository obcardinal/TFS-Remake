package org.jetbrains.tfsIntegration.core;

import com.intellij.ide.util.PropertiesComponent;
import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.NotNull;

public final class ExternalTfvcUpdateSettings {
  private static final String ENABLED_KEY = "tfs.remake.externalTfUpdate.enabled";
  private static final String COMMAND_KEY = "tfs.remake.externalTfUpdate.command";

  private ExternalTfvcUpdateSettings() {
  }

  public static boolean isEnabled(@NotNull Project project) {
    return PropertiesComponent.getInstance(project).getBoolean(ENABLED_KEY, false);
  }

  public static void setEnabled(@NotNull Project project, boolean enabled) {
    PropertiesComponent.getInstance(project).setValue(ENABLED_KEY, enabled, false);
  }

  @NotNull
  public static String getCommand(@NotNull Project project) {
    String value = PropertiesComponent.getInstance(project).getValue(COMMAND_KEY, "");
    return value == null ? "" : value;
  }

  public static void setCommand(@NotNull Project project, String command) {
    PropertiesComponent.getInstance(project).setValue(COMMAND_KEY, command == null ? "" : command.trim(), "");
  }
}
