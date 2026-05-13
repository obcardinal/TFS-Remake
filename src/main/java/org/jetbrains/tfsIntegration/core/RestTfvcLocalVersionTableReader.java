package org.jetbrains.tfsIntegration.core;

import java.io.BufferedInputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

final class RestTfvcLocalVersionTableReader {
  static final int DIRECTORY_ENCODING = -3;
  private static final int MAGIC = -22580;
  private static final int SUPPORTED_SCHEMA = 2;
  private static final int MAX_STRING_BYTES = 16 * 1024 * 1024;

  private RestTfvcLocalVersionTableReader() {
  }

  static int read(File tableFile, EntryConsumer consumer) throws IOException {
    LittleEndianReader reader = new LittleEndianReader(tableFile);
    try {
      int magic = reader.readInt16();
      if (magic != MAGIC) {
        throw new IOException("Unsupported TFVC local version table header");
      }
      int schema = reader.readInt32();
      if (schema != SUPPORTED_SCHEMA) {
        throw new IOException("Unsupported TFVC local version table schema " + schema);
      }
      reader.readBoolean(); // pending reconcile flag; not needed for read-only bootstrap.
      int count = reader.readInt32();
      if (count < 0) {
        throw new IOException("Invalid TFVC local version table row count " + count);
      }
      for (int i = 0; i < count; i++) {
        byte flags = reader.readByte();
        String serverPath = reader.readString();
        String localPath = reader.readString();
        int version = reader.readInt32();
        int itemId = reader.readInt32();
        long lastModifiedTime = reader.readInt64();
        int encoding = reader.readInt32();
        long checkinDate = reader.readInt64();
        long length = 0L;
        byte[] hashValue = new byte[0];
        if (encoding != DIRECTORY_ENCODING) {
          length = reader.readInt64();
          hashValue = reader.readBytes(16);
          if (reader.readBoolean()) {
            reader.skipFully(16);
          }
        }
        consumer.accept(new Entry(flags, serverPath, localPath, version, itemId,
            lastModifiedTime, encoding, checkinDate, length, hashValue));
      }
      return count;
    } finally {
      reader.close();
    }
  }

  interface EntryConsumer {
    void accept(Entry entry) throws IOException;
  }

  static final class Entry {
    private static final int DELETED = 1;
    private static final int PENDING_RECONCILE = 2;
    private static final int LOCAL_ITEM_MISSING = 4;
    private static final int SYMLINK = 32;

    private final byte flags;
    private final String serverPath;
    private final String localPath;
    private final int version;
    private final int itemId;
    private final long lastModifiedTime;
    private final int encoding;
    private final long checkinDate;
    private final long length;
    private final byte[] hashValue;

    private Entry(byte flags,
                  String serverPath,
                  String localPath,
                  int version,
                  int itemId,
                  long lastModifiedTime,
                  int encoding,
                  long checkinDate,
                  long length,
                  byte[] hashValue) {
      this.flags = flags;
      this.serverPath = serverPath;
      this.localPath = localPath;
      this.version = version;
      this.itemId = itemId;
      this.lastModifiedTime = lastModifiedTime;
      this.encoding = encoding;
      this.checkinDate = checkinDate;
      this.length = length;
      this.hashValue = hashValue == null ? new byte[0] : hashValue;
    }

    String getServerPath() {
      return serverPath;
    }

    String getLocalPath() {
      return localPath;
    }

    int getVersion() {
      return version;
    }

    int getItemId() {
      return itemId;
    }

    int getEncoding() {
      return encoding;
    }

    long getLength() {
      return length;
    }

    byte[] getHashValue() {
      byte[] copy = new byte[hashValue.length];
      System.arraycopy(hashValue, 0, copy, 0, hashValue.length);
      return copy;
    }

    boolean isFile() {
      return encoding != DIRECTORY_ENCODING;
    }

    boolean hasUsableContentHash() {
      if (!isFile() || hashValue.length != 16) {
        return false;
      }
      for (byte b : hashValue) {
        if (b != 0) {
          return true;
        }
      }
      return false;
    }

    boolean hasUnsafeLocalState() {
      int value = flags & 255;
      return (value & (DELETED | PENDING_RECONCILE | LOCAL_ITEM_MISSING | SYMLINK)) != 0
          || version <= 0
          || itemId <= 0;
    }
  }

  private static final class LittleEndianReader {
    private final BufferedInputStream input;

    private LittleEndianReader(File file) throws IOException {
      input = new BufferedInputStream(new FileInputStream(file), 64 * 1024);
    }

    private byte readByte() throws IOException {
      int value = input.read();
      if (value < 0) {
        throw new EOFException();
      }
      return (byte)value;
    }

    private boolean readBoolean() throws IOException {
      return readByte() != 0;
    }

    private int readInt16() throws IOException {
      int b0 = readByte() & 255;
      int b1 = readByte() & 255;
      return (short)(b0 | (b1 << 8));
    }

    private int readInt32() throws IOException {
      int b0 = readByte() & 255;
      int b1 = readByte() & 255;
      int b2 = readByte() & 255;
      int b3 = readByte() & 255;
      return b0 | (b1 << 8) | (b2 << 16) | (b3 << 24);
    }

    private long readInt64() throws IOException {
      long b0 = readByte() & 255L;
      long b1 = readByte() & 255L;
      long b2 = readByte() & 255L;
      long b3 = readByte() & 255L;
      long b4 = readByte() & 255L;
      long b5 = readByte() & 255L;
      long b6 = readByte() & 255L;
      long b7 = readByte() & 255L;
      return b0
          | (b1 << 8)
          | (b2 << 16)
          | (b3 << 24)
          | (b4 << 32)
          | (b5 << 40)
          | (b6 << 48)
          | (b7 << 56);
    }

    private String readString() throws IOException {
      int byteCount = readCompressedInt();
      if (byteCount < 0 || byteCount > MAX_STRING_BYTES) {
        throw new IOException("Invalid TFVC local version table string length " + byteCount);
      }
      if (byteCount == 0) {
        return "";
      }
      return new String(readBytes(byteCount), StandardCharsets.UTF_16LE);
    }

    private int readCompressedInt() throws IOException {
      int result = 0;
      int shift = 0;
      while (shift <= 28) {
        int value = readByte() & 255;
        result |= (value & 127) << shift;
        if ((value & 128) == 0) {
          return result;
        }
        shift += 7;
      }
      throw new IOException("Invalid TFVC local version table compressed integer");
    }

    private byte[] readBytes(int count) throws IOException {
      byte[] bytes = new byte[count];
      int offset = 0;
      while (offset < count) {
        int read = input.read(bytes, offset, count - offset);
        if (read < 0) {
          throw new EOFException();
        }
        offset += read;
      }
      return bytes;
    }

    private void skipFully(int count) throws IOException {
      int remaining = count;
      while (remaining > 0) {
        long skipped = input.skip(remaining);
        if (skipped <= 0) {
          readByte();
          skipped = 1;
        }
        remaining -= (int)skipped;
      }
    }

    private void close() throws IOException {
      input.close();
    }
  }
}
