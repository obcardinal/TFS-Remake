package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.MultiLineLabelUI;
import com.intellij.openapi.util.Disposer;
import com.intellij.openapi.util.Pair;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.ui.DocumentAdapter;
import com.intellij.ui.DoubleClickListener;
import com.intellij.ui.table.TableView;
import com.intellij.util.ui.EmptyIcon;
import com.intellij.util.ui.UIUtil;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.table.JTableHeader;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.checkin.CheckinParameters;
import org.jetbrains.tfsIntegration.checkin.CheckinPoliciesManager;
import org.jetbrains.tfsIntegration.checkin.PolicyFailure;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;

public class CheckinParametersForm implements Disposable {
   private static final Color REQUIRED_BACKGROUND_COLOR = new Color(252, 248, 199);
   private static final Color NOT_INSTALLED_POLICY_COLOR = UIUtil.getInactiveTextColor();
   private static final Icon WARNING_ICON = UIUtil.getBalloonWarningIcon();
   private static final Icon ERROR_ICON = UIUtil.getBalloonErrorIcon();
   private static final Icon EMPTY_ICON;
   private JPanel myContentPane;
   private JComboBox myServersCombo;
   private JPanel myServerChooserPanel;
   private JTabbedPane myTabbedPane;
   private JPanel myNotesPanel;
   private JPanel myCheckinNotesTab;
   private JLabel myErrorLabel;
   private JPanel myWorkItemsTab;
   private JPanel myPoliciesTab;
   private TableView<PolicyWarningTableRow> myWarningsTable;
   private JButton myEvaluateButton;
   private WorkItemsPanel myWorkItemsPanel;
   private final CheckinParameters myState;
   private final Project myProject;
   private final List<PolicyFailure> myWarningPayloads = new ArrayList<PolicyFailure>();
   private PolicyWarningsTableModel myWarningsTableModel;

