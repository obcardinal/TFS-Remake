package org.jetbrains.tfsIntegration.tfvc;

import java.io.IOException;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Objects;

public interface TfvcAuthProvider {
  void apply(HttpRequest.Builder builder) throws IOException, InterruptedException, TfvcException;

  default AuthState applyWithState(HttpRequest.Builder builder) throws IOException, InterruptedException, TfvcException {
    apply(builder);
    return AuthState.none();
  }

  TfvcAuthMode mode();

  default boolean refreshAfterUnauthorized() throws IOException, InterruptedException, TfvcException {
    return false;
  }

  default boolean refreshAfterUnauthorized(AuthState failedState) throws IOException, InterruptedException, TfvcException {
    return refreshAfterUnauthorized();
  }

  default String describe() {
    return mode().name().toLowerCase();
  }

  static TfvcAuthProvider none() {
    return new TfvcAuthProvider() {
      @Override
      public void apply(HttpRequest.Builder builder) {
      }

      @Override
      public TfvcAuthMode mode() {
        return TfvcAuthMode.NONE;
      }
    };
  }

  static TfvcAuthProvider pat(String pat) {
    return new PatAuthProvider(pat);
  }

  static TfvcAuthProvider bearer(String token) {
    return new HeaderAuthProvider("Bearer", token, TfvcAuthMode.BEARER);
  }

  static TfvcAuthProvider entraOAuth(String token) {
    return new HeaderAuthProvider("Bearer", token, TfvcAuthMode.ENTRA_OAUTH);
  }

  static TfvcAuthProvider basic(String username, String password) {
    String credentials = Objects.requireNonNull(username, "username") + ":" + Objects.requireNonNull(password, "password");
    String encoded = Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
    return new StaticHeaderAuthProvider("Basic " + encoded, "basic");
  }

  final class PatAuthProvider implements TfvcAuthProvider {
    private final String headerValue;

    private PatAuthProvider(String pat) {
      String value = ":" + Objects.requireNonNull(pat, "pat");
      this.headerValue = "Basic " + Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public void apply(HttpRequest.Builder builder) {
      builder.header("Authorization", headerValue);
    }

    @Override
    public TfvcAuthMode mode() {
      return TfvcAuthMode.PAT;
    }
  }

  final class HeaderAuthProvider implements TfvcAuthProvider {
    private final String scheme;
    private final String token;
    private final TfvcAuthMode mode;

    private HeaderAuthProvider(String scheme, String token, TfvcAuthMode mode) {
      this.scheme = Objects.requireNonNull(scheme, "scheme");
      this.token = Objects.requireNonNull(token, "token");
      this.mode = Objects.requireNonNull(mode, "mode");
    }

    @Override
    public void apply(HttpRequest.Builder builder) {
      builder.header("Authorization", scheme + " " + token);
    }

    @Override
    public TfvcAuthMode mode() {
      return mode;
    }
  }

  final class StaticHeaderAuthProvider implements TfvcAuthProvider {
    private final String value;
    private final TfvcAuthMode mode;

    private StaticHeaderAuthProvider(String value, String description) {
      this.value = Objects.requireNonNull(value, "value");
      this.mode = "basic".equals(description) ? TfvcAuthMode.BASIC : TfvcAuthMode.NONE;
    }

    @Override
    public void apply(HttpRequest.Builder builder) {
      builder.header("Authorization", value);
    }

    @Override
    public TfvcAuthMode mode() {
      return mode;
    }
  }

  final class AuthState {
    private static final AuthState NONE = new AuthState("");
    private final String accessTokenFingerprint;

    private AuthState(String accessTokenFingerprint) {
      this.accessTokenFingerprint = accessTokenFingerprint == null ? "" : accessTokenFingerprint;
    }

    public static AuthState none() {
      return NONE;
    }

    public static AuthState accessTokenFingerprint(String accessTokenFingerprint) {
      return accessTokenFingerprint == null || accessTokenFingerprint.isEmpty()
          ? NONE
          : new AuthState(accessTokenFingerprint);
    }

    public boolean hasAccessTokenFingerprint() {
      return !accessTokenFingerprint.isEmpty();
    }

    public String getAccessTokenFingerprint() {
      return accessTokenFingerprint;
    }
  }
}
