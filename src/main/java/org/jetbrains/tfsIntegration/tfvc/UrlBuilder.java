package org.jetbrains.tfsIntegration.tfvc;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

final class UrlBuilder {
  private final TfvcClientConfig config;

  UrlBuilder(TfvcClientConfig config) {
    this.config = config;
  }

  URI tfvc(String resource, Map<String, String> query) {
    StringBuilder uri = new StringBuilder(config.getServerUri().toString());
    if (!config.getProject().isEmpty()) {
      uri.append('/').append(encodePathSegment(config.getProject()));
    }
    uri.append("/_apis/tfvc/");
    uri.append(resource);

    Map<String, String> merged = new LinkedHashMap<String, String>();
    if (query != null) {
      merged.putAll(query);
    }
    merged.put("api-version", config.getApiVersion());
    appendQuery(uri, merged);
    return URI.create(uri.toString());
  }

  static void appendQuery(StringBuilder uri, Map<String, String> query) {
    if (query.isEmpty()) {
      return;
    }
    boolean first = true;
    for (Map.Entry<String, String> entry : query.entrySet()) {
      if (entry.getValue() == null) {
        continue;
      }
      uri.append(first ? '?' : '&');
      uri.append(encodeQueryComponent(entry.getKey()));
      uri.append('=');
      uri.append(encodeQueryComponent(entry.getValue()));
      first = false;
    }
  }

  static String encodePathSegment(String value) {
    return encode(value, false).replace("%2F", "/");
  }

  static String encodeQueryComponent(String value) {
    return encode(value, true);
  }

  private static String encode(String value, boolean query) {
    StringBuilder out = new StringBuilder();
    byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
    for (byte raw : bytes) {
      int ch = raw & 0xff;
      if (isUnreserved(ch) || (query && ch == '$')) {
        out.append((char) ch);
      } else {
        out.append('%');
        String hex = Integer.toHexString(ch).toUpperCase();
        if (hex.length() == 1) {
          out.append('0');
        }
        out.append(hex);
      }
    }
    return out.toString();
  }

  private static boolean isUnreserved(int ch) {
    return (ch >= 'A' && ch <= 'Z') ||
        (ch >= 'a' && ch <= 'z') ||
        (ch >= '0' && ch <= '9') ||
        ch == '-' || ch == '.' || ch == '_' || ch == '~';
  }
}
