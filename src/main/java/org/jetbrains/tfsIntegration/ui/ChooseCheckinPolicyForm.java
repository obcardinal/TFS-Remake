package org.jetbrains.tfsIntegration.ui;

import com.intellij.ui.CollectionListModel;
import com.intellij.ui.DoubleClickListener;
import com.intellij.ui.components.JBList;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.util.EventDispatcher;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.event.MouseEvent;
import java.util.EventListener;
import java.util.List;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import org.jetbrains.tfsIntegration.checkin.PolicyBase;

public class ChooseCheckinPolicyForm {
  private JList myPoliciesList;
  private JPanel myContentPane;
  private JTextArea myDescriptionArea;
  private final EventDispatcher<Listener> myEventDispatcher;

  public ChooseCheckinPolicyForm(List<PolicyBase> policies) {
    setupUI();
    myEventDispatcher = EventDispatcher.create(Listener.class);

    myPoliciesList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    myPoliciesList.setModel(new CollectionListModel(policies));
    myPoliciesList.setCellRenderer(
        new DefaultListCellRenderer() {
          @Override
          public Component getListCellRendererComponent(
              JList list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
            Component component =
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            PolicyBase policy = (PolicyBase) value;
            setText(policy.getPolicyType().getName());
            return component;
          }
        });
    myPoliciesList.addListSelectionListener(
        new ListSelectionListener() {
          @Override
          public void valueChanged(ListSelectionEvent e) {
            PolicyBase policy = getSelectedPolicy();
            myDescriptionArea.setText(
                policy != null ? policy.getPolicyType().getDescription() : null);
            myEventDispatcher.getMulticaster().stateChanged();
          }
        });
    new DoubleClickListener() {
      @Override
      protected boolean onDoubleClick(MouseEvent e) {
        if (getSelectedPolicy() != null) {
          myEventDispatcher.getMulticaster().close();
          return true;
        }
        return false;
      }
    }.installOn(myPoliciesList);

    myDescriptionArea.setWrapStyleWord(true);
  }

  public PolicyBase getSelectedPolicy() {
    return (PolicyBase) myPoliciesList.getSelectedValue();
  }

  public void addListener(Listener listener) {
    myEventDispatcher.addListener(listener);
  }

  public JComponent getContentPane() {
    return myContentPane;
  }

  private void setupUI() {
    myContentPane = new JPanel(new BorderLayout(8, 8));

    myPoliciesList = new JBList();
    JBScrollPane policiesScrollPane = new JBScrollPane(myPoliciesList);
    policiesScrollPane.setPreferredSize(new Dimension(150, 100));
    myContentPane.add(policiesScrollPane, BorderLayout.CENTER);

    myDescriptionArea = new JTextArea();
    myDescriptionArea.setEditable(false);
    myDescriptionArea.setLineWrap(true);
    JBScrollPane descriptionScrollPane = new JBScrollPane(myDescriptionArea);
    descriptionScrollPane.setColumnHeaderView(new JLabel("Description"));
    descriptionScrollPane.setPreferredSize(new Dimension(150, 100));
    myContentPane.add(descriptionScrollPane, BorderLayout.SOUTH);
  }

  public JComponent $$$getRootComponent$$$() {
    return myContentPane;
  }

  public interface Listener extends EventListener {
    void stateChanged();

    void close();
  }
}
