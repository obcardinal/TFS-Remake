package org.jetbrains.tfsIntegration.core.tfs;

import com.intellij.openapi.util.io.StreamUtil;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.history.VcsFileRevision;
import com.intellij.util.diff.Diff;
import com.intellij.util.diff.FilesTooBigForDiffException;
import com.intellij.util.diff.Diff.Change;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.TFSFileRevision;

public class AnnotationBuilder {
   private String myAnnotatedContent;
   private VcsFileRevision[] myLineRevisions;
   private final List myLineNumbers;

   public AnnotationBuilder(List revisions, AnnotationBuilder.ContentProvider contentProvider) throws VcsException {
      this(revisions, contentProvider, (String)null);
   }

   public AnnotationBuilder(List revisions,
                            AnnotationBuilder.ContentProvider contentProvider,
                            @Nullable String displayedContent) throws VcsException {
      this(revisions, contentProvider, fixedDisplayedContent(displayedContent));
   }

   public AnnotationBuilder(List revisions,
                            AnnotationBuilder.ContentProvider contentProvider,
                            @Nullable AnnotationBuilder.DisplayedContentProvider displayedContentProvider) throws VcsException {
      if (revisions != null && revisions.size() >= 1) {
         Iterator iterator = revisions.iterator();
         TFSFileRevision revision = (TFSFileRevision)iterator.next();
         this.myAnnotatedContent = normalizeLineSeparators(contentProvider.getContent(revision));
         String[] annotatedLines = splitLines(this.myAnnotatedContent);
         String[] lines = annotatedLines;
         this.myLineRevisions = new VcsFileRevision[lines.length];
         this.myLineNumbers = new ArrayList(lines.length);

         for(int i = 0; i < lines.length; ++i) {
            this.myLineNumbers.add(i);
         }

         while(iterator.hasNext()) {
            TFSFileRevision previousRevision = (TFSFileRevision)iterator.next();
            String previousContent = contentProvider.getContent(previousRevision);
            String[] previousLines = splitLines(previousContent);

            Change change;
            try {
               change = Diff.buildChanges(previousLines, lines);
            } catch (FilesTooBigForDiffException var11) {
               throw new VcsException(var11);
            }

            this.annotateAll(change, revision);
            if (this.allLinesAnnotated()) {
               break;
            }

            lines = previousLines;
            revision = previousRevision;
         }

         this.fillAllNotAnnotated((VcsFileRevision)revisions.get(revisions.size() - 1));
         String displayedContent = displayedContentProvider == null ? null : displayedContentProvider.getContent();
         if (displayedContent != null) {
            this.alignToDisplayedContent(displayedContent);
         }
      } else {
         throw new IllegalArgumentException();
      }
   }

   private void annotateAll(Change changesList, VcsFileRevision revision) {
      for(Change change = changesList; change != null; change = change.link) {
         this.annotate(change, revision);
      }

      this.recalculateLineNumbers(changesList);
   }

   private void annotate(Change change, VcsFileRevision revision) {
      if (change.inserted > 0) {
         for(int line = change.line1; line < change.line1 + change.inserted; ++line) {
            Integer origLine = (Integer)this.myLineNumbers.get(line);
            if (origLine != null && this.myLineRevisions[origLine] == null) {
               this.myLineRevisions[origLine] = revision;
            }
         }
      }

   }

   private void recalculateLineNumbers(Change changesList) {
      Change change = changesList;

      int i;
      for(int removedLinesCount = 0; change != null; change = change.link) {
         for(i = 0; i < change.inserted; ++i) {
            this.myLineNumbers.remove(change.line1 - removedLinesCount);
         }

         removedLinesCount += change.inserted;
      }

      for(change = changesList; change != null; change = change.link) {
         for(i = 0; i < change.deleted; ++i) {
            this.myLineNumbers.add(change.line0, (Object)null);
         }
      }

   }

   private boolean allLinesAnnotated() {
      VcsFileRevision[] var1 = this.myLineRevisions;
      int var2 = var1.length;

      for(int var3 = 0; var3 < var2; ++var3) {
         VcsFileRevision revision = var1[var3];
         if (revision == null) {
            return false;
         }
      }

      return true;
   }

   private void fillAllNotAnnotated(VcsFileRevision vcsFileRevision) {
      for(int i = 0; i < this.myLineRevisions.length; ++i) {
         if (this.myLineRevisions[i] == null) {
            this.myLineRevisions[i] = vcsFileRevision;
         }
      }

   }

