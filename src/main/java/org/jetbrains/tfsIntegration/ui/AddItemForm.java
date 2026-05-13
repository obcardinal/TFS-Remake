package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.Disposable;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Condition;
import com.intellij.openapi.util.Disposer;
import com.intellij.ui.TitledSeparator;
import com.intellij.util.EventDispatcher;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.WorkspaceInfo;
import org.jetbrains.tfsIntegration.core.tfs.version.VersionSpecBase;
import org.jetbrains.tfsIntegration.ui.servertree.TfsTreeForm;

public class AddItemForm implements Disposable {
   private JPanel myContentPane;
   private SelectRevisionForm mySelectRevisionForm;
   private TfsTreeForm myTreeForm;
   private TitledSeparator myServerItemSeparator;
   private final EventDispatcher<ChangeListener> myEventDispatcher;

   public AddItemForm(final Project project, final WorkspaceInfo workspace, String serverPath) {
      this.$$$setupUI$$$();
      this.myEventDispatcher = EventDispatcher.create(ChangeListener.class);
      this.myServerItemSeparator.setLabelFor(this.myTreeForm.getPreferredFocusedComponent());
      Disposer.register(this, this.myTreeForm);
      this.myTreeForm.addListener(new TfsTreeForm.SelectionListener() {
         public void selectionChanged() {
            TfsTreeForm.SelectedItem selectedItem = AddItemForm.this.myTreeForm.getSelectedItem();
            if (selectedItem != null) {
               AddItemForm.this.mySelectRevisionForm.init(project, workspace, selectedItem.path, selectedItem.isDirectory);
            }

            ((ChangeListener)AddItemForm.this.myEventDispatcher.getMulticaster()).stateChanged(new ChangeEvent(this));
         }
      });
      this.mySelectRevisionForm.addListener(new SelectRevisionForm.Listener() {
         public void revisionChanged() {
            ((ChangeListener)AddItemForm.this.myEventDispatcher.getMulticaster()).stateChanged(new ChangeEvent(this));
         }
      });
      this.myTreeForm.initialize(workspace.getServer(), serverPath, false, false, (Condition)null);
   }

   public JPanel getContentPane() {
      return this.myContentPane;
   }

   public void addListener(ChangeListener listener) {
      this.myEventDispatcher.addListener(listener);
   }

   @Nullable
   public TfsTreeForm.SelectedItem getServerItem() {
      return this.myTreeForm.getSelectedItem();
   }

   @Nullable
   public VersionSpecBase getVersion() {
      return this.mySelectRevisionForm.getVersionSpec();
   }

   public JComponent getPreferredFocusedComponent() {
      return this.myTreeForm.getPreferredFocusedComponent();
   }

   public void dispose() {
   }

   private void $$$setupUI$$$() {
      org.jetbrains.tfsIntegration.ui.UiDesignerFallback.setup(this);
   }
}
