package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.wm.IdeFocusManager;
import com.intellij.ui.DocumentAdapter;
import com.intellij.util.EventDispatcher;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.net.URI;
import java.text.MessageFormat;
import java.util.EventListener;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.tfsIntegration.core.tfs.TfsUtil;

public class ProxySettingsForm {
   private JPanel myContentPane;
   private JRadioButton myNoProxyRadioButton;
   private JRadioButton myProxyServerRadioButton;
   private JTextField myProxyServerTextField;
   private JLabel myMessageLabel;
   private JLabel myInfoLabel;
   private JLabel myProxyUrlLabel;
   private final EventDispatcher<ProxySettingsForm.Listener> myEventDispatcher;

   public ProxySettingsForm(@Nullable URI initialProxyUri, @Nullable String serverQualifiedUsername) {
      this.$$$setupUI$$$();
      this.myEventDispatcher = EventDispatcher.create(ProxySettingsForm.Listener.class);
      if (initialProxyUri == null) {
         this.myNoProxyRadioButton.setSelected(true);
      } else {
         this.myProxyServerRadioButton.setSelected(true);
         this.myProxyServerTextField.setText(initialProxyUri.toString());
      }

      ActionListener radioButtonListener = new ActionListener() {
         public void actionPerformed(ActionEvent e) {
            ProxySettingsForm.this.updateContols();
            ((ProxySettingsForm.Listener)ProxySettingsForm.this.myEventDispatcher.getMulticaster()).stateChanged();
         }
      };
      this.myNoProxyRadioButton.addActionListener(radioButtonListener);
      this.myProxyServerRadioButton.addActionListener(radioButtonListener);
      this.myProxyServerTextField.getDocument().addDocumentListener(new DocumentAdapter() {
         protected void textChanged(@NotNull DocumentEvent e) {
            if (e == null) {
               $$$reportNull$$$0(0);
            }

            ((ProxySettingsForm.Listener)ProxySettingsForm.this.myEventDispatcher.getMulticaster()).stateChanged();
         }
      });
      String infoMessage = MessageFormat.format("Credentials to connect to the proxy: {0}", serverQualifiedUsername != null ? serverQualifiedUsername : "(not specified)");
      this.myInfoLabel.setText(infoMessage);
      this.updateContols();
   }

   private void updateContols() {
      this.myProxyServerTextField.setEnabled(this.myProxyServerRadioButton.isSelected());
      this.myInfoLabel.setEnabled(this.myProxyServerRadioButton.isSelected());
      this.myProxyUrlLabel.setEnabled(this.myProxyServerRadioButton.isSelected());
      if (this.myProxyServerRadioButton.isSelected()) {
         IdeFocusManager.getGlobalInstance().doWhenFocusSettlesDown(() -> {
            IdeFocusManager.getGlobalInstance().requestFocus(this.myProxyServerTextField, true);
         });
      }

   }

   public JComponent getContentPane() {
      return this.myContentPane;
   }

   public void addListener(ProxySettingsForm.Listener listener) {
      this.myEventDispatcher.addListener(listener);
   }

   public void removeListener(ProxySettingsForm.Listener listener) {
      this.myEventDispatcher.removeListener(listener);
   }

   public boolean isValid() {
      return this.myNoProxyRadioButton.isSelected() || TfsUtil.getUrl(this.myProxyServerTextField.getText(), true, true) != null;
   }

   @Nullable
   public URI getProxyUri() {
      return this.myNoProxyRadioButton.isSelected() ? null : TfsUtil.getUrl(this.myProxyServerTextField.getText(), true, true);
   }

   public void setMessage(@Nullable String message) {
      this.myMessageLabel.setText(message);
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
