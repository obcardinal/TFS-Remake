package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.TextFieldWithBrowseButton;
import com.intellij.ui.DocumentAdapter;
import com.intellij.util.EventDispatcher;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.net.URI;
import java.text.DateFormat;
import java.text.ParseException;
import java.util.Date;
import java.util.EventListener;
import javax.swing.ButtonGroup;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.TfsUtil;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.version.ChangesetVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.version.DateVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.version.LabelVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.version.LatestVersionSpec;
import org.jetbrains.tfsIntegration.core.tfs.version.VersionSpecBase;
import org.jetbrains.tfsIntegration.core.tfs.version.WorkspaceVersionSpec;

public class SelectRevisionForm {
  private static final DateFormat DATE_FORMAT = DateFormat.getInstance();

  private JPanel myPanel;
  private JRadioButton latestRadioButton;
  private JRadioButton dateRadioButton;
  private JRadioButton changesetRadioButton;
  private JRadioButton labelRadioButton;
  private JRadioButton workspaceRadioButton;
  private TextFieldWithBrowseButton.NoPathCompletion labelVersionText;
  private TextFieldWithBrowseButton.NoPathCompletion changesetVersionText;
  private JTextField dateText;
  private JTextField workspaceText;
  private WorkspaceInfo myWorkspace;
  private Project myProject;
  private String myServerPath;
  private boolean myIsDirectory;
  private final EventDispatcher<Listener> myEventDispatcher;

  public SelectRevisionForm(Project project, WorkspaceInfo workspace, String serverPath, boolean isDirectory) {
    this();
    init(project, workspace, serverPath, isDirectory);
  }

  public SelectRevisionForm() {
    setupUI();
    myEventDispatcher = EventDispatcher.create(Listener.class);
    DocumentListener documentListener =
        new DocumentAdapter() {
          @Override
          protected void textChanged(@NotNull DocumentEvent e) {
            myEventDispatcher.getMulticaster().revisionChanged();
          }
        };
    labelVersionText.getTextField().getDocument().addDocumentListener(documentListener);
    changesetVersionText.getTextField().getDocument().addDocumentListener(documentListener);
    dateText.getDocument().addDocumentListener(documentListener);
    workspaceText.getDocument().addDocumentListener(documentListener);

    ActionListener radioButtonListener =
        new ActionListener() {
          @Override
          public void actionPerformed(ActionEvent e) {
            updateControls();
            myEventDispatcher.getMulticaster().revisionChanged();
          }
        };
    latestRadioButton.addActionListener(radioButtonListener);
    dateRadioButton.addActionListener(radioButtonListener);
    changesetRadioButton.addActionListener(radioButtonListener);
    labelRadioButton.addActionListener(radioButtonListener);
    workspaceRadioButton.addActionListener(radioButtonListener);

    changesetVersionText
        .getButton()
        .addActionListener(
            new ActionListener() {
              @Override
              public void actionPerformed(ActionEvent e) {
                RestSelectChangesetDialog dialog =
                    new RestSelectChangesetDialog(myProject, getServerUri(), myServerPath, myServerPath, myIsDirectory);
                if (dialog.showAndGet()) {
                  changesetVersionText.setText(String.valueOf(dialog.getChangeset()));
                }
              }
            });
    labelVersionText
        .getButton()
        .addActionListener(
            new ActionListener() {
              @Override
              public void actionPerformed(ActionEvent e) {
                RestSelectLabelDialog dialog =
                    new RestSelectLabelDialog(myProject, getServerUri(), myServerPath);
                if (dialog.showAndGet()) {
                  labelVersionText.setText(dialog.getLabelString());
                }
              }
            });
    latestRadioButton.setSelected(true);
  }

  public void init(Project project, WorkspaceInfo workspace, String serverPath, boolean isDirectory) {
    myWorkspace = workspace;
    myProject = project;
    myServerPath = serverPath;
    myIsDirectory = isDirectory;
  }

  @Nullable
  private URI getServerUri() {
    return myWorkspace != null && myWorkspace.getServer() != null ? myWorkspace.getServer().getUri() : null;
  }

  private void updateControls() {
    workspaceText.setEnabled(workspaceRadioButton.isSelected());
    if (!workspaceRadioButton.isSelected()) {
      workspaceText.setText(null);
    } else {
      workspaceText.setText(
          myWorkspace.getName() + ';' + TfsUtil.getNameWithoutDomain(myWorkspace.getOwnerName()));
    }

    dateText.setEnabled(dateRadioButton.isSelected());
    if (!dateRadioButton.isSelected()) {
      dateText.setText(null);
    } else {
      dateText.setText(DATE_FORMAT.format(new Date()));
    }

    labelVersionText.setEnabled(labelRadioButton.isSelected());
    if (!labelRadioButton.isSelected()) {
      labelVersionText.setText(null);
    }

    changesetVersionText.setEnabled(changesetRadioButton.isSelected());
    if (!changesetRadioButton.isSelected()) {
      changesetVersionText.setText(null);
    }
  }

  public JPanel getPanel() {
    return myPanel;
  }

