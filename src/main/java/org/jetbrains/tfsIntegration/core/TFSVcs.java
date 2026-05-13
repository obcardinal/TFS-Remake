package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.options.Configurable;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Disposer;
import com.intellij.openapi.vcs.AbstractVcs;
import com.intellij.openapi.vcs.CheckoutProvider;
import com.intellij.openapi.vcs.CommittedChangesProvider;
import com.intellij.openapi.vcs.EditFileProvider;
import com.intellij.openapi.vcs.FilePath;
import com.intellij.openapi.vcs.ProjectLevelVcsManager;
import com.intellij.openapi.vcs.VcsKey;
import com.intellij.openapi.vcs.VcsShowConfirmationOption;
import com.intellij.openapi.vcs.VcsShowSettingOption;
import com.intellij.openapi.vcs.VcsVFSListener;
import com.intellij.openapi.vcs.VcsConfiguration.StandardConfirmation;
import com.intellij.openapi.vcs.VcsConfiguration.StandardOption;
import com.intellij.openapi.vcs.annotate.AnnotationProvider;
import com.intellij.openapi.vcs.changes.ChangeProvider;
import com.intellij.openapi.vcs.diff.DiffProvider;
import com.intellij.openapi.vcs.history.VcsHistoryProvider;
import com.intellij.openapi.vcs.history.VcsRevisionNumber;
import com.intellij.openapi.vcs.rollback.RollbackEnvironment;
import com.intellij.openapi.vcs.update.UpdateEnvironment;
import com.intellij.openapi.vcs.versionBrowser.ChangeBrowserSettings;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.util.containers.ContainerUtil;
import com.intellij.vcsUtil.VcsUtil;
import java.util.Iterator;
import java.util.List;
import javax.swing.JLabel;
import org.jetbrains.annotations.NonNls;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.checkin.CheckinParameters;
import org.jetbrains.tfsIntegration.core.tfs.TfsFileUtil;
import org.jetbrains.tfsIntegration.core.tfs.RestTfvcExplicitWorkspaceMappingProvider;
import org.jetbrains.tfsIntegration.core.tfs.TfsRevisionNumber;
import org.jetbrains.tfsIntegration.core.tfs.Workstation;

public class TFSVcs extends AbstractVcs {
   @NonNls
   public static final String TFS_NAME = "TFS";
   public static final Logger LOG = Logger.getInstance(TFSVcs.class);
   private static final VcsKey ourKey = createKey("TFS");
   private VcsVFSListener myFileListener;
   private final VcsShowConfirmationOption myAddConfirmation;
   private final VcsShowConfirmationOption myDeleteConfirmation;
   private final VcsShowSettingOption myCheckoutOptions;
   private CommittedChangesProvider<TFSChangeList, ChangeBrowserSettings> myCommittedChangesProvider;
   private VcsHistoryProvider myHistoryProvider;
   private DiffProvider myDiffProvider;
   private TFSCheckinEnvironment myCheckinEnvironment;
   private UpdateEnvironment myUpdateEnvironment;
   private AnnotationProvider myAnnotationProvider;
   private final List<TFSVcs.RevisionChangedListener> myRevisionChangedListeners;
   private final TFSVcs.CheckinData myCheckinData;

   public TFSVcs(@NotNull Project project) {
      super(project, "TFS");
      this.myRevisionChangedListeners = ContainerUtil.createLockFreeCopyOnWriteList();
      this.myCheckinData = new TFSVcs.CheckinData();
      ProjectLevelVcsManager vcsManager = ProjectLevelVcsManager.getInstance(project);
      this.myAddConfirmation = vcsManager.getStandardConfirmation(StandardConfirmation.ADD, this);
      this.myDeleteConfirmation = vcsManager.getStandardConfirmation(StandardConfirmation.REMOVE, this);
      this.myCheckoutOptions = vcsManager.getStandardOption(StandardOption.CHECKOUT, this);
   }

   public TFSVcs.CheckinData getCheckinData() {
      return this.myCheckinData;
   }

   public static TFSVcs getInstance(Project project) {
      return (TFSVcs)ProjectLevelVcsManager.getInstance(project).findVcsByName("TFS");
   }

   @NotNull
   @NonNls
   public String getDisplayName() {
      return "TFS";
   }

   public Configurable getConfigurable() {
      return new TFSProjectConfigurable(this.myProject);
   }

   public void activate() {
      this.myFileListener = new TFSFileListener(this.getProject(), this);
      TfsSdkManager.activate();
   }

   public void deactivate() {
      Disposer.dispose(this.myFileListener);
   }

