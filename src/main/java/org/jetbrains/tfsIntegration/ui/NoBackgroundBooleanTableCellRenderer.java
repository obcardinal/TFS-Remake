package org.jetbrains.tfsIntegration.ui;

import java.awt.Component;
import javax.swing.JCheckBox;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.TableCellRenderer;

public class NoBackgroundBooleanTableCellRenderer extends JCheckBox implements TableCellRenderer {
  private final JPanel myPanel = new JPanel();

  public NoBackgroundBooleanTableCellRenderer() {
    setHorizontalAlignment(SwingConstants.CENTER);
  }

  @Override
  public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus,
                                                 int row, int column) {
    if (value == null) {
      myPanel.setBackground(table.getBackground());
      return myPanel;
    }
    setForeground(table.getForeground());
    setBackground(table.getBackground());
    setSelected(((Boolean)value).booleanValue());
    return this;
  }
}
