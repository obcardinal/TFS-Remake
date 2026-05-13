package org.jetbrains.tfsIntegration.core.revision;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.jetbrains.tfsIntegration.tfvc.TfvcEncoding;

public final class TFSContentRevisionEncodingTestRunner {
  private TFSContentRevisionEncodingTestRunner() {
  }

  public static void main(String[] args) {
    assertSame(StandardCharsets.UTF_8, TFSContentRevision.charsetForTfvcEncoding(65001), "UTF-8 code page");
    assertSame(StandardCharsets.UTF_16LE, TFSContentRevision.charsetForTfvcEncoding(1200), "UTF-16LE code page");
    assertSame(StandardCharsets.UTF_16BE, TFSContentRevision.charsetForTfvcEncoding(1201), "UTF-16BE code page");
    assertEquals(Charset.forName("windows-1252"), TFSContentRevision.charsetForTfvcEncoding(1252), "Windows 1252 code page");
    assertEquals(Charset.forName("cp850"), TFSContentRevision.charsetForTfvcEncoding(850), "DOS/OEM 850 code page");
    assertNull(TFSContentRevision.charsetForTfvcEncoding(-1), "unknown negative encoding");
    assertNull(TFSContentRevision.charsetForTfvcEncoding(999999), "unsupported encoding");
    assertEquals(Integer.valueOf(65001), Integer.valueOf(TfvcEncoding.codePageForCharset(StandardCharsets.UTF_8)), "UTF-8 TFVC encoding");
    assertEquals(Integer.valueOf(1252), Integer.valueOf(TfvcEncoding.codePageForCharset(Charset.forName("windows-1252"))), "Windows 1252 TFVC encoding");
    assertEquals(Integer.valueOf(850), Integer.valueOf(TfvcEncoding.codePageForCharset(Charset.forName("cp850"))), "DOS/OEM 850 TFVC encoding");
    assertTrue(TfvcEncoding.isKnown(850), "DOS/OEM 850 is a known TFVC encoding");
    assertTrue(TfvcEncoding.canDecode("caf\u00e9".getBytes(Charset.forName("windows-1252")), 1252), "Windows 1252 bytes decode with 1252");
    assertFalse(TfvcEncoding.canDecode("caf\u00e9".getBytes(Charset.forName("windows-1252")), 65001), "Windows 1252 bytes do not decode as UTF-8");
    System.out.println("All TFS content revision encoding tests passed");
  }

  private static void assertSame(Object expected, Object actual, String label) {
    if (expected != actual) {
      throw new AssertionError(label + ": expected same instance");
    }
  }

  private static void assertEquals(Object expected, Object actual, String label) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      throw new AssertionError(label + ": expected=" + expected + " actual=" + actual);
    }
  }

  private static void assertNull(Object actual, String label) {
    if (actual != null) {
      throw new AssertionError(label + ": expected null but got " + actual);
    }
  }

  private static void assertTrue(boolean actual, String label) {
    if (!actual) {
      throw new AssertionError(label + ": expected true");
    }
  }

  private static void assertFalse(boolean actual, String label) {
    if (actual) {
      throw new AssertionError(label + ": expected false");
    }
  }
}
