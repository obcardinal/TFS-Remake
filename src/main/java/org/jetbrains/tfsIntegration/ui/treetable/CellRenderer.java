package org.jetbrains.tfsIntegration.ui.treetable;

import javax.swing.JLabel;

public class CellRenderer<T> {
  protected void render(CustomTreeTable<T> treeTable, TreeTableColumn<T> column, T value, JLabel cell) {
    cell.setText(column.getPresentableString(value));
  }
}
