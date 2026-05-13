package org.jetbrains.tfsIntegration.core;

import com.intellij.openapi.application.Application;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ModalityState;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vcs.RepositoryLocation;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.openapi.vcs.changes.committed.ChangesCacheFile;
import com.intellij.openapi.vcs.changes.committed.CommittedChangesBrowserUseCase;
import com.intellij.openapi.vcs.changes.committed.CommittedChangesCache;
import com.intellij.openapi.vcs.changes.committed.CommittedChangesTreeBrowser;
import com.intellij.openapi.vcs.changes.committed.DecoratorManager;
import com.intellij.openapi.vcs.versionBrowser.ChangeBrowserSettings;
import com.intellij.openapi.vcs.versionBrowser.CommittedChangeList;
import com.intellij.ui.treeStructure.Tree;
import java.awt.event.AdjustmentListener;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeListener;
import javax.swing.event.TreeSelectionListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreePath;

final class RepositoryCommittedChangesAutoLoader {
   private static final int SCROLL_THRESHOLD_PIXELS = 48;
   private static final long REPOSITORY_REFRESH_COOLDOWN_MILLIS = 900_000L;
   private static final RepositoryCommittedChangesAutoLoader NO_OP = new RepositoryCommittedChangesAutoLoader();
   private static final Object REPOSITORY_REFRESH_LOCK = new Object();
   private static final Map<Project, Long> REPOSITORY_REFRESH_TIMESTAMPS = new WeakHashMap<Project, Long>();

   private final Project project;
   private final TFSCommittedChangesProvider provider;
   private final CommittedChangesTreeBrowser browser;
   private final Map<String, Long> nextBeforeByLocation = Collections.synchronizedMap(new LinkedHashMap<String, Long>());
   private final Set<String> exhaustedLocations = Collections.synchronizedSet(new HashSet<String>());
   private JScrollPane scrollPane;
   private Tree changesTree;
   private AdjustmentListener adjustmentListener;
   private ChangeListener viewportListener;
   private TreeSelectionListener selectionListener;
   private final Set<TFSChangeList> selectedDetailsCache = new LinkedHashSet<TFSChangeList>();
   private volatile boolean disposed;
   private volatile boolean loadingOlder;
   private volatile boolean exhausted;

   private RepositoryCommittedChangesAutoLoader() {
      this.project = null;
      this.provider = null;
      this.browser = null;
      this.disposed = true;
   }

   private RepositoryCommittedChangesAutoLoader(Project project, TFSCommittedChangesProvider provider, CommittedChangesTreeBrowser browser) {
      this.project = project;
      this.provider = provider;
      this.browser = browser;
   }

   static RepositoryCommittedChangesAutoLoader install(Project project,
                                                       TFSCommittedChangesProvider provider,
                                                       DecoratorManager manager,
                                                       RepositoryLocation location) {
      if (project == null || provider == null || location != null || !(manager instanceof CommittedChangesTreeBrowser)) {
         return NO_OP;
      }
      RepositoryCommittedChangesAutoLoader loader =
          new RepositoryCommittedChangesAutoLoader(project, provider, (CommittedChangesTreeBrowser)manager);
      loader.hidePersistedRepositoryRowsIfPossibleNow();
      loader.scheduleInitialRefresh();
      loader.scheduleScrollListenerInstall(4);
      return loader;
   }

   void dispose() {
      this.disposed = true;
      if (this.scrollPane != null) {
         if (this.adjustmentListener != null) {
            this.scrollPane.getVerticalScrollBar().removeAdjustmentListener(this.adjustmentListener);
         }
         if (this.viewportListener != null) {
            this.scrollPane.getViewport().removeChangeListener(this.viewportListener);
         }
      }
      if (this.changesTree != null && this.selectionListener != null) {
         this.changesTree.removeTreeSelectionListener(this.selectionListener);
      }
      releaseSelectedDetailsCache(Collections.<TFSChangeList>emptySet());
      this.scrollPane = null;
      this.changesTree = null;
      this.adjustmentListener = null;
      this.viewportListener = null;
      this.selectionListener = null;
   }

