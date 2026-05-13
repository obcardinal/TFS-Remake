package org.jetbrains.tfsIntegration.ui;

import java.util.Collections;
import java.util.List;
import javax.swing.table.AbstractTableModel;

public class ConflictsTableModel extends AbstractTableModel {
   private List<ConflictTableRow> myRows = Collections.emptyList();

   public ConflictsTableModel() {
   }

   public String getColumnName(int column) {
      return ConflictsTableModel.Column.values()[column].getCaption();
   }

   public int getRowCount() {
      return this.myRows.size();
   }

   public int getColumnCount() {
      return ConflictsTableModel.Column.values().length;
   }

   public Object getValueAt(int rowIndex, int columnIndex) {
      ConflictTableRow row = this.myRows.get(rowIndex);
      return ConflictsTableModel.Column.values()[columnIndex].getValue(row);
   }

   public List<ConflictTableRow> getRows() {
      return this.myRows;
   }

   public ConflictTableRow getRowAt(int rowIndex) {
      return this.myRows.get(rowIndex);
   }

   public void setRows(List<ConflictTableRow> rows) {
      this.myRows = rows != null ? rows : Collections.<ConflictTableRow>emptyList();
      this.fireTableDataChanged();
   }

   public static enum Column {
      Name("Name") {
         public String getValue(ConflictTableRow row) {
            return row.getName();
         }
      };

      private final String myCaption;

      private Column(String caption) {
         this.myCaption = caption;
      }

      public String getCaption() {
         return this.myCaption;
      }

      public abstract String getValue(ConflictTableRow row);
   }
}
