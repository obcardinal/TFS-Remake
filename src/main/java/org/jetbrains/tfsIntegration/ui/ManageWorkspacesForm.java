package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.util.Comparing;
import com.intellij.openapi.vcs.VcsException;
import com.intellij.ui.DoubleClickListener;
import com.intellij.util.EventDispatcher;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Annotation;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Item;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EventListener;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import javax.swing.tree.DefaultMutableTreeNode;
import org.jdom.JDOMException;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.checkin.CheckinPoliciesManager;
import org.jetbrains.tfsIntegration.checkin.DuplicatePolicyIdException;
import org.jetbrains.tfsIntegration.checkin.PolicyParseException;
import org.jetbrains.tfsIntegration.checkin.StatefulPolicyDescriptor;
import org.jetbrains.tfsIntegration.checkin.StatefulPolicyParser;
import org.jetbrains.tfsIntegration.config.TfsServerConnectionHelper;
import org.jetbrains.tfsIntegration.core.TFSBundle;
import org.jetbrains.tfsIntegration.core.configuration.TFSConfigurationManager;
import org.jetbrains.tfsIntegration.core.configuration.TfsCheckinPoliciesCompatibility;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.core.tfs.TfsExecutionUtil;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.Workstation;
import org.jetbrains.tfsIntegration.exceptions.OperationFailedException;
import org.jetbrains.tfsIntegration.exceptions.TfsException;
import org.jetbrains.tfsIntegration.exceptions.UserCancelledException;
import org.jetbrains.tfsIntegration.exceptions.WorkspaceNotFoundException;
import org.jetbrains.tfsIntegration.ui.treetable.CellRenderer;
import org.jetbrains.tfsIntegration.ui.treetable.ContentProvider;
import org.jetbrains.tfsIntegration.ui.treetable.CustomTreeTable;
import org.jetbrains.tfsIntegration.ui.treetable.TreeTableColumn;
import org.jetbrains.tfsIntegration.webservice.TfsRequestManager;

public class ManageWorkspacesForm {
   private static final TreeTableColumn<Object> COLUMN_SERVER_WORKSPACE = new TreeTableColumn<Object>("Server / workspace", 200) {
      public String getPresentableString(Object value) {
         if (value instanceof ServerInfo) {
            ServerInfo server = (ServerInfo)value;
            return server.getQualifiedUsername() != null ? MessageFormat.format("{0} [{1}]", server.getPresentableUri(), server.getQualifiedUsername()) : server.getPresentableUri();
         } else {
            return value instanceof WorkspaceInfo ? ((WorkspaceInfo)value).getName() : "";
         }
      }
   };
   private static final TreeTableColumn<Object> COLUMN_SERVER = new TreeTableColumn<Object>("Server", 200) {
      public String getPresentableString(Object value) {
         if (value instanceof ServerInfo) {
            ServerInfo server = (ServerInfo)value;
            return server.getQualifiedUsername() != null ? MessageFormat.format("{0} [{1}]", server.getPresentableUri(), server.getQualifiedUsername()) : server.getPresentableUri();
         } else {
            return "";
         }
      }
   };
   private static final TreeTableColumn<Object> COLUMN_COMMENT = new TreeTableColumn<Object>("Workspace comment", 100) {
      public String getPresentableString(Object value) {
         return value instanceof WorkspaceInfo ? ((WorkspaceInfo)value).getComment() : "";
      }
   };
   private JPanel myContentPane;
   private JButton myAddServerButton;
   private JButton myRemoveServerButton;
   private JButton myProxySettingsButton;
   private JButton myCreateWorkspaceButton;
   private JButton myEditWorkspaceButton;
   private JButton myDeleteWorkspaceButton;
   private CustomTreeTable<Object> myTable;
   private JPanel myWorkspacesPanel;
   private JButton myCheckInPoliciesButton;
   private JButton myReloadWorkspacesButton;
   private final Project myProject;
   private boolean myShowWorkspaces = true;
   private final EventDispatcher<ManageWorkspacesForm.Listener> myEventDispatcher;
   private final ListSelectionListener mySelectionListener;
   private final ContentProvider<Object> myContentProvider;