  public void setVersionSpec(VersionSpecBase version) {
    latestRadioButton.setEnabled(true);
    dateRadioButton.setEnabled(true);
    changesetRadioButton.setEnabled(true);
    labelRadioButton.setEnabled(true);
    workspaceRadioButton.setEnabled(true);
    if (version instanceof LatestVersionSpec) {
      latestRadioButton.setSelected(true);
    } else if (version instanceof ChangesetVersionSpec) {
      changesetRadioButton.setSelected(true);
      changesetVersionText.setEnabled(true);
      changesetVersionText.setText(version.getPresentableString());
    } else if (version instanceof WorkspaceVersionSpec) {
      workspaceRadioButton.setSelected(true);
      workspaceText.setEnabled(true);
      workspaceText.setText(version.getPresentableString());
    } else if (version instanceof DateVersionSpec) {
      dateRadioButton.setSelected(true);
      dateText.setEnabled(true);
      dateText.setText(version.getPresentableString());
    } else if (version instanceof LabelVersionSpec) {
      labelRadioButton.setSelected(true);
      labelVersionText.setEnabled(true);
      labelVersionText.setText(version.getPresentableString());
    }
    updateControls();
  }

  @Nullable
  public VersionSpecBase getVersionSpec() {
    if (latestRadioButton.isSelected()) {
      return LatestVersionSpec.INSTANCE;
    } else if (changesetRadioButton.isSelected()) {
      try {
        int changeset = Integer.parseInt(changesetVersionText.getText());
        return new ChangesetVersionSpec(changeset);
      } catch (NumberFormatException e) {
        return null;
      }
    } else if (workspaceRadioButton.isSelected()) {
      return parseWorkspaceVersionSpec(workspaceText.getText());
    } else if (dateRadioButton.isSelected()) {
      try {
        return new DateVersionSpec(DATE_FORMAT.parse(dateText.getText()));
      } catch (ParseException e) {
        return null;
      }
    } else if (labelRadioButton.isSelected()) {
      return labelVersionText.getText().trim().length() > 0
          ? LabelVersionSpec.fromStringRepresentation(labelVersionText.getText())
          : null;
    }
    return null;
  }

  @Nullable
  private WorkspaceVersionSpec parseWorkspaceVersionSpec(String versionSpec) {
    if (versionSpec == null || versionSpec.length() == 0 || versionSpec.charAt(0) == ';') {
      return null;
    }
    int semicolonIndex = versionSpec.indexOf(';');
    String workspaceName = semicolonIndex < 0 ? versionSpec : versionSpec.substring(0, semicolonIndex);
    if (!WorkspaceInfo.isValidName(workspaceName)) {
      return null;
    }

    String ownerName =
        semicolonIndex >= 0 && semicolonIndex != versionSpec.length() - 1
            ? versionSpec.substring(semicolonIndex + 1)
            : TfsUtil.getNameWithoutDomain(myWorkspace.getOwnerName());
    int newLength;
    for (newLength = ownerName.length();
        newLength > 0 && ownerName.charAt(newLength - 1) == ' ';
        --newLength) {
    }
    if (newLength == 0) {
      ownerName = TfsUtil.getNameWithoutDomain(myWorkspace.getOwnerName());
    } else if (newLength < ownerName.length()) {
      ownerName = ownerName.substring(0, newLength);
    }
    return new WorkspaceVersionSpec(workspaceName, ownerName);
  }

  public void disable() {
    latestRadioButton.setSelected(true);
    latestRadioButton.setEnabled(false);
    dateRadioButton.setEnabled(false);
    changesetRadioButton.setEnabled(false);
    labelRadioButton.setEnabled(false);
    workspaceRadioButton.setEnabled(false);
    updateControls();
  }

  public void addListener(Listener listener) {
    myEventDispatcher.addListener(listener);
  }

  public void removeListener(Listener listener) {
    myEventDispatcher.removeListener(listener);
  }

  private void setupUI() {
    myPanel = new JPanel(new GridBagLayout());
    ButtonGroup buttonGroup = new ButtonGroup();

    latestRadioButton = addRadio("Latest", 0, buttonGroup);
    changesetRadioButton = addRadio("Changeset", 1, buttonGroup);
    dateRadioButton = addRadio("Date", 2, buttonGroup);
    labelRadioButton = addRadio("Label", 3, buttonGroup);
    workspaceRadioButton = addRadio("Workspace", 4, buttonGroup);

    changesetVersionText = new TextFieldWithBrowseButton.NoPathCompletion();
    changesetVersionText.setEnabled(false);
    addField(changesetVersionText, 1);

    dateText = new JTextField();
    dateText.setEnabled(false);
    addField(dateText, 2);

    labelVersionText = new TextFieldWithBrowseButton.NoPathCompletion();
    labelVersionText.setEnabled(false);
    labelVersionText.setText("");
    addField(labelVersionText, 3);

    workspaceText = new JTextField();
    workspaceText.setEnabled(false);
    addField(workspaceText, 4);
  }

  private JRadioButton addRadio(String text, int row, ButtonGroup group) {
    JRadioButton radioButton = new JRadioButton(text);
    GridBagConstraints constraints = new GridBagConstraints();
    constraints.gridx = 0;
    constraints.gridy = row;
    constraints.anchor = GridBagConstraints.WEST;
    constraints.insets = new Insets(0, 0, 4, 8);
    myPanel.add(radioButton, constraints);
    group.add(radioButton);
    return radioButton;
  }

  private void addField(JComponent field, int row) {
    GridBagConstraints constraints = new GridBagConstraints();
    constraints.gridx = 1;
    constraints.gridy = row;
    constraints.fill = GridBagConstraints.HORIZONTAL;
    constraints.weightx = 1.0;
    constraints.insets = new Insets(0, 0, 4, 0);
    myPanel.add(field, constraints);
  }

  public JComponent $$$getRootComponent$$$() {
    return myPanel;
  }

  public interface Listener extends EventListener {
    void revisionChanged();
  }
}