   private void scheduleInitialRefresh() {
      invokeLater(new Runnable() {
         public void run() {
            hidePersistedRepositoryRows();
            if (markRepositoryRefreshScheduled(project)) {
               refreshCommittedCachesIgnoringExistingTfsCache(project);
            }
         }
      });
   }

   private void hidePersistedRepositoryRows() {
      if (!isSafe()) {
         return;
      }
      this.browser.setItems(Collections.<CommittedChangeList>emptyList(), CommittedChangesBrowserUseCase.COMMITTED);
      this.browser.setLoading(true);
   }

   private void hidePersistedRepositoryRowsIfPossibleNow() {
      Application application = ApplicationManager.getApplication();
      if (application != null && application.isDispatchThread()) {
         hidePersistedRepositoryRows();
      }
   }

   private static boolean markRepositoryRefreshScheduled(Project project) {
      if (!isProjectSafe(project)) {
         return false;
      }
      long now = System.currentTimeMillis();
      synchronized (REPOSITORY_REFRESH_LOCK) {
         Long lastRefresh = REPOSITORY_REFRESH_TIMESTAMPS.get(project);
         if (lastRefresh != null && now - lastRefresh.longValue() < REPOSITORY_REFRESH_COOLDOWN_MILLIS) {
            return false;
         }
         REPOSITORY_REFRESH_TIMESTAMPS.put(project, Long.valueOf(now));
         return true;
      }
   }

   private static void refreshCommittedCachesIgnoringExistingTfsCache(Project project) {
      if (!isProjectSafe(project)) {
         return;
      }
      CommittedChangesCache cache = CommittedChangesCache.getInstance(project);
      clearTfsCommittedCaches(cache);
      cache.refreshAllCachesAsync(true, false);
   }

   private static void clearTfsCommittedCaches(CommittedChangesCache cache) {
      Collection cacheFiles = cache.getCachesHolder().getAllCaches();
      for (Object cacheObject : cacheFiles) {
         if (!(cacheObject instanceof ChangesCacheFile)) {
            continue;
         }
         ChangesCacheFile cacheFile = (ChangesCacheFile)cacheObject;
         if (cacheFile.getProvider() instanceof TFSCommittedChangesProvider) {
            cacheFile.delete();
            resetTfsCommittedCache(cacheFile);
         }
      }
   }

   private static void resetTfsCommittedCache(ChangesCacheFile cacheFile) {
      try {
         Method reset = ChangesCacheFile.class.getDeclaredMethod("reset");
         reset.setAccessible(true);
         reset.invoke(cacheFile);
      } catch (ReflectiveOperationException ignored) {
      } catch (RuntimeException ignored) {
      }
   }

   private void scheduleScrollListenerInstall(final int attemptsRemaining) {
      invokeLater(new Runnable() {
         public void run() {
            installScrollListener(attemptsRemaining);
         }
      });
   }

   private void installScrollListener(int attemptsRemaining) {
      if (!isSafe() || this.scrollPane != null) {
         return;
      }
      Tree tree = this.browser.getChangesTree();
      JScrollPane foundScrollPane = (JScrollPane)SwingUtilities.getAncestorOfClass(JScrollPane.class, tree);
      if (foundScrollPane == null) {
         if (attemptsRemaining > 0) {
            scheduleScrollListenerInstall(attemptsRemaining - 1);
         }
         return;
      }

      this.changesTree = tree;
      this.scrollPane = foundScrollPane;
      this.adjustmentListener = event -> maybeLoadOlderOnScroll();
      this.viewportListener = event -> maybeLoadOlderOnScroll();
      this.selectionListener = event -> releaseUnselectedDetailsCache();
      this.scrollPane.getVerticalScrollBar().addAdjustmentListener(this.adjustmentListener);
      this.scrollPane.getViewport().addChangeListener(this.viewportListener);
      this.changesTree.addTreeSelectionListener(this.selectionListener);
      maybeLoadOlderOnScroll();
   }

