package org.jetbrains.tfsIntegration.core.configuration;

import com.intellij.notification.Notification;
import com.intellij.openapi.util.Comparing;
import com.intellij.util.xmlb.annotations.Tag;
import com.intellij.util.xmlb.annotations.Transient;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

@Tag("configuration")
public class ServerConfiguration {
  @Nullable
  private Credentials myCredentials;
  @Nullable
  private String myProxyUri;
  private boolean myProxyInaccessible;
  private Notification myAuthCanceledNotification;

  public ServerConfiguration() {
  }

  public ServerConfiguration(Credentials credentials) {
    myCredentials = credentials;
  }

  public ServerConfiguration copy() {
    ServerConfiguration copy = new ServerConfiguration();
    copy.myCredentials = myCredentials;
    copy.myProxyUri = myProxyUri;
    copy.myProxyInaccessible = myProxyInaccessible;
    copy.myAuthCanceledNotification = myAuthCanceledNotification;
    return copy;
  }

  @Tag("credentials")
  @Nullable
  public Credentials getCredentials() {
    return myCredentials;
  }

  public void setCredentials(@NotNull Credentials credentials) {
    if (credentials == null) {
      throw new IllegalArgumentException("credentials must not be null");
    }
    myCredentials = credentials;
  }

  @Tag("proxy")
  @Nullable
  public String getProxyUri() {
    return myProxyUri;
  }

  public void setProxyUri(@Nullable String proxyUri) {
    if (!Comparing.equal(myProxyUri, proxyUri)) {
      myProxyInaccessible = false;
    }
    myProxyUri = proxyUri;
  }

  @Transient
  public boolean isProxyInaccessible() {
    return myProxyInaccessible;
  }

  public void setProxyInaccessible() {
    myProxyInaccessible = true;
  }

  @Transient
  public Notification getAuthCanceledNotification() {
    return myAuthCanceledNotification;
  }

  public void setAuthCanceledNotification(Notification authCanceledNotification) {
    myAuthCanceledNotification = authCanceledNotification;
  }
}
