package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.event.DocumentEvent;
import com.intellij.openapi.editor.event.DocumentListener;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.AbstractVcsHelper;
import com.intellij.openapi.vcs.VcsKey;
import com.intellij.openapi.vcs.annotate.AnnotationTooltipBuilder;
import com.intellij.openapi.vcs.annotate.FileAnnotation;
import com.intellij.openapi.vcs.annotate.LineAnnotationAspect;
import com.intellij.openapi.vcs.annotate.LineAnnotationAspectAdapter;
import com.intellij.openapi.vcs.ex.LineStatusTracker;
import com.intellij.openapi.vcs.history.VcsFileRevision;
import com.intellij.openapi.vcs.history.VcsRevisionNumber;
import com.intellij.openapi.vcs.impl.LineStatusTrackerManager;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.ui.GuiUtils;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.AnnotationBuilder;
import org.jetbrains.tfsIntegration.core.tfs.TfsRevisionNumber;
import org.jetbrains.tfsIntegration.core.tfs.TfsUtil;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;

public class TFSFileAnnotation extends FileAnnotation {
  private final TFSVcs myVcs;
  private final WorkspaceInfo myWorkspace;
  private final String myServerPath;
  private final String myBaseAnnotatedContent;
  private final VcsFileRevision[] myBaseLineRevisions;
  private String myDisplayedAnnotatedContent;
  private VcsFileRevision[] myDisplayedLineRevisions;
  private final List<VcsFileRevision> myRevisions;
  private final VirtualFile myFile;
  private final LineAnnotationAspect revisionAspect;
  private final LineAnnotationAspect dateAspect;
  private final LineAnnotationAspect authorAspect;
  private final TFSVcs.RevisionChangedListener myListener;
  private final Document myDocument;
  private final DocumentListener myDocumentListener;

  private static final Comparator<VcsFileRevision> REVISION_COMPARATOR = new Comparator<VcsFileRevision>() {
    @Override
    public int compare(VcsFileRevision left, VcsFileRevision right) {
      if (left == right) {
        return 0;
      }
      if (left == null) {
        return 1;
      }
      if (right == null) {
        return -1;
      }
      VcsRevisionNumber leftNumber = left.getRevisionNumber();
      VcsRevisionNumber rightNumber = right.getRevisionNumber();
      if (leftNumber == rightNumber) {
        return 0;
      }
      if (leftNumber == null) {
        return 1;
      }
      if (rightNumber == null) {
        return -1;
      }
      return -1 * leftNumber.compareTo(rightNumber);
    }
  };

  public TFSFileAnnotation(TFSVcs vcs,
                           WorkspaceInfo workspace,
                           String serverPath,
                           String annotatedContent,
                           VcsFileRevision[] lineRevisions,
                           VirtualFile file) {
    this(vcs, workspace, serverPath, annotatedContent, lineRevisions, null, null, file);
  }

  public TFSFileAnnotation(TFSVcs vcs,
                           WorkspaceInfo workspace,
                           String serverPath,
                           String annotatedContent,
                           VcsFileRevision[] lineRevisions,
                           @Nullable String displayedAnnotatedContent,
                           @Nullable VcsFileRevision[] displayedLineRevisions,
                           VirtualFile file) {
    super(vcs.getProject());
    myVcs = vcs;
    myWorkspace = workspace;
    myServerPath = serverPath;
    myBaseAnnotatedContent = annotatedContent;
    myBaseLineRevisions = lineRevisions;
    myDisplayedAnnotatedContent = displayedAnnotatedContent;
    myDisplayedLineRevisions = displayedLineRevisions;
    myRevisions = buildRevisions(lineRevisions);
    myFile = file;
    revisionAspect = new TFSAnnotationAspect(TFSAnnotationAspect.REVISION, false) {
      @Override
      public String getValue(int lineNumber) {
        VcsFileRevision fileRevision = getLineRevision(lineNumber);
        return fileRevision == null ? "" : ((TfsRevisionNumber) fileRevision.getRevisionNumber()).getChangesetString();
      }
    };
    dateAspect = new TFSAnnotationAspect(TFSAnnotationAspect.DATE, true) {
      @Override
      public String getValue(int lineNumber) {
        VcsFileRevision fileRevision = getLineRevision(lineNumber);
        return fileRevision == null ? "" : FileAnnotation.formatDate(fileRevision.getRevisionDate());
      }
    };
    authorAspect = new TFSAnnotationAspect(TFSAnnotationAspect.AUTHOR, true) {
      @Override
      public String getValue(int lineNumber) {
        VcsFileRevision fileRevision = getLineRevision(lineNumber);
        return fileRevision == null ? "" : TfsUtil.getNameWithoutDomain(fileRevision.getAuthor());
      }
    };
    myListener = new TFSVcs.RevisionChangedListener() {
      @Override
      public void revisionChanged() {
        try {
          GuiUtils.runOrInvokeAndWait(new Runnable() {
            @Override
            public void run() {
              close();
            }
          });
        } catch (InvocationTargetException ignored) {
        } catch (InterruptedException ignored) {
        }
      }
    };
    myVcs.addRevisionChangedListener(myListener);
    myDocument = file == null ? null : FileDocumentManager.getInstance().getCachedDocument(file);
    myDocumentListener = new DocumentListener() {
      @Override
      public void documentChanged(DocumentEvent event) {
        // IntelliJ maps live editor lines back to VCS lines when LineStatusTracker is active.
        if (!hasOperationalLineStatusTracker(myVcs.getProject(), myDocument)) {
          alignDisplayedToCurrentDocument();
        }
      }
    };
    if (myDocument != null) {
      myDocument.addDocumentListener(myDocumentListener);
    }
  }