   private void releaseUnselectedDetailsCache() {
      if (!isSafe() || this.changesTree == null) {
         releaseSelectedDetailsCache(Collections.<TFSChangeList>emptySet());
         return;
      }
      Set<TFSChangeList> currentlySelected = currentSelectedTfsChangeLists();
      releaseSelectedDetailsCache(currentlySelected);
   }

   private Set<TFSChangeList> currentSelectedTfsChangeLists() {
      Set<TFSChangeList> result = new LinkedHashSet<TFSChangeList>();
      TreePath[] selectionPaths = this.changesTree.getSelectionPaths();
      if (selectionPaths == null) {
         return result;
      }
      for (TreePath selectionPath : selectionPaths) {
         Object lastComponent = selectionPath.getLastPathComponent();
         if (!(lastComponent instanceof DefaultMutableTreeNode)) {
            continue;
         }
         Object userObject = ((DefaultMutableTreeNode)lastComponent).getUserObject();
         if (userObject instanceof TFSChangeList) {
            result.add((TFSChangeList)userObject);
         }
      }
      return result;
   }

   private void releaseSelectedDetailsCache(Set<TFSChangeList> currentlySelected) {
      List<TFSChangeList> toRelease = new ArrayList<TFSChangeList>();
      for (TFSChangeList changeList : this.selectedDetailsCache) {
         if (!currentlySelected.contains(changeList)) {
            toRelease.add(changeList);
         }
      }
      for (TFSChangeList changeList : toRelease) {
         changeList.releaseTransientDetailsCache();
         this.selectedDetailsCache.remove(changeList);
      }
      this.selectedDetailsCache.addAll(currentlySelected);
   }

   private void maybeLoadOlderOnScroll() {
      if (!isSafe() || this.loadingOlder || this.exhausted || this.scrollPane == null) {
         return;
      }
      JScrollBar verticalBar = this.scrollPane.getVerticalScrollBar();
      int remaining = verticalBar.getMaximum() - (verticalBar.getValue() + verticalBar.getVisibleAmount());
      if (remaining <= SCROLL_THRESHOLD_PIXELS) {
         loadOlderPage();
      }
   }

   private void loadOlderPage() {
      if (!isSafe() || this.loadingOlder || this.exhausted) {
         return;
      }
      this.loadingOlder = true;
      this.browser.setLoading(true);
      Application application = ApplicationManager.getApplication();
      if (application == null) {
         finishOlderLoad(OlderPage.empty(false), false);
         return;
      }

      application.executeOnPooledThread(new Runnable() {
         public void run() {
            OlderPage page = OlderPage.empty(false);
            boolean failed = false;
            try {
               page = loadOlderPageInBackground();
            } catch (ProcessCanceledException e) {
               failed = true;
            } catch (VcsException e) {
               failed = true;
            } catch (IOException e) {
               failed = true;
            } catch (RuntimeException e) {
               failed = true;
            }

            final OlderPage loadedPage = page;
            final boolean loadFailed = failed;
            invokeLater(new Runnable() {
               public void run() {
                  finishOlderLoad(loadedPage, loadFailed);
               }
            });
         }
      });
   }

