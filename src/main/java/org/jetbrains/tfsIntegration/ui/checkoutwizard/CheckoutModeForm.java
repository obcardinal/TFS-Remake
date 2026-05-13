package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import com.intellij.openapi.wm.IdeFocusManager;
import com.intellij.ui.DocumentAdapter;
import com.intellij.uiDesigner.core.GridConstraints;
import com.intellij.uiDesigner.core.GridLayoutManager;
import com.intellij.uiDesigner.core.Spacer;
import com.intellij.util.EventDispatcher;
import com.intellij.util.ui.UIUtil;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JTextField;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import javax.swing.event.DocumentEvent;
import org.jetbrains.annotations.NotNull;

public class CheckoutModeForm {
  private JPanel myContentPanel;
  private JRadioButton myAutoModeButton;
  private JRadioButton myManualModeButton;
  private JTextField myWorkspaceNameField;
  private JLabel myErrorLabel;
  private final EventDispatcher<ChangeListener> myEventDispatcher;

  public CheckoutModeForm() {
    $$$setupUI$$$();
    myEventDispatcher = EventDispatcher.create(ChangeListener.class);
    myErrorLabel.setIcon(UIUtil.getBalloonWarningIcon());
    myAutoModeButton.addActionListener(
        new ActionListener() {
          @Override
          public void actionPerformed(ActionEvent e) {
            myEventDispatcher.getMulticaster().stateChanged(new ChangeEvent(this));
            IdeFocusManager.findInstanceByComponent(myContentPanel)
                .requestFocus(myWorkspaceNameField, true);
          }
        });
    myManualModeButton.addActionListener(
        new ActionListener() {
          @Override
          public void actionPerformed(ActionEvent e) {
            myEventDispatcher.getMulticaster().stateChanged(new ChangeEvent(this));
          }
        });
    myWorkspaceNameField
        .getDocument()
        .addDocumentListener(
            new DocumentAdapter() {
              @Override
              protected void textChanged(@NotNull DocumentEvent e) {
                if (e == null) {
                  throw new IllegalArgumentException(
                      "Argument for @NotNull parameter 'e' of "
                          + "org/jetbrains/tfsIntegration/ui/checkoutwizard/CheckoutModeForm$3.textChanged must not be null");
                }
                myAutoModeButton.setSelected(true);
                myEventDispatcher.getMulticaster().stateChanged(new ChangeEvent(this));
              }
            });
  }

  public JPanel getContentPanel() {
    return myContentPanel;
  }

  public boolean isAutoModeSelected() {
    return myAutoModeButton.isSelected();
  }

  public void setAutoModeSelected(boolean selected) {
    if (selected) {
      myAutoModeButton.setSelected(true);
    } else {
      myManualModeButton.setSelected(true);
    }
  }

  public String getNewWorkspaceName() {
    return myWorkspaceNameField.getText();
  }

  public void setNewWorkspaceName(String name) {
    myWorkspaceNameField.setText(name);
  }

  public void addListener(ChangeListener listener) {
    myEventDispatcher.addListener(listener);
  }

  public void setErrorMessage(String message) {
    myErrorLabel.setText(message);
    myErrorLabel.setVisible(message != null);
  }

  public JComponent getPreferredFocusedComponent() {
    return myAutoModeButton.isSelected() ? myWorkspaceNameField : myManualModeButton;
  }

