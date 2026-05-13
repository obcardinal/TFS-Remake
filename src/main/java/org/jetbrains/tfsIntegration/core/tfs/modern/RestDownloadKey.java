package org.jetbrains.tfsIntegration.core.tfs.modern;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public final class RestDownloadKey {
  private static final String PREFIX = "tfvc-rest-download:";

  private final String path;
  private final int changeset;

  private RestDownloadKey(String path, int changeset) {
    this.path = path;
    this.changeset = changeset;
  }

  public static String create(String path, int changeset) {
    return PREFIX + "path=" + encode(path) + "&changeset=" + changeset;
  }

  public static boolean isRestDownloadKey(String value) {
    return value != null && value.startsWith(PREFIX);
  }

  public static RestDownloadKey parse(String value) {
    if (!isRestDownloadKey(value)) {
      throw new IllegalArgumentException("Not a modern TFVC REST download key.");
    }
    String body = value.substring(PREFIX.length());
    String path = null;
    int changeset = Integer.MIN_VALUE;
    String[] pairs = body.split("&");
    for (String pair : pairs) {
      int separator = pair.indexOf('=');
      if (separator < 0) {
        continue;
      }
      String name = pair.substring(0, separator);
      String rawValue = pair.substring(separator + 1);
      if ("path".equals(name)) {
        path = decode(rawValue);
      } else if ("changeset".equals(name)) {
        changeset = Integer.parseInt(rawValue);
      }
    }
    if (path == null || path.trim().isEmpty() || changeset == Integer.MIN_VALUE) {
      throw new IllegalArgumentException("Incomplete modern TFVC REST download key.");
    }
    return new RestDownloadKey(path, changeset);
  }

  public String getPath() {
    return path;
  }

  public int getChangeset() {
    return changeset;
  }

  private static String encode(String value) {
    try {
      return URLEncoder.encode(value, StandardCharsets.UTF_8.name());
    } catch (UnsupportedEncodingException e) {
      throw new IllegalStateException(e);
    }
  }

  private static String decode(String value) {
    try {
      return URLDecoder.decode(value, StandardCharsets.UTF_8.name());
    } catch (UnsupportedEncodingException e) {
      throw new IllegalStateException(e);
    }
  }
}