  @Override
  public void dispose() {
    if (myDocument != null) {
      myDocument.removeDocumentListener(myDocumentListener);
    }
    myVcs.removeRevisionChangedListener(myListener);
  }

  private void alignDisplayedToCurrentDocument() {
    if (myDocument == null) {
      return;
    }
    try {
      AnnotationBuilder.DisplayedContentAlignment alignment =
          AnnotationBuilder.alignLineRevisionsToDisplayedContent(myBaseLineRevisions, myBaseAnnotatedContent, myDocument.getText());
      myDisplayedAnnotatedContent = alignment.getAnnotatedContent();
      myDisplayedLineRevisions = alignment.getLineRevisions();
    } catch (VcsException ignored) {
    }
  }

  @Override
  public String getAnnotatedContent() {
    return useDisplayedLineCoordinates() ? myDisplayedAnnotatedContent : myBaseAnnotatedContent;
  }

  @Override
  public LineAnnotationAspect[] getAspects() {
    return new LineAnnotationAspect[] { revisionAspect, dateAspect, authorAspect };
  }

  @Nullable
  private VcsFileRevision getLineRevision(int lineNumber) {
    VcsFileRevision[] lineRevisions = activeLineRevisions();
    return lineNumber >= 0 && lineNumber < lineRevisions.length ? lineRevisions[lineNumber] : null;
  }

  @Nullable
  @Override
  public String getToolTip(int lineNumber) {
    return getToolTip(lineNumber, false);
  }

  @Nullable
  @Override
  public String getHtmlToolTip(int lineNumber) {
    return getToolTip(lineNumber, true);
  }

  @Nullable
  private String getToolTip(int lineNumber, boolean asHtml) {
    VcsFileRevision fileRevision = getLineRevision(lineNumber);
    if (fileRevision == null) {
      return null;
    }
    String commitMessage = fileRevision.getCommitMessage() == null ? "(no comment)" : fileRevision.getCommitMessage();
    return AnnotationTooltipBuilder.buildSimpleTooltip(getProject(), asHtml, "Changeset",
        ((TfsRevisionNumber) fileRevision.getRevisionNumber()).getChangesetString(), commitMessage);
  }

  @Nullable
  @Override
  public VcsRevisionNumber getLineRevisionNumber(int lineNumber) {
    VcsFileRevision fileRevision = getLineRevision(lineNumber);
    return fileRevision == null ? null : fileRevision.getRevisionNumber();
  }

  @Override
  public Date getLineDate(int lineNumber) {
    VcsFileRevision fileRevision = getLineRevision(lineNumber);
    return fileRevision == null ? null : fileRevision.getRevisionDate();
  }

  @Override
  public List<VcsFileRevision> getRevisions() {
    return myRevisions == null ? buildRevisions(activeLineRevisions()) : myRevisions;
  }

  private static List<VcsFileRevision> buildRevisions(VcsFileRevision[] lineRevisions) {
    Set<VcsFileRevision> set = new LinkedHashSet<VcsFileRevision>();
    if (lineRevisions == null) {
      return Collections.emptyList();
    }
    for (VcsFileRevision revision : lineRevisions) {
      if (isListableRevision(revision)) {
        set.add(revision);
      }
    }
    List<VcsFileRevision> result = new ArrayList<VcsFileRevision>(set);
    Collections.sort(result, REVISION_COMPARATOR);
    return Collections.unmodifiableList(result);
  }

  private static boolean isListableRevision(@Nullable VcsFileRevision revision) {
    return revision != null && revision.getRevisionNumber() != null;
  }

  @Override
  public int getLineCount() {
    return activeLineRevisions().length;
  }

  private boolean useDisplayedLineCoordinates() {
    return myDisplayedAnnotatedContent != null
        && myDisplayedLineRevisions != null
        && !hasOperationalLineStatusTracker(myVcs == null ? null : myVcs.getProject(), myDocument);
  }

  private VcsFileRevision[] activeLineRevisions() {
    return useDisplayedLineCoordinates() ? myDisplayedLineRevisions : myBaseLineRevisions;
  }

  static boolean hasOperationalLineStatusTracker(@Nullable Project project, @Nullable VirtualFile file) {
    if (project == null || file == null) {
      return false;
    }
    return hasOperationalLineStatusTracker(project, FileDocumentManager.getInstance().getCachedDocument(file));
  }

  private static boolean hasOperationalLineStatusTracker(@Nullable Project project, @Nullable Document document) {
    if (project == null || document == null) {
      return false;
    }
    try {
      LineStatusTracker<?> tracker = LineStatusTrackerManager.getInstance(project).getLineStatusTracker(document);
      return tracker != null && tracker.isOperational();
    } catch (Throwable ignored) {
      return false;
    }
  }

  @Nullable
  @Override
  public VcsRevisionNumber getCurrentRevision() {
    return null;
  }

  @Override
  public VcsKey getVcsKey() {
    return TFSVcs.getKey();
  }

  @Override
  public VirtualFile getFile() {
    return myFile;
  }

  private abstract class TFSAnnotationAspect extends LineAnnotationAspectAdapter {
    static final String REVISION = "Revision";
    static final String DATE = "Date";
    static final String AUTHOR = "Author";

    TFSAnnotationAspect(String id, boolean showByDefault) {
      super(id, id, showByDefault);
    }

    @Override
    protected void showAffectedPaths(int lineNum) {
      VcsFileRevision revision = getLineRevision(lineNum);
      if (revision == null) {
        return;
      }
      if (myFile == null) {
        return;
      }
      AbstractVcsHelper.getInstance(myVcs.getProject()).loadAndShowCommittedChangesDetails(
          myVcs.getProject(),
          revision.getRevisionNumber(),
          myFile,
          TFSVcs.getKey(),
          null,
          false);
    }
  }
}
