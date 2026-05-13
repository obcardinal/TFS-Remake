package org.jetbrains.tfsIntegration.core.tfs.modern;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.Objects;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.configuration.Credentials;
import org.jetbrains.tfsIntegration.core.configuration.TFSConfigurationManager;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcException;

public final class EntraOAuthCredentials {
  private static final long ACCESS_TOKEN_SKEW_SECONDS = 120L;

  private EntraOAuthCredentials() {
  }

  public static boolean isEntraOAuth(@Nullable Credentials credentials) {
    return credentials != null && credentials.getType() == Credentials.Type.EntraOAuth;
  }

  public static Credentials create(EntraOAuthTokenSet tokenSet) {
    return new Credentials(tokenSet.getAccountName(), "", tokenSet.serialize(), true, Credentials.Type.EntraOAuth);
  }

  @Nullable
  public static EntraOAuthTokenSet parse(@Nullable Credentials credentials) {
    if (!isEntraOAuth(credentials) || credentials.getPassword() == null) {
      return null;
    }
    try {
      return EntraOAuthTokenSet.parse(credentials.getPassword());
    } catch (TfvcException ignored) {
      return null;
    } catch (RuntimeException ignored) {
      return null;
    }
  }

  @Nullable
  static EntraOAuthTokenSet freshTokenSet(@Nullable URI serverUri, @Nullable Credentials credentials) {
    try {
      return freshTokenSetOrThrow(serverUri, credentials);
    } catch (IOException ignored) {
      return null;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return null;
    } catch (TfvcException ignored) {
      return null;
    } catch (RuntimeException ignored) {
      return null;
    }
  }

  @Nullable
  static EntraOAuthTokenSet freshTokenSetOrThrow(@Nullable URI serverUri, @Nullable Credentials credentials)
      throws IOException, InterruptedException, TfvcException {
    EntraOAuthTokenSet tokenSet = parse(credentials);
    if (tokenSet == null) {
      return null;
    }
    if (tokenSet.hasUsableAccessToken(Instant.now(), ACCESS_TOKEN_SKEW_SECONDS)) {
      return tokenSet;
    }
    if (!tokenSet.canRefresh()) {
      throw new TfvcException("Microsoft Entra access token expired and no refresh token is available. Sign in again.");
    }
    return refreshTokenSetOrThrow(serverUri, tokenSet);
  }

  static EntraOAuthTokenSet refreshTokenSetOrThrow(@Nullable URI serverUri, @Nullable Credentials credentials)
      throws IOException, InterruptedException, TfvcException {
    return refreshTokenSetOrThrow(serverUri, credentials, new TokenRefresher() {
      @Override
      public EntraOAuthTokenSet refresh(EntraOAuthTokenSet tokens)
          throws IOException, InterruptedException, TfvcException {
        return refreshWithDefaultClient(tokens);
      }
    });
  }

  static EntraOAuthTokenSet refreshTokenSetOrThrow(@Nullable URI serverUri,
                                                   @Nullable Credentials credentials,
                                                   TokenRefresher refresher)
      throws IOException, InterruptedException, TfvcException {
    EntraOAuthTokenSet tokenSet = parse(credentials);
    if (tokenSet == null) {
      return null;
    }
    if (!tokenSet.canRefresh()) {
      throw new TfvcException("Microsoft Entra refresh token is unavailable. Sign in again.");
    }
    return refreshTokenSetOrThrow(serverUri, tokenSet, refresher);
  }

  private static EntraOAuthTokenSet refreshTokenSetOrThrow(@Nullable URI serverUri, EntraOAuthTokenSet tokenSet)
      throws IOException, InterruptedException, TfvcException {
    return refreshTokenSetOrThrow(serverUri, tokenSet, new TokenRefresher() {
      @Override
      public EntraOAuthTokenSet refresh(EntraOAuthTokenSet tokens)
          throws IOException, InterruptedException, TfvcException {
        return refreshWithDefaultClient(tokens);
      }
    });
  }

  private static EntraOAuthTokenSet refreshWithDefaultClient(EntraOAuthTokenSet tokenSet)
      throws IOException, InterruptedException, TfvcException {
    return new EntraOAuthTokenClient().refresh(tokenSet);
  }

  static EntraOAuthTokenSet refreshTokenSetOrThrow(@Nullable URI serverUri,
                                                   EntraOAuthTokenSet tokenSet,
                                                   TokenRefresher refresher)
      throws IOException, InterruptedException, TfvcException {
    EntraOAuthTokenSet refreshed = refresher
        .refresh(tokenSet)
        .withAccountCacheKeyFrom(tokenSet);
    if (!refreshed.hasUsableAccessToken(Instant.now(), ACCESS_TOKEN_SKEW_SECONDS)) {
      throw new TfvcException("Microsoft Entra token refresh did not return a usable access token.");
    }
    if (!sameIdentity(tokenSet, refreshed)) {
      throw new TfvcException("Microsoft Entra token refresh returned credentials for a different account. Sign in again.");
    }
    persistRefreshed(serverUri, tokenSet, refreshed);
    return refreshed;
  }

  private static void persistRefreshed(@Nullable URI serverUri,
                                       EntraOAuthTokenSet expected,
                                       EntraOAuthTokenSet refreshed) {
    if (serverUri == null) {
      return;
    }
    TFSConfigurationManager manager = TFSConfigurationManager.getInstance();
    synchronized (manager) {
      EntraOAuthTokenSet current = parse(manager.getCredentials(serverUri));
      if (!sameRefreshTarget(expected, current)) {
        return;
      }
      manager.storeCredentials(serverUri, create(refreshed));
    }
  }

  static boolean sameRefreshTarget(@Nullable EntraOAuthTokenSet expected, @Nullable EntraOAuthTokenSet current) {
    return sameIdentity(expected, current) &&
        safe(expected.getRefreshToken()).equals(safe(current.getRefreshToken()));
  }

  static boolean sameIdentity(@Nullable EntraOAuthTokenSet expected, @Nullable EntraOAuthTokenSet current) {
    return expected != null && current != null &&
        Objects.equals(expected.getTenantId(), current.getTenantId()) &&
        Objects.equals(expected.getClientId(), current.getClientId()) &&
        Objects.equals(expected.getScope(), current.getScope()) &&
        Objects.equals(expected.getAccountCacheKey(), current.getAccountCacheKey());
  }

  public static String safeFailureMessage(Throwable e) {
    String message = e == null ? "Microsoft Entra authentication failed." : e.getMessage();
    return SecretRedactor.redact(message == null ? "Microsoft Entra authentication failed." : message);
  }

  private static String safe(String value) {
    return value == null ? "" : value;
  }

  interface TokenRefresher {
    EntraOAuthTokenSet refresh(EntraOAuthTokenSet tokens) throws IOException, InterruptedException, TfvcException;
  }
}
