package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import com.intellij.openapi.application.Application;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.util.EventDispatcher;
import com.intellij.util.ui.EmptyIcon;
import com.intellij.util.ui.UIUtil;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.util.EventListener;
import java.util.IdentityHashMap;
import java.util.Map;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.event.TreeExpansionEvent;
import javax.swing.event.TreeWillExpandListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerUiModel;

public final class CheckoutServerPathBrowserForm {
  private final CheckoutServerPathBrowserService service;
  private final CheckoutWorkspaceMappingResolver mappingResolver;
  private final EventDispatcher<Listener> dispatcher;
  private final JPanel contentPane;
  private final JTree tree;
  private final JLabel messageLabel;
  private final Map<DefaultMutableTreeNode, Boolean> loadedNodes;
  private final Map<DefaultMutableTreeNode, Boolean> loadingNodes;
  private CheckoutServerPathBrowserModel browserModel;
  private DefaultTreeModel treeModel;
  private CheckoutWorkspaceMappingResult mappingResult;

  public CheckoutServerPathBrowserForm() {
    this(new CheckoutServerPathBrowserService(), new CheckoutWorkspaceMappingResolver());
  }

  CheckoutServerPathBrowserForm(CheckoutWorkspaceMappingResolver mappingResolver) {
    this(new CheckoutServerPathBrowserService(), mappingResolver);
  }

  CheckoutServerPathBrowserForm(CheckoutServerPathBrowserService service) {
    this(service, new CheckoutWorkspaceMappingResolver());
  }

  CheckoutServerPathBrowserForm(CheckoutServerPathBrowserService service,
                                CheckoutWorkspaceMappingResolver mappingResolver) {
    this.service = service;
    this.mappingResolver = mappingResolver;
    this.dispatcher = EventDispatcher.create(Listener.class);
    this.contentPane = new JPanel(new BorderLayout(8, 8));
    this.tree = new JTree();
    this.messageLabel = new JLabel();
    this.loadedNodes = new IdentityHashMap<DefaultMutableTreeNode, Boolean>();
    this.loadingNodes = new IdentityHashMap<DefaultMutableTreeNode, Boolean>();
    buildUi();
  }

  public void initialize(TfsServerUiModel server, String initialPath) {
    this.browserModel = new CheckoutServerPathBrowserModel(server, service);
    this.loadedNodes.clear();
    this.loadingNodes.clear();
    DefaultMutableTreeNode root = new DefaultMutableTreeNode(CheckoutServerPathEntry.root());
    this.treeModel = new DefaultTreeModel(root);
    this.tree.setModel(treeModel);
    browserModel.setSelectedPath(initialPath == null ? "$/" : initialPath);
    loadChildrenAsync(root);
    expandRoot();
    selectPath(browserModel.getSelectedPath());
    updateMappingMessage();
  }

  public JComponent getContentPane() {
    return contentPane;
  }

  public JComponent getPreferredFocusedComponent() {
    return tree;
  }

  public void addListener(Listener listener) {
    dispatcher.addListener(listener);
  }

  public String getSelectedPath() {
    return browserModel == null ? null : browserModel.getSelectedPath();
  }

  public CheckoutWorkspaceMappingResult getMappingResult() {
    return mappingResult;
  }

  String getMessageText() {
    return messageLabel.getText();
  }

  CheckoutServerPathBrowserModel getBrowserModelForTest() {
    return browserModel;
  }

  private void buildUi() {
    JLabel intro = new JLabel(
        "<html>Browse TFVC server paths through read-only REST item listing. "
            + "This does not create workspaces, mappings, or download files.</html>");
    contentPane.add(intro, BorderLayout.NORTH);
    tree.setRootVisible(true);
    tree.setShowsRootHandles(true);
    tree.setPreferredSize(new Dimension(740, 260));
    tree.addTreeSelectionListener(e -> {
      Object value = selectedUserObject();
      if (value instanceof CheckoutServerPathEntry && browserModel != null) {
        browserModel.setSelectedPath(((CheckoutServerPathEntry)value).getPath());
        updateMappingMessage();
      }
      dispatcher.getMulticaster().selectionChanged();
    });
    tree.addTreeWillExpandListener(new TreeWillExpandListener() {
      @Override
      public void treeWillExpand(TreeExpansionEvent event) {
        Object component = event.getPath().getLastPathComponent();
        if (component instanceof DefaultMutableTreeNode) {
          loadChildrenAsync((DefaultMutableTreeNode)component);
        }
      }

      @Override
      public void treeWillCollapse(TreeExpansionEvent event) {
      }
    });
    contentPane.add(new JScrollPane(tree), BorderLayout.CENTER);
    messageLabel.setIcon(UIUtil.getBalloonWarningIcon());
    contentPane.add(messageLabel, BorderLayout.SOUTH);
  }

