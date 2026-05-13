package org.jetbrains.tfsIntegration.core.configuration;

import com.intellij.ide.ui.OptionsSearchTopHitProvider;
import com.intellij.ide.ui.PublicMethodBasedOptionDescription;
import com.intellij.ide.ui.search.OptionDescription;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.ProjectLevelVcsManager;
import com.intellij.openapi.vcs.impl.VcsDescriptor;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import org.jetbrains.annotations.NotNull;

final class TFSOptionsTopHitProvider implements OptionsSearchTopHitProvider.ProjectLevelProvider {
  private static final Logger LOG = Logger.getInstance(TFSOptionsTopHitProvider.class);

  @NotNull
  public String getId() {
    return "vcs";
  }

  @NotNull
  public Collection<OptionDescription> getOptions(@NotNull Project project) {
    if (project == null) {
      throw new IllegalArgumentException("project must not be null");
    }
    try {
      if (LOG.isDebugEnabled()) {
        LOG.debug("TFS options top-hit provider requested: projectDisposed=" + project.isDisposed());
      }
      for (VcsDescriptor descriptor : ProjectLevelVcsManager.getInstance(project).getAllVcss()) {
        if ("TFS".equals(descriptor.getDisplayName())) {
          Collection<OptionDescription> options = Collections.unmodifiableCollection(Arrays.<OptionDescription>asList(
              new Option("TFS: Use HTTP Proxy settings", null, "useIdeaHttpProxy", "setUseIdeaHttpProxy"),
              new Option("TFS: Evaluate Team Explorer policies", "teamExplorer", null, "setSupportTfsCheckinPolicies"),
              new Option("TFS: Evaluate Teamprise policies", "teamprise", null, "setSupportStatefulCheckinPolicies"),
              new Option("TFS: Warn about not installed policies", "nonInstalled", null, "setReportNotInstalledCheckinPolicies")
          ));
          LOG.debug("TFS options top-hit provider registered settings entries: count=" + options.size());
          return options;
        }
      }
      if (LOG.isDebugEnabled()) {
        LOG.debug("TFS options top-hit provider skipped: TFS VCS descriptor not present.");
      }
      return Collections.emptyList();
    } catch (LinkageError e) {
      LOG.warn("TFS options top-hit provider failed due to IntelliJ API linkage: cause=" + diagnostic(e));
      throw e;
    } catch (RuntimeException e) {
      LOG.warn("TFS options top-hit provider failed: cause=" + diagnostic(e));
      throw e;
    }
  }

  private static String diagnostic(Throwable error) {
    StringBuilder result = new StringBuilder(error.getClass().getName());
    String message = error.getMessage();
    if (message != null && !message.isEmpty()) {
      result.append(": ").append(message);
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
    return result.toString();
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

  private static final class Option extends PublicMethodBasedOptionDescription {
    private final String myField;

    private Option(String option, String field, String getterName, String setterName) {
      super(option, "vcs.TFS", getterName, setterName, TFSConfigurationManager::getInstance);
      myField = field;
    }

    public TFSConfigurationManager getInstance() {
      return TFSConfigurationManager.getInstance();
    }

    public boolean isOptionEnabled() {
      if (myField == null) {
        return super.isOptionEnabled();
      }
      try {
        Object instance = getInstance().getCheckinPoliciesCompatibility();
        Field field = instance.getClass().getField(myField);
        return field.getBoolean(instance);
      } catch (NoSuchFieldException ignored) {
      } catch (IllegalAccessException ignored) {
      }
      return false;
    }
  }
}
