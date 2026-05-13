package org.jetbrains.tfsIntegration.tfvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public final class Json {
  private Json() {
  }

  public static Object parse(String text) throws TfvcException {
    return new Parser(text).parse();
  }

  public static String stringify(Object value) {
    StringBuilder out = new StringBuilder();
    writeJson(out, value);
    return out.toString();
  }

  @SuppressWarnings("unchecked")
  public static Map<String, Object> asObject(Object value) {
    if (!(value instanceof Map)) {
      throw new IllegalArgumentException("Expected JSON object but got " + value);
    }
    return (Map<String, Object>) value;
  }

  @SuppressWarnings("unchecked")
  public static List<Object> asList(Object value) {
    if (value == null) {
      return new ArrayList<Object>();
    }
    if (!(value instanceof List)) {
      throw new IllegalArgumentException("Expected JSON array but got " + value);
    }
    return (List<Object>) value;
  }

  public static <T> List<T> mapList(Object value, Function<Object, T> mapper) {
    List<T> result = new ArrayList<T>();
    for (Object element : asList(value)) {
      result.add(mapper.apply(element));
    }
    return result;
  }

  public static String asString(Object value) {
    return value == null ? null : value.toString();
  }

  public static boolean asBoolean(Object value, boolean defaultValue) {
    return value instanceof Boolean ? ((Boolean) value).booleanValue() : defaultValue;
  }

  public static int asInteger(Object value, int defaultValue) {
    Integer number = asIntegerOrNull(value);
    return number == null ? defaultValue : number.intValue();
  }

  public static Integer asIntegerOrNull(Object value) {
    if (value == null) {
      return null;
    }
    if (value instanceof Number) {
      return Integer.valueOf(((Number) value).intValue());
    }
    return Integer.valueOf(value.toString());
  }

  public static Long asLongOrNull(Object value) {
    if (value == null) {
      return null;
    }
    if (value instanceof Number) {
      return Long.valueOf(((Number) value).longValue());
    }
    return Long.valueOf(value.toString());
  }

  public static Instant asInstant(Object value) {
    String text = asString(value);
    return text == null || text.isEmpty() ? null : Instant.parse(text);
  }

  private static void writeJson(StringBuilder out, Object value) {
    if (value == null) {
      out.append("null");
    } else if (value instanceof String) {
      writeString(out, (String) value);
    } else if (value instanceof Number || value instanceof Boolean) {
      out.append(value);
    } else if (value instanceof Map) {
      @SuppressWarnings("unchecked")
      Map<String, Object> object = (Map<String, Object>) value;
      out.append('{');
      boolean first = true;
      for (Map.Entry<String, Object> entry : object.entrySet()) {
        if (!first) {
          out.append(',');
        }
        writeString(out, entry.getKey());
        out.append(':');
        writeJson(out, entry.getValue());
        first = false;
      }
      out.append('}');
    } else if (value instanceof Iterable) {
      out.append('[');
      boolean first = true;
      for (Object element : (Iterable<?>) value) {
        if (!first) {
          out.append(',');
        }
        writeJson(out, element);
        first = false;
      }
      out.append(']');
    } else {
      writeString(out, value.toString());
    }
  }

  private static void writeString(StringBuilder out, String value) {
    out.append('"');
    for (int i = 0; i < value.length(); i++) {
      char ch = value.charAt(i);
      switch (ch) {
        case '"':
          out.append("\\\"");
          break;
        case '\\':
          out.append("\\\\");
          break;
        case '\b':
          out.append("\\b");
          break;
        case '\f':
          out.append("\\f");
          break;
        case '\n':
          out.append("\\n");
          break;
        case '\r':
          out.append("\\r");
          break;
        case '\t':
          out.append("\\t");
          break;
        default:
          if (ch < 0x20) {
            out.append(String.format("\\u%04x", Integer.valueOf(ch)));
          } else {
            out.append(ch);
          }
      }
    }
    out.append('"');
  }

  private static final class Parser {
    private final String text;
    private int index;

    private Parser(String text) {
      this.text = text == null ? "" : text;
    }

    private Object parse() throws TfvcException {
      skipWhitespace();
      Object value = readValue();
      skipWhitespace();
      if (index != text.length()) {
        throw error("Unexpected trailing JSON content");
      }
      return value;
    }

    private Object readValue() throws TfvcException {
      skipWhitespace();
      if (index >= text.length()) {
        throw error("Unexpected end of JSON");
      }
      char ch = text.charAt(index);
      if (ch == '"') {
        return readString();
      }
      if (ch == '{') {
        return readObject();
      }
      if (ch == '[') {
        return readArray();
      }
      if (ch == 't') {
        expect("true");
        return Boolean.TRUE;
      }
      if (ch == 'f') {
        expect("false");
        return Boolean.FALSE;
      }
      if (ch == 'n') {
        expect("null");
        return null;
      }
      if (ch == '-' || Character.isDigit(ch)) {
        return readNumber();
      }
      throw error("Unexpected JSON token");
    }

    private Map<String, Object> readObject() throws TfvcException {
      expect('{');
      Map<String, Object> object = new LinkedHashMap<String, Object>();
      skipWhitespace();
      if (peek('}')) {
        index++;
        return object;
      }
      while (true) {
        skipWhitespace();
        String key = readString();
        skipWhitespace();
        expect(':');
        Object value = readValue();
        object.put(key, value);
        skipWhitespace();
        if (peek('}')) {
          index++;
          return object;
        }
        expect(',');
      }
    }

    private List<Object> readArray() throws TfvcException {
      expect('[');
      List<Object> values = new ArrayList<Object>();
      skipWhitespace();
      if (peek(']')) {
        index++;
        return values;
      }
      while (true) {
        values.add(readValue());
        skipWhitespace();
        if (peek(']')) {
          index++;
          return values;
        }
        expect(',');
      }
    }

    private String readString() throws TfvcException {
      expect('"');
      StringBuilder out = new StringBuilder();
      while (index < text.length()) {
        char ch = text.charAt(index++);
        if (ch == '"') {
          return out.toString();
        }
        if (ch == '\\') {
          if (index >= text.length()) {
            throw error("Unexpected end of escape sequence");
          }
          char escaped = text.charAt(index++);
          switch (escaped) {
            case '"':
            case '\\':
            case '/':
              out.append(escaped);
              break;
            case 'b':
              out.append('\b');
              break;
            case 'f':
              out.append('\f');
              break;
            case 'n':
              out.append('\n');
              break;
            case 'r':
              out.append('\r');
              break;
            case 't':
              out.append('\t');
              break;
            case 'u':
              if (index + 4 > text.length()) {
                throw error("Invalid unicode escape");
              }
              out.append((char) Integer.parseInt(text.substring(index, index + 4), 16));
              index += 4;
              break;
            default:
              throw error("Invalid escape sequence");
          }
        } else {
          out.append(ch);
        }
      }
      throw error("Unterminated JSON string");
    }

    private Number readNumber() {
      int start = index;
      if (peek('-')) {
        index++;
      }
      while (index < text.length() && Character.isDigit(text.charAt(index))) {
        index++;
      }
      boolean decimal = false;
      if (peek('.')) {
        decimal = true;
        index++;
        while (index < text.length() && Character.isDigit(text.charAt(index))) {
          index++;
        }
      }
      if (index < text.length() && (text.charAt(index) == 'e' || text.charAt(index) == 'E')) {
        decimal = true;
        index++;
        if (index < text.length() && (text.charAt(index) == '+' || text.charAt(index) == '-')) {
          index++;
        }
        while (index < text.length() && Character.isDigit(text.charAt(index))) {
          index++;
        }
      }
      String number = text.substring(start, index);
      return decimal ? new BigDecimal(number) : Long.valueOf(number);
    }

    private void skipWhitespace() {
      while (index < text.length() && Character.isWhitespace(text.charAt(index))) {
        index++;
      }
    }

    private void expect(String expected) throws TfvcException {
      if (!text.startsWith(expected, index)) {
        throw error("Expected " + expected);
      }
      index += expected.length();
    }

    private void expect(char expected) throws TfvcException {
      if (!peek(expected)) {
        throw error("Expected '" + expected + "'");
      }
      index++;
    }

    private boolean peek(char expected) {
      return index < text.length() && text.charAt(index) == expected;
    }

    private TfvcException error(String message) {
      return new TfvcException(message + " at JSON offset " + index);
    }
  }
}
