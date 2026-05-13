package org.jetbrains.tfsIntegration.ui;

import com.intellij.ui.DocumentAdapter;
import com.intellij.util.EventDispatcher;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.EventListener;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class MergeNameForm {
   private final EventDispatcher<MergeNameForm.Listener> myEventDispatcher;
   private final String myYoursPath;
   private final String myTheirsPath;
   private JRadioButton myYoursRadioButton;
   private JRadioButton myTheirsRadioButton;
   private JRadioButton myUseCustomRadioButton;
   private JTextField myCustomPathTextField;
   private JPanel myContentPanel;
   private JLabel myErrorLabel;

   public MergeNameForm(String yoursName, String theirsName) {
      this.$$$setupUI$$$();
      this.myEventDispatcher = EventDispatcher.create(MergeNameForm.Listener.class);
      this.myYoursPath = yoursName;
      this.myTheirsPath = theirsName;
      this.myYoursRadioButton.setText(this.myYoursRadioButton.getText() + ": " + this.myYoursPath);
      this.myYoursRadioButton.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent ae) {
            MergeNameForm.this.update();
         }
      });
      this.myTheirsRadioButton.setText(this.myTheirsRadioButton.getText() + ": " + this.myTheirsPath);
      this.myTheirsRadioButton.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent ae) {
            MergeNameForm.this.update();
         }
      });
      this.myCustomPathTextField.setText(this.myYoursPath);
      this.myUseCustomRadioButton.addActionListener(new ActionListener() {
         public void actionPerformed(ActionEvent ae) {
            MergeNameForm.this.update();
         }
      });
      this.myCustomPathTextField.setText(this.myYoursPath);
      this.myCustomPathTextField.getDocument().addDocumentListener(new DocumentAdapter() {
         protected void textChanged(@NotNull DocumentEvent e) {
            if (e == null) {
               $$$reportNull$$$0(0);
            }

            ((MergeNameForm.Listener)MergeNameForm.this.myEventDispatcher.getMulticaster()).selectedPathChanged();
         }
      });
      this.myErrorLabel.setText(" ");
   }

   private void update() {
      this.myCustomPathTextField.setEnabled(this.myUseCustomRadioButton.isSelected());
      ((MergeNameForm.Listener)this.myEventDispatcher.getMulticaster()).selectedPathChanged();
   }

   public JComponent getPanel() {
      return this.myContentPanel;
   }

   @Nullable
   public String getSelectedPath() {
      if (this.myYoursRadioButton.isSelected()) {
         return this.myYoursPath;
      } else if (this.myTheirsRadioButton.isSelected()) {
         return this.myTheirsPath;
      } else if (this.myUseCustomRadioButton.isSelected()) {
         return this.myCustomPathTextField.getText();
      } else {
         throw new IllegalStateException("Unexpected state");
      }
   }

   public void addListener(MergeNameForm.Listener listener) {
      this.myEventDispatcher.addListener(listener);
   }

   public void removeListener(MergeNameForm.Listener listener) {
      this.myEventDispatcher.removeListener(listener);
   }

   public void setErrorText(String errorMessage) {
      this.myErrorLabel.setText(errorMessage);
   }

   public interface Listener extends EventListener {
      void selectedPathChanged();
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }

   private void $$$setupUI$$$() {
      org.jetbrains.tfsIntegration.ui.UiDesignerFallback.setup(this);
   }
}
