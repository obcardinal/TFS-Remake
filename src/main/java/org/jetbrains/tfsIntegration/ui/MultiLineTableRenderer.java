package org.jetbrains.tfsIntegration.ui;

import com.intellij.util.ui.UIUtil;

import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.UIManager;
import javax.swing.plaf.UIResource;
import javax.swing.table.TableCellRenderer;
import java.awt.Color;
import java.awt.Component;

public abstract class MultiLineTableRenderer extends JTextArea implements TableCellRenderer {
   public MultiLineTableRenderer() {
      setLineWrap(true);
      setWrapStyleWord(true);
      setBorder(UIManager.getBorder("Table.cellNoFocusBorder"));
   }

   public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
      if (isSelected) {
         super.setForeground(table.getSelectionForeground());
         super.setBackground(table.getSelectionBackground());
      } else {
         Color background = table.getBackground();
         if (background == null || background instanceof UIResource) {
            Color alternateRowColor = UIManager.getColor("Table.alternateRowColor");
            if (alternateRowColor != null && row % 2 == 0) {
               background = alternateRowColor;
            }
         }

         super.setForeground(table.getForeground());
         super.setBackground(background);
      }

      setFont(table.getFont());
      if (hasFocus && !isSelected && table.isCellEditable(row, column)) {
         Color foreground = UIUtil.getTableFocusCellForeground();
         if (foreground != null) {
            super.setForeground(foreground);
         }

         Color background = UIUtil.getTableFocusCellBackground();
         if (background != null) {
            super.setBackground(background);
         }
      }

      customize(table, this, isSelected, value);
      setSize(table.getColumnModel().getColumn(column).getWidth(), 100000);
      table.setRowHeight(row, getPreferredSize().height);
      return this;
   }

   protected abstract void customize(JTable table, JTextArea textArea, boolean isSelected, Object value);
}
