package org.jetbrains.tfsIntegration.ui;

import com.intellij.ide.util.treeView.AbstractTreeStructure;
import com.intellij.openapi.application.Application;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.util.ActionCallback;
import com.intellij.ui.treeStructure.SimpleNode;
import com.intellij.ui.treeStructure.SimpleTree;
import com.intellij.ui.treeStructure.SimpleTreeStructure;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.event.TreeExpansionEvent;
import javax.swing.event.TreeExpansionListener;
import javax.swing.event.TreeSelectionEvent;
import javax.swing.event.TreeSelectionListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeNode;

public class WorkItemQueriesTreeBuilder implements Disposable {
  private static final Object LOADING_CHILD = "Loading...";

  private final JTree myTree;
  private final TreeSelectionListener mySelectionListener;
  private final TreeExpansionListener myExpansionListener;
  private final Map<DefaultMutableTreeNode, LoadingState> myLoadingNodes =
      new IdentityHashMap<DefaultMutableTreeNode, LoadingState>();
  private SimpleTreeStructure myTreeStructure;
  private DefaultTreeModel myModel;
  private int myGeneration;
  private boolean mySuppressSelectionEvents;
  private boolean myDisposed;

  public WorkItemQueriesTreeBuilder(JTree tree, SimpleTreeStructure treeStructure) {
    this.myTree = requireTree(tree);
    this.mySelectionListener = new TreeSelectionListener() {
      public void valueChanged(TreeSelectionEvent event) {
        handleSelection(event);
      }
    };
    this.myExpansionListener = new TreeExpansionListener() {
      public void treeExpanded(TreeExpansionEvent event) {
        handleExpansion(event);
      }

      public void treeCollapsed(TreeExpansionEvent event) {
      }
    };
    this.myTree.addTreeSelectionListener(this.mySelectionListener);
    this.myTree.addTreeExpansionListener(this.myExpansionListener);
    setTreeStructure(requireTreeStructure(treeStructure));
  }

  public AbstractTreeStructure getTreeStructure() {
    return this.myTreeStructure;
  }

  public void setTreeStructure(SimpleTreeStructure treeStructure) {
    if (this.myDisposed) {
      return;
    }
    this.myGeneration++;
    this.myModel = null;
    cancelPendingLoads();
    this.myTreeStructure = requireTreeStructure(treeStructure);
    this.mySuppressSelectionEvents = true;
    try {
      this.myModel = new DefaultTreeModel(buildNode(this.myTreeStructure.getRootElement(), true));
      this.myTree.setModel(this.myModel);
      this.myTree.setRootVisible(false);
    } finally {
      this.mySuppressSelectionEvents = false;
    }
  }

  public ActionCallback queueUpdate() {
    final ActionCallback callback = new ActionCallback();
    runOnEdt(new Runnable() {
      public void run() {
        if (!myDisposed && myModel != null) {
          Object root = myModel.getRoot();
          if (root instanceof DefaultMutableTreeNode) {
            loadChildren((DefaultMutableTreeNode)root);
          }
        }
        callback.setDone();
      }
    });
    return callback;
  }

  public void expand(SimpleNode node, Runnable onDone) {
    if (!this.myDisposed && node != null && this.myModel != null) {
      TreePath path = findPath((DefaultMutableTreeNode)this.myModel.getRoot(), node);
      if (path != null) {
        Object last = path.getLastPathComponent();
        if (last instanceof DefaultMutableTreeNode) {
          final DefaultMutableTreeNode treeNode = (DefaultMutableTreeNode)last;
          if (hasLoadingChild(treeNode)) {
            loadChildrenAsync(treeNode, new Runnable() {
              public void run() {
                expandLoadedPath(treeNode, onDone);
              }
            });
            return;
          }
        }
        this.myTree.expandPath(path);
      }
    }
    if (onDone != null) {
      onDone.run();
    }
  }

  public void cleanUp() {
    this.mySuppressSelectionEvents = true;
    try {
      this.myTree.clearSelection();
    } finally {
      this.mySuppressSelectionEvents = false;
    }
  }

  public void dispose() {
    if (this.myDisposed) {
      return;
    }
    this.myDisposed = true;
    this.myGeneration++;
    cancelPendingLoads();
    this.myTree.removeTreeSelectionListener(this.mySelectionListener);
    this.myTree.removeTreeExpansionListener(this.myExpansionListener);
  }

