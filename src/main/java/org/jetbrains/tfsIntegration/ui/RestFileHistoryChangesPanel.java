package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.application.Application;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;
import com.intellij.openapi.vcs.changes.Change;
import com.intellij.openapi.vcs.changes.ChangeViewDiffRequestProcessor;
import com.intellij.openapi.vcs.changes.PreviewDiffSplitterComponent;
import com.intellij.openapi.vcs.changes.committed.CommittedChangesBrowser;
import com.intellij.openapi.vcs.changes.committed.CommittedChangesBrowserUseCase;
import com.intellij.openapi.vcs.changes.ui.ChangesTree;
import com.intellij.openapi.vcs.changes.ui.VcsTreeModelData;
import com.intellij.util.ui.tree.TreeUtil;
import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreeNode;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.TFSChangeList;
import org.jetbrains.tfsIntegration.core.TFSFileRevision;
import org.jetbrains.tfsIntegration.core.TFSVcs;

public final class RestFileHistoryChangesPanel {
  private static final String DIFF_PREVIEW_PLACE = "TFVC File History";
  private static final String DIFF_PREVIEW_PROPORTION_KEY = "TFVC.FileHistory.Changes.DiffPreview";

  private final Project project;

  private JPanel contentPane;
  private JLabel statusLabel;
  private CommittedChangesBrowser changesBrowser;
  @Nullable
  private PreviewDiffSplitterComponent diffPreview;
  private volatile int changesLoadGeneration;

  public RestFileHistoryChangesPanel(Project project) {
    this.project = project;
    setupUi();
    setSelectedRevision(null);
  }

  public JComponent getContentPane() {
    return contentPane;
  }

  public void setSelectedRevision(@Nullable TFSFileRevision revision) {
    if (revision == null) {
      statusLabel.setText("Select a TFVC file-history row to view changed files.");
      showNoChanges();
      return;
    }

    showInlineChanges(revision);
  }

  private void showInlineChanges(TFSFileRevision revision) {
    final int generation = ++changesLoadGeneration;
    if (project == null) {
      showNoChanges(generation);
      statusLabel.setText("Changes are not available without a project context.");
      return;
    }
    final TFSChangeList changeList = revision.createCommittedChangeList(TFSVcs.getInstance(project));
    if (changeList == null) {
      showNoChanges(generation);
      statusLabel.setText("Changes are not available for the selected history row.");
      return;
    }
    showNoChanges(generation);
    statusLabel.setText("Loading changed files for the selected history row.");
    Application application = ApplicationManager.getApplication();
    if (application == null || application.isDisposed() || application.isDisposeInProgress() || project.isDisposed()) {
      statusLabel.setText("Changes are not available while the IDE is disposing.");
      return;
    }
    application.executeOnPooledThread(new Runnable() {
      @Override
      public void run() {
        try {
          Collection<?> loaded = changeList.getChanges();
          final List<Change> changes = toChanges(loaded);
          applyChanges(generation, changes, changes.isEmpty()
              ? "No changed files were returned for the selected history row."
              : "Select a changed file to preview its diff.");
        } catch (ProcessCanceledException ignored) {
          applyChanges(generation, Collections.<Change>emptyList(), "Changed-file loading was canceled.");
        } catch (RuntimeException e) {
          applyChanges(generation, Collections.<Change>emptyList(),
              "Unable to load changed files for the selected history row.");
        }
      }
    });
  }

  private void showNoChanges() {
    showNoChanges(++changesLoadGeneration);
  }

  private void showNoChanges(int generation) {
    if (generation == changesLoadGeneration) {
      changesBrowser.setChangesToDisplay(Collections.<Change>emptyList());
      closeDiffPreview();
    }
  }

  private void applyChanges(final int generation, final List<Change> changes, final String status) {
    Application application = ApplicationManager.getApplication();
    if (application == null || application.isDisposed() || application.isDisposeInProgress()) {
      return;
    }
    application.invokeLater(new Runnable() {
      @Override
      public void run() {
        if (generation != changesLoadGeneration || project == null || project.isDisposed()) {
          return;
        }
        closeDiffPreview();
        changesBrowser.setChangesToDisplay(changes);
        statusLabel.setText(status);
      }
    }, ModalityState.NON_MODAL, project.getDisposed());
  }

