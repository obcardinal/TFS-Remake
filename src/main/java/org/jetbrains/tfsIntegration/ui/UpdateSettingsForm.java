package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.options.ConfigurationException;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.wm.IdeFocusManager;
import com.intellij.ui.CollectionListModel;
import com.intellij.ui.TitledSeparator;
import com.intellij.ui.components.JBList;
import com.intellij.ui.components.JBScrollPane;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.core.ExternalTfvcUpdateSettings;
import org.jetbrains.tfsIntegration.core.TFSBundle;
import org.jetbrains.tfsIntegration.core.TFSProjectConfiguration;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.version.LatestVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.version.VersionSpecBase;

public class UpdateSettingsForm {
  private final Map<WorkspaceInfo, WorkspaceSettings> myWorkspaceSettings;
  private JPanel myPanel;
  private JCheckBox myRecursiveBox;
  private JList myWorkspacesList;
  private SelectRevisionForm mySelectRevisionForm;
  private JPanel myWorkspaceSettingsPanel;
  private final Project myProject;
  private WorkspaceInfo mySelectedWorkspace;
  private JCheckBox myExternalTfUpdateBox;
  private JTextField myExternalTfCommandField;

  public UpdateSettingsForm(
      final Project project,
      final String title,
      Map<WorkspaceInfo, WorkspaceSettings> workspaceSettings) {
    myProject = project;
    myWorkspaceSettings = workspaceSettings;
    setupUI();

    List<WorkspaceInfo> workspaces = new ArrayList<WorkspaceInfo>(myWorkspaceSettings.keySet());
    Collections.sort(
        workspaces,
        new Comparator<WorkspaceInfo>() {
          @Override
          public int compare(WorkspaceInfo o1, WorkspaceInfo o2) {
            return o1.getName().compareTo(o2.getName());
          }
        });
    myWorkspacesList.setModel(new CollectionListModel(workspaces));
    myWorkspacesList.getSelectionModel().setSelectionMode(0);
    myWorkspacesList.setCellRenderer(
        new DefaultListCellRenderer() {
          @Override
          public Component getListCellRendererComponent(
              JList list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
            Component component =
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            WorkspaceInfo workspace = (WorkspaceInfo) value;
            setText(
                MessageFormat.format(
                    "{0} [{1}]", workspace.getName(), workspace.getServer().getPresentableUri()));
            return component;
          }
        });
    myWorkspacesList.addListSelectionListener(
        new ListSelectionListener() {
          @Override
          public void valueChanged(ListSelectionEvent e) {
            try {
              applyCurrentValue();
            } catch (ConfigurationException ex) {
              Messages.showErrorDialog(project, ex.getMessage(), title);
            }

            mySelectedWorkspace = (WorkspaceInfo) myWorkspacesList.getSelectedValue();
            if (mySelectedWorkspace != null) {
              WorkspaceSettings workspaceSettings = myWorkspaceSettings.get(mySelectedWorkspace);
              mySelectRevisionForm.init(
                  project,
                  mySelectedWorkspace,
                  workspaceSettings.serverPath,
                  workspaceSettings.isDirectory);
              mySelectRevisionForm.setVersionSpec(workspaceSettings.version);
            } else {
              mySelectRevisionForm.disable();
            }
          }
        });

    if (workspaces.isEmpty()) {
      mySelectRevisionForm.disable();
    } else {
      myWorkspacesList.setSelectedIndex(0);
      IdeFocusManager.getGlobalInstance()
          .doWhenFocusSettlesDown(
              new Runnable() {
                @Override
                public void run() {
                  IdeFocusManager.getGlobalInstance().requestFocus(myWorkspacesList, true);
                }
              });
    }
  }

  private void applyCurrentValue() throws ConfigurationException {
    if (mySelectedWorkspace != null) {
      VersionSpecBase version = mySelectRevisionForm.getVersionSpec();
      if (version == null) {
        throw new ConfigurationException("Invalid version specified");
      }
      myWorkspaceSettings.get(mySelectedWorkspace).version = version;
    }
  }

  public void reset(TFSProjectConfiguration configuration) {
    myRecursiveBox.setSelected(configuration.getState().UPDATE_RECURSIVELY);
    myExternalTfUpdateBox.setSelected(ExternalTfvcUpdateSettings.isEnabled(myProject));
    myExternalTfCommandField.setText(ExternalTfvcUpdateSettings.getCommand(myProject));
    updateExternalTfCommandField();
    for (Map.Entry<WorkspaceInfo, WorkspaceSettings> entry : myWorkspaceSettings.entrySet()) {
      entry.getValue().version = configuration.getUpdateWorkspaceInfo(entry.getKey()).getVersion();
    }
  }

  public void apply(TFSProjectConfiguration configuration) throws ConfigurationException {
    applyCurrentValue();
    configuration.getState().UPDATE_RECURSIVELY = myRecursiveBox.isSelected();
    ExternalTfvcUpdateSettings.setEnabled(myProject, myExternalTfUpdateBox.isSelected());
    ExternalTfvcUpdateSettings.setCommand(myProject, myExternalTfCommandField.getText());
    for (Map.Entry<WorkspaceInfo, WorkspaceSettings> entry : myWorkspaceSettings.entrySet()) {
      configuration.getUpdateWorkspaceInfo(entry.getKey()).setVersion(entry.getValue().version);
    }
  }

