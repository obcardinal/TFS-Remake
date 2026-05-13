package org.jetbrains.tfsIntegration.webservice;

import com.intellij.util.net.HttpConfigurable;
import com.intellij.util.proxy.CommonProxy;
import org.jetbrains.tfsIntegration.core.configuration.TFSConfigurationManager;

public class HTTPProxyInfo {
  public final String host;
  public final int port;
  public final String user;
  public final String password;

  private HTTPProxyInfo(String host, int port, String user, String password) {
    this.host = host;
    this.port = port;
    this.user = user;
    this.password = password;
  }

  public static boolean shouldPromptForPassword() {
    if (TFSConfigurationManager.getInstance().useIdeaHttpProxy()) {
      HttpConfigurable configurable = HttpConfigurable.getInstance();
      return configurable.USE_HTTP_PROXY &&
          configurable.PROXY_AUTHENTICATION &&
          !configurable.KEEP_PROXY_PASSWORD;
    }
    return false;
  }

  public static void promptForPassword() {
    HttpConfigurable configurable = HttpConfigurable.getInstance();
    configurable.getPromptedAuthentication(configurable.PROXY_HOST, "Proxy authentication");
  }

  public static HTTPProxyInfo getCurrent() {
    CommonProxy.isInstalledAssertion();
    if (TFSConfigurationManager.getInstance().useIdeaHttpProxy()) {
      HttpConfigurable configurable = HttpConfigurable.getInstance();
      if (configurable.USE_HTTP_PROXY) {
        if (configurable.PROXY_AUTHENTICATION) {
          return new HTTPProxyInfo(
              configurable.PROXY_HOST,
              configurable.PROXY_PORT,
              configurable.getProxyLogin(),
              configurable.getPlainProxyPassword());
        }
        return new HTTPProxyInfo(configurable.PROXY_HOST, configurable.PROXY_PORT, null, null);
      }
    }
    return new HTTPProxyInfo(null, -1, null, null);
  }
}