  private static List<Change> toChanges(Collection<?> loaded) {
    if (loaded == null || loaded.isEmpty()) {
      return Collections.emptyList();
    }
    List<Change> changes = new ArrayList<Change>(loaded.size());
    for (Object item : loaded) {
      if (item instanceof Change) {
        changes.add((Change)item);
      }
    }
    return changes;
  }

  private void setupUi() {
    contentPane = new JPanel(new BorderLayout(0, 8));
    statusLabel = new JLabel();
    changesBrowser = new CommittedChangesBrowser(project);
    changesBrowser.setUseCase(CommittedChangesBrowserUseCase.COMMITTED);

    JComponent changesComponent = changesBrowser;
    if (project != null) {
      changesComponent = installDiffPreview();
    }

    contentPane.add(changesComponent, BorderLayout.CENTER);
    contentPane.add(statusLabel, BorderLayout.SOUTH);
  }

  private JComponent installDiffPreview() {
    final Disposable previewDisposable = Disposer.newDisposable("TFVC file-history diff preview");
    Disposer.register(project, previewDisposable);

    SelectedChangeDiffRequestProcessor processor = new SelectedChangeDiffRequestProcessor(
        project,
        DIFF_PREVIEW_PLACE,
        changesBrowser.getViewer(),
        previewDisposable);
    diffPreview = new PreviewDiffSplitterComponent(processor, DIFF_PREVIEW_PROPORTION_KEY);
    diffPreview.setFirstComponent(changesBrowser);
    changesBrowser.setShowDiffActionPreview(diffPreview);
    changesBrowser.getViewer().addSelectionListener(new Runnable() {
      @Override
      public void run() {
        if (!changesBrowser.getSelectedChanges().isEmpty() && diffPreview != null) {
          openDiffPreviewForSelection();
        } else {
          closeDiffPreview();
        }
      }
    }, previewDisposable);
    return diffPreview;
  }

  private void openDiffPreviewForSelection() {
    if (diffPreview != null) {
      diffPreview.openPreview(false);
    }
  }

  private void closeDiffPreview() {
    if (diffPreview != null) {
      diffPreview.closePreview();
    }
  }

  private static final class SelectedChangeDiffRequestProcessor extends ChangeViewDiffRequestProcessor {
    private final ChangesTree tree;

    private SelectedChangeDiffRequestProcessor(Project project, String place, ChangesTree tree, Disposable parentDisposable) {
      super(project, place);
      this.tree = tree;
      Disposer.register(parentDisposable, this);
      this.tree.addSelectionListener(new Runnable() {
        @Override
        public void run() {
          refresh(false);
        }
      }, this);
    }

    @Override
    public Iterable<Wrapper> iterateSelectedChanges() {
      return wrap(VcsTreeModelData.selected(tree));
    }

    @Override
    public Iterable<Wrapper> iterateAllChanges() {
      return Collections.emptyList();
    }

    @Override
    protected boolean showAllChangesForEmptySelection() {
      return false;
    }

    @Override
    protected void selectChange(Wrapper change) {
      DefaultMutableTreeNode node = TreeUtil.findNodeWithObject(
          (DefaultMutableTreeNode) tree.getRoot(),
          change.getUserObject());
      if (node != null) {
        TreeUtil.selectPath(tree, TreeUtil.getPathFromRoot((TreeNode) node), false);
      }
    }

    private static Iterable<Wrapper> wrap(VcsTreeModelData treeModelData) {
      List<Wrapper> result = new ArrayList<Wrapper>();
      int selectionIndex = 0;
      for (Change change : treeModelData.iterateUserObjects(Change.class)) {
        result.add(new SelectedChangeWrapper(change, selectionIndex++));
      }
      return result;
    }
  }

  private static final class SelectedChangeWrapper extends ChangeViewDiffRequestProcessor.ChangeWrapper {
    private final Change selectedChange;
    private final int selectionIndex;

    private SelectedChangeWrapper(Change change, int selectionIndex) {
      super(change);
      this.selectedChange = change;
      this.selectionIndex = selectionIndex;
    }

    @Override
    public boolean equals(Object o) {
      if (this == o) {
        return true;
      }
      if (o == null || getClass() != o.getClass()) {
        return false;
      }
      SelectedChangeWrapper that = (SelectedChangeWrapper)o;
      return selectionIndex == that.selectionIndex && selectedChange == that.selectedChange;
    }

    @Override
    public int hashCode() {
      return 31 * System.identityHashCode(selectedChange) + selectionIndex;
    }
  }
}
