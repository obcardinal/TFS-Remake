package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.TextFieldWithBrowseButton;
import com.intellij.util.ui.AbstractTableCellEditor;
import com.intellij.util.ui.CellEditorComponentWithBrowseButton;
import java.awt.Component;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.JTable;
import javax.swing.JTextField;
import org.jetbrains.tfsIntegration.core.tfs.ServerInfo;
import org.jetbrains.tfsIntegration.ui.servertree.ServerBrowserDialog;

public class ServerPathCellEditor extends AbstractTableCellEditor {
   private final String myTitle;
   private CellEditorComponentWithBrowseButton<JTextField> myComponent;
   private final Project myProject;
   private final ServerInfo myServer;

   public ServerPathCellEditor(String title, Project project, ServerInfo server) {
      this.myTitle = title;
      this.myProject = project;
      this.myServer = server;
   }

   public Object getCellEditorValue() {
      return ((JTextField)this.myComponent.getChildComponent()).getText();
   }

   public Component getTableCellEditorComponent(JTable table, Object value, boolean isSelected, int row, int column) {
      ActionListener listener = new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            ServerBrowserDialog d = new ServerBrowserDialog(ServerPathCellEditor.this.myTitle, ServerPathCellEditor.this.myProject, ServerPathCellEditor.this.myServer, (String)ServerPathCellEditor.this.getCellEditorValue(), true, false);
            if (d.showAndGet()) {
               ((JTextField)ServerPathCellEditor.this.myComponent.getChildComponent()).setText(d.getSelectedPath());
            }

         }
      };
      this.myComponent = new CellEditorComponentWithBrowseButton(new TextFieldWithBrowseButton(listener), this);
      ((JTextField)this.myComponent.getChildComponent()).setText((String)value);
      return this.myComponent;
   }
}