   public ManageWorkspacesForm(Project project, boolean editPoliciesButtonVisible) {
      this.$$$setupUI$$$();
      this.myEventDispatcher = EventDispatcher.create(ManageWorkspacesForm.Listener.class);
      this.mySelectionListener = new ListSelectionListener() {
         public void valueChanged(ListSelectionEvent e) {
            ManageWorkspacesForm.this.updateButtons();
            ((ManageWorkspacesForm.Listener)ManageWorkspacesForm.this.myEventDispatcher.getMulticaster()).selectionChanged();
         }
      };
      this.myContentProvider = new ContentProvider<Object>() {
         public Collection<?> getRoots() {
            List<ServerInfo> servers = new ArrayList(Workstation.getInstance().getServers());
            Collections.sort(servers, (s1, s2) -> {
               return s1.getPresentableUri().compareTo(s2.getPresentableUri());
            });
            return servers;
         }

         public Collection<?> getChildren(@NotNull Object parent) {
            if (parent == null) {
               $$$reportNull$$$0(0);
            }

            if (parent instanceof ServerInfo && ManageWorkspacesForm.this.myShowWorkspaces) {
               List<WorkspaceInfo> workspaces = new ArrayList(((ServerInfo)parent).getWorkspacesForCurrentOwnerAndComputer());
               Collections.sort(workspaces, (o1, o2) -> {
                  return o1.getName().compareTo(o2.getName());
               });
               return workspaces;
            } else {
               return Collections.emptyList();
            }
         }
      };
      this.myProject = project;
      this.myAddServerButton.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            ManageWorkspacesForm.this.addServer();
         }
      });
      this.myRemoveServerButton.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            ManageWorkspacesForm.this.removeServer(ManageWorkspacesForm.this.getSelectedServer());
         }
      });
      this.myProxySettingsButton.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            ManageWorkspacesForm.this.changeProxySettings(ManageWorkspacesForm.this.getSelectedServer());
         }
      });
      this.myCreateWorkspaceButton.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            ServerInfo server = ManageWorkspacesForm.this.getSelectedServer();
            if (server == null) {
               server = ManageWorkspacesForm.this.getSelectedWorkspace().getServer();
            }

            ManageWorkspacesForm.this.createWorkspace(server);
         }
      });
      this.myEditWorkspaceButton.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            ManageWorkspacesForm.this.editWorkspace(ManageWorkspacesForm.this.getSelectedWorkspace());
         }
      });
      this.myDeleteWorkspaceButton.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            ManageWorkspacesForm.this.deleteWorkspace(ManageWorkspacesForm.this.getSelectedWorkspace());
         }
      });
      this.myCheckInPoliciesButton.setVisible(editPoliciesButtonVisible);
      this.myCheckInPoliciesButton.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            ManageWorkspacesForm.this.configureCheckinPolicies();
         }
      });
      this.myReloadWorkspacesButton.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            ManageWorkspacesForm.this.reloadWorkspaces(ManageWorkspacesForm.this.getSelectedServer());
         }
      });
      this.updateButtons();
   }

   private void reloadWorkspaces(ServerInfo server) {
      try {
         Object selection = this.getSelectedObject();
         server.refreshWorkspacesForCurrentOwnerAndComputer(this.myContentPane, true);
         this.updateControls(selection);
      } catch (UserCancelledException var3) {
         ;
      } catch (TfsException var4) {
         Messages.showErrorDialog(this.myContentPane, var4.getMessage(), TFSBundle.message("reload.workspaces.title"));
      }

   }

   private void createUIComponents() {
      this.myTable = new CustomTreeTable(new ManageWorkspacesForm.CellRendererImpl(), false, true);
      this.myTable.getSelectionModel().setSelectionMode(0);
      (new DoubleClickListener() {
         protected boolean onDoubleClick(MouseEvent event) {
            WorkspaceInfo workspace = ManageWorkspacesForm.this.getSelectedWorkspace();
            if (workspace != null) {
               ManageWorkspacesForm.this.editWorkspace(workspace);
               return true;
            } else {
               return false;
            }
         }
      }).installOn(this.myTable);
   }

   public void setShowWorkspaces(boolean showWorkspaces) {
      this.myShowWorkspaces = showWorkspaces;
      this.myWorkspacesPanel.setVisible(this.myShowWorkspaces);
      this.myReloadWorkspacesButton.setVisible(this.myShowWorkspaces);
      List<TreeTableColumn<Object>> columns = this.myShowWorkspaces ? Arrays.asList(COLUMN_SERVER_WORKSPACE, COLUMN_COMMENT) : Collections.singletonList(COLUMN_SERVER);
      this.myTable.initialize(columns, this.myContentProvider);
      this.myTable.getSelectionModel().addListSelectionListener(this.mySelectionListener);
      this.myTable.expandAll();
   }

   private void updateControls(Object selectedServerOrWorkspace) {
      this.myTable.updateContent();
      this.myTable.getSelectionModel().addListSelectionListener(this.mySelectionListener);
      this.myTable.expandAll();
      Object newSelection = null;

      for(int i = 0; i < this.myTable.getModel().getRowCount(); ++i) {
         Object o = ((DefaultMutableTreeNode)this.myTable.getModel().getValueAt(i, 0)).getUserObject();
         if (Comparing.equal(o, selectedServerOrWorkspace)) {
            newSelection = o;
            break;
         }

         if (selectedServerOrWorkspace instanceof WorkspaceInfo) {
            WorkspaceInfo selectedWorkspace = (WorkspaceInfo)selectedServerOrWorkspace;
            if (selectedWorkspace.getServer().equals(o)) {
               newSelection = o;
            }

            if (o instanceof WorkspaceInfo) {
               WorkspaceInfo workspace = (WorkspaceInfo)o;
               if (selectedWorkspace.getName().equals(workspace.getName()) && selectedWorkspace.getOwnerName().equals(workspace.getOwnerName()) && selectedWorkspace.getServer().equals(workspace.getServer())) {
                  newSelection = o;
                  break;
               }
            }
         }
      }

      this.myTable.select(newSelection);
   }

   private void updateButtons() {
      ServerInfo selectedServer = this.getSelectedServer();
      WorkspaceInfo selectedWorkspace = this.getSelectedWorkspace();
      this.myRemoveServerButton.setEnabled(selectedServer != null);
      this.myProxySettingsButton.setEnabled(selectedServer != null);
      this.myCreateWorkspaceButton.setEnabled(selectedServer != null || selectedWorkspace != null);
      this.myEditWorkspaceButton.setEnabled(selectedWorkspace != null);
      this.myDeleteWorkspaceButton.setEnabled(selectedWorkspace != null);
      this.myCheckInPoliciesButton.setEnabled(selectedServer != null);
      this.myReloadWorkspacesButton.setEnabled(selectedServer != null);
   }

   private void addServer() {
      TfsServerConnectionHelper.AddServerResult result = TfsServerConnectionHelper.addServer(this.getContentPane());
      if (result != null) {
         if (result.workspacesLoadError != null) {
            Messages.showErrorDialog(this.myContentPane, TFSBundle.message("failed.to.load.workspaces", result.workspacesLoadError), TFSBundle.message("add.server.title"));
         }

         TFSConfigurationManager.getInstance().storeCredentials(result.uri, result.authorizedCredentials);
         ServerInfo newServer = new ServerInfo(result.uri, result.instanceId, result.workspaces, result.authorizedCredentials.getQualifiedUsername(), result.beans);
         Workstation.getInstance().addServer(newServer);
         List<WorkspaceInfo> workspaces = newServer.getWorkspacesForCurrentOwnerAndComputer();
         this.updateControls(workspaces.isEmpty() ? newServer : workspaces.iterator().next());
      }
   }

   private void removeServer(@NotNull ServerInfo server) {
      if (server == null) {
         $$$reportNull$$$0(0);
      }

      String warning = TFSBundle.message("remove.server.prompt", server.getPresentableUri());
      if (Messages.showYesNoDialog(this.myContentPane, warning, TFSBundle.message("remove.server.title"), Messages.getWarningIcon()) == 0) {
         Workstation.getInstance().removeServer(server);
         this.updateControls((Object)null);
      }

   }

   private void changeProxySettings(@NotNull ServerInfo server) {
      if (server == null) {
         $$$reportNull$$$0(1);
      }

      ProxySettingsDialog d = new ProxySettingsDialog(this.myProject, server.getUri());
      if (d.showAndGet()) {
         TFSConfigurationManager.getInstance().setProxyUri(server.getUri(), d.getProxyUri());
      }

   }

   private void createWorkspace(@NotNull ServerInfo server) {
      if (server == null) {
         $$$reportNull$$$0(2);
      }

      boolean update = false;
      if (TfsRequestManager.shouldShowLoginDialog(server.getUri())) {
         update = true;

         try {
            TfsServerConnectionHelper.ensureAuthenticated(this.myContentPane, server.getUri(), true);
         } catch (UserCancelledException var7) {
            return;
         } catch (TfsException var8) {
            Messages.showErrorDialog(this.getContentPane(), var8.getMessage(), TFSBundle.message("create.workspace"));
            return;
         }
      }

      WorkspaceDialog d = new WorkspaceDialog(this.myProject, server);
      if (d.showAndGet()) {
         try {
            WorkspaceInfo newWorkspace = new WorkspaceInfo(server, server.getQualifiedUsername(), Workstation.getComputerName());
            newWorkspace.setName(d.getWorkspaceName());
            newWorkspace.setLocation(d.getWorkspaceLocation());
            newWorkspace.setComment(d.getWorkspaceComment());
            newWorkspace.setWorkingFolders(d.getWorkingFolders());
            newWorkspace.saveToServer(this.myContentPane, (WorkspaceInfo)null);
            this.updateControls(newWorkspace);
            return;
         } catch (UserCancelledException var5) {
            ;
         } catch (TfsException var6) {
            Messages.showErrorDialog(this.myProject, var6.getMessage(), TFSBundle.message("create.workspace.title"));
         }
      }

      if (update) {
         this.updateControls((Object)null);
      }

   }

   private void editWorkspace(@NotNull WorkspaceInfo workspace) {
      if (workspace == null) {
         $$$reportNull$$$0(3);
      }

      try {
         workspace.loadFromServer(this.myContentPane, true);
      } catch (WorkspaceNotFoundException var9) {
         Messages.showErrorDialog(this.myProject, var9.getMessage(), TFSBundle.message("edit.workspace.title"));

         try {
            workspace.getServer().refreshWorkspacesForCurrentOwnerAndComputer(this.myContentPane, true);
            this.updateControls((Object)null);
         } catch (UserCancelledException var5) {
            ;
         } catch (TfsException var6) {
            Messages.showErrorDialog(this.myContentPane, var6.getMessage(), TFSBundle.message("reload.workspaces.title"));
         }

         return;
      } catch (UserCancelledException var10) {
         return;
      } catch (TfsException var11) {
         Messages.showErrorDialog(this.myProject, var11.getMessage(), TFSBundle.message("edit.workspace.title"));
         return;
      }

      WorkspaceInfo modifiedWorkspace = workspace.getCopy();
      WorkspaceDialog d = new WorkspaceDialog(this.myProject, modifiedWorkspace);
      if (d.showAndGet()) {
         modifiedWorkspace.setName(d.getWorkspaceName());
         modifiedWorkspace.setLocation(d.getWorkspaceLocation());
         modifiedWorkspace.setComment(d.getWorkspaceComment());
         modifiedWorkspace.setWorkingFolders(d.getWorkingFolders());

         try {
            modifiedWorkspace.saveToServer(this.myContentPane, workspace);
            this.updateControls(modifiedWorkspace);
         } catch (UserCancelledException var7) {
            ;
         } catch (TfsException var8) {
            Messages.showErrorDialog(this.myProject, var8.getMessage(), TFSBundle.message("save.workspace.title"));
         }
      }

   }

   private void deleteWorkspace(@NotNull WorkspaceInfo workspace) {
      if (workspace == null) {
         $$$reportNull$$$0(4);
      }

      if (Messages.showYesNoDialog(this.myContentPane, TFSBundle.message("delete.workspace.prompt", workspace.getName()), TFSBundle.message("delete.workspace.title"), Messages.getWarningIcon()) == 0) {
         try {
            workspace.getServer().deleteWorkspace(workspace, this.myContentPane, true);
            this.updateControls(workspace);
         } catch (UserCancelledException var3) {
            ;
         } catch (TfsException var4) {
            Messages.showErrorDialog(this.myProject, var4.getMessage(), TFSBundle.message("delete.workspace.title"));
         }

      }
   }

   @Nullable
   private Object getSelectedObject() {
      if (this.myTable.getSelectedRowCount() == 1) {
         Collection<Object> selection = this.myTable.getSelectedItems();
         if (selection.size() == 1) {
            return this.myTable.getSelectedItems().iterator().next();
         }
      }

      return null;
   }

   @Nullable
   public WorkspaceInfo getSelectedWorkspace() {
      Object selectedObject = this.getSelectedObject();
      return selectedObject instanceof WorkspaceInfo ? (WorkspaceInfo)selectedObject : null;
   }

   @Nullable
   public ServerInfo getSelectedServer() {
      Object selectedObject = this.getSelectedObject();
      if (selectedObject instanceof ServerInfo) {
         return (ServerInfo)selectedObject;
      } else {
         return selectedObject instanceof WorkspaceInfo ? ((WorkspaceInfo)selectedObject).getServer() : null;
      }
   }

   public void setSelectedWorkspace(WorkspaceInfo workspace) {
      this.myTable.select(workspace);
   }

   public void setSelectedServer(ServerInfo server) {
      this.myTable.select(server);
   }

   public void selectFirstServer() {
      Collection<?> servers = this.myContentProvider.getRoots();
      if (!servers.isEmpty()) {
         this.myTable.select(servers.iterator().next());
      }

   }

   public void selectFirstWorkspace() {
      Collection<?> servers = this.myContentProvider.getRoots();
      Iterator var2 = servers.iterator();

      while(var2.hasNext()) {
         Object server = var2.next();
         Collection<?> workspaces = this.myContentProvider.getChildren(server);
         if (!workspaces.isEmpty()) {
            this.myTable.select(workspaces.iterator().next());
            break;
         }
      }

   }

   public JComponent getContentPane() {
      return this.myContentPane;
   }

   public void addSelectionListener(ManageWorkspacesForm.Listener listener) {
      this.myEventDispatcher.addListener(listener);
   }

   private void configureCheckinPolicies() {
      try {
         CheckinPoliciesManager.getInstalledPolicies();
      } catch (DuplicatePolicyIdException var8) {
         String message = MessageFormat.format("Several checkin policies with the same id found: ''{0}''.\nPlease review your extensions.", var8.getDuplicateId());
         Messages.showErrorDialog(this.myProject, message, "Edit Checkin Policies");
         return;
      }

      final ServerInfo server = this.getSelectedServer();
      TfsExecutionUtil.Process<Map<String, ManageWorkspacesForm.ProjectEntry>> process = new TfsExecutionUtil.Process<Map<String, ManageWorkspacesForm.ProjectEntry>>() {
         public Map<String, ManageWorkspacesForm.ProjectEntry> run() throws TfsException, VcsException {
            Map<String, ManageWorkspacesForm.ProjectEntry> entries = new HashMap();
            List<Item> projectItems = server.getVCS().getChildItems("$/", true, ManageWorkspacesForm.this.myContentPane, (String)null);
            if (projectItems.isEmpty()) {
               throw new OperationFailedException("No team project found");
            } else {
               Item projectItem;
               ManageWorkspacesForm.ProjectEntry entry;
               for(Iterator var3 = projectItems.iterator(); var3.hasNext(); entries.put(projectItem.getItem(), entry)) {
                  projectItem = (Item)var3.next();
                  entry = new ManageWorkspacesForm.ProjectEntry();
                  Collection<Annotation> policiesAnnotations = server.getVCS().queryAnnotations("TeampriseCheckinPolicies", projectItem.getItem(), ManageWorkspacesForm.this.myContentPane, (String)null, true);
                  if (!policiesAnnotations.isEmpty()) {
                     try {
                        entry.descriptors = StatefulPolicyParser.parseDescriptors(((Annotation)policiesAnnotations.iterator().next()).getValue());
                     } catch (PolicyParseException var10) {
                        String message = MessageFormat.format("Cannot load checkin policies definitions:\n{0}", var10.getMessage());
                        throw new OperationFailedException(message);
                     }
                  }

                  Collection<Annotation> overridesAnnotations = server.getVCS().queryAnnotations("IntellijOverrides", projectItem.getItem(), ManageWorkspacesForm.this.myContentPane, (String)null, true);
                  if (!overridesAnnotations.isEmpty()) {
                     String messagex;
                     try {
                        entry.policiesCompatibilityOverride = TfsCheckinPoliciesCompatibility.fromOverridesAnnotationValue(((Annotation)overridesAnnotations.iterator().next()).getValue());
                     } catch (IOException var11) {
                        messagex = MessageFormat.format("Cannot load checkin policies overrides:\n{0}", var11.getMessage());
                        throw new OperationFailedException(messagex);
                     } catch (JDOMException var12) {
                        messagex = MessageFormat.format("Cannot load checkin policies overrides:\n{0}", var12.getMessage());
                        throw new OperationFailedException(messagex);
                     }
                  }
               }

               return entries;
            }
         }
      };
      TfsExecutionUtil.ResultWithError<Map<String, ManageWorkspacesForm.ProjectEntry>> loadResult = TfsExecutionUtil.executeInBackground("Loading Checkin Policies", this.myProject, process);
      if (!loadResult.cancelled && !loadResult.showDialogIfError("Configure Checkin Policies")) {
         Map<String, ManageWorkspacesForm.ProjectEntry> projectToDescriptors = (Map)loadResult.result;
         CheckInPoliciesDialog d = new CheckInPoliciesDialog(this.myProject, this.getSelectedServer(), projectToDescriptors);
         if (d.showAndGet()) {
            final Map<String, ManageWorkspacesForm.ProjectEntry> modifications = d.getModifications();
            if (!modifications.isEmpty()) {
               TfsExecutionUtil.ResultWithError<Void> saveResult = TfsExecutionUtil.executeInBackground("Saving Checkin Policies", this.myProject, new TfsExecutionUtil.VoidProcess() {
                  public void run() throws TfsException, VcsException {
                     Iterator var1 = modifications.entrySet().iterator();

                     while(var1.hasNext()) {
                        Entry<String, ManageWorkspacesForm.ProjectEntry> i = (Entry)var1.next();
                        server.getVCS().deleteAnnotation((String)i.getKey(), "TeampriseCheckinPolicies", ManageWorkspacesForm.this.myContentPane, (String)null);
                        server.getVCS().deleteAnnotation((String)i.getKey(), "IntellijOverrides", ManageWorkspacesForm.this.myContentPane, (String)null);
                        ManageWorkspacesForm.ProjectEntry entry = (ManageWorkspacesForm.ProjectEntry)i.getValue();
                        if (!entry.descriptors.isEmpty()) {
                           String annotationValue = StatefulPolicyParser.saveDescriptors(entry.descriptors);
                           server.getVCS().createAnnotation((String)i.getKey(), "TeampriseCheckinPolicies", annotationValue, ManageWorkspacesForm.this.myContentPane, (String)null);
                        }

                        if (entry.policiesCompatibilityOverride != null) {
                           server.getVCS().createAnnotation((String)i.getKey(), "IntellijOverrides", entry.policiesCompatibilityOverride.toOverridesAnnotationValue(), ManageWorkspacesForm.this.myContentPane, (String)null);
                        }
                     }

                  }
               });
               saveResult.showDialogIfError("Save Checkin Policies");
            }
         }

      }
   }

   public JComponent getPreferredFocusedComponent() {
      return this.myTable;
   }

   private static class CellRendererImpl extends CellRenderer<Object> {
      private CellRendererImpl() {
      }

      protected void render(CustomTreeTable<Object> treeTable, TreeTableColumn<Object> column, Object value, JLabel cell) {
         super.render(treeTable, column, value, cell);
         if (column == ManageWorkspacesForm.COLUMN_SERVER_WORKSPACE || column == ManageWorkspacesForm.COLUMN_SERVER) {
            if (value instanceof ServerInfo) {
               cell.setIcon(UiConstants.ICON_SERVER);
            } else if (value instanceof WorkspaceInfo) {
               cell.setIcon(UiConstants.ICON_FILE);
            }
         }

      }
   }

   public static class ProjectEntry {
      public List<StatefulPolicyDescriptor> descriptors = new ArrayList();
      @Nullable
      public TfsCheckinPoliciesCompatibility policiesCompatibilityOverride;

      public ProjectEntry() {
      }
   }

   public interface Listener extends EventListener {
      void selectionChanged();
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }

   private void $$$setupUI$$$() {
      org.jetbrains.tfsIntegration.ui.UiDesignerFallback.setup(this);
   }
}
