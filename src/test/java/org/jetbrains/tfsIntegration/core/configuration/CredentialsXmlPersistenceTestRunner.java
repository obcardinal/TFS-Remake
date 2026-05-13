package org.jetbrains.tfsIntegration.core.configuration;

import com.intellij.openapi.util.JDOMUtil;
import com.intellij.util.xmlb.XmlSerializer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class CredentialsXmlPersistenceTestRunner {
  private CredentialsXmlPersistenceTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    assertStoredPasswordIsNotSerializedToXml();
    assertStoredEntraTokensAreNotSerializedToXml();
    assertCredentialSnapshotsCompareFullEntraTokenPayload();
    assertUnusableEntraRefreshIsRejectedBeforePersistence();
    System.out.println("All TFS credentials XML persistence tests passed");
  }

  private static void assertStoredPasswordIsNotSerializedToXml() throws Exception {
    String valueThatMustStayOutOfXml = "DO_NOT_PERSIST_THIS_TEST_VALUE";
    TFSConfigurationManager.State state = new TFSConfigurationManager.State();
    ServerConfiguration configuration = new ServerConfiguration();
    configuration.setCredentials(new Credentials(
        "test-user",
        "",
        valueThatMustStayOutOfXml,
        true,
        Credentials.Type.Alternate));
    state.config.put("https://example.invalid/tfs/", configuration);

    String xml = JDOMUtil.writeElement(XmlSerializer.serialize(state));
    assertNotContains(xml, valueThatMustStayOutOfXml, "serialized TFS configuration XML");
    assertNotContains(xml, "<password", "serialized TFS configuration XML");
    assertNotContains(xml, "</password>", "serialized TFS configuration XML");
  }

  private static void assertStoredEntraTokensAreNotSerializedToXml() throws Exception {
    String secretJson = "{\"accessToken\":\"ACCESS_TOKEN_TEST_VALUE\",\"refreshToken\":\"REFRESH_TOKEN_TEST_VALUE\"," +
        "\"id_token\":\"ID_TOKEN_TEST_VALUE\",\"client_secret\":\"CLIENT_SECRET_TEST_VALUE\"," +
        "\"device_code\":\"DEVICE_CODE_TEST_VALUE\"}";
    TFSConfigurationManager.State state = new TFSConfigurationManager.State();
    ServerConfiguration configuration = new ServerConfiguration();
    configuration.setCredentials(new Credentials(
        "user@example.invalid",
        "",
        secretJson,
        true,
        Credentials.Type.EntraOAuth));
    state.config.put("https://example.invalid/tfs/", configuration);

    String xml = JDOMUtil.writeElement(XmlSerializer.serialize(state));
    assertNotContains(xml, "ACCESS_TOKEN_TEST_VALUE", "serialized TFS configuration XML");
    assertNotContains(xml, "REFRESH_TOKEN_TEST_VALUE", "serialized TFS configuration XML");
    assertNotContains(xml, "ID_TOKEN_TEST_VALUE", "serialized TFS configuration XML");
    assertNotContains(xml, "CLIENT_SECRET_TEST_VALUE", "serialized TFS configuration XML");
    assertNotContains(xml, "DEVICE_CODE_TEST_VALUE", "serialized TFS configuration XML");
    assertNotContains(xml, "<password", "serialized TFS configuration XML");
    assertNotContains(xml, "</password>", "serialized TFS configuration XML");
  }

  private static void assertCredentialSnapshotsCompareFullEntraTokenPayload() {
    Credentials first = new Credentials(
        "user@example.invalid",
        "",
        "{\"accessToken\":\"ACCESS_A\",\"refreshToken\":\"REFRESH_A\"}",
        true,
        Credentials.Type.EntraOAuth);
    Credentials same = new Credentials(
        "user@example.invalid",
        "",
        "{\"accessToken\":\"ACCESS_A\",\"refreshToken\":\"REFRESH_A\"}",
        true,
        Credentials.Type.EntraOAuth);
    Credentials refreshed = new Credentials(
        "user@example.invalid",
        "",
        "{\"accessToken\":\"ACCESS_B\",\"refreshToken\":\"REFRESH_A\"}",
        true,
        Credentials.Type.EntraOAuth);
    Credentials switched = new Credentials(
        "user@example.invalid",
        "",
        "{\"accessToken\":\"ACCESS_A\",\"refreshToken\":\"REFRESH_B\"}",
        true,
        Credentials.Type.EntraOAuth);

    assertTrue(TFSConfigurationManager.sameCredentials(first, same), "identical Entra credentials should match");
    assertTrue(!TFSConfigurationManager.sameCredentials(first, refreshed), "refreshed Entra token JSON should not match stale snapshot");
    assertTrue(!TFSConfigurationManager.sameCredentials(first, switched), "switched Entra token JSON should not match stale snapshot");
  }

  private static void assertUnusableEntraRefreshIsRejectedBeforePersistence() throws Exception {
    String source = source("src/main/java/org/jetbrains/tfsIntegration/core/tfs/modern/EntraOAuthCredentials.java");
    int refreshMethod = source.indexOf("private static EntraOAuthTokenSet refreshTokenSetOrThrow");
    assertTrue(refreshMethod >= 0, "Entra refresh helper should remain source-visible to persistence guard test");

    int persist = source.indexOf("persistRefreshed(serverUri, tokenSet, refreshed)", refreshMethod);
    int usableCheck = source.indexOf("refreshed.hasUsableAccessToken", refreshMethod);
    assertTrue(persist >= 0, "Entra refresh helper should persist refreshed usable tokens");
    assertTrue(usableCheck >= 0, "Entra refresh helper should validate refreshed access-token usability");
    assertTrue(usableCheck < persist, "unusable refreshed Entra token sets must be rejected before persistence");
  }

  private static String source(String path) throws Exception {
    return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
  }

  private static void assertNotContains(String value, String forbidden, String label) {
    if (value.contains(forbidden)) {
      throw new AssertionError(label + " contains forbidden token: " + forbidden + "\n" + value);
    }
  }

  private static void assertTrue(boolean condition, String label) {
    if (!condition) {
      throw new AssertionError(label);
    }
  }
}
