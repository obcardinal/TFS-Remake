package org.jetbrains.tfsIntegration.core.configuration;

import com.intellij.openapi.util.PasswordUtil;
import com.intellij.util.xmlb.annotations.Attribute;
import com.intellij.util.xmlb.annotations.Tag;
import org.jetbrains.annotations.NonNls;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.TFSBundle;
import org.jetbrains.tfsIntegration.core.tfs.TfsUtil;

@Tag("credentials")
public class Credentials {
  @NotNull
  private String myUserName;
  @NotNull
  private String myDomain;
  @Nullable
  private String myPassword;
  private boolean myStorePassword;
  private Type myType;

  public static Credentials createNative() {
    return new Credentials("", "", "", true, Type.NtlmNative);
  }

  public Credentials() {
    this("", "", (String)null, false, Type.NtlmExplicit);
  }

  public Credentials(@NotNull String userName,
                     @NotNull String domain,
                     @Nullable String password,
                     boolean storePassword,
                     Type type) {
    if (userName == null) {
      throw new IllegalArgumentException("userName must not be null");
    }
    if (domain == null) {
      throw new IllegalArgumentException("domain must not be null");
    }
    myUserName = userName;
    myDomain = domain;
    myPassword = password;
    myStorePassword = storePassword;
    myType = type;
  }

  public Credentials(@NotNull String credentials,
                     @Nullable String password,
                     boolean storePassword,
                     Type type) {
    if (credentials == null) {
      throw new IllegalArgumentException("credentials must not be null");
    }
    int separator = credentials.indexOf('\\');
    myDomain = separator != -1 ? credentials.substring(0, separator) : "";
    myUserName = separator != -1 ? credentials.substring(separator + 1) : credentials;
    myPassword = password;
    myStorePassword = storePassword;
    myType = type;
  }

  @Nullable
  public String getPassword() {
    return myPassword;
  }

  public void resetPassword() {
    myPassword = null;
    myStorePassword = false;
  }

  @Tag("password")
  @Nullable
  public String getEncodedPassword() {
    return null;
  }

  public void setEncodedPassword(String encodedPassword) {
    myPassword = encodedPassword != null ? PasswordUtil.decodePassword(encodedPassword) : null;
    myStorePassword = true;
  }

  @Attribute("stored")
  public boolean isStorePasswordSerialized() {
    return myStorePassword;
  }

  public void setStorePasswordSerialized(boolean storePassword) {
    myStorePassword = storePassword;
  }

  public boolean isStorePassword() {
    return myStorePassword;
  }

  @Tag("domain")
  @NotNull
  public String getDomain() {
    return myDomain;
  }

  public void setDomain(@NotNull String domain) {
    if (domain == null) {
      throw new IllegalArgumentException("domain must not be null");
    }
    myDomain = domain;
  }

  @Tag("username")
  @NotNull
  public String getUserName() {
    return myUserName;
  }

  public void setUserName(@NotNull String userName) {
    if (userName == null) {
      throw new IllegalArgumentException("userName must not be null");
    }
    myUserName = userName;
  }

  public Type getType() {
    return myType;
  }

  @Attribute("nativeAuth")
  public String getUseNativeSerialized() {
    return null;
  }

  public void setUseNativeSerialized(String useNative) {
    if (UseNative.Yes.name().equals(useNative)) {
      myType = Type.NtlmNative;
      myPassword = "";
    } else if (UseNative.Reset.name().equals(useNative)) {
      myType = Type.NtlmNative;
      myPassword = null;
    } else {
      myType = Type.NtlmExplicit;
    }
  }

  @Attribute("type")
  public String getTypeSerialized() {
    return myType.name();
  }

  public void setTypeSerialized(String typeName) {
    try {
      myType = Type.valueOf(typeName);
    } catch (IllegalArgumentException e) {
      myType = Type.NtlmExplicit;
    }
  }

  @NotNull
  public String getQualifiedUsername() {
    return getDomain().length() > 0 ? TfsUtil.getQualifiedUsername(getDomain(), getUserName()) : getUserName();
  }

  @NonNls
  public String toString() {
    return myType.name() + ": " + getQualifiedUsername() + "," +
        (getPassword() != null ? getPassword().replaceAll(".", "x") : "(no password)");
  }

  public boolean shouldShowLoginDialog() {
    return myPassword == null;
  }

  public enum Type {
    NtlmExplicit,
    NtlmNative,
    Alternate,
    EntraOAuth;

    public String getPresentableText() {
      return TFSBundle.message("credentials.type." + name());
    }
  }

  private enum UseNative {
    Yes,
    No,
    Reset
  }
}
