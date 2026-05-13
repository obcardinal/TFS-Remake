package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.ui.TextFieldWithBrowseButton;

import javax.swing.BorderFactory;
import javax.swing.DefaultCellEditor;
import javax.swing.JTextField;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.util.EventObject;

public class FieldWithButtonCellEditor<T> extends DefaultCellEditor {
   public FieldWithButtonCellEditor(boolean pathCompletion, final FieldWithButtonCellEditor.Helper<T> helper) {
      super(new JTextField());
      setClickCountToStart(1);
      final TextFieldWithBrowseButton field = pathCompletion ? new TextFieldWithBrowseButton() : new TextFieldWithBrowseButton.NoPathCompletion();
      field.setOpaque(false);
      field.getTextField().setBorder(BorderFactory.createEmptyBorder());
      field.getButton().addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            String value = helper.processButtonClick(field.getText());
            if (value != null) {
               field.setText(value);
            }
         }
      });
      delegate = new EditorDelegate() {
         public void setValue(Object value) {
            field.setText(helper.toStringRepresentation((T)value));
         }

         public Object getCellEditorValue() {
            return helper.fromStringRepresentation(field.getText());
         }

         public boolean shouldSelectCell(EventObject anEvent) {
            if (anEvent instanceof MouseEvent) {
               MouseEvent event = (MouseEvent)anEvent;
               return event.getID() != MouseEvent.MOUSE_DRAGGED;
            }

            return true;
         }
      };
      editorComponent = field;
   }

   public interface Helper<T> {
      String toStringRepresentation(T value);

      T fromStringRepresentation(String value);

      String processButtonClick(String value);
   }
}