  private void handleSelection(TreeSelectionEvent event) {
    if (this.myDisposed || this.mySuppressSelectionEvents || !(this.myTree instanceof SimpleTree)) {
      return;
    }
    TreePath path = event.getPath();
    if (path == null) {
      return;
    }
    if (!event.isAddedPath(path)) {
      return;
    }
    TreePath selectedPath = this.myTree.getSelectionPath();
    if (selectedPath == null || !selectedPath.equals(path)) {
      return;
    }
    Object component = path.getLastPathComponent();
    if (!(component instanceof DefaultMutableTreeNode)) {
      return;
    }
    Object userObject = ((DefaultMutableTreeNode)component).getUserObject();
    if (userObject instanceof NodePresentation) {
      ((NodePresentation)userObject).node.handleSelection((SimpleTree)this.myTree);
    }
  }

  private void handleExpansion(TreeExpansionEvent event) {
    if (this.myDisposed) {
      return;
    }
    Object component = event.getPath().getLastPathComponent();
    if (component instanceof DefaultMutableTreeNode) {
      loadChildrenIfNeeded((DefaultMutableTreeNode)component);
    }
  }

  private DefaultMutableTreeNode buildNode(Object element, boolean root) {
    DefaultMutableTreeNode treeNode = new DefaultMutableTreeNode(new NodePresentation(element));
    if (element instanceof SimpleNode) {
      SimpleNode node = (SimpleNode)element;
      if (!node.isAlwaysLeaf()) {
        if (root || !node.isAlwaysShowPlus()) {
          addChildren(treeNode, node);
        } else {
          treeNode.add(new DefaultMutableTreeNode(LOADING_CHILD));
        }
      }
    }
    return treeNode;
  }

  private void loadChildrenIfNeeded(DefaultMutableTreeNode treeNode) {
    if (hasLoadingChild(treeNode)) {
      loadChildrenAsync(treeNode, null);
    }
  }

  private void loadChildren(DefaultMutableTreeNode treeNode) {
    Object userObject = treeNode.getUserObject();
    if (!(userObject instanceof NodePresentation)) {
      return;
    }
    Object element = ((NodePresentation)userObject).element;
    if (!(element instanceof SimpleNode)) {
      return;
    }
    treeNode.removeAllChildren();
    addChildren(treeNode, (SimpleNode)element);
    if (this.myModel != null) {
      this.myModel.reload(treeNode);
    }
  }

  private void loadChildrenAsync(final DefaultMutableTreeNode treeNode, Runnable onDone) {
    if (this.myDisposed || this.myModel == null) {
      runCallback(onDone);
      return;
    }
    if (!SwingUtilities.isEventDispatchThread()) {
      final Runnable callback = onDone;
      SwingUtilities.invokeLater(new Runnable() {
        public void run() {
          loadChildrenAsync(treeNode, callback);
        }
      });
      return;
    }
    final Object userObject = treeNode.getUserObject();
    if (!(userObject instanceof NodePresentation)) {
      runCallback(onDone);
      return;
    }
    final Object element = ((NodePresentation)userObject).element;
    if (!(element instanceof SimpleNode)) {
      runCallback(onDone);
      return;
    }
    final DefaultTreeModel model = this.myModel;
    final int generation = this.myGeneration;
    LoadingState existing = this.myLoadingNodes.get(treeNode);
    if (existing != null && existing.isCurrent(model, generation)) {
      existing.addCallback(onDone);
      return;
    }
    final LoadingState loadingState = new LoadingState(model, generation);
    loadingState.addCallback(onDone);
    this.myLoadingNodes.put(treeNode, loadingState);
    Runnable loader = new Runnable() {
      public void run() {
        final DefaultMutableTreeNode loaded = new DefaultMutableTreeNode(userObject);
        addChildren(loaded, (SimpleNode)element);
        SwingUtilities.invokeLater(new Runnable() {
          public void run() {
            applyLoadedChildren(treeNode, loaded, model, generation);
          }
        });
      }
    };
    Application application = ApplicationManager.getApplication();
    if (application == null || application.isDisposed() || application.isDisposeInProgress()) {
      finishLoading(treeNode, loadingState);
    } else {
      application.executeOnPooledThread(loader);
    }
  }

  private void applyLoadedChildren(DefaultMutableTreeNode target,
                                   DefaultMutableTreeNode loaded,
                                   DefaultTreeModel model,
                                   int generation) {
    LoadingState loadingState = this.myLoadingNodes.get(target);
    if (this.myDisposed
        || loadingState == null
        || !loadingState.isCurrent(model, generation)
        || model != this.myModel
        || generation != this.myGeneration
        || !isNodeInModel(model, target)) {
      finishLoading(target, loadingState);
      return;
    }
    TreePath path = new TreePath(target.getPath());
    boolean wasExpanded = this.myTree.isExpanded(path);
    target.removeAllChildren();
    while (loaded.getChildCount() > 0) {
      target.add((DefaultMutableTreeNode)loaded.getChildAt(0));
    }
    model.reload(target);
    if (wasExpanded) {
      this.myTree.expandPath(path);
    }
    finishLoading(target, loadingState);
  }