  private void loadChildrenAsync(final DefaultMutableTreeNode node) {
    if (browserModel == null || !(node.getUserObject() instanceof CheckoutServerPathEntry)) {
      return;
    }
    final CheckoutServerPathEntry entry = (CheckoutServerPathEntry)node.getUserObject();
    if (!entry.isFolder()
        || Boolean.TRUE.equals(loadedNodes.get(node))
        || Boolean.TRUE.equals(loadingNodes.get(node))) {
      return;
    }
    final CheckoutServerPathBrowserModel model = browserModel;
    loadingNodes.put(node, Boolean.TRUE);
    node.removeAllChildren();
    node.add(new DefaultMutableTreeNode("Loading..."));
    if (treeModel != null) {
      treeModel.nodeStructureChanged(node);
    }
    Runnable loader = new Runnable() {
      @Override
      public void run() {
        final CheckoutServerPathListResult result = model.loadChildren(entry.getPath());
        SwingUtilities.invokeLater(new Runnable() {
          @Override
          public void run() {
            applyLoadedChildren(model, node, entry, result);
          }
        });
      }
    };
    Application application = ApplicationManager.getApplication();
    if (application == null || application.isDisposed() || application.isDisposeInProgress()) {
      loader.run();
    } else {
      application.executeOnPooledThread(loader);
    }
  }

  private void applyLoadedChildren(CheckoutServerPathBrowserModel model,
                                   DefaultMutableTreeNode node,
                                   CheckoutServerPathEntry entry,
                                   CheckoutServerPathListResult result) {
    if (model != browserModel) {
      return;
    }
    loadingNodes.remove(node);
    node.removeAllChildren();
    if (result.isSuccess()) {
      for (CheckoutServerPathEntry child : result.getChildren()) {
        DefaultMutableTreeNode childNode = new DefaultMutableTreeNode(child);
        if (child.isFolder()) {
          childNode.add(new DefaultMutableTreeNode("Loading..."));
        }
        node.add(childNode);
      }
      node.setUserObject(entry);
      node.setAllowsChildren(true);
      loadedNodes.put(node, Boolean.TRUE);
      updateMappingMessage();
    } else {
      node.add(new DefaultMutableTreeNode(result.getMessage()));
      setMessage(result.getMessage(), true);
    }
    if (treeModel != null) {
      treeModel.nodeStructureChanged(node);
    }
  }

  private void expandRoot() {
    Object root = tree.getModel().getRoot();
    if (root instanceof DefaultMutableTreeNode) {
      tree.expandPath(new TreePath(((DefaultMutableTreeNode)root).getPath()));
    }
  }

  private void selectPath(String path) {
    DefaultMutableTreeNode root = (DefaultMutableTreeNode)tree.getModel().getRoot();
    DefaultMutableTreeNode node = findNode(root, CheckoutServerPathEntry.normalize(path));
    if (node == null) {
      node = root;
    }
    TreePath treePath = new TreePath(node.getPath());
    tree.setSelectionPath(treePath);
    tree.scrollPathToVisible(treePath);
  }

  private DefaultMutableTreeNode findNode(DefaultMutableTreeNode node, String path) {
    Object value = node.getUserObject();
    if (value instanceof CheckoutServerPathEntry
        && CheckoutServerPathEntry.normalize(((CheckoutServerPathEntry)value).getPath()).equalsIgnoreCase(path)) {
      return node;
    }
    for (int i = 0; i < node.getChildCount(); i++) {
      Object child = node.getChildAt(i);
      if (child instanceof DefaultMutableTreeNode) {
        DefaultMutableTreeNode found = findNode((DefaultMutableTreeNode)child, path);
        if (found != null) {
          return found;
        }
      }
    }
    return null;
  }

  private Object selectedUserObject() {
    TreePath selection = tree.getSelectionPath();
    if (selection == null) {
      return null;
    }
    Object component = selection.getLastPathComponent();
    return component instanceof DefaultMutableTreeNode ? ((DefaultMutableTreeNode)component).getUserObject() : null;
  }

  private void updateMappingMessage() {
    if (browserModel == null || browserModel.getSelectedPath() == null) {
      mappingResult = null;
      setMessage(CheckoutRestUnsupportedMessages.WORKSPACE_MAPPING_UNAVAILABLE, true);
      return;
    }
    CheckoutServerPathListResult lastListResult = browserModel.getLastResult();
    if (lastListResult != null && !lastListResult.isSuccess()) {
      mappingResult = null;
      setMessage(lastListResult.getMessage(), true);
      return;
    }
    mappingResult = mappingResolver.resolve(browserModel.getSelectedPath());
    setMessage(mappingResult.getMessage(), !mappingResult.isKnown());
  }

  private void setMessage(String text, boolean error) {
    messageLabel.setText(text);
    messageLabel.setVisible(text != null && !text.isEmpty());
    messageLabel.setIcon(error
        ? UIUtil.getBalloonWarningIcon()
        : EmptyIcon.create(0, UIUtil.getBalloonWarningIcon().getIconHeight()));
  }

  public interface Listener extends EventListener {
    void selectionChanged();
  }
}
