package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.history.VcsFileRevision;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import org.jetbrains.tfsIntegration.core.TFSFileRevision;

public final class AnnotationBuilderLineNormalizationTestRunner {
  private AnnotationBuilderLineNormalizationTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    testSplitLinesPreservesTrailingEmptyLine();
    testDisplayedContentTrailingNewlineKeepsLineCount();
    testLocalInsertedLineHasNoRevision();
    testLocalEnterInBaseContentHasNoRevision();
    testLocalEnterAtEofInBaseContentHasNoRevision();
    testLeadingLocalInsertedLineHasNoRevision();
    testLocalDeletedLineShrinksLineRevisions();
    testLocalReplacedLineHasNoRevision();
    testLiveDocumentEnterRealignsLineRevisions();
    testLiveDocumentReplacementClearsLineRevision();
    testCrLfDisplayedContentNormalizesToLf();
    testDisplayedContentProviderRunsAfterRevisionContentLoads();
    System.out.println("All annotation line normalization tests passed");
  }

  private static void testSplitLinesPreservesTrailingEmptyLine() {
    assertEquals(1, AnnotationBuilder.splitLines("").length, "empty document line count");
    assertEquals(1, AnnotationBuilder.splitLines("one").length, "single line without line separator");
    assertEquals(2, AnnotationBuilder.splitLines("one\n").length, "single line with trailing LF");
    assertEquals(3, AnnotationBuilder.splitLines("one\r\ntwo\r\n").length, "CRLF trailing empty line");
  }

  private static void testDisplayedContentTrailingNewlineKeepsLineCount() throws Exception {
    final TFSFileRevision current = revision(2);
    final TFSFileRevision previous = revision(1);
    AnnotationBuilder builder = new AnnotationBuilder(revisions(current, previous), new AnnotationBuilder.ContentProvider() {
      @Override
      public String getContent(TFSFileRevision revision) throws VcsException {
        return revision == current ? "one\ntwo" : "one";
      }
    }, "one\ntwo\n");

    assertEquals("one\ntwo\n", builder.getAnnotatedContent(), "displayed content should be current file content");
    assertEquals(3, builder.getLineRevisions().length, "annotation line count should include trailing empty line");
    assertLineModelMatches(builder, "trailing newline line model");
    assertSame(previous, builder.getLineRevisions()[0], "unchanged first line revision");
    assertSame(current, builder.getLineRevisions()[1], "server-added second line revision");
    assertNull(builder.getLineRevisions()[2], "local trailing empty line has no server revision");
  }

  private static void testLocalInsertedLineHasNoRevision() throws Exception {
    final TFSFileRevision current = revision(4);
    final TFSFileRevision previous = revision(3);
    AnnotationBuilder builder = new AnnotationBuilder(revisions(current, previous), new AnnotationBuilder.ContentProvider() {
      @Override
      public String getContent(TFSFileRevision revision) throws VcsException {
        return revision == current ? "one\nthree" : "one";
      }
    }, "one\ntwo\nthree");

    assertEquals(3, builder.getLineRevisions().length, "local inserted line should be represented in line revisions");
    assertLineModelMatches(builder, "local inserted line model");
    assertSame(previous, builder.getLineRevisions()[0], "first unchanged line revision");
    assertNull(builder.getLineRevisions()[1], "local-only inserted line has no server revision");
    assertSame(current, builder.getLineRevisions()[2], "server second line maps after local insertion");
  }

  private static void testLocalEnterInBaseContentHasNoRevision() throws Exception {
    final TFSFileRevision current = revision(5);
    AnnotationBuilder builder = new AnnotationBuilder(revisions(current), new AnnotationBuilder.ContentProvider() {
      @Override
      public String getContent(TFSFileRevision revision) {
        return "one\ntwo";
      }
    }, "one\n\ntwo");

    assertEquals(3, builder.getLineRevisions().length, "local blank line from Enter should be represented");
    assertLineModelMatches(builder, "local Enter inserted blank line model");
    assertSame(current, builder.getLineRevisions()[0], "first server line revision");
    assertNull(builder.getLineRevisions()[1], "local blank line has no server revision");
    assertSame(current, builder.getLineRevisions()[2], "second server line shifts after local blank line");
  }

  private static void testLocalEnterAtEofInBaseContentHasNoRevision() throws Exception {
    final TFSFileRevision current = revision(6);
    AnnotationBuilder builder = new AnnotationBuilder(revisions(current), new AnnotationBuilder.ContentProvider() {
      @Override
      public String getContent(TFSFileRevision revision) {
        return "one";
      }
    }, "one\n");

    assertEquals(2, builder.getLineRevisions().length, "local trailing blank line from Enter should be represented");
    assertLineModelMatches(builder, "local Enter at EOF line model");
    assertSame(current, builder.getLineRevisions()[0], "server line revision");
    assertNull(builder.getLineRevisions()[1], "local trailing blank line has no server revision");
  }

  private static void testCrLfDisplayedContentNormalizesToLf() throws Exception {
    final TFSFileRevision current = revision(6);
    AnnotationBuilder builder = new AnnotationBuilder(revisions(current), new AnnotationBuilder.ContentProvider() {
      @Override
      public String getContent(TFSFileRevision revision) {
        return "one\ntwo";
      }
    }, "one\r\ntwo\r\n");

    assertEquals("one\ntwo\n", builder.getAnnotatedContent(), "CRLF displayed content should be normalized for IntelliJ document line count");
    assertEquals(3, builder.getLineRevisions().length, "normalized CRLF trailing separator should keep final empty line");
    assertLineModelMatches(builder, "CRLF displayed line model");
  }

  private static void testLeadingLocalInsertedLineHasNoRevision() throws Exception {
    final TFSFileRevision current = revision(11);
    final TFSFileRevision previous = revision(10);
    AnnotationBuilder builder = new AnnotationBuilder(revisions(current, previous), new AnnotationBuilder.ContentProvider() {
      @Override
      public String getContent(TFSFileRevision revision) {
        return revision == current ? "one\ntwo" : "one";
      }
    }, "local\none\ntwo");

    assertEquals(3, builder.getLineRevisions().length, "leading local inserted line should be represented");
    assertLineModelMatches(builder, "leading local inserted line model");
    assertNull(builder.getLineRevisions()[0], "leading local-only line has no server revision");
    assertSame(previous, builder.getLineRevisions()[1], "server first line shifts after leading insertion");
    assertSame(current, builder.getLineRevisions()[2], "server second line shifts after leading insertion");
  }

  private static void testLocalDeletedLineShrinksLineRevisions() throws Exception {
    final TFSFileRevision current = revision(13);
    final TFSFileRevision previous = revision(12);
    AnnotationBuilder builder = new AnnotationBuilder(revisions(current, previous), new AnnotationBuilder.ContentProvider() {
      @Override
      public String getContent(TFSFileRevision revision) {
        return revision == current ? "one\ntwo\nthree" : "one\nthree";
      }
    }, "one\nthree");

    assertEquals(2, builder.getLineRevisions().length, "local deleted line should shrink annotation line count");
    assertLineModelMatches(builder, "local deleted line model");
    assertSame(previous, builder.getLineRevisions()[0], "first line revision after local deletion");
    assertSame(previous, builder.getLineRevisions()[1], "third line revision after local deletion");
  }

  private static void testLocalReplacedLineHasNoRevision() throws Exception {
    final TFSFileRevision current = revision(15);
    final TFSFileRevision previous = revision(14);
    AnnotationBuilder builder = new AnnotationBuilder(revisions(current, previous), new AnnotationBuilder.ContentProvider() {
      @Override
      public String getContent(TFSFileRevision revision) {
        return revision == current ? "one\nserver\nthree" : "one\nthree";
      }
    }, "one\nlocal\nthree");

    assertEquals(3, builder.getLineRevisions().length, "local replaced line should keep displayed line count");
    assertLineModelMatches(builder, "local replaced line model");
    assertSame(previous, builder.getLineRevisions()[0], "first line revision after local replacement");
    assertNull(builder.getLineRevisions()[1], "local replacement line has no server revision");
    assertSame(previous, builder.getLineRevisions()[2], "third line revision after local replacement");
  }

  private static void testLiveDocumentEnterRealignsLineRevisions() throws Exception {
    final TFSFileRevision current = revision(16);
    AnnotationBuilder.DisplayedContentAlignment alignment =
        AnnotationBuilder.alignLineRevisionsToDisplayedContent(
            new VcsFileRevision[] { current, current },
            "one\ntwo",
            "one\n\ntwo");

    assertEquals("one\n\ntwo", alignment.getAnnotatedContent(), "live Enter displayed content");
    assertEquals(3, alignment.getLineRevisions().length, "live Enter should add a revision slot");
    assertSame(current, alignment.getLineRevisions()[0], "live Enter first line revision");
    assertNull(alignment.getLineRevisions()[1], "live Enter inserted blank line has no server revision");
    assertSame(current, alignment.getLineRevisions()[2], "live Enter second line shifts down");
  }

  private static void testLiveDocumentReplacementClearsLineRevision() throws Exception {
    final TFSFileRevision current = revision(17);
    final TFSFileRevision previous = revision(16);
    AnnotationBuilder.DisplayedContentAlignment alignment =
        AnnotationBuilder.alignLineRevisionsToDisplayedContent(
            new VcsFileRevision[] { previous, current, previous },
            "one\nserver\nthree",
            "one\nlocal\nthree");

    assertEquals("one\nlocal\nthree", alignment.getAnnotatedContent(), "live replacement displayed content");
    assertEquals(3, alignment.getLineRevisions().length, "live replacement keeps line count");
    assertSame(previous, alignment.getLineRevisions()[0], "live replacement first line revision");
    assertNull(alignment.getLineRevisions()[1], "live replacement line has no server revision");
    assertSame(previous, alignment.getLineRevisions()[2], "live replacement third line revision");
  }

  private static void testDisplayedContentProviderRunsAfterRevisionContentLoads() throws Exception {
    final TFSFileRevision current = revision(8);
    final TFSFileRevision previous = revision(7);
    final StringBuilder events = new StringBuilder();
    final String[] displayedContent = new String[] { "base\nserver" };
    AnnotationBuilder builder = new AnnotationBuilder(revisions(current, previous), new AnnotationBuilder.ContentProvider() {
      @Override
      public String getContent(TFSFileRevision revision) {
        events.append(events.length() == 0 ? "" : "|").append("content-").append(revision.getRevisionNumber().asString());
        displayedContent[0] = "base\nlocal\nserver\n";
        return revision == current ? "base\nserver" : "base";
      }
    }, new AnnotationBuilder.DisplayedContentProvider() {
      @Override
      public String getContent() {
        events.append("|displayed");
        return displayedContent[0];
      }
    });

    assertEquals("content-8:8|content-7:7|displayed", events.toString(),
        "displayed content should be read after revision contents");
    assertEquals("base\nlocal\nserver\n", builder.getAnnotatedContent(),
        "displayed content provider should supply the latest local editor snapshot");
    assertEquals(4, builder.getLineRevisions().length,
        "latest displayed editor snapshot should define annotation line count");
    assertLineModelMatches(builder, "lazy displayed content line model");
    assertSame(previous, builder.getLineRevisions()[0], "first unchanged line revision");
    assertNull(builder.getLineRevisions()[1], "local-only inserted line has no server revision");
    assertSame(current, builder.getLineRevisions()[2], "server line maps after local insertion");
    assertNull(builder.getLineRevisions()[3], "local trailing empty line has no server revision");
  }

  private static List<TFSFileRevision> revisions(TFSFileRevision... revisions) {
    return Arrays.asList(revisions);
  }

  private static TFSFileRevision revision(int changeset) {
    return new TFSFileRevision(null, null, changeset, "$/Project/File.txt", new Date(changeset * 1000L),
        "comment " + changeset, "user", changeset);
  }

  private static void assertEquals(Object expected, Object actual, String label) {
    if (expected == null ? actual != null : !expected.equals(actual)) {
      throw new AssertionError(label + ": expected=" + expected + " actual=" + actual);
    }
  }

  private static void assertSame(Object expected, Object actual, String label) {
    if (expected != actual) {
      throw new AssertionError(label + ": expected same instance");
    }
  }

  private static void assertNull(Object actual, String label) {
    if (actual != null) {
      throw new AssertionError(label + ": expected null but got " + actual);
    }
  }

  private static void assertLineModelMatches(AnnotationBuilder builder, String label) {
    assertEquals(AnnotationBuilder.splitLines(builder.getAnnotatedContent()).length, builder.getLineRevisions().length,
        label + " should have one revision slot per annotated content line");
  }
}
