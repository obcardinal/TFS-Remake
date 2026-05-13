package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.wm.IdeFocusManager;
import com.intellij.ui.DocumentAdapter;
import com.intellij.ui.DoubleClickListener;
import com.intellij.ui.table.TableView;
import com.intellij.util.EventDispatcher;
import java.util.ArrayList;
import java.awt.event.MouseEvent;
import java.util.EventListener;
import java.util.List;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import javax.swing.event.DocumentEvent;
import javax.swing.table.JTableHeader;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.checkin.PolicyFailure;

public class OverridePolicyWarningsForm {
   private JLabel myIconLabel;
   private TableView<PolicyWarningTableRow> myWarningsTable;
   private JCheckBox myOverrideCheckBox;
   private JTextArea myReasonTextArea;
   private JPanel myContentPane;
   private final List<PolicyFailure> myWarningPayloads;
   private final EventDispatcher<OverridePolicyWarningsForm.Listener> myEventDispatcher;

   public OverridePolicyWarningsForm(final Project project, List<PolicyFailure> failures) {
      this.$$$setupUI$$$();
      this.myWarningPayloads = failures == null ? new ArrayList<PolicyFailure>() : new ArrayList<PolicyFailure>(failures);
      this.myEventDispatcher = EventDispatcher.create(OverridePolicyWarningsForm.Listener.class);
      this.myIconLabel.setIcon(Messages.getWarningIcon());
      this.myWarningsTable.setTableHeader((JTableHeader)null);
      (new DoubleClickListener() {
         protected boolean onDoubleClick(MouseEvent e) {
            PolicyFailure failure = OverridePolicyWarningsForm.this.getSelectedPayload();
            if (failure != null) {
               failure.activate(project);
               return true;
            } else {
               return false;
            }
         }
      }).installOn(this.myWarningsTable);
      PolicyWarningsTableModel model = new PolicyWarningsTableModel();
      model.setRows(PolicyWarningTableRowMapper.fromPolicyFailures(this.myWarningPayloads));
      this.myWarningsTable.setModelAndUpdateColumns(model);
      this.myOverrideCheckBox.addChangeListener(new ChangeListener() {
         public void stateChanged(ChangeEvent e) {
            OverridePolicyWarningsForm.this.myReasonTextArea.setEnabled(OverridePolicyWarningsForm.this.myOverrideCheckBox.isSelected());
            if (OverridePolicyWarningsForm.this.myReasonTextArea.isEnabled()) {
               IdeFocusManager.getGlobalInstance().doWhenFocusSettlesDown(() -> {
                  IdeFocusManager.getGlobalInstance().requestFocus(OverridePolicyWarningsForm.this.myReasonTextArea, true);
               });
            }

            ((OverridePolicyWarningsForm.Listener)OverridePolicyWarningsForm.this.myEventDispatcher.getMulticaster()).stateChanged();
         }
      });
      this.myReasonTextArea.getDocument().addDocumentListener(new DocumentAdapter() {
         protected void textChanged(@NotNull DocumentEvent e) {
            if (e == null) {
               $$$reportNull$$$0(0);
            }

            ((OverridePolicyWarningsForm.Listener)OverridePolicyWarningsForm.this.myEventDispatcher.getMulticaster()).stateChanged();
         }
      });
   }

   @Nullable
   public String getReason() {
      return this.myOverrideCheckBox.isSelected() ? this.myReasonTextArea.getText() : null;
   }

   public void addListener(OverridePolicyWarningsForm.Listener listener) {
      this.myEventDispatcher.addListener(listener);
   }

   public JComponent getContentPane() {
      return this.myContentPane;
   }

   private PolicyFailure getSelectedPayload() {
      PolicyWarningTableRow row = this.myWarningsTable.getSelectedObject();
      if (row == null) {
         return null;
      }
      int payloadIndex = row.getPayloadIndex();
      if (payloadIndex < 0 || payloadIndex >= this.myWarningPayloads.size()) {
         return null;
      }
      return this.myWarningPayloads.get(payloadIndex);
   }

   public interface Listener extends EventListener {
      void stateChanged();
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }

   private void $$$setupUI$$$() {
      org.jetbrains.tfsIntegration.ui.UiDesignerFallback.setup(this);
   }
}
