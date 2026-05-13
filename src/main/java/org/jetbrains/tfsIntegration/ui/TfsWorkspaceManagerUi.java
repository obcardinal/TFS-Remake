package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.application.Application;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.vcs.changes.VcsDirtyScopeManager;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import org.jetbrains.tfsIntegration.core.RestTfvcWorkspaceMapping;
import org.jetbrains.tfsIntegration.core.RestTfvcWorkspaceMappingStore;
import org.jetbrains.tfsIntegration.core.TFSProjectConfiguration;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;

public final class TfsWorkspaceManagerUi {
  private static final Logger LOG = Logger.getInstance(TfsWorkspaceManagerUi.class);
  private static final String ERROR_TITLE = "TFS Workspace Manager";
  private static final String ERROR_MESSAGE = "Unable to open TFS workspace manager. See IDE log for details.";
  private static final Pattern URL = Pattern.compile("https?://\\S+");
  private static final Pattern AUTH_HEADER = Pattern.compile("(?i)(authorization\\s*[:=]\\s*)([^\\r\\n]+)");
  private static final Pattern BEARER = Pattern.compile("(?i)bearer\\s+[A-Za-z0-9._~+\\-/]+=*");
  private static final Pattern BASIC = Pattern.compile("(?i)basic\\s+[A-Za-z0-9+/=]+");
  private static final Pattern SECRET_FIELD =
      Pattern.compile("(?i)((password|passwd|token|pat|secret|cookie)\\s*[:=]\\s*)([^\\s,;]+)");

  private TfsWorkspaceManagerUi() {
  }

  public static void open(Project project) {
    open(project, "direct");
  }

  static void open(ProjectConfigurableForm form, String source) {
    String safeSource = safeSource(source);
    LOG.debug("TFS workspace manager resolving settings project: source=" + safeSource);
    try {
      Project project = projectFrom(form);
      open(project, form, safeSource);
    } catch (RuntimeException e) {
      reportOpenFailure(null, safeSource + "-project-resolution", e);
    }
  }

  public static void open(Project project, String source) {
    open(project, null, source);
  }

  private static void open(Project project, ProjectConfigurableForm settingsForm, String source) {
    String safeSource = safeSource(source);
    LOG.debug("TFS workspace manager open requested: source=" + safeSource + ", project=" + projectState(project));
    try {
      if (LOG.isDebugEnabled()) {
        LOG.debug("TFS workspace manager constructing dialog: source=" + safeSource);
      }
      RestTfsServerManagerDialog dialog = new RestTfsServerManagerDialog(
          project,
          settingsForm != null ? loadSettingsFormMappings(settingsForm, project) : loadProjectMappings(project));
      if (LOG.isDebugEnabled()) {
        LOG.debug("TFS workspace manager dialog constructed: source=" + safeSource);
      }
      LOG.debug("TFS workspace manager showing dialog: source=" + safeSource);
      if (dialog.showAndGet()) {
        if (settingsForm == null || !saveSettingsFormMappings(settingsForm, dialog.getWorkspaceMappings())) {
          saveProjectMappings(project, dialog.getWorkspaceMappings());
        }
      }
      LOG.debug("TFS workspace manager dialog closed normally: source=" + safeSource);
    } catch (LinkageError e) {
      reportOpenFailure(project, safeSource, e);
    } catch (RuntimeException e) {
      reportOpenFailure(project, safeSource, e);
    }
  }

  private static List<RestTfvcWorkspaceMapping> loadProjectMappings(Project project) {
    TFSProjectConfiguration configuration = project == null ? null : TFSProjectConfiguration.getInstance(project);
    return configuration == null || configuration.getState() == null
        ? Collections.<RestTfvcWorkspaceMapping>emptyList()
        : RestTfvcWorkspaceMappingStore.load(configuration.getState());
  }

  private static void saveProjectMappings(Project project, List<RestTfvcWorkspaceMapping> mappings) {
    TFSProjectConfiguration configuration = project == null ? null : TFSProjectConfiguration.getInstance(project);
    if (configuration != null && configuration.getState() != null) {
      RestTfvcWorkspaceMappingStore.save(configuration.getState(), mappings);
      markEverythingDirty(project);
    }
  }

  private static void markEverythingDirty(final Project project) {
    if (project == null || project.isDisposed()) {
      return;
    }
    try {
      TfsFileUtil.class.getMethod("markEverythingDirty", Project.class).invoke(null, project);
      return;
    } catch (ReflectiveOperationException ignored) {
      // Fall through for older bundled TfsFileUtil bytecode used by source-recovery builds.
    } catch (RuntimeException ignored) {
      return;
    }
    Application application = ApplicationManager.getApplication();
    if (application == null || application.isDisposed() || application.isDisposeInProgress()) {
      return;
    }
    application.runReadAction(new Runnable() {
      public void run() {
        Application currentApplication = ApplicationManager.getApplication();
        if (currentApplication == null || currentApplication.isDisposed()
            || currentApplication.isDisposeInProgress() || project.isDisposed()) {
          return;
        }
        VcsDirtyScopeManager.getInstance(project).markEverythingDirty();
      }
    });
  }

