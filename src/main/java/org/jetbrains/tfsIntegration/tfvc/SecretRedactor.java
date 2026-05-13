package org.jetbrains.tfsIntegration.tfvc;

import java.net.URI;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.regex.Pattern;

public final class SecretRedactor {
  private static final Pattern AUTHORIZATION_HEADER =
      Pattern.compile("(?i)(\"?authorization\"?\\s*[:=]\\s*\"?)(Bearer|Basic|NTLM|Negotiate)\\s+[^\\s,;\"}]+");
  private static final Pattern COOKIE_HEADER =
      Pattern.compile("(?im)(\\b(?:cookie|set-cookie)\\s*:\\s*)[^\\r\\n]+");
  private static final Pattern TOKEN_FIELD =
      Pattern.compile("(?i)(\"?(?:pat|token|access_token|accessToken|refresh_token|refreshToken|id_token|idToken|device_code|deviceCode|client_secret|clientSecret|password|cookie|set-cookie|FedAuth|FedAuth1|VssSessionToken|vssps\\.token)\"?\\s*[=:]\\s*\"?)[^\\s,;\"}]+");
  private static final Pattern TOKEN_WORD_VALUE =
      Pattern.compile("(?i)(\\b(?:access|refresh|id|device)?\\s*token\\s+)[A-Za-z0-9._~+/=-]{16,}");
  private static final Pattern JWT_LIKE_VALUE =
      Pattern.compile("\\b[A-Za-z0-9_-]{20,}\\.[A-Za-z0-9_-]{20,}\\.[A-Za-z0-9_-]{3,}\\b");
  private static final Pattern URI_USER_INFO =
      Pattern.compile("(?i)(https?://)[^\\s/@]+@");

  private SecretRedactor() {
  }

  public static String redact(String value) {
    if (value == null || value.isEmpty()) {
      return value;
    }
    String redacted = URI_USER_INFO.matcher(value).replaceAll("$1<redacted>@");
    redacted = AUTHORIZATION_HEADER.matcher(redacted).replaceAll("$1$2 <redacted>");
    redacted = COOKIE_HEADER.matcher(redacted).replaceAll("$1<redacted>");
    redacted = TOKEN_FIELD.matcher(redacted).replaceAll("$1<redacted>");
    redacted = TOKEN_WORD_VALUE.matcher(redacted).replaceAll("$1<redacted>");
    return JWT_LIKE_VALUE.matcher(redacted).replaceAll("<redacted>");
  }

  public static String redactUri(URI uri) {
    if (uri == null) {
      return "";
    }
    String value = uri.toString();
    String userInfo = uri.getRawUserInfo();
    if (userInfo != null && !userInfo.isEmpty()) {
      value = value.replace(userInfo + "@", "<redacted>@");
    }
    return redact(value);
  }

  public static Throwable redactThrowable(Throwable throwable) {
    return redactThrowable(throwable, new IdentityHashMap<Throwable, Throwable>());
  }

  private static Throwable redactThrowable(Throwable throwable, Map<Throwable, Throwable> seen) {
    if (throwable == null) {
      return null;
    }
    Throwable cached = seen.get(throwable);
    if (cached != null) {
      return cached;
    }
    RedactedThrowable redacted = new RedactedThrowable(redactThrowableMessage(throwable));
    seen.put(throwable, redacted);
    Throwable cause = throwable.getCause() == throwable ? null : redactThrowable(throwable.getCause(), seen);
    if (cause != null && cause != redacted) {
      redacted.initCause(cause);
    }
    redacted.setStackTrace(throwable.getStackTrace());
    Throwable[] suppressed = throwable.getSuppressed();
    for (int i = 0; i < suppressed.length; i++) {
      Throwable redactedSuppressed = redactThrowable(suppressed[i], seen);
      if (redactedSuppressed != null && redactedSuppressed != redacted) {
        redacted.addSuppressed(redactedSuppressed);
      }
    }
    return redacted;
  }

  private static String redactThrowableMessage(Throwable throwable) {
    String message = throwable.getMessage();
    if (message == null || message.isEmpty()) {
      return throwable.getClass().getName();
    }
    return throwable.getClass().getName() + ": " + redact(message);
  }

  private static final class RedactedThrowable extends Exception {
    private static final long serialVersionUID = 1L;

    private RedactedThrowable(String message) {
      super(message);
    }
  }
}