   public ChangeProvider getChangeProvider() {
      return new TFSChangeProvider(this.myProject);
   }

   @NotNull
   public TFSCheckinEnvironment createCheckinEnvironment() {
      if (this.myCheckinEnvironment == null) {
         this.myCheckinEnvironment = new TFSCheckinEnvironment(this);
      }

      TFSCheckinEnvironment var10000 = this.myCheckinEnvironment;
      if (this.myCheckinEnvironment == null) {
         $$$reportNull$$$0(1);
      }

      return var10000;
   }

   public RollbackEnvironment createRollbackEnvironment() {
      return new TFSRollbackEnvironment(this.myProject);
   }

   public boolean fileIsUnderVcs(FilePath filePath) {
      return this.isVersionedDirectory(filePath.getVirtualFile());
   }

   public boolean isVersionedDirectory(VirtualFile dir) {
      if (dir == null) {
         return false;
      } else {
         ProgressManager.checkCanceled();
         FilePath filePath = TfsFileUtil.getFilePath(dir);
         return !Workstation.getInstance().findWorkspacesCached(filePath, false).isEmpty()
             || RestTfvcExplicitWorkspaceMappingProvider.hasConfiguredMapping(this.myProject, filePath, false);
      }
   }

   @NotNull
   public EditFileProvider getEditFileProvider() {
      return new TFSEditFileProvider(this.myProject);
   }

   public UpdateEnvironment createUpdateEnvironment() {
      if (this.myUpdateEnvironment == null) {
         this.myUpdateEnvironment = new TFSUpdateEnvironment(this);
      }

      return this.myUpdateEnvironment;
   }

   public AnnotationProvider getAnnotationProvider() {
      if (this.myAnnotationProvider == null) {
         this.myAnnotationProvider = new TFSAnnotationProvider(this);
      }

      return this.myAnnotationProvider;
   }

   public static void assertTrue(boolean condition, @NonNls String message) {
      LOG.assertTrue(condition, message);
      if (!condition) {
         error(message);
      }

   }

   public static void error(@NonNls String message) {
      LOG.error(message);
      throw new RuntimeException("Assertion failed: " + message);
   }

   public static void assertTrue(boolean condition) {
      assertTrue(condition, "");
   }

   @NotNull
   public CommittedChangesProvider<TFSChangeList, ChangeBrowserSettings> getCommittedChangesProvider() {
      if (this.myCommittedChangesProvider == null) {
         this.myCommittedChangesProvider = new TFSCommittedChangesProvider(this.myProject);
      }

      CommittedChangesProvider var10000 = this.myCommittedChangesProvider;
      if (this.myCommittedChangesProvider == null) {
         $$$reportNull$$$0(2);
      }

      return var10000;
   }

   public VcsHistoryProvider getVcsHistoryProvider() {
      if (this.myHistoryProvider == null) {
         this.myHistoryProvider = new TFSHistoryProvider(this.myProject);
      }

      return this.myHistoryProvider;
   }

   public DiffProvider getDiffProvider() {
      if (this.myDiffProvider == null) {
         this.myDiffProvider = new TFSDiffProvider(this.myProject);
      }

      return this.myDiffProvider;
   }

   @Nullable
   public VcsRevisionNumber parseRevisionNumber(String revisionNumberString) {
      return TfsRevisionNumber.tryParse(revisionNumberString);
   }

   @Nullable
   public String getRevisionPattern() {
      return "\\d+";
   }

   public void fireRevisionChanged() {
      Iterator var1 = this.myRevisionChangedListeners.iterator();

      while(var1.hasNext()) {
         TFSVcs.RevisionChangedListener listener = (TFSVcs.RevisionChangedListener)var1.next();
         listener.revisionChanged();
      }

   }

   public void addRevisionChangedListener(TFSVcs.RevisionChangedListener listener) {
      this.myRevisionChangedListeners.add(listener);
   }

   public void removeRevisionChangedListener(TFSVcs.RevisionChangedListener listener) {
      this.myRevisionChangedListeners.remove(listener);
   }

   public static VcsKey getKey() {
      return ourKey;
   }

   public static boolean isUnderTFS(FilePath path, Project project) {
      AbstractVcs vcs = VcsUtil.getVcsFor(project, path);
      return vcs != null && "TFS".equals(vcs.getName());
   }

   public CheckoutProvider getCheckoutProvider() {
      return new TFSCheckoutProvider();
   }

   public static class CheckinData {
      public CheckinParameters parameters;
      JLabel messageLabel;

      public CheckinData() {
      }
   }

   public interface RevisionChangedListener {
      void revisionChanged();
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }
}