  private void addChildren(DefaultMutableTreeNode treeNode, SimpleNode node) {
    SimpleNode[] children = node.getChildren();
    if (children == null) {
      return;
    }
    for (SimpleNode child : children) {
      treeNode.add(buildNode(child, false));
    }
  }

  private static boolean hasLoadingChild(DefaultMutableTreeNode treeNode) {
    return treeNode.getChildCount() == 1
        && ((DefaultMutableTreeNode)treeNode.getChildAt(0)).getUserObject() == LOADING_CHILD;
  }

  private TreePath findPath(DefaultMutableTreeNode treeNode, SimpleNode target) {
    Object userObject = treeNode.getUserObject();
    if (userObject instanceof NodePresentation) {
      Object element = ((NodePresentation)userObject).element;
      if (element == target || element.equals(target)) {
        return new TreePath(treeNode.getPath());
      }
    }
    Enumeration children = treeNode.children();
    while (children.hasMoreElements()) {
      Object child = children.nextElement();
      if (child instanceof DefaultMutableTreeNode) {
        TreePath path = findPath((DefaultMutableTreeNode)child, target);
        if (path != null) {
          return path;
        }
      }
    }
    return null;
  }

  private void expandLoadedPath(DefaultMutableTreeNode treeNode, Runnable onDone) {
    if (!this.myDisposed && this.myModel != null && isNodeInModel(this.myModel, treeNode)) {
      this.myTree.expandPath(new TreePath(treeNode.getPath()));
    }
    runCallback(onDone);
  }

  private void finishLoading(DefaultMutableTreeNode treeNode, LoadingState loadingState) {
    if (loadingState != null) {
      LoadingState current = this.myLoadingNodes.get(treeNode);
      if (current == loadingState) {
        this.myLoadingNodes.remove(treeNode);
      }
      runCallbacks(loadingState);
    }
  }

  private void cancelPendingLoads() {
    if (this.myLoadingNodes.isEmpty()) {
      return;
    }
    List<LoadingState> states = new ArrayList<LoadingState>(this.myLoadingNodes.values());
    this.myLoadingNodes.clear();
    for (LoadingState state : states) {
      runCallbacks(state);
    }
  }

  private void runCallbacks(LoadingState loadingState) {
    List<Runnable> callbacks = loadingState.drainCallbacks();
    for (Runnable callback : callbacks) {
      runCallback(callback);
    }
  }

  private static void runCallback(Runnable callback) {
    if (callback != null) {
      callback.run();
    }
  }

  private static boolean isNodeInModel(DefaultTreeModel model, DefaultMutableTreeNode target) {
    if (model == null || target == null) {
      return false;
    }
    Object root = model.getRoot();
    TreeNode current = target;
    while (current != null) {
      if (current == root) {
        return true;
      }
      current = current.getParent();
    }
    return false;
  }

  private static void runOnEdt(Runnable runnable) {
    if (SwingUtilities.isEventDispatchThread()) {
      runnable.run();
    } else {
      SwingUtilities.invokeLater(runnable);
    }
  }

  private static JTree requireTree(JTree tree) {
    if (tree == null) {
      throw new IllegalArgumentException(
          "Argument for @NotNull parameter 'tree' of org/jetbrains/tfsIntegration/ui/WorkItemQueriesTreeBuilder.<init> must not be null");
    }
    return tree;
  }

  private static SimpleTreeStructure requireTreeStructure(SimpleTreeStructure treeStructure) {
    if (treeStructure == null) {
      throw new IllegalArgumentException(
          "Argument for @NotNull parameter 'treeStructure' of org/jetbrains/tfsIntegration/ui/WorkItemQueriesTreeBuilder.<init> must not be null");
    }
    return treeStructure;
  }

  private static final class NodePresentation {
    private final Object element;
    private final SimpleNode node;

    private NodePresentation(Object element) {
      this.element = element;
      this.node = element instanceof SimpleNode ? (SimpleNode)element : null;
    }

    public String toString() {
      if (this.node == null) {
        return String.valueOf(this.element);
      }
      this.node.update();
      return this.node.toString();
    }
  }

  private static final class LoadingState {
    private final DefaultTreeModel model;
    private final int generation;
    private final List<Runnable> callbacks = new ArrayList<Runnable>();

    private LoadingState(DefaultTreeModel model, int generation) {
      this.model = model;
      this.generation = generation;
    }

    private boolean isCurrent(DefaultTreeModel model, int generation) {
      return this.model == model && this.generation == generation;
    }

    private void addCallback(Runnable callback) {
      if (callback != null) {
        this.callbacks.add(callback);
      }
    }

    private List<Runnable> drainCallbacks() {
      List<Runnable> result = new ArrayList<Runnable>(this.callbacks);
      this.callbacks.clear();
      return result;
    }
  }
}