  public JComponent getPanel() {
    return myPanel;
  }

  private void setupUI() {
    myPanel = new JPanel(new GridBagLayout());
    GridBagConstraints leftTitle = new GridBagConstraints();
    leftTitle.gridx = 0;
    leftTitle.gridy = 0;
    leftTitle.fill = GridBagConstraints.HORIZONTAL;
    leftTitle.weightx = 0.45;
    leftTitle.insets = new Insets(0, 0, 4, 8);
    TitledSeparator separator = new TitledSeparator();
    separator.setText("&Affected workspaces");
    myPanel.add(separator, leftTitle);

    myWorkspaceSettingsPanel = new JPanel(new BorderLayout());
    myWorkspaceSettingsPanel.setBorder(
        com.intellij.ui.IdeBorderFactory.PlainSmallWithIndent.createTitledBorder(
            null, "Selected workspace version", 0, 0, null, null));
    GridBagConstraints rightPanel = new GridBagConstraints();
    rightPanel.gridx = 1;
    rightPanel.gridy = 0;
    rightPanel.gridheight = 2;
    rightPanel.fill = GridBagConstraints.BOTH;
    rightPanel.weightx = 0.55;
    rightPanel.weighty = 1.0;
    myPanel.add(myWorkspaceSettingsPanel, rightPanel);

    JBScrollPane scrollPane = new JBScrollPane();
    GridBagConstraints listConstraints = new GridBagConstraints();
    listConstraints.gridx = 0;
    listConstraints.gridy = 1;
    listConstraints.fill = GridBagConstraints.BOTH;
    listConstraints.weightx = 0.45;
    listConstraints.weighty = 1.0;
    listConstraints.insets = new Insets(0, 0, 4, 8);
    myPanel.add(scrollPane, listConstraints);

    myWorkspacesList = new JBList();
    scrollPane.setViewportView(myWorkspacesList);
    separator.setLabelFor(scrollPane);

    myRecursiveBox = new JCheckBox();
    myRecursiveBox.setSelected(true);
    myRecursiveBox.setText(
        TFSBundle.message("checkbox.update.switch.configurable.descend.into.child.directories"));
    GridBagConstraints recursiveConstraints = new GridBagConstraints();
    recursiveConstraints.gridx = 0;
    recursiveConstraints.gridy = 2;
    recursiveConstraints.anchor = GridBagConstraints.WEST;
    recursiveConstraints.insets = new Insets(4, 0, 0, 8);
    myPanel.add(myRecursiveBox, recursiveConstraints);

    myExternalTfUpdateBox = new JCheckBox();
    myExternalTfUpdateBox.setText("Use external TF command-line update when a real $tf workspace is found");
    myExternalTfUpdateBox.addActionListener(e -> updateExternalTfCommandField());
    GridBagConstraints externalBoxConstraints = new GridBagConstraints();
    externalBoxConstraints.gridx = 0;
    externalBoxConstraints.gridy = 3;
    externalBoxConstraints.anchor = GridBagConstraints.WEST;
    externalBoxConstraints.insets = new Insets(4, 0, 0, 8);
    myPanel.add(myExternalTfUpdateBox, externalBoxConstraints);

    JPanel externalCommandPanel = new JPanel(new BorderLayout(4, 0));
    JLabel externalCommandLabel = new JLabel("TF command:");
    myExternalTfCommandField = new JTextField();
    myExternalTfCommandField.setToolTipText("Leave empty to use 'tf' from PATH.");
    externalCommandPanel.add(externalCommandLabel, BorderLayout.WEST);
    externalCommandPanel.add(myExternalTfCommandField, BorderLayout.CENTER);
    GridBagConstraints externalCommandConstraints = new GridBagConstraints();
    externalCommandConstraints.gridx = 0;
    externalCommandConstraints.gridy = 4;
    externalCommandConstraints.fill = GridBagConstraints.HORIZONTAL;
    externalCommandConstraints.weightx = 0.45;
    externalCommandConstraints.insets = new Insets(2, 0, 0, 8);
    myPanel.add(externalCommandPanel, externalCommandConstraints);

    mySelectRevisionForm = new SelectRevisionForm();
    myWorkspaceSettingsPanel.add(mySelectRevisionForm.$$$getRootComponent$$$(), BorderLayout.CENTER);
  }

  private void updateExternalTfCommandField() {
    myExternalTfCommandField.setEnabled(myExternalTfUpdateBox.isSelected());
  }

  public JComponent $$$getRootComponent$$$() {
    return myPanel;
  }

  public static class WorkspaceSettings {
    public final String serverPath;
    public final boolean isDirectory;
    public VersionSpecBase version;

    public WorkspaceSettings(@NotNull String serverPath, boolean isDirectory) {
      if (serverPath == null) {
        throw new IllegalArgumentException("serverPath must not be null");
      }
      version = LatestVersionSpec.INSTANCE;
      this.serverPath = serverPath;
      this.isDirectory = isDirectory;
    }
  }
}
