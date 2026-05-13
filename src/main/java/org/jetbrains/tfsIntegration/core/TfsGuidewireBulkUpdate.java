package org.jetbrains.tfsIntegration.core;

import com.intellij.ide.plugins.IdeaPluginDescriptor;
import com.intellij.ide.plugins.PluginManagerCore;
import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.extensions.PluginId;
import com.intellij.openapi.project.Project;
import java.lang.reflect.Method;
import org.jetbrains.annotations.NotNull;

public final class TfsGuidewireBulkUpdate {
  private static final Logger LOG = Logger.getInstance(TfsGuidewireBulkUpdate.class);
  private static final String GUIDE_WIRE_STUDIO_PLUGIN_ID = "com.guidewire.studio";
  private static final String STUDIO_PROJECT_MESSAGE_BUS_CLASS =
      "com.guidewire.studio.util.bus.StudioProjectMessageBus";
  private static final String BULK_UPDATE_BEGIN = "BulkUpdateBegin";
  private static final String BULK_UPDATE_END = "BulkUpdateEnd";
  private static final boolean DISABLED =
      Boolean.getBoolean("org.jetbrains.tfsIntegration.disableGuidewireBulkUpdateBridge");
  private static volatile Method publishMethod;
  private static volatile boolean unavailable;

  private TfsGuidewireBulkUpdate() {
  }

  public static boolean begin(@NotNull Project project) {
    return publish(project, BULK_UPDATE_BEGIN);
  }

  public static void end(@NotNull Project project, boolean started) {
    if (started) {
      publish(project, BULK_UPDATE_END);
    }
  }

  private static boolean publish(@NotNull Project project, @NotNull String topic) {
    if (DISABLED || project.isDisposed()) {
      return false;
    }
    try {
      Method method = resolvePublishMethod();
      if (method == null) {
        return false;
      }
      method.invoke(null, project, topic, Boolean.TRUE);
      return true;
    } catch (ClassNotFoundException | NoSuchMethodException | LinkageError e) {
      unavailable = true;
      if (LOG.isDebugEnabled()) {
        LOG.debug("Guidewire Studio bulk-update bridge is unavailable", e);
      }
      return false;
    } catch (ReflectiveOperationException | RuntimeException e) {
      if (LOG.isDebugEnabled()) {
        LOG.debug("Guidewire Studio bulk-update message was not delivered", e);
      }
      return false;
    } catch (Throwable e) {
      if (LOG.isDebugEnabled()) {
        LOG.debug("Guidewire Studio bulk-update bridge failed", e);
      }
      return false;
    }
  }

  private static Method resolvePublishMethod() throws ClassNotFoundException, NoSuchMethodException {
    Method cached = publishMethod;
    if (cached != null) {
      return cached;
    }
    if (unavailable) {
      return null;
    }
    synchronized (TfsGuidewireBulkUpdate.class) {
      if (publishMethod != null) {
        return publishMethod;
      }
      IdeaPluginDescriptor descriptor = PluginManagerCore.getPlugin(PluginId.getId(GUIDE_WIRE_STUDIO_PLUGIN_ID));
      if (descriptor == null || !descriptor.isEnabled()) {
        unavailable = true;
        return null;
      }
      ClassLoader classLoader = descriptor.getPluginClassLoader();
      if (classLoader == null) {
        unavailable = true;
        return null;
      }
      Class<?> messageBusClass = Class.forName(STUDIO_PROJECT_MESSAGE_BUS_CLASS, false, classLoader);
      Method method = messageBusClass.getMethod("publish", Project.class, String.class, Object.class);
      publishMethod = method;
      return method;
    }
  }
}