   private OlderPage loadOlderPageInBackground() throws VcsException, IOException {
      CommittedChangesCache cache = CommittedChangesCache.getInstance(this.project);
      Collection cacheFiles = cache.getCachesHolder().getAllCaches();
      if (cacheFiles.isEmpty()) {
         return OlderPage.empty(false);
      }

      List<CommittedChangeList> collected = new ArrayList<CommittedChangeList>();
      Set<Long> seenChangesets = new HashSet<Long>();
      boolean attemptedOlderQuery = false;
      int remaining = TFSCommittedChangesProvider.DEFAULT_REPOSITORY_QUERY_LIMIT;

      for (Object cacheObject : cacheFiles) {
         if (!isSafe()) {
            return OlderPage.empty(false);
         }
         if (remaining <= 0) {
            break;
         }
         if (!(cacheObject instanceof ChangesCacheFile)) {
            continue;
         }
         ChangesCacheFile cacheFile = (ChangesCacheFile)cacheObject;
         if (!(cacheFile.getProvider() instanceof TFSCommittedChangesProvider)) {
            continue;
         }

         RepositoryLocation cacheLocation = cacheFile.getLocation();
         if (cacheLocation == null) {
            continue;
         }
         String locationKey = cacheLocation.getKey();
         if (this.exhaustedLocations.contains(locationKey)) {
            continue;
         }

         Long cursor = this.nextBeforeByLocation.get(locationKey);
         if (cursor == null) {
            if (cacheFile.isEmpty()) {
               continue;
            }
            cursor = Long.valueOf(cacheFile.getFirstCachedChangelist());
         }

         if (cursor.longValue() <= 1L) {
            attemptedOlderQuery = true;
            this.exhaustedLocations.add(locationKey);
            continue;
         }

         ChangeBrowserSettings settings = this.provider.createDefaultSettings();
         settings.USE_CHANGE_BEFORE_FILTER = true;
         settings.CHANGE_BEFORE = String.valueOf(cursor.longValue() - 1L);

         attemptedOlderQuery = true;
         List changes = this.provider.getCommittedChanges(settings, cacheLocation, remaining);
         long minChangeset = Long.MAX_VALUE;
         for (Object changeObject : changes) {
            if (!(changeObject instanceof CommittedChangeList)) {
               continue;
            }
            CommittedChangeList changeList = (CommittedChangeList)changeObject;
            long number = changeList.getNumber();
            if (number > 0L) {
               minChangeset = Math.min(minChangeset, number);
               if (seenChangesets.add(Long.valueOf(number))) {
                  collected.add(changeList);
                  remaining--;
                  if (remaining <= 0) {
                     break;
                  }
               }
            }
         }

         if (minChangeset == Long.MAX_VALUE) {
            this.exhaustedLocations.add(locationKey);
         } else {
            this.nextBeforeByLocation.put(locationKey, Long.valueOf(minChangeset));
         }
         if (remaining <= 0) {
            break;
         }
      }

      return new OlderPage(collected, attemptedOlderQuery && collected.isEmpty());
   }

   private void finishOlderLoad(OlderPage page, boolean failed) {
      this.loadingOlder = false;
      if (!isSafe()) {
         return;
      }
      if (!failed) {
         if (!page.changes.isEmpty()) {
            this.browser.append(page.changes);
            this.exhausted = false;
            scheduleLazyLoadCheck();
         } else if (page.exhausted) {
            this.exhausted = true;
         }
      }
      this.browser.setLoading(false);
   }

   private void scheduleLazyLoadCheck() {
      invokeLater(new Runnable() {
         public void run() {
            maybeLoadOlderOnScroll();
         }
      });
   }

   private void invokeLater(Runnable runnable) {
      invokeLater(this.project, runnable);
   }

   private static void invokeLater(Project project, Runnable runnable) {
      Application application = ApplicationManager.getApplication();
      if (application == null || application.isDisposed() || application.isDisposeInProgress()
          || project == null || project.isDisposed()) {
         return;
      }
      application.invokeLater(runnable, ModalityState.NON_MODAL, project.getDisposed());
   }

   private boolean isSafe() {
      return !this.disposed && isProjectSafe(this.project);
   }

   private static boolean isProjectSafe(Project project) {
      Application application = ApplicationManager.getApplication();
      return application != null
          && !application.isDisposed()
          && !application.isDisposeInProgress()
          && project != null
          && !project.isDisposed();
   }

   private static final class OlderPage {
      private final List<CommittedChangeList> changes;
      private final boolean exhausted;

      private OlderPage(List<CommittedChangeList> changes, boolean exhausted) {
         this.changes = changes;
         this.exhausted = exhausted;
      }

      private static OlderPage empty(boolean exhausted) {
         return new OlderPage(Collections.<CommittedChangeList>emptyList(), exhausted);
      }
   }
}