  @SuppressWarnings("unchecked")
  private static List<RestTfvcWorkspaceMapping> loadSettingsFormMappings(ProjectConfigurableForm form, Project project) {
    try {
      Method method = ProjectConfigurableForm.class.getMethod("getRestCheckinMappings");
      Object result = method.invoke(form);
      return result instanceof List
          ? RestTfvcWorkspaceMappingStore.copyMappings((List<RestTfvcWorkspaceMapping>)result)
          : loadProjectMappings(project);
    } catch (ReflectiveOperationException e) {
      return loadProjectMappings(project);
    } catch (RuntimeException e) {
      return loadProjectMappings(project);
    }
  }

  private static boolean saveSettingsFormMappings(ProjectConfigurableForm form,
                                                  List<RestTfvcWorkspaceMapping> mappings) {
    try {
      Method method = ProjectConfigurableForm.class.getMethod("setRestCheckinMappings", List.class);
      method.invoke(form, RestTfvcWorkspaceMappingStore.copyMappings(mappings));
      return true;
    } catch (ReflectiveOperationException e) {
      return false;
    } catch (RuntimeException e) {
      return false;
    }
  }

  static Project projectFrom(ProjectConfigurableForm form) {
    try {
      Field field = ProjectConfigurableForm.class.getDeclaredField("myProject");
      field.setAccessible(true);
      return (Project)field.get(form);
    } catch (ReflectiveOperationException e) {
      throw new IllegalStateException("Cannot resolve TFS settings project for workspace manager.", e);
    }
  }

  static String diagnostic(Throwable error) {
    StringBuilder result = new StringBuilder(error.getClass().getName());
    String message = error.getMessage();
    if (message != null && !message.isEmpty()) {
      result.append(": ").append(redact(message));
    }
    StackTraceElement frame = firstPluginFrame(error);
    if (frame != null) {
      result
          .append(" at ")
          .append(frame.getClassName())
          .append(".")
          .append(frame.getMethodName())
          .append(":")
          .append(frame.getLineNumber());
    }
    Throwable cause = error.getCause();
    if (cause != null && cause != error) {
      result.append("; cause=").append(cause.getClass().getName());
      String causeMessage = cause.getMessage();
      if (causeMessage != null && !causeMessage.isEmpty()) {
        result.append(": ").append(redact(causeMessage));
      }
    }
    return result.toString();
  }

  static String redact(String value) {
    String result = URL.matcher(value).replaceAll("https://<redacted>");
    result = AUTH_HEADER.matcher(result).replaceAll("$1<redacted>");
    result = BEARER.matcher(result).replaceAll("Bearer <redacted>");
    result = BASIC.matcher(result).replaceAll("Basic <redacted>");
    return SECRET_FIELD.matcher(result).replaceAll("$1<redacted>");
  }

  private static void reportOpenFailure(Project project, String source, Throwable error) {
    LOG.warn("Unable to open TFS workspace manager. source=" + safeSource(source)
        + ", cause=" + diagnostic(error)
        + ", pluginStack=" + pluginStack(error));
    Messages.showErrorDialog(project, ERROR_MESSAGE, ERROR_TITLE);
  }

  private static String safeSource(String source) {
    if (source == null || source.isEmpty()) {
      return "unknown";
    }
    StringBuilder result = new StringBuilder();
    for (int i = 0; i < source.length(); i++) {
      char ch = source.charAt(i);
      if (Character.isLetterOrDigit(ch) || ch == '-' || ch == '_' || ch == ':' || ch == '.') {
        result.append(ch);
      } else {
        result.append('_');
      }
    }
    return result.toString();
  }

  private static String projectState(Project project) {
    return project == null ? "none" : "present,disposed=" + project.isDisposed();
  }

  private static String pluginStack(Throwable error) {
    StringBuilder result = new StringBuilder();
    appendPluginStack(result, error);
    Throwable cause = error.getCause();
    if (cause != null && cause != error) {
      result.append("; causeStack=");
      appendPluginStack(result, cause);
    }
    return result.toString();
  }

  private static void appendPluginStack(StringBuilder result, Throwable error) {
    int added = 0;
    for (StackTraceElement frame : error.getStackTrace()) {
      if (frame.getClassName().startsWith("org.jetbrains.tfsIntegration.")) {
        if (added > 0) {
          result.append(" <- ");
        }
        result.append(frame.getClassName())
            .append(".")
            .append(frame.getMethodName())
            .append(":")
            .append(frame.getLineNumber());
        added++;
        if (added == 8) {
          break;
        }
      }
    }
    if (added == 0) {
      StackTraceElement[] frames = error.getStackTrace();
      result.append(frames.length == 0 ? "<empty>" : frames[0].getClassName() + "." + frames[0].getMethodName() + ":" + frames[0].getLineNumber());
    }
  }

  private static StackTraceElement firstPluginFrame(Throwable error) {
    for (StackTraceElement frame : error.getStackTrace()) {
      if (frame.getClassName().startsWith("org.jetbrains.tfsIntegration.")) {
        return frame;
      }
    }
    StackTraceElement[] frames = error.getStackTrace();
    return frames.length == 0 ? null : frames[0];
  }
}