  private void $$$setupUI$$$() {
    myContentPanel = new JPanel();
    myContentPanel.setLayout(
        new GridLayoutManager(6, 1, new Insets(0, 0, 0, 0), -1, -1, false, false));

    myManualModeButton = new JRadioButton();
    myManualModeButton.setSelected(false);
    myManualModeButton.setText("Choose workspace manually");
    myManualModeButton.setMnemonic('M');
    myManualModeButton.setDisplayedMnemonicIndex(17);
    myContentPanel.add(
        myManualModeButton,
        new GridConstraints(
            2, 0, 1, 1, 8, 0, 3, 0, (Dimension) null, (Dimension) null, (Dimension) null));

    JPanel autoDetailsPanel = new JPanel();
    autoDetailsPanel.setLayout(
        new GridLayoutManager(2, 2, new Insets(0, 0, 0, 0), -1, -1, false, false));
    autoDetailsPanel.setBorder(
        BorderFactory.createTitledBorder(
            BorderFactory.createEmptyBorder(0, 20, 0, 0),
            null,
            0,
            0,
            (Font) null,
            (Color) null));
    myContentPanel.add(
        autoDetailsPanel,
        new GridConstraints(
            1, 0, 1, 1, 0, 3, 1, 3, (Dimension) null, (Dimension) null, (Dimension) null));

    JLabel workspaceNameLabel = new JLabel();
    workspaceNameLabel.setText("Workspace name:");
    workspaceNameLabel.setDisplayedMnemonic('W');
    workspaceNameLabel.setDisplayedMnemonicIndex(0);
    autoDetailsPanel.add(
        workspaceNameLabel,
        new GridConstraints(
            0, 0, 1, 1, 8, 0, 0, 0, (Dimension) null, (Dimension) null, (Dimension) null));

    myWorkspaceNameField = new JTextField();
    myWorkspaceNameField.setText("");
    autoDetailsPanel.add(
        myWorkspaceNameField,
        new GridConstraints(
            0, 1, 1, 1, 10, 1, 2, 0, (Dimension) null, new Dimension(458, 20), (Dimension) null));

    JLabel autoDescription = new JLabel();
    autoDescription.setText(
        "<html>On import new workspace will be created automatically with a given name.<br>"
            + "Workspace will contain the appropriate working folder mapping<br>"
            + "to match your choice of server and local paths.");
    autoDetailsPanel.add(
        autoDescription,
        new GridConstraints(
            1, 0, 1, 2, 8, 0, 0, 0, (Dimension) null, (Dimension) null, (Dimension) null));

    myContentPanel.add(
        new Spacer(),
        new GridConstraints(
            4, 0, 1, 1, 0, 2, 1, 6, (Dimension) null, (Dimension) null, (Dimension) null));

    JPanel manualDetailsPanel = new JPanel(new BorderLayout(0, 0));
    manualDetailsPanel.setBorder(
        BorderFactory.createTitledBorder(
            BorderFactory.createEmptyBorder(0, 20, 0, 0),
            null,
            0,
            0,
            (Font) null,
            (Color) null));
    myContentPanel.add(
        manualDetailsPanel,
        new GridConstraints(
            3, 0, 1, 1, 0, 3, 3, 3, (Dimension) null, (Dimension) null, (Dimension) null));

    JLabel manualDescription = new JLabel();
    manualDescription.setText(
        "<html>Existing workspace will be used for import.<br>"
            + "Available server paths will depend on the working folder mappings for selected workspace.");
    manualDetailsPanel.add(manualDescription, BorderLayout.CENTER);

    myAutoModeButton = new JRadioButton();
    myAutoModeButton.setSelected(true);
    myAutoModeButton.setText("Create workspace automatically");
    myAutoModeButton.setMnemonic('A');
    myAutoModeButton.setDisplayedMnemonicIndex(17);
    myContentPanel.add(
        myAutoModeButton,
        new GridConstraints(
            0, 0, 1, 1, 9, 0, 3, 0, (Dimension) null, (Dimension) null, (Dimension) null));

    myErrorLabel = new JLabel();
    myErrorLabel.setText("Label");
    myContentPanel.add(
        myErrorLabel,
        new GridConstraints(
            5, 0, 1, 1, 8, 0, 2, 0, (Dimension) null, (Dimension) null, (Dimension) null));

    workspaceNameLabel.setLabelFor(myWorkspaceNameField);
    ButtonGroup buttonGroup = new ButtonGroup();
    buttonGroup.add(myAutoModeButton);
    buttonGroup.add(myManualModeButton);
  }

  public JComponent $$$getRootComponent$$$() {
    return myContentPanel;
  }
}
