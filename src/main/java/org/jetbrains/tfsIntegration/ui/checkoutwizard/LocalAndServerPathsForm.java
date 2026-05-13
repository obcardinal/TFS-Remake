package org.jetbrains.tfsIntegration.ui.checkoutwizard;

import java.awt.BorderLayout;
import com.intellij.openapi.Disposable;
import com.intellij.openapi.fileChooser.FileChooserDescriptor;
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.TextComponentAccessor;
import com.intellij.openapi.ui.TextFieldWithBrowseButton;
import com.intellij.openapi.ui.ComponentWithBrowseButton.BrowseFolderActionListener;
import com.intellij.ui.DocumentAdapter;
import com.intellij.util.EventDispatcher;
import com.intellij.util.ui.EmptyIcon;
import com.intellij.util.ui.UIUtil;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import javax.swing.event.DocumentEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.TFSBundle;
import org.jetbrains.tfsIntegration.core.tfs.modern.TfsServerUiModel;

public class LocalAndServerPathsForm implements Disposable {
   private TextFieldWithBrowseButton myLocalPathField;
   private JPanel myContentPanel;
   private JLabel myMessageLabel;
   private CheckoutServerPathBrowserForm myServerPathForm;
   private JLabel myServerPathLabel;
   private JLabel myLocalPathLabel;
   private final EventDispatcher<ChangeListener> myEventDispatcher;

   public LocalAndServerPathsForm() {
      this(new CheckoutWorkspaceMappingResolver());
   }

   LocalAndServerPathsForm(CheckoutWorkspaceMappingResolver mappingResolver) {
      this.myEventDispatcher = EventDispatcher.create(ChangeListener.class);
      this.myServerPathForm = new CheckoutServerPathBrowserForm(mappingResolver);
      this.$$$setupUI$$$();
      this.myServerPathForm.addListener(new CheckoutServerPathBrowserForm.Listener() {
         public void selectionChanged() {
            ((ChangeListener)LocalAndServerPathsForm.this.myEventDispatcher.getMulticaster()).stateChanged(new ChangeEvent(this));
         }
      });
      this.myLocalPathLabel.setLabelFor(this.myLocalPathField.getChildComponent());
      ((JTextField)this.myLocalPathField.getChildComponent()).getDocument().addDocumentListener(new DocumentAdapter() {
         protected void textChanged(@NotNull DocumentEvent e) {
            if (e == null) {
               $$$reportNull$$$0(0);
            }

            ((ChangeListener)LocalAndServerPathsForm.this.myEventDispatcher.getMulticaster()).stateChanged(new ChangeEvent(this));
         }
      });
      FileChooserDescriptor descriptor = FileChooserDescriptorFactory.createSingleFolderDescriptor();
      BrowseFolderActionListener<JTextField> listener = new BrowseFolderActionListener(TFSBundle.message("choose.local.path.title"), TFSBundle.message("choose.local.path.description"), this.myLocalPathField, (Project)null, descriptor, TextComponentAccessor.TEXT_FIELD_WHOLE_TEXT);
      this.myServerPathLabel.setLabelFor(this.myServerPathForm.getPreferredFocusedComponent());
      this.myLocalPathField.addActionListener(listener);
      this.myMessageLabel.setIcon(UIUtil.getBalloonWarningIcon());
   }

   public void initialize(TfsServerUiModel server, String initialPath) {
      this.myServerPathForm.initialize(server, initialPath);
   }

   public String getLocalPath() {
      return this.myLocalPathField.getText();
   }

   public JPanel getContentPanel() {
      return this.myContentPanel;
   }

   @Nullable
   public String getServerPath() {
      return this.myServerPathForm.getSelectedPath();
   }

   public void addListener(ChangeListener listener) {
      this.myEventDispatcher.addListener(listener);
   }

   public void setMessage(String text, boolean error) {
      if (text != null) {
         this.myMessageLabel.setVisible(true);
         this.myMessageLabel.setText(text);
         this.myMessageLabel.setIcon(error
             ? UIUtil.getBalloonWarningIcon()
             : EmptyIcon.create(0, UIUtil.getBalloonWarningIcon().getIconHeight()));
      } else {
         this.myMessageLabel.setVisible(false);
      }

   }

   public JComponent getPreferredFocusedComponent() {
      return this.myServerPathForm.getPreferredFocusedComponent();
   }

   public void dispose() {
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }

   private void $$$setupUI$$$() {
      this.myLocalPathField = new TextFieldWithBrowseButton();
      this.myContentPanel = new JPanel(new BorderLayout(8, 8));
      this.myMessageLabel = new JLabel();
      this.myServerPathLabel = new JLabel("Source path:");
      this.myLocalPathLabel = new JLabel("Destination:");

      JPanel serverPanel = new JPanel(new BorderLayout(4, 4));
      serverPanel.add(this.myServerPathLabel, BorderLayout.NORTH);
      serverPanel.add(this.myServerPathForm.getContentPane(), BorderLayout.CENTER);

      JPanel localPanel = new JPanel(new BorderLayout(4, 4));
      localPanel.add(this.myLocalPathLabel, BorderLayout.WEST);
      localPanel.add(this.myLocalPathField, BorderLayout.CENTER);

      this.myContentPanel.add(serverPanel, BorderLayout.CENTER);
      this.myContentPanel.add(localPanel, BorderLayout.NORTH);
      this.myContentPanel.add(this.myMessageLabel, BorderLayout.SOUTH);
   }
}
