package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.util.Pair;
import com.intellij.ui.DoubleClickListener;
import com.intellij.ui.table.TableView;
import com.intellij.util.ArrayUtilRt;
import com.intellij.util.ui.ColumnInfo;
import com.intellij.util.ui.ListTableModel;
import com.intellij.util.ui.UIUtil;
import java.awt.Color;
import java.awt.Component;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellRenderer;
import org.jdom.Element;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.checkin.CheckinPoliciesManager;
import org.jetbrains.tfsIntegration.checkin.DuplicatePolicyIdException;
import org.jetbrains.tfsIntegration.checkin.PolicyBase;
import org.jetbrains.tfsIntegration.checkin.StatefulPolicyDescriptor;
import org.jetbrains.tfsIntegration.checkin.StatefulPolicyParser;
import org.jetbrains.tfsIntegration.core.TFSBundle;
import org.jetbrains.tfsIntegration.core.TFSVcs;
import org.jetbrains.tfsIntegration.core.configuration.TfsCheckinPoliciesCompatibility;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlPath;

public class CheckInPoliciesForm {
   private final ColumnInfo[] COLUMNS;
   private JComboBox myProjectCombo;
   private JButton myAddButton;
   private JButton myEditButton;
   private TableView<Pair<StatefulPolicyDescriptor, Boolean>> myPoliciesTable;
   private JButton myRemoveButton;
   private JPanel myContentPane;
   private JCheckBox myTeampriseCheckBox;
   private JCheckBox myNonInstalledPoliciesCheckBox;
   private JCheckBox myTeamExplorerCheckBox;
   private JCheckBox myOverrideCheckBox;
   private final Project myProject;
   private final Map<String, CheckInPoliciesForm.ModifyableProjectEntry> myProjectToDescriptors;
   private static final CheckInPoliciesForm.MyRenderer NAME_RENDERER = new CheckInPoliciesForm.MyRenderer() {
      protected String getValue(StatefulPolicyDescriptor descriptor) {
         return descriptor.getType().getName();
      }
   };
   private static final CheckInPoliciesForm.MyRenderer DESCRIPTION_RENDERER = new CheckInPoliciesForm.MyRenderer() {
      protected String getValue(StatefulPolicyDescriptor descriptor) {
         return descriptor.getType().getDescription();
      }

      public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
         JLabel component = (JLabel)super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
         Pair<StatefulPolicyDescriptor, Boolean> item = (Pair)value;
         component.setToolTipText(this.getValue((StatefulPolicyDescriptor)item.first));
         return component;
      }
   };

   public CheckInPoliciesForm(Project project, Map<String, ManageWorkspacesForm.ProjectEntry> projectToDescriptors) {
      ColumnInfo[] var10001 = new ColumnInfo[3];
      this.$$$setupUI$$$();
      var10001[0] = new ColumnInfo<Pair<StatefulPolicyDescriptor, Boolean>, Boolean>("Enabled") {
         public Boolean valueOf(Pair<StatefulPolicyDescriptor, Boolean> item) {
            return ((StatefulPolicyDescriptor)item.first).isEnabled();
         }

         public Class getColumnClass() {
            return Boolean.class;
         }

         public int getWidth(JTable table) {
            return 60;
         }

         public boolean isCellEditable(Pair<StatefulPolicyDescriptor, Boolean> item) {
            return true;
         }

         public void setValue(Pair<StatefulPolicyDescriptor, Boolean> item, Boolean value) {
            ((StatefulPolicyDescriptor)item.first).setEnabled(value);
            ((CheckInPoliciesForm.ModifyableProjectEntry)CheckInPoliciesForm.this.myProjectToDescriptors.get(CheckInPoliciesForm.this.getSelectedProject())).isModified = true;
         }
      };
      var10001[1] = new ColumnInfo<Pair<StatefulPolicyDescriptor, Boolean>, Pair<StatefulPolicyDescriptor, Boolean>>("Policy Type") {
         public Pair<StatefulPolicyDescriptor, Boolean> valueOf(Pair<StatefulPolicyDescriptor, Boolean> item) {
            return item;
         }

         public TableCellRenderer getRenderer(Pair<StatefulPolicyDescriptor, Boolean> item) {
            return CheckInPoliciesForm.NAME_RENDERER;
         }
      };
      var10001[2] = new ColumnInfo<Pair<StatefulPolicyDescriptor, Boolean>, Pair<StatefulPolicyDescriptor, Boolean>>("Description") {
         public Pair<StatefulPolicyDescriptor, Boolean> valueOf(Pair<StatefulPolicyDescriptor, Boolean> item) {
            return item;
         }

         public TableCellRenderer getRenderer(Pair<StatefulPolicyDescriptor, Boolean> item) {
            return CheckInPoliciesForm.DESCRIPTION_RENDERER;
         }
      };
      this.COLUMNS = var10001;
      this.myProject = project;
      this.myProjectToDescriptors = new HashMap(projectToDescriptors.size());
      Iterator var3 = projectToDescriptors.entrySet().iterator();

      while(var3.hasNext()) {
         Entry<String, ManageWorkspacesForm.ProjectEntry> e = (Entry)var3.next();
         this.myProjectToDescriptors.put(e.getKey(), new CheckInPoliciesForm.ModifyableProjectEntry(new CheckInPoliciesForm.ModifyableProjectEntry((ManageWorkspacesForm.ProjectEntry)e.getValue())));
      }

      this.myProjectCombo.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            CheckInPoliciesForm.this.updateTable();
            CheckInPoliciesForm.this.updateCheckboxes();
         }
      });
      this.myPoliciesTable.getSelectionModel().addListSelectionListener(new ListSelectionListener() {
         public void valueChanged(ListSelectionEvent e) {
            CheckInPoliciesForm.this.updateButtons();
         }
      });
      List<String> projects = new ArrayList(this.myProjectToDescriptors.keySet());
      Collections.sort(projects, (s1, s2) -> {
         return s1.compareTo(s2);
      });
      this.myProjectCombo.setModel(new DefaultComboBoxModel(ArrayUtilRt.toStringArray(projects)));
      this.myProjectCombo.setRenderer(new DefaultListCellRenderer() {
         public Component getListCellRendererComponent(JList list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
            JLabel component = (JLabel)super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            String path = (String)value;
            component.setText(VersionControlPath.getTeamProject(path));
            return component;
         }
      });
      this.myPoliciesTable.setModelAndUpdateColumns(new ListTableModel(this.COLUMNS));
      this.myEditButton.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            StatefulPolicyDescriptor descriptor = CheckInPoliciesForm.this.getSelectedDescriptor();
            CheckInPoliciesForm.this.editPolicy(descriptor);
         }
      });
      this.myRemoveButton.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            StatefulPolicyDescriptor descriptor = CheckInPoliciesForm.this.getSelectedDescriptor();
            String message = MessageFormat.format("Are you sure to remove checkin policy ''{0}''?", descriptor.getType().getName());
            if (Messages.showOkCancelDialog(CheckInPoliciesForm.this.myProject, message, "Remove Checkin Policy", Messages.getQuestionIcon()) == 0) {
               CheckInPoliciesForm.ModifyableProjectEntry projectEntry = (CheckInPoliciesForm.ModifyableProjectEntry)CheckInPoliciesForm.this.myProjectToDescriptors.get(CheckInPoliciesForm.this.getSelectedProject());
               projectEntry.descriptors.remove(descriptor);
               projectEntry.isModified = true;
               CheckInPoliciesForm.this.updateTable();
               CheckInPoliciesForm.this.updateButtons();
            }

         }
      });
      this.myAddButton.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            CheckInPoliciesForm.ModifyableProjectEntry projectEntry = (CheckInPoliciesForm.ModifyableProjectEntry)CheckInPoliciesForm.this.myProjectToDescriptors.get(CheckInPoliciesForm.this.getSelectedProject());
            ArrayList policies = new ArrayList();

            PolicyBase installed;
            try {
               Iterator var4 = CheckinPoliciesManager.getInstalledPolicies().iterator();

               label38:
               while(var4.hasNext()) {
                  installed = (PolicyBase)var4.next();
                  if (!installed.canEdit()) {
                     Iterator var6 = projectEntry.descriptors.iterator();

                     while(var6.hasNext()) {
                        StatefulPolicyDescriptor descriptor = (StatefulPolicyDescriptor)var6.next();
                        if (descriptor.getType().equals(installed.getPolicyType())) {
                           continue label38;
                        }
                     }
                  }

                  policies.add(installed);
               }
            } catch (DuplicatePolicyIdException var8) {
               String message = MessageFormat.format("Several checkin policies with the same id found: ''{0}''.\nPlease review your extensions.", var8.getDuplicateId());
               Messages.showErrorDialog(CheckInPoliciesForm.this.myProject, message, "Add Checkin Policy");
               return;
            }

            ChooseCheckinPolicyDialog d = new ChooseCheckinPolicyDialog(CheckInPoliciesForm.this.myProject, policies);
            if (d.showAndGet()) {
               installed = d.getSelectedPolicy();
               StatefulPolicyDescriptor newDescriptor = new StatefulPolicyDescriptor(installed.getPolicyType(), true, StatefulPolicyParser.createEmptyConfiguration(), Collections.emptyList(), "0", (String)null);
               if (CheckInPoliciesForm.this.editPolicy(newDescriptor)) {
                  projectEntry.descriptors.add(newDescriptor);
                  projectEntry.isModified = true;
                  CheckInPoliciesForm.this.updateTable();
                  int index = projectEntry.descriptors.size() - 1;
                  CheckInPoliciesForm.this.myPoliciesTable.getSelectionModel().setSelectionInterval(index, index);
                  CheckInPoliciesForm.this.updateButtons();
               }
            }
         }
      });
      (new DoubleClickListener() {
         protected boolean onDoubleClick(MouseEvent e) {
            StatefulPolicyDescriptor descriptor = CheckInPoliciesForm.this.getSelectedDescriptor();
            if (descriptor != null) {
               CheckInPoliciesForm.this.editPolicy(descriptor);
            }

            return true;
         }
      }).installOn(this.myPoliciesTable);
      this.myTeampriseCheckBox.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            CheckInPoliciesForm.ModifyableProjectEntry entry = (CheckInPoliciesForm.ModifyableProjectEntry)CheckInPoliciesForm.this.myProjectToDescriptors.get(CheckInPoliciesForm.this.getSelectedProject());
            entry.policiesCompatibilityOverride.teamprise = CheckInPoliciesForm.this.myTeampriseCheckBox.isSelected();
            entry.isModified = true;
         }
      });
      this.myTeamExplorerCheckBox.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            CheckInPoliciesForm.ModifyableProjectEntry entry = (CheckInPoliciesForm.ModifyableProjectEntry)CheckInPoliciesForm.this.myProjectToDescriptors.get(CheckInPoliciesForm.this.getSelectedProject());
            entry.policiesCompatibilityOverride.teamExplorer = CheckInPoliciesForm.this.myTeamExplorerCheckBox.isSelected();
            entry.isModified = true;
         }
      });
      this.myNonInstalledPoliciesCheckBox.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            CheckInPoliciesForm.ModifyableProjectEntry entry = (CheckInPoliciesForm.ModifyableProjectEntry)CheckInPoliciesForm.this.myProjectToDescriptors.get(CheckInPoliciesForm.this.getSelectedProject());
            entry.policiesCompatibilityOverride.nonInstalled = CheckInPoliciesForm.this.myNonInstalledPoliciesCheckBox.isSelected();
            entry.isModified = true;
         }
      });
      this.myOverrideCheckBox.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            CheckInPoliciesForm.ModifyableProjectEntry entry = (CheckInPoliciesForm.ModifyableProjectEntry)CheckInPoliciesForm.this.myProjectToDescriptors.get(CheckInPoliciesForm.this.getSelectedProject());
            if (CheckInPoliciesForm.this.myOverrideCheckBox.isSelected()) {
               entry.policiesCompatibilityOverride = new TfsCheckinPoliciesCompatibility(false, false, false);
            } else {
               entry.policiesCompatibilityOverride = null;
            }

            CheckInPoliciesForm.this.updateCheckboxes();
            entry.isModified = true;
         }
      });
      ActionListener l = new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            boolean b = CheckInPoliciesForm.this.myTeamExplorerCheckBox.isSelected() || CheckInPoliciesForm.this.myTeampriseCheckBox.isSelected();
            CheckInPoliciesForm.this.myNonInstalledPoliciesCheckBox.setEnabled(b);
            if (!b) {
               CheckInPoliciesForm.this.myNonInstalledPoliciesCheckBox.setSelected(false);
               ((CheckInPoliciesForm.ModifyableProjectEntry)CheckInPoliciesForm.this.myProjectToDescriptors.get(CheckInPoliciesForm.this.getSelectedProject())).policiesCompatibilityOverride.nonInstalled = false;
            }

         }
      };
      this.myTeamExplorerCheckBox.addActionListener(l);
      this.myTeampriseCheckBox.addActionListener(l);
      this.updateTable();
      this.updateCheckboxes();
      this.updateButtons();
   }

   private void updateCheckboxes() {
      CheckInPoliciesForm.ModifyableProjectEntry entry = (CheckInPoliciesForm.ModifyableProjectEntry)this.myProjectToDescriptors.get(this.getSelectedProject());
      this.myOverrideCheckBox.setText(TFSBundle.message("override.policies.compatibility.checkbox", VersionControlPath.getTeamProject(this.getSelectedProject())));
      this.myOverrideCheckBox.setSelected(entry.policiesCompatibilityOverride != null);
      this.updateSlaveCheckboxes(entry.policiesCompatibilityOverride);
   }

   private void updateSlaveCheckboxes(@Nullable TfsCheckinPoliciesCompatibility override) {
      if (override != null) {
         this.myTeampriseCheckBox.setEnabled(true);
         this.myTeampriseCheckBox.setSelected(override.teamprise);
         this.myTeamExplorerCheckBox.setEnabled(true);
         this.myTeamExplorerCheckBox.setSelected(override.teamExplorer);
         this.myNonInstalledPoliciesCheckBox.setSelected(override.nonInstalled);
         this.myNonInstalledPoliciesCheckBox.setEnabled(this.myTeamExplorerCheckBox.isSelected() || this.myTeampriseCheckBox.isSelected());
      } else {
         this.myOverrideCheckBox.setSelected(false);
         this.myTeampriseCheckBox.setSelected(false);
         this.myTeampriseCheckBox.setEnabled(false);
         this.myTeamExplorerCheckBox.setSelected(false);
         this.myTeamExplorerCheckBox.setEnabled(false);
         this.myNonInstalledPoliciesCheckBox.setSelected(false);
         this.myNonInstalledPoliciesCheckBox.setEnabled(false);
      }

   }

   private void updateButtons() {
      StatefulPolicyDescriptor descriptor = this.getSelectedDescriptor();
      if (descriptor == null) {
         this.myEditButton.setEnabled(false);
         this.myRemoveButton.setEnabled(false);
      } else {
         try {
            PolicyBase policy = CheckinPoliciesManager.find(descriptor.getType());
            this.myEditButton.setEnabled(policy != null && canEditSafe(policy));
            this.myRemoveButton.setEnabled(true);
         } catch (DuplicatePolicyIdException var3) {
            throw new RuntimeException(var3);
         }
      }

   }

   private void updateTable() {
      ArrayList list = new ArrayList(((CheckInPoliciesForm.ModifyableProjectEntry)this.myProjectToDescriptors.get(this.getSelectedProject())).descriptors.size());

      try {
         Iterator var2 = ((CheckInPoliciesForm.ModifyableProjectEntry)this.myProjectToDescriptors.get(this.getSelectedProject())).descriptors.iterator();

         while(var2.hasNext()) {
            StatefulPolicyDescriptor descriptor = (StatefulPolicyDescriptor)var2.next();
            list.add(Pair.create(descriptor, CheckinPoliciesManager.find(descriptor.getType()) != null));
         }
      } catch (DuplicatePolicyIdException var4) {
         throw new RuntimeException(var4);
      }

      ((ListTableModel)this.myPoliciesTable.getModel()).setItems(list);
   }

   private String getSelectedProject() {
      return (String)this.myProjectCombo.getSelectedItem();
   }

   @Nullable
   private StatefulPolicyDescriptor getSelectedDescriptor() {
      Pair<StatefulPolicyDescriptor, Boolean> selected = (Pair)this.myPoliciesTable.getSelectedObject();
      return (StatefulPolicyDescriptor)Pair.getFirst(selected);
   }

   public JComponent getContentPane() {
      return this.myContentPane;
   }

   private boolean editPolicy(StatefulPolicyDescriptor descriptor) {
      PolicyBase policy;
      try {
         policy = CheckinPoliciesManager.find(descriptor.getType());
      } catch (DuplicatePolicyIdException var10) {
         throw new RuntimeException(var10);
      }

      if (policy == null) {
         return false;
      } else if (!canEditSafe(policy)) {
         return true;
      } else {
         try {
            policy.loadState(descriptor.getConfiguration().clone());
         } catch (Throwable var9) {
            String message = MessageFormat.format("Cannot load state of checkin policy ''{0}'':\n{1}", descriptor.getType().getName(), var9.getMessage());
            Messages.showErrorDialog(this.myProject, message, "Edit Checkin Policy");
            return false;
         }

         boolean result;
         try {
            result = policy.edit(this.myProject);
         } catch (Throwable var8) {
            String message = MessageFormat.format("Cannot edit checkin policy ''{0}'':\n{1}", descriptor.getType().getName(), var8.getMessage());
            Messages.showErrorDialog(this.myProject, message, "Edit Checkin Policy");
            return false;
         }

         if (result) {
            Element configurationElement = StatefulPolicyParser.createEmptyConfiguration();

            try {
               policy.saveState(configurationElement);
               descriptor.setConfiguration(configurationElement);
               ((CheckInPoliciesForm.ModifyableProjectEntry)this.myProjectToDescriptors.get(this.getSelectedProject())).isModified = true;
            } catch (Throwable var7) {
               String message = MessageFormat.format("Cannot save state of checkin policy ''{0}'':\n{1}", descriptor.getType().getName(), var7.getMessage());
               Messages.showErrorDialog(this.myProject, message, "Edit Checkin Policy");
            }
         }

         return result;
      }
   }

   private static boolean canEditSafe(PolicyBase policy) {
      try {
         return policy.canEdit();
      } catch (Throwable var2) {
         TFSVcs.LOG.warn(var2);
         return false;
      }
   }

   public Map<String, ManageWorkspacesForm.ProjectEntry> getModifications() {
      Map<String, ManageWorkspacesForm.ProjectEntry> result = new HashMap();
      Iterator var2 = this.myProjectToDescriptors.entrySet().iterator();

      while(var2.hasNext()) {
         Entry<String, CheckInPoliciesForm.ModifyableProjectEntry> entry = (Entry)var2.next();
         if (((CheckInPoliciesForm.ModifyableProjectEntry)entry.getValue()).isModified) {
            result.put(entry.getKey(), entry.getValue());
         }
      }

      return result;
   }

   private abstract static class MyRenderer extends DefaultTableCellRenderer {
      private static final Color NOT_INSTALLED_POLICY_COLOR = UIUtil.getInactiveTextColor();

      private MyRenderer() {
      }

      public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
         JLabel component = (JLabel)super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
         Pair<StatefulPolicyDescriptor, Boolean> item = (Pair)value;
         component.setText(this.getValue((StatefulPolicyDescriptor)item.first));
         Color foreground;
         if (isSelected) {
            foreground = table.getSelectionForeground();
         } else {
            foreground = (Boolean)item.second ? table.getForeground() : NOT_INSTALLED_POLICY_COLOR;
         }

         component.setForeground(foreground);
         return component;
      }

      protected abstract String getValue(StatefulPolicyDescriptor var1);
   }

   private static class ModifyableProjectEntry extends ManageWorkspacesForm.ProjectEntry {
      public boolean isModified = false;

      ModifyableProjectEntry(ManageWorkspacesForm.ProjectEntry entry) {
         this.descriptors = entry.descriptors;
         this.policiesCompatibilityOverride = entry.policiesCompatibilityOverride;
      }
   }

   private void $$$setupUI$$$() {
      org.jetbrains.tfsIntegration.ui.UiDesignerFallback.setup(this);
   }
}
