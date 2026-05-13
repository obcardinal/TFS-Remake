package org.jetbrains.tfsIntegration.core.tfs.operations;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class ByteLineThreeWayMerge {
  private static final long DEFAULT_MAX_AUTO_MERGE_LCS_CELLS = 8_000_000L;
  private static final int SIDE_COMMON = -1;
  private static final int SIDE_LOCAL = 0;
  private static final int SIDE_SERVER = 1;

  private ByteLineThreeWayMerge() {
  }

  public static boolean canAutoMerge(@NotNull byte[] base, @NotNull byte[] local, @NotNull byte[] server) {
    return canAutoMerge(base, local, server, DEFAULT_MAX_AUTO_MERGE_LCS_CELLS);
  }

  public static boolean canAutoMerge(@NotNull byte[] base,
                                     @NotNull byte[] local,
                                     @NotNull byte[] server,
                                     long maxLcsCells) {
    int baseLines = countLines(base);
    return isLcsMatrixWithinLimit(baseLines, countLines(local), maxLcsCells)
        && isLcsMatrixWithinLimit(baseLines, countLines(server), maxLcsCells);
  }

  @NotNull
  public static Result merge(@NotNull byte[] base, @NotNull byte[] local, @NotNull byte[] server) {
    if (Arrays.equals(local, server)) {
      return Result.merged(local);
    }
    if (Arrays.equals(base, local)) {
      return Result.merged(server);
    }
    if (Arrays.equals(base, server)) {
      return Result.merged(local);
    }

    List<byte[]> baseLines = splitLines(base);
    List<Hunk> localHunks = diff(baseLines, splitLines(local), SIDE_LOCAL);
    List<Hunk> serverHunks = diff(baseLines, splitLines(server), SIDE_SERVER);
    List<Hunk> mergedHunks = splitCommonOverlappingEdits(localHunks, serverHunks);

    List<Hunk> accepted = new ArrayList<Hunk>(mergedHunks.size());
    for (Hunk hunk : mergedHunks) {
      if (hunk.isEmpty()) {
        continue;
      }
      if (!accepted.isEmpty()) {
        Hunk previous = accepted.get(accepted.size() - 1);
        if (previous.sameRange(hunk) && previous.sameReplacement(hunk)) {
          continue;
        }
        if (previous.conflictsWith(hunk)) {
          return Result.conflict();
        }
      }
      accepted.add(hunk);
    }

    ByteArrayOutputStream out = new ByteArrayOutputStream(base.length + Math.max(0, local.length - base.length)
        + Math.max(0, server.length - base.length));
    int baseIndex = 0;
    for (Hunk hunk : accepted) {
      if (hunk.start < baseIndex) {
        return Result.conflict();
      }
      appendLines(out, baseLines, baseIndex, hunk.start);
      appendLines(out, hunk.replacement, 0, hunk.replacement.size());
      baseIndex = Math.max(baseIndex, hunk.end);
    }
    appendLines(out, baseLines, baseIndex, baseLines.size());
    return Result.merged(out.toByteArray());
  }

  @NotNull
  private static List<Hunk> diff(@NotNull List<byte[]> base, @NotNull List<byte[]> target, int side) {
    int[][] lcs = buildLcs(base, target);
    List<Hunk> hunks = new ArrayList<Hunk>();
    int i = 0;
    int j = 0;
    HunkBuilder current = null;
    while (i < base.size() || j < target.size()) {
      if (i < base.size() && j < target.size() && Arrays.equals(base.get(i), target.get(j))) {
        if (current != null) {
          hunks.add(current.build(i));
          current = null;
        }
        i++;
        j++;
      } else if (j < target.size() && (i == base.size() || lcs[i][j + 1] >= lcs[i + 1][j])) {
        if (current == null) {
          current = new HunkBuilder(i, side);
        }
        current.replacement.add(target.get(j));
        j++;
      } else {
        if (current == null) {
          current = new HunkBuilder(i, side);
        }
        i++;
      }
    }
    if (current != null) {
      hunks.add(current.build(i));
    }
    return hunks;
  }

  @NotNull
  private static List<Hunk> splitCommonOverlappingEdits(@NotNull List<Hunk> localHunks,
                                                        @NotNull List<Hunk> serverHunks) {
    List<Hunk> hunks = new ArrayList<Hunk>(localHunks.size() + serverHunks.size());
    hunks.addAll(localHunks);
    hunks.addAll(serverHunks);
    boolean changed;
    do {
      changed = false;
      outer:
      for (int i = 0; i < hunks.size(); i++) {
        Hunk left = hunks.get(i);
        if (left.side == SIDE_COMMON || left.isEmpty()) {
          continue;
        }
        for (int j = i + 1; j < hunks.size(); j++) {
          Hunk right = hunks.get(j);
          if (right.side == SIDE_COMMON || right.isEmpty() || left.side == right.side) {
            continue;
          }
          SplitHunks split = splitCommonEdge(left, right);
          if (split == null) {
            continue;
          }
          hunks.remove(j);
          hunks.remove(i);
          split.addTo(hunks);
          changed = true;
          break outer;
        }
      }
    } while (changed);
    hunks.sort(Hunk.ORDER);
    return hunks;
  }

  @Nullable
  private static SplitHunks splitCommonEdge(@NotNull Hunk left, @NotNull Hunk right) {
    if (left.start == right.start) {
      int prefix = commonPrefixLength(left.replacement, right.replacement);
      if (prefix > 0) {
        int consumedBaseLines = commonBaseLinesToConsume(left, right, prefix);
        Hunk common = new Hunk(left.start, left.start + consumedBaseLines, SIDE_COMMON,
            copyRange(left.replacement, 0, prefix));
        Hunk leftRest = new Hunk(left.start + consumedBaseLines, left.end, left.side,
            copyRange(left.replacement, prefix, left.replacement.size()));
        Hunk rightRest = new Hunk(right.start + consumedBaseLines, right.end, right.side,
            copyRange(right.replacement, prefix, right.replacement.size()));
        return new SplitHunks(common, leftRest, rightRest);
      }
    }
    if (left.end == right.end) {
      int suffix = commonSuffixLength(left.replacement, right.replacement);
      if (suffix > 0) {
        int consumedBaseLines = commonBaseLinesToConsume(left, right, suffix);
        Hunk leftRest = new Hunk(left.start, left.end - consumedBaseLines, left.side,
            copyRange(left.replacement, 0, left.replacement.size() - suffix));
        Hunk rightRest = new Hunk(right.start, right.end - consumedBaseLines, right.side,
            copyRange(right.replacement, 0, right.replacement.size() - suffix));
        Hunk common = new Hunk(left.end - consumedBaseLines, left.end, SIDE_COMMON,
            copyRange(left.replacement, left.replacement.size() - suffix, left.replacement.size()));
        return new SplitHunks(common, leftRest, rightRest);
      }
    }
    return null;
  }

  private static int commonBaseLinesToConsume(@NotNull Hunk left, @NotNull Hunk right, int commonReplacementLines) {
    int leftBaseLines = left.end - left.start;
    int rightBaseLines = right.end - right.start;
    if (leftBaseLines == 0 || rightBaseLines == 0) {
      return 0;
    }
    return Math.min(commonReplacementLines, Math.min(leftBaseLines, rightBaseLines));
  }

  private static int commonPrefixLength(@NotNull List<byte[]> left, @NotNull List<byte[]> right) {
    int count = Math.min(left.size(), right.size());
    int index = 0;
    while (index < count && Arrays.equals(left.get(index), right.get(index))) {
      index++;
    }
    return index;
  }

  private static int commonSuffixLength(@NotNull List<byte[]> left, @NotNull List<byte[]> right) {
    int count = Math.min(left.size(), right.size());
    int index = 0;
    while (index < count && Arrays.equals(left.get(left.size() - 1 - index), right.get(right.size() - 1 - index))) {
      index++;
    }
    return index;
  }

  @NotNull
  private static List<byte[]> copyRange(@NotNull List<byte[]> lines, int start, int end) {
    return new ArrayList<byte[]>(lines.subList(start, end));
  }

  private static int[][] buildLcs(@NotNull List<byte[]> left, @NotNull List<byte[]> right) {
    int[][] lcs = new int[left.size() + 1][right.size() + 1];
    for (int i = left.size() - 1; i >= 0; i--) {
      for (int j = right.size() - 1; j >= 0; j--) {
        if (Arrays.equals(left.get(i), right.get(j))) {
          lcs[i][j] = lcs[i + 1][j + 1] + 1;
        } else {
          lcs[i][j] = Math.max(lcs[i + 1][j], lcs[i][j + 1]);
        }
      }
    }
    return lcs;
  }

  @NotNull
  private static List<byte[]> splitLines(@NotNull byte[] content) {
    List<byte[]> lines = new ArrayList<byte[]>();
    int start = 0;
    for (int i = 0; i < content.length; i++) {
      if (content[i] == '\n') {
        lines.add(Arrays.copyOfRange(content, start, i + 1));
        start = i + 1;
      }
    }
    if (start < content.length) {
      lines.add(Arrays.copyOfRange(content, start, content.length));
    }
    return lines;
  }

  private static int countLines(@NotNull byte[] content) {
    int lines = 0;
    int start = 0;
    for (int i = 0; i < content.length; i++) {
      if (content[i] == '\n') {
        lines++;
        start = i + 1;
      }
    }
    return start < content.length ? lines + 1 : lines;
  }

  private static boolean isLcsMatrixWithinLimit(int leftLines, int rightLines, long maxCells) {
    if (maxCells <= 0) {
      return false;
    }
    long left = (long)leftLines + 1L;
    long right = (long)rightLines + 1L;
    return left <= maxCells / right;
  }

  private static void appendLines(@NotNull ByteArrayOutputStream out,
                                  @NotNull List<byte[]> lines,
                                  int start,
                                  int end) {
    for (int i = start; i < end; i++) {
      byte[] line = lines.get(i);
      out.write(line, 0, line.length);
    }
  }

  public static final class Result {
    private final boolean conflict;
    private final byte[] content;

    private Result(boolean conflict, byte[] content) {
      this.conflict = conflict;
      this.content = content;
    }

    @NotNull
    private static Result merged(@NotNull byte[] content) {
      return new Result(false, content);
    }

    @NotNull
    private static Result conflict() {
      return new Result(true, null);
    }

    public boolean hasConflict() {
      return conflict;
    }

    @NotNull
    public byte[] getContent() {
      if (content == null) {
        throw new IllegalStateException("Merged content is not available for conflicting changes.");
      }
      return content;
    }
  }

  private static final class Hunk {
    private static final Comparator<Hunk> ORDER = new Comparator<Hunk>() {
      public int compare(Hunk left, Hunk right) {
        if (left.start != right.start) {
          return left.start - right.start;
        }
        if (left.end != right.end) {
          return left.end - right.end;
        }
        return left.side - right.side;
      }
    };

    private final int start;
    private final int end;
    private final int side;
    private final List<byte[]> replacement;

    private Hunk(int start, int end, int side, List<byte[]> replacement) {
      this.start = start;
      this.end = end;
      this.side = side;
      this.replacement = replacement;
    }

    private boolean isEmpty() {
      return start == end && replacement.isEmpty();
    }

    private boolean sameRange(@NotNull Hunk other) {
      return start == other.start && end == other.end;
    }

    private boolean sameReplacement(@NotNull Hunk other) {
      if (replacement.size() != other.replacement.size()) {
        return false;
      }
      for (int i = 0; i < replacement.size(); i++) {
        if (!Arrays.equals(replacement.get(i), other.replacement.get(i))) {
          return false;
        }
      }
      return true;
    }

    private boolean conflictsWith(@NotNull Hunk other) {
      if (side == other.side) {
        return false;
      }
      if (sameRange(other)) {
        return !sameReplacement(other);
      }
      if (start == end && other.start == other.end) {
        return start == other.start;
      }
      return Math.max(start, other.start) < Math.min(end, other.end);
    }
  }

  private static final class SplitHunks {
    private final Hunk common;
    private final Hunk leftRest;
    private final Hunk rightRest;

    private SplitHunks(@NotNull Hunk common, @NotNull Hunk leftRest, @NotNull Hunk rightRest) {
      this.common = common;
      this.leftRest = leftRest;
      this.rightRest = rightRest;
    }

    private void addTo(@NotNull List<Hunk> hunks) {
      addIfNotEmpty(hunks, common);
      addIfNotEmpty(hunks, leftRest);
      addIfNotEmpty(hunks, rightRest);
    }

    private static void addIfNotEmpty(@NotNull List<Hunk> hunks, @NotNull Hunk hunk) {
      if (!hunk.isEmpty()) {
        hunks.add(hunk);
      }
    }
  }

  private static final class HunkBuilder {
    private final int start;
    private final int side;
    private final List<byte[]> replacement = new ArrayList<byte[]>();

    private HunkBuilder(int start, int side) {
      this.start = start;
      this.side = side;
    }

    @NotNull
    private Hunk build(int end) {
      return new Hunk(start, end, side, replacement);
    }
  }
}
