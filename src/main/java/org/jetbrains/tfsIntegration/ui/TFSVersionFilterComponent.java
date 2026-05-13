package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.vcs.versionBrowser.ChangeBrowserSettings;
import com.intellij.openapi.vcs.versionBrowser.StandardVersionFilterComponent;
import java.awt.BorderLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JTextField;
import org.jetbrains.annotations.Nullable;

public class TFSVersionFilterComponent extends StandardVersionFilterComponent<ChangeBrowserSettings> {
  private final JPanel myPanel;
  private final JCheckBox myUseAuthorFilter;
  private final JTextField myAuthorField;
  private final JPanel myStandardPanel;

  public TFSVersionFilterComponent(boolean showDateFilter) {
    super(showDateFilter);
    myPanel = new JPanel(new BorderLayout());
    JPanel authorPanel = new JPanel(new BorderLayout());
    myUseAuthorFilter = new JCheckBox("Author");
    myAuthorField = new JTextField();
    authorPanel.add(myUseAuthorFilter, BorderLayout.WEST);
    authorPanel.add(myAuthorField, BorderLayout.CENTER);
    myPanel.add(authorPanel, BorderLayout.NORTH);

    myStandardPanel = new JPanel(new BorderLayout());
    myStandardPanel.add(getStandardPanel(), BorderLayout.CENTER);
    myPanel.add(myStandardPanel, BorderLayout.CENTER);
    init(new ChangeBrowserSettings());
  }

  @Override
  protected void updateAllEnabled(ActionEvent e) {
    super.updateAllEnabled(e);
    updatePair(myUseAuthorFilter, myAuthorField, e);
  }

  @Override
  protected void initValues(ChangeBrowserSettings settings) {
    super.initValues(settings);
    myUseAuthorFilter.setSelected(settings.USE_USER_FILTER);
    myAuthorField.setText(settings.USER);
  }

  @Override
  public void saveValues(ChangeBrowserSettings settings) {
    super.saveValues(settings);
    settings.USER = myAuthorField.getText();
    settings.USE_USER_FILTER = myUseAuthorFilter.isSelected();
  }

  @Override
  protected void installCheckBoxListener(ActionListener filterListener) {
    super.installCheckBoxListener(filterListener);
    myUseAuthorFilter.addActionListener(filterListener);
    myAuthorField.addActionListener(filterListener);
  }

  public JPanel getPanel() {
    return myPanel;
  }

  @Nullable
  public String getAuthorFilter() {
    return myUseAuthorFilter.isSelected() && myAuthorField.getText().length() > 0
        ? myAuthorField.getText()
        : null;
  }

  @Override
  protected String getChangeNumberTitle() {
    return "Revision";
  }

  @Override
  public JComponent getComponent() {
    return getPanel();
  }

  public JComponent $$$getRootComponent$$$() {
    return myPanel;
  }
}
