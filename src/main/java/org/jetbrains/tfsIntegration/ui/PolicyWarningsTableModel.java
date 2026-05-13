package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.util.text.StringUtil;
import com.intellij.util.ui.ColumnInfo;
import com.intellij.util.ui.ListTableModel;
import com.intellij.util.ui.UIUtil;
import java.awt.Color;
import java.util.Collections;
import java.util.List;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.table.TableCellRenderer;

public final class PolicyWarningsTableModel extends ListTableModel<PolicyWarningTableRow> {
  private static final MultiLineTableRenderer WARNING_TABLE_RENDERER = new MultiLineTableRenderer() {
    @Override
    protected void customize(JTable table, JTextArea textArea, boolean isSelected, Object value) {
      PolicyWarningTableRow row = (PolicyWarningTableRow)value;
      textArea.setText(row.getMessage());
      String tooltip = row.getTooltipText();
      textArea.setToolTipText(StringUtil.isNotEmpty(tooltip) ? tooltip : null);
      Color foreground;
      if (isSelected) {
        foreground = table.getSelectionForeground();
      } else {
        foreground = row.isNotInstalledPolicy() ? UIUtil.getInactiveTextColor() : table.getForeground();
      }
      textArea.setForeground(foreground);
    }
  };

  private static final ColumnInfo<PolicyWarningTableRow, PolicyWarningTableRow> WARNING_COLUMN =
      new ColumnInfo<PolicyWarningTableRow, PolicyWarningTableRow>("message") {
        @Override
        public PolicyWarningTableRow valueOf(PolicyWarningTableRow row) {
          return row;
        }

        @Override
        public TableCellRenderer getRenderer(PolicyWarningTableRow row) {
          return WARNING_TABLE_RENDERER;
        }
      };

  public PolicyWarningsTableModel() {
    super(new ColumnInfo[]{WARNING_COLUMN}, Collections.<PolicyWarningTableRow>emptyList(), -1);
  }

  public void setRows(List<PolicyWarningTableRow> rows) {
    setItems(rows == null ? Collections.<PolicyWarningTableRow>emptyList() : rows);
  }
}
