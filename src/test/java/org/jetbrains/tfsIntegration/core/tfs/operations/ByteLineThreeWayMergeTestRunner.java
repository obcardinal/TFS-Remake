package org.jetbrains.tfsIntegration.core.tfs.operations;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class ByteLineThreeWayMergeTestRunner {
  private ByteLineThreeWayMergeTestRunner() {
  }

  public static void main(String[] args) {
    mergesDifferentLines();
    keepsLocalWhenServerUnchanged();
    keepsServerWhenLocalUnchanged();
    detectsSameLineConflict();
    mergesCommonReplacementWithAdjacentIndependentEdits();
    mergesCommonReplacementWithAdjacentIndependentEditsMirrored();
    keepsCommonInsertionOnceWithAdjacentIndependentEdits();
    conflictsOnDifferentInsertionsAtSamePoint();
    preservesCrLfBytes();
    acceptsLargeFewLineContentForAutoMerge();
    rejectsAutoMergeWhenLcsMatrixWouldBeTooLarge();
    System.out.println("All byte-line three-way merge tests passed");
  }

  private static void mergesDifferentLines() {
    byte[] base = bytes("a\nb\nc\n");
    byte[] local = bytes("a\nLOCAL\nc\n");
    byte[] server = bytes("a\nb\nSERVER\n");
    assertMerged("a\nLOCAL\nSERVER\n", ByteLineThreeWayMerge.merge(base, local, server));
  }

  private static void keepsLocalWhenServerUnchanged() {
    byte[] base = bytes("a\nb\n");
    byte[] local = bytes("a\nLOCAL\n");
    assertMerged("a\nLOCAL\n", ByteLineThreeWayMerge.merge(base, local, base));
  }

  private static void keepsServerWhenLocalUnchanged() {
    byte[] base = bytes("a\nb\n");
    byte[] server = bytes("a\nSERVER\n");
    assertMerged("a\nSERVER\n", ByteLineThreeWayMerge.merge(base, base, server));
  }

  private static void detectsSameLineConflict() {
    ByteLineThreeWayMerge.Result result = ByteLineThreeWayMerge.merge(
        bytes("a\nb\n"),
        bytes("a\nLOCAL\n"),
        bytes("a\nSERVER\n"));
    if (!result.hasConflict()) {
      throw new AssertionError("same-line edits should be reported as a real conflict");
    }
  }

  private static void mergesCommonReplacementWithAdjacentIndependentEdits() {
    ByteLineThreeWayMerge.Result result = ByteLineThreeWayMerge.merge(
        bytes("a\nb\nc\nd\n"),
        bytes("a\nX\nc\nL\n"),
        bytes("a\nX\nS\nd\n"));
    assertMerged("a\nX\nS\nL\n", result);
  }

  private static void mergesCommonReplacementWithAdjacentIndependentEditsMirrored() {
    ByteLineThreeWayMerge.Result result = ByteLineThreeWayMerge.merge(
        bytes("a\nb\nc\nd\n"),
        bytes("a\nX\nL\nd\n"),
        bytes("a\nX\nc\nS\n"));
    assertMerged("a\nX\nL\nS\n", result);
  }

  private static void keepsCommonInsertionOnceWithAdjacentIndependentEdits() {
    ByteLineThreeWayMerge.Result result = ByteLineThreeWayMerge.merge(
        bytes("a\nb\nc\n"),
        bytes("a\nI\nb\nL\n"),
        bytes("a\nI\nS\nc\n"));
    assertMerged("a\nI\nS\nL\n", result);
  }

  private static void conflictsOnDifferentInsertionsAtSamePoint() {
    ByteLineThreeWayMerge.Result result = ByteLineThreeWayMerge.merge(
        bytes("a\nb\n"),
        bytes("a\nLOCAL\nb\n"),
        bytes("a\nSERVER\nb\n"));
    if (!result.hasConflict()) {
      throw new AssertionError("different insertions at the same point should remain a conflict");
    }
  }

  private static void preservesCrLfBytes() {
    byte[] base = bytes("a\r\nb\r\nc\r\n");
    byte[] local = bytes("a\r\nLOCAL\r\nc\r\n");
    byte[] server = bytes("a\r\nb\r\nSERVER\r\n");
    assertBytes(bytes("a\r\nLOCAL\r\nSERVER\r\n"), ByteLineThreeWayMerge.merge(base, local, server).getContent());
  }

  private static void acceptsLargeFewLineContentForAutoMerge() {
    byte[] largeLine = bytes(repeat('x', 6 * 1024 * 1024) + "\n");
    byte[] base = concat(largeLine, bytes("base\n"));
    byte[] local = concat(largeLine, bytes("local\n"));
    byte[] server = concat(largeLine, bytes("base\nserver\n"));
    if (!ByteLineThreeWayMerge.canAutoMerge(base, local, server)) {
      throw new AssertionError("large few-line files should not be rejected by an arbitrary byte-size limit");
    }
  }

  private static void rejectsAutoMergeWhenLcsMatrixWouldBeTooLarge() {
    byte[] manyLines = bytes(repeat("x\n", 200));
    if (ByteLineThreeWayMerge.canAutoMerge(manyLines, manyLines, manyLines, 10_000L)) {
      throw new AssertionError("auto-merge should be guarded by LCS matrix complexity, not byte size");
    }
  }

  private static void assertMerged(String expected, ByteLineThreeWayMerge.Result result) {
    if (result.hasConflict()) {
      throw new AssertionError("merge unexpectedly reported conflict");
    }
    assertBytes(bytes(expected), result.getContent());
  }

  private static void assertBytes(byte[] expected, byte[] actual) {
    if (!Arrays.equals(expected, actual)) {
      throw new AssertionError("Unexpected merged content:\nexpected=" + new String(expected, StandardCharsets.UTF_8)
          + "\nactual=" + new String(actual, StandardCharsets.UTF_8));
    }
  }

  private static byte[] bytes(String text) {
    return text.getBytes(StandardCharsets.UTF_8);
  }

  private static String repeat(char value, int count) {
    char[] chars = new char[count];
    Arrays.fill(chars, value);
    return new String(chars);
  }

  private static String repeat(String value, int count) {
    StringBuilder builder = new StringBuilder(value.length() * count);
    for (int i = 0; i < count; i++) {
      builder.append(value);
    }
    return builder.toString();
  }

  private static byte[] concat(byte[] left, byte[] right) {
    byte[] result = Arrays.copyOf(left, left.length + right.length);
    System.arraycopy(right, 0, result, left.length, right.length);
    return result;
  }
}
