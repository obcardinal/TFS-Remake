package org.jetbrains.tfsIntegration.ui;

import com.intellij.ui.TitledSeparator;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.table.JBTable;
import com.intellij.ui.treeStructure.Tree;
import java.awt.BorderLayout;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JTree;

public final class UiDesignerFallback {
  private UiDesignerFallback() {}

  public static void setup(Object form) {
    try {
      for (Field field : form.getClass().getDeclaredFields()) {
        if (Modifier.isStatic(field.getModifiers())) {
          continue;
        }
        field.setAccessible(true);
        if (field.get(form) == null) {
          Object component = createValue(field.getType());
          if (component != null) {
            field.set(form, component);
          }
        }
      }
    } catch (ReflectiveOperationException e) {
      throw new IllegalStateException("Unable to initialize UI Designer fallback for " + form.getClass().getName(), e);
    }
  }

  private static Object createValue(Class<?> type) throws ReflectiveOperationException {
    if (type == JPanel.class || type == JComponent.class) {
      return new JPanel(new BorderLayout());
    }
    if (type == JButton.class) {
      return new JButton();
    }
    if (type == JCheckBox.class) {
      return new JCheckBox();
    }
    if (type == JRadioButton.class) {
      return new JRadioButton();
    }
    if (type == JTextField.class) {
      return new JTextField();
    }
    if (type == JPasswordField.class) {
      return new JPasswordField();
    }
    if (type == JTextArea.class) {
      return new JTextArea();
    }
    if (type == JLabel.class) {
      return new JLabel();
    }
    if (type == JComboBox.class) {
      return new JComboBox();
    }
    if (type == JList.class) {
      return new JList();
    }
    if (type == JTable.class) {
      return new JTable();
    }
    if (type == JBTable.class) {
      return new JBTable();
    }
    if (type == JTree.class) {
      return new JTree();
    }
    if (type == Tree.class) {
      return new Tree();
    }
    if (type == JScrollPane.class) {
      return new JScrollPane();
    }
    if (type == JBScrollPane.class) {
      return new JBScrollPane();
    }
    if (type == JSplitPane.class) {
      return new JSplitPane();
    }
    if (type == TitledSeparator.class) {
      return new TitledSeparator();
    }
    if (JComponent.class.isAssignableFrom(type)) {
      Constructor<?> constructor = type.getDeclaredConstructor();
      constructor.setAccessible(true);
      return constructor.newInstance();
    }
    return null;
  }
}