   public CheckinParametersForm(CheckinParameters state, Project project) {
      this.myProject = project;
      this.myState = state;
      this.createUIComponents();
      this.$$$setupUI$$$();
      this.ensureStandaloneLayout();
      this.myServersCombo.setRenderer(new DefaultListCellRenderer() {
         public Component getListCellRendererComponent(JList list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
            JLabel label = (JLabel)super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            if (value instanceof ServerInfo) {
               label.setText(((ServerInfo)value).getPresentableUri());
            }

            label.setIcon(UiConstants.ICON_SERVER);
            return label;
         }
      });
      this.myWarningsTableModel = new PolicyWarningsTableModel();
      this.myWarningsTable.setModelAndUpdateColumns(this.myWarningsTableModel);
      this.myWarningsTable.setTableHeader((JTableHeader)null);
      (new DoubleClickListener() {
         protected boolean onDoubleClick(MouseEvent e) {
            PolicyFailure failure = CheckinParametersForm.this.getSelectedWarningPayload();
            if (failure != null) {
               failure.activate(CheckinParametersForm.this.myProject);
            }

            return true;
         }
      }).installOn(this.myWarningsTable);
      this.myEvaluateButton.setEnabled(this.myState.evaluationEnabled() && this.myState.getPoliciesLoadError() == null);
      this.myEvaluateButton.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            CheckinParametersForm.this.evaluatePolicies();
         }
      });
      this.myServerChooserPanel.setVisible(this.myState.getServers().size() > 1);
      this.myServersCombo.setModel(new DefaultComboBoxModel(this.myState.getServers().toArray()));
      Pair<ServerInfo, ? extends Component> pair = this.getInitialSelectedTab();
      this.myServersCombo.setSelectedItem(pair.first);
      this.myTabbedPane.setSelectedIndex(this.myTabbedPane.indexOfComponent((Component)pair.second));
      this.myServersCombo.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            CheckinParametersForm.this.updateSelectedServerState(false);
         }
      });
      this.updateSelectedServerState(false);
   }

   public CheckinParameters getState() {
      return this.myState;
   }

   public Project getProject() {
      return this.myProject;
   }

   private void evaluatePolicies() {
      boolean completed = ProgressManager.getInstance().runProcessWithProgressSynchronously(() -> {
         ProgressIndicator pi = ProgressManager.getInstance().getProgressIndicator();
         pi.setIndeterminate(true);
         this.myState.evaluatePolicies(pi);
      }, "Evaluating Checkin Policies", true, this.myProject);
      if (completed) {
         this.updatePoliciesWarnings();
         this.updateErrorMessage(false);
      }

   }

   private void updatePoliciesWarnings() {
      List<PolicyFailure> failures = new ArrayList();
      if (!this.myState.evaluationEnabled()) {
         failures.add(new PolicyFailure(CheckinPoliciesManager.DUMMY_POLICY, "Evaluation of checkin policies was disabled", "Use Project Settings | TFS configuration settings to enable checkin policies evaluation"));
      } else if (this.myState.getPoliciesLoadError() != null) {
         failures.add(new PolicyFailure(CheckinPoliciesManager.DUMMY_POLICY, "Cannot load checkin policies definitions", this.myState.getPoliciesLoadError()));
      } else if (!this.myState.policiesEvaluated()) {
         failures.add(new PolicyFailure(CheckinPoliciesManager.DUMMY_POLICY, "Checkin policies were not evaluated") {
            public void activate(@NotNull Project project) {
               if (project == null) {
                  $$$reportNull$$$0(0);
               }

               CheckinParametersForm.this.evaluatePolicies();
            }
         });
      } else if (this.myState.getFailures(this.getSelectedServer()).isEmpty()) {
         failures.add(new PolicyFailure(CheckinPoliciesManager.DUMMY_POLICY, "All checkin policies are satisfied") {
            public void activate(@NotNull Project project) {
               if (project == null) {
                  $$$reportNull$$$0(0);
               }

            }
         });
      } else {
         failures.addAll(this.myState.getFailures(this.getSelectedServer()));
      }

      this.myWarningPayloads.clear();
      this.myWarningPayloads.addAll(failures);
      this.myWarningsTableModel.setRows(PolicyWarningTableRowMapper.fromPolicyFailures(this.myWarningPayloads));
   }

   private PolicyFailure getSelectedWarningPayload() {
      PolicyWarningTableRow row = this.myWarningsTable.getSelectedObject();
      if (row == null) {
         return null;
      }
      int payloadIndex = row.getPayloadIndex();
      if (payloadIndex < 0 || payloadIndex >= this.myWarningPayloads.size()) {
         return null;
      }
      return this.myWarningPayloads.get(payloadIndex);
   }

   private Pair<ServerInfo, ? extends Component> getInitialSelectedTab() {
      Iterator var1 = this.myState.getServers().iterator();

      ServerInfo server;
      do {
         if (!var1.hasNext()) {
            var1 = this.myState.getServers().iterator();

            do {
               if (!var1.hasNext()) {
                  return Pair.create(this.myState.getServers().get(0), this.myWorkItemsTab);
               }

               server = (ServerInfo)var1.next();
            } while(!this.myState.hasPolicyFailures(server));

            return Pair.create(server, this.myPoliciesTab);
         }

         server = (ServerInfo)var1.next();
      } while(!this.myState.hasEmptyNotes(server));

      return Pair.create(server, this.myCheckinNotesTab);
   }

   private void createUIComponents() {
      this.myWorkItemsPanel = new WorkItemsPanel(this);
      Disposer.register(this, this.myWorkItemsPanel);
      this.myErrorLabel = new JLabel() {
         public void updateUI() {
            this.setUI(new MultiLineLabelUI());
         }

         public Dimension getMinimumSize() {
            return this.getPreferredSize();
         }
      };
      this.myErrorLabel.setVerticalTextPosition(1);
   }

   private void ensureStandaloneLayout() {
      if (this.myContentPane.getComponentCount() > 0) {
         return;
      }

      this.myContentPane.setLayout(new java.awt.BorderLayout(0, 8));
      this.myServerChooserPanel.setLayout(new java.awt.BorderLayout(8, 0));
      this.myServerChooserPanel.add(new JLabel("Server:"), java.awt.BorderLayout.WEST);
      this.myServerChooserPanel.add(this.myServersCombo, java.awt.BorderLayout.CENTER);

      this.myNotesPanel.setLayout(new java.awt.GridBagLayout());
      this.myCheckinNotesTab.setLayout(new java.awt.BorderLayout());
      this.myCheckinNotesTab.add(new javax.swing.JScrollPane(this.myNotesPanel), java.awt.BorderLayout.CENTER);

      this.myWorkItemsTab.setLayout(new java.awt.BorderLayout());
      this.myWorkItemsTab.add(this.myWorkItemsPanel.getContentPane(), java.awt.BorderLayout.CENTER);

      this.myPoliciesTab.setLayout(new java.awt.BorderLayout());
      this.myPoliciesTab.add(new javax.swing.JScrollPane(this.myWarningsTable), java.awt.BorderLayout.CENTER);
      this.myPoliciesTab.add(this.myEvaluateButton, java.awt.BorderLayout.SOUTH);

      this.myTabbedPane.addTab("Check-in Notes", this.myCheckinNotesTab);
      this.myTabbedPane.addTab("Work Items", this.myWorkItemsTab);
      this.myTabbedPane.addTab("Check-in Policies", this.myPoliciesTab);

      this.myContentPane.add(this.myServerChooserPanel, java.awt.BorderLayout.NORTH);
      this.myContentPane.add(this.myTabbedPane, java.awt.BorderLayout.CENTER);
      this.myContentPane.add(this.myErrorLabel, java.awt.BorderLayout.SOUTH);
   }

   private void updateSelectedServerState(boolean evaluateNotes) {
      if (this.myWorkItemsPanel != null) {
         this.myWorkItemsPanel.update();
      }
      this.udpateCheckinNotes();
      this.updatePoliciesWarnings();
      this.updateErrorMessage(evaluateNotes);
   }

   public ServerInfo getSelectedServer() {
      return (ServerInfo)this.myServersCombo.getSelectedItem();
   }

   public JComponent getContentPane() {
      return this.myContentPane;
   }

   private void udpateCheckinNotes() {
      this.myNotesPanel.removeAll();
      List<CheckinParameters.CheckinNote> notes = this.myState.getCheckinNotes(this.getSelectedServer());
      Insets labelInsets = new Insets(0, 0, 5, 0);
      Insets fieldInsets = new Insets(0, 20, 10, 0);
      int i = 0;
      Iterator var5 = notes.iterator();

      while(var5.hasNext()) {
         final CheckinParameters.CheckinNote note = (CheckinParameters.CheckinNote)var5.next();
         String text = note.name + ":";
         if (note.required) {
            text = "<html><b>" + text + "</b></html>";
         }

         JLabel label = new JLabel(text);
         GridBagConstraints c = new GridBagConstraints(0, i++, 1, 1, 0.0D, 0.0D, 17, 0, labelInsets, 0, 0);
         this.myNotesPanel.add(label, c);
         final JTextField field = new JTextField(note.value);
         if (note.required) {
            field.setBackground(REQUIRED_BACKGROUND_COLOR);
         }

         c = new GridBagConstraints(0, i++, 1, 1, 0.0D, 0.0D, 18, 2, fieldInsets, 0, 0);
         this.myNotesPanel.add(field, c);
         field.getDocument().addDocumentListener(new DocumentAdapter() {
            protected void textChanged(@NotNull DocumentEvent e) {
               if (e == null) {
                  $$$reportNull$$$0(0);
               }

               note.value = field.getText();
               CheckinParametersForm.this.updateErrorMessage(true);
            }
         });
      }

      this.myNotesPanel.add(new JPanel(), new GridBagConstraints(0, i, 1, 1, 1.0D, 10.0D, 17, 3, labelInsets, 0, 0));
   }

   public void updateErrorMessage(boolean evaluateNotes) {
      if (evaluateNotes) {
         this.myState.validateNotes();
      }

      Icon icon = this.myState.hasPolicyFailures(this.getSelectedServer()) ? WARNING_ICON : EMPTY_ICON;
      this.myTabbedPane.setIconAt(this.myTabbedPane.indexOfComponent(this.myPoliciesTab), icon);
      icon = this.myState.hasEmptyNotes(this.getSelectedServer()) ? ERROR_ICON : EMPTY_ICON;
      this.myTabbedPane.setIconAt(this.myTabbedPane.indexOfComponent(this.myCheckinNotesTab), icon);
      Pair<String, CheckinParameters.Severity> message = this.myState.getValidationMessage(CheckinParameters.Severity.BOTH);
      this.myErrorLabel.setText((String)Pair.getFirst(message));
      this.myErrorLabel.setIcon(message == null ? null : (message.second == CheckinParameters.Severity.ERROR ? ERROR_ICON : WARNING_ICON));
   }

   public void dispose() {
   }

   static {
      EMPTY_ICON = EmptyIcon.create(0, WARNING_ICON.getIconHeight());
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }

   private void $$$setupUI$$$() {
      org.jetbrains.tfsIntegration.ui.UiDesignerFallback.setup(this);
   }
}
