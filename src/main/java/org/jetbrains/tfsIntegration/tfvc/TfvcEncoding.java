package org.jetbrains.tfsIntegration.tfvc;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

public final class TfvcEncoding {
  public static final int UNKNOWN_ENCODING = Integer.MIN_VALUE;
  public static final int UTF8_CODE_PAGE = 65001;
  public static final int UTF16_LE_CODE_PAGE = 1200;
  public static final int UTF16_BE_CODE_PAGE = 1201;

  private TfvcEncoding() {
  }

  public static int positiveOrUnknown(@Nullable Integer encoding) {
    return encoding == null || encoding.intValue() <= 0 ? UNKNOWN_ENCODING : encoding.intValue();
  }

  public static boolean isKnown(int encoding) {
    return encoding > 0 && charsetForCodePage(encoding) != null;
  }

  public static int codePageForCharset(@Nullable Charset charset) {
    if (charset == null) {
      return UNKNOWN_ENCODING;
    }
    if (StandardCharsets.UTF_8.equals(charset)) {
      return UTF8_CODE_PAGE;
    }
    if (StandardCharsets.UTF_16LE.equals(charset)) {
      return UTF16_LE_CODE_PAGE;
    }
    if (StandardCharsets.UTF_16BE.equals(charset)) {
      return UTF16_BE_CODE_PAGE;
    }
    int codePage = parseCodePage(charset.name());
    if (codePage > 0) {
      return codePage;
    }
    Set<String> aliases = charset.aliases();
    for (String alias : aliases) {
      codePage = parseCodePage(alias);
      if (codePage > 0) {
        return codePage;
      }
    }
    return UNKNOWN_ENCODING;
  }

  @Nullable
  public static Charset charsetForCodePage(int encoding) {
    if (encoding <= 0 || encoding == UNKNOWN_ENCODING) {
      return null;
    }
    if (encoding == UTF8_CODE_PAGE) {
      return StandardCharsets.UTF_8;
    }
    if (encoding == UTF16_LE_CODE_PAGE) {
      return StandardCharsets.UTF_16LE;
    }
    if (encoding == UTF16_BE_CODE_PAGE) {
      return StandardCharsets.UTF_16BE;
    }
    Charset charset = charsetForName("windows-" + encoding);
    if (charset != null) {
      return charset;
    }
    charset = charsetForName("cp" + encoding);
    if (charset != null) {
      return charset;
    }
    return charsetForName("IBM" + encoding);
  }

  public static boolean canDecode(byte[] content, int encoding) {
    return decode(content, encoding) != null;
  }

  @Nullable
  public static String decode(byte[] content, int encoding) {
    Charset charset = charsetForCodePage(encoding);
    if (charset == null) {
      return null;
    }
    try {
      return charset.newDecoder()
          .onMalformedInput(CodingErrorAction.REPORT)
          .onUnmappableCharacter(CodingErrorAction.REPORT)
          .decode(ByteBuffer.wrap(content))
          .toString();
    } catch (CharacterCodingException e) {
      return null;
    } catch (RuntimeException e) {
      return null;
    }
  }

  private static int parseCodePage(String name) {
    if (name == null) {
      return UNKNOWN_ENCODING;
    }
    String normalized = name.trim().toLowerCase();
    if (normalized.startsWith("windows-")) {
      return parsePositiveInt(normalized.substring("windows-".length()));
    }
    if (normalized.startsWith("x-windows-")) {
      return parsePositiveInt(normalized.substring("x-windows-".length()));
    }
    if (normalized.startsWith("cp")) {
      return parsePositiveInt(normalized.substring("cp".length()));
    }
    if (normalized.startsWith("ibm-")) {
      return parsePositiveInt(normalized.substring("ibm-".length()));
    }
    if (normalized.startsWith("ibm")) {
      return parsePositiveInt(normalized.substring("ibm".length()));
    }
    return UNKNOWN_ENCODING;
  }

  @Nullable
  private static Charset charsetForName(String name) {
    try {
      return Charset.forName(name);
    } catch (RuntimeException ignored) {
      return null;
    }
  }

  private static int parsePositiveInt(String value) {
    try {
      int parsed = Integer.parseInt(value);
      return parsed > 0 ? parsed : UNKNOWN_ENCODING;
    } catch (NumberFormatException e) {
      return UNKNOWN_ENCODING;
    }
  }
}
