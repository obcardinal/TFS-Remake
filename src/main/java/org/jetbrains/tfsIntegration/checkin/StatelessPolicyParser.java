package org.jetbrains.tfsIntegration.checkin;

import jcifs.util.Base64;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class StatelessPolicyParser {
  public StatelessPolicyParser() {
  }

  public static List<PolicyDescriptor> parseDescriptors(String data) throws PolicyParseException {
    byte[] bytes = Base64.decode(data);
    ByteArrayInputStream stream = new ByteArrayInputStream(bytes);
    List<PolicyDescriptor> result = new ArrayList<PolicyDescriptor>();
    try {
      while (stream.available() > 0) {
        String name = readString(stream);
        String id = readString(stream);
        readString(stream);
        String installationInstructions = readString(stream);
        boolean enabled = readBoolean(stream);
        int configurationLength = readInt32(stream);
        readBytes(stream, configurationLength);

        PolicyType type = new PolicyType(id, name, "", installationInstructions);
        result.add(new PolicyDescriptor(type, enabled));
      }
    }
    catch (IOException e) {
      throw new PolicyParseException("Unexpected end of data stream");
    }
    return result;
  }

  private static boolean readBoolean(InputStream stream) throws PolicyParseException, IOException {
    int value = stream.read();
    if (value == -1) {
      throw new PolicyParseException("Unexpected end of data stream");
    }
    return value != 0;
  }

  private static String readString(InputStream stream) throws PolicyParseException, IOException {
    int length = read7BitEncodedInt(stream);
    byte[] bytes = readBytes(stream, length);
    return new String(bytes, 0, length, StandardCharsets.UTF_8);
  }

  private static byte[] readBytes(InputStream stream, int length) throws PolicyParseException, IOException {
    byte[] bytes = new byte[length];
    int read = stream.read(bytes, 0, length);
    if (read != length) {
      throw new PolicyParseException("Unexpected end of data stream");
    }
    return bytes;
  }

  private static int read7BitEncodedInt(InputStream stream) throws PolicyParseException, IOException {
    int result = 0;
    int shift = 0;
    int current;
    do {
      if (shift == 35) {
        throw new PolicyParseException("Unexpected end of data stream");
      }
      current = stream.read();
      if (current == -1) {
        throw new PolicyParseException("Unexpected end of data stream");
      }
      result |= (current & 127) << shift;
      shift += 7;
    }
    while ((current & 128) != 0);
    return result;
  }

  private static int readInt32(InputStream stream) throws PolicyParseException, IOException {
    byte[] bytes = readBytes(stream, 4);
    return bytes[0] & 255
           | (bytes[1] & 255) << 8
           | (bytes[2] & 255) << 16
           | (bytes[3] & 255) << 24;
  }
}