   private void alignToDisplayedContent(String displayedContent) throws VcsException {
      DisplayedContentAlignment alignment =
          alignLineRevisionsToDisplayedContent(this.myLineRevisions, this.myAnnotatedContent, displayedContent);
      this.myLineRevisions = alignment.getLineRevisions();
      this.myAnnotatedContent = alignment.getAnnotatedContent();
   }

   public static DisplayedContentAlignment alignLineRevisionsToDisplayedContent(VcsFileRevision[] sourceRevisions,
                                                                                 String sourceContent,
                                                                                 @Nullable String displayedContent)
      throws VcsException {
      String normalizedSourceContent = normalizeLineSeparators(sourceContent);
      String normalizedDisplayedContent = normalizeLineSeparators(displayedContent);
      String[] sourceLines = splitLines(normalizedSourceContent);
      String[] displayedLines = splitLines(normalizedDisplayedContent);
      VcsFileRevision[] adjustedSourceRevisions = adjustRevisionCount(sourceRevisions, sourceLines.length);
      if (sameLines(sourceLines, displayedLines)) {
         return new DisplayedContentAlignment(normalizedDisplayedContent, adjustedSourceRevisions);
      }

      Change change;
      try {
         change = Diff.buildChanges(sourceLines, displayedLines);
      } catch (FilesTooBigForDiffException e) {
         throw new VcsException(e);
      }

      return new DisplayedContentAlignment(
          normalizedDisplayedContent,
          mapRevisionsToDisplayedLines(adjustedSourceRevisions, sourceLines.length, displayedLines.length, change));
   }

   private static VcsFileRevision[] adjustRevisionCount(VcsFileRevision[] sourceRevisions, int sourceLineCount) {
      if (sourceRevisions != null && sourceRevisions.length == sourceLineCount) {
         return sourceRevisions;
      }
      VcsFileRevision[] result = new VcsFileRevision[sourceLineCount];
      if (sourceRevisions != null) {
         System.arraycopy(sourceRevisions, 0, result, 0, Math.min(sourceRevisions.length, result.length));
      }
      return result;
   }

   private static VcsFileRevision[] mapRevisionsToDisplayedLines(VcsFileRevision[] sourceRevisions,
                                                                  int sourceLineCount,
                                                                  int displayedLineCount,
                                                                  Change changesList) {
      VcsFileRevision[] result = new VcsFileRevision[displayedLineCount];
      int sourceLine = 0;
      int displayedLine = 0;
      for(Change change = changesList; change != null; change = change.link) {
         while(sourceLine < change.line0 && displayedLine < change.line1) {
            result[displayedLine++] = sourceRevisions[sourceLine++];
         }

         sourceLine += change.deleted;
         displayedLine += change.inserted;
      }

      while(sourceLine < sourceLineCount && displayedLine < displayedLineCount) {
         result[displayedLine++] = sourceRevisions[sourceLine++];
      }

      return result;
   }

   private static boolean sameLines(String[] left, String[] right) {
      if (left.length != right.length) {
         return false;
      }
      for(int i = 0; i < left.length; ++i) {
         if (!left[i].equals(right[i])) {
            return false;
         }
      }
      return true;
   }

   static String[] splitLines(String string) {
      return normalizeLineSeparators(string).split("\n", -1);
   }

   private static String normalizeLineSeparators(String string) {
      return StreamUtil.convertSeparators(string == null ? "" : string);
   }

   public String getAnnotatedContent() {
      return this.myAnnotatedContent;
   }

   public VcsFileRevision[] getLineRevisions() {
      return this.myLineRevisions;
   }

   public static final class DisplayedContentAlignment {
      private final String annotatedContent;
      private final VcsFileRevision[] lineRevisions;

      private DisplayedContentAlignment(String annotatedContent, VcsFileRevision[] lineRevisions) {
         this.annotatedContent = annotatedContent;
         this.lineRevisions = lineRevisions;
      }

      public String getAnnotatedContent() {
         return annotatedContent;
      }

      public VcsFileRevision[] getLineRevisions() {
         return lineRevisions;
      }
   }

   public interface ContentProvider {
      String getContent(TFSFileRevision var1) throws VcsException;
   }

   public interface DisplayedContentProvider {
      @Nullable
      String getContent() throws VcsException;
   }

   private static DisplayedContentProvider fixedDisplayedContent(@Nullable final String displayedContent) {
      return new DisplayedContentProvider() {
         @Nullable
         public String getContent() {
            return displayedContent;
         }
      };
   }
}
