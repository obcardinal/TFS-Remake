package org.jetbrains.tfsIntegration.core.configuration;

import com.intellij.credentialStore.CredentialAttributes;
import com.intellij.credentialStore.CredentialAttributesKt;
import com.intellij.ide.passwordSafe.PasswordSafe;
import java.net.URI;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

final class TfsCredentialPasswordStore {
  private static final String SERVICE_PREFIX = "TFS Remake";

  private TfsCredentialPasswordStore() {
  }

  @Nullable
  static Credentials loadPassword(@Nullable URI serverUri, @Nullable Credentials credentials) {
    if (serverUri == null || credentials == null || credentials.getPassword() != null || !credentials.isStorePassword()) {
      return credentials;
    }
    String password = load(serverUri, credentials);
    return password == null ? credentials : copy(credentials, password, true);
  }

  @Nullable
  static Credentials persistAndStrip(@Nullable URI serverUri, @Nullable Credentials credentials) {
    if (credentials == null) {
      return null;
    }
    if (serverUri != null) {
      if (credentials.isStorePassword() && credentials.getPassword() != null) {
        boolean stored = store(serverUri, credentials);
        if (!stored) {
          String kind = credentials.getType() == Credentials.Type.EntraOAuth
              ? "Microsoft Entra tokens"
              : "TFS credentials";
          throw new IllegalStateException("Cannot store " + kind + " in IntelliJ PasswordSafe.");
        }
      } else if (!credentials.isStorePassword()) {
        clear(serverUri, credentials);
      }
    }
    return copy(credentials, null, credentials.isStorePassword());
  }

  static boolean clear(@Nullable URI serverUri, @Nullable Credentials credentials) {
    if (serverUri == null || credentials == null) {
      return true;
    }
    try {
      PasswordSafe.getInstance().set(attributes(serverUri, credentials), null);
      return true;
    } catch (RuntimeException ignored) {
      // PasswordSafe can be unavailable in stripped test runtimes; XML persistence must still stay secret-free.
      return false;
    }
  }

  static boolean sameEntry(@Nullable URI serverUri, @Nullable Credentials left, @Nullable Credentials right) {
    return serverUri != null &&
        left != null &&
        right != null &&
        left.getQualifiedUsername().equals(right.getQualifiedUsername());
  }

  @Nullable
  private static String load(@NotNull URI serverUri, @NotNull Credentials credentials) {
    try {
      com.intellij.credentialStore.Credentials stored =
          PasswordSafe.getInstance().get(attributes(serverUri, credentials));
      return stored == null ? null : stored.getPasswordAsString();
    } catch (RuntimeException ignored) {
      return null;
    }
  }

  private static boolean store(@NotNull URI serverUri, @NotNull Credentials credentials) {
    try {
      PasswordSafe.getInstance().set(
          attributes(serverUri, credentials),
          new com.intellij.credentialStore.Credentials(credentials.getQualifiedUsername(), credentials.getPassword()));
      return true;
    } catch (RuntimeException ignored) {
      // Keep the in-memory credential usable for the current session, but do not serialize the secret to XML.
      return false;
    }
  }

  @NotNull
  private static CredentialAttributes attributes(@NotNull URI serverUri, @NotNull Credentials credentials) {
    return new CredentialAttributes(
        CredentialAttributesKt.generateServiceName(SERVICE_PREFIX, normalize(serverUri)),
        credentials.getQualifiedUsername(),
        TFSConfigurationManager.class);
  }

  private static String normalize(URI serverUri) {
    String value = TFSConfigurationManager.storageSafeServerUri(serverUri).toString();
    return value.endsWith("/") ? value : value + "/";
  }

  @NotNull
  private static Credentials copy(@NotNull Credentials source, @Nullable String password, boolean storePassword) {
    return new Credentials(
        source.getUserName(),
        source.getDomain(),
        password,
        storePassword,
        source.getType());
  }
}
