package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.ValidationInfo;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.openapi.wm.IdeFocusManager;
import com.intellij.ui.DocumentAdapter;
import com.intellij.ui.HyperlinkLabel;
import com.intellij.ui.SimpleListCellRenderer;
import com.intellij.util.EventDispatcher;
import com.intellij.util.Function;
import com.intellij.util.net.HttpConfigurable;
import java.awt.Graphics;
import java.awt.event.ActionListener;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.HyperlinkEvent;
import javax.swing.event.HyperlinkListener;
import javax.swing.event.HyperlinkEvent.EventType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.tfsIntegration.core.TFSBundle;
import org.jetbrains.tfsIntegration.core.configuration.Credentials;
import org.jetbrains.tfsIntegration.core.tfs.TfsUtil;
import org.jetbrains.tfsIntegration.webservice.auth.NativeNTLM2Scheme;

public class TfsLoginForm {
   private JTextField myAddressField;
   private JTextField myUsernameField;
   private JTextField myDomainField;
   private JPasswordField myPasswordField;
   private JCheckBox myStorePasswordCheckbox;
   private JPanel myContentPane;
   private HyperlinkLabel myProxyPasswordLabel;
   private JPasswordField myProxyPasswordField;
   private JPanel myProxyPanel;
   private JLabel myUsernameLabel;
   private JLabel myDomainLabel;
   private JLabel myPasswordLabel;
   private ComboBox<Credentials.Type> myTypeCombo;
   private final EventDispatcher<ChangeListener> myEventDispatcher;

   public TfsLoginForm(URI initialUri, Credentials initialCredentials, boolean allowUrlChange) {
      this.$$$setupUI$$$();
      this.myEventDispatcher = EventDispatcher.create(ChangeListener.class);
      this.myAddressField.setText(initialUri != null ? TfsUtil.getPresentableUri(initialUri) : null);
      this.myAddressField.setEditable(allowUrlChange);
      this.myUsernameField.setText(initialCredentials != null ? initialCredentials.getUserName() : null);
      this.myDomainField.setText(initialCredentials != null ? initialCredentials.getDomain() : null);
      this.myPasswordField.setText(initialCredentials != null ? initialCredentials.getPassword() : null);
      DocumentListener changeListener = new DocumentAdapter() {
         protected void textChanged(@NotNull DocumentEvent e) {
            if (e == null) {
               $$$reportNull$$$0(0);
            }

            ((ChangeListener)TfsLoginForm.this.myEventDispatcher.getMulticaster()).stateChanged(new ChangeEvent(this));
         }
      };
      this.myAddressField.getDocument().addDocumentListener(changeListener);
      this.myUsernameField.getDocument().addDocumentListener(changeListener);
      this.myDomainField.getDocument().addDocumentListener(changeListener);
      this.myPasswordField.getDocument().addDocumentListener(changeListener);
      this.myProxyPasswordLabel.setHyperlinkText("", TFSBundle.message("login.dialog.proxy.label.1"), TFSBundle.message("login.dialog.proxy.label.2"));
      this.myProxyPasswordLabel.addHyperlinkListener(new HyperlinkListener() {
         public void hyperlinkUpdate(HyperlinkEvent e) {
            if (e.getEventType() == EventType.ACTIVATED) {
               HttpConfigurable.editConfigurable(TfsLoginForm.this.myContentPane);
            }

         }
      });
      if (TfsLoginDialog.shouldPromptForProxyPassword(false)) {
         HttpConfigurable hc = HttpConfigurable.getInstance();
         this.myProxyPasswordField.setText(hc.getPlainProxyPassword());
         this.myProxyPanel.setVisible(true);
      } else {
         this.myProxyPanel.setVisible(false);
      }

      this.myTypeCombo.setRenderer(SimpleListCellRenderer.create("", Credentials.Type::getPresentableText));
      if (NativeNTLM2Scheme.isAvailable()) {
         this.myTypeCombo.setModel(new DefaultComboBoxModel(new Credentials.Type[]{Credentials.Type.NtlmNative, Credentials.Type.NtlmExplicit, Credentials.Type.Alternate}));
         this.myTypeCombo.setSelectedItem(initialCredentials == null ? Credentials.Type.NtlmNative : initialCredentials.getType());
      } else {
         this.myTypeCombo.setModel(new DefaultComboBoxModel(new Credentials.Type[]{Credentials.Type.NtlmExplicit, Credentials.Type.Alternate}));
      }

      this.myTypeCombo.addActionListener((e) -> {
         this.updateOnTypeChange();
         if (this.getCredentialsType() != Credentials.Type.NtlmNative) {
            IdeFocusManager.findInstanceByComponent(this.myContentPane).requestFocus(this.myUsernameField, true);
         }

      });
      this.myTypeCombo.addActionListener((e) -> {
         ((ChangeListener)this.myEventDispatcher.getMulticaster()).stateChanged(new ChangeEvent(this));
      });
      this.updateOnTypeChange();
   }

   private Credentials.Type getCredentialsType() {
      return (Credentials.Type)this.myTypeCombo.getSelectedItem();
   }

   private void updateOnTypeChange() {
      boolean isNative = this.getCredentialsType() == Credentials.Type.NtlmNative;
      this.myUsernameLabel.setEnabled(!isNative);
      this.myUsernameField.setEnabled(!isNative);
      this.myDomainLabel.setEnabled(this.getCredentialsType() == Credentials.Type.NtlmExplicit);
      this.myDomainField.setEnabled(this.getCredentialsType() == Credentials.Type.NtlmExplicit);
      this.myPasswordLabel.setEnabled(!isNative);
      this.myPasswordField.setEnabled(!isNative);
      this.myStorePasswordCheckbox.setEnabled(!isNative);
      ((ChangeListener)this.myEventDispatcher.getMulticaster()).stateChanged(new ChangeEvent(this));
   }

   public JComponent getPreferredFocusedComponent() {
      if (this.myAddressField.isEditable()) {
         return this.myAddressField;
      } else {
         return (JComponent)(StringUtil.isEmpty(this.myUsernameField.getText()) ? this.myUsernameField : this.myPasswordField);
      }
   }

   public JPanel getContentPane() {
      return this.myContentPane;
   }

   public String getUrl() {
      return this.myAddressField.getText();
   }

   public String getUsername() {
      return this.myUsernameField.getText();
   }

   public String getDomain() {
      return this.myDomainField.getText();
   }

   public String getPassword() {
      return String.valueOf(this.myPasswordField.getPassword());
   }

   public Credentials getCredentials() {
      return this.getCredentialsType() == Credentials.Type.NtlmNative ? Credentials.createNative() : new Credentials(this.getUsername(), this.getDomain(), this.getPassword(), this.myStorePasswordCheckbox.isSelected(), this.getCredentialsType());
   }

   public void addListener(ChangeListener listener) {
      this.myEventDispatcher.addListener(listener);
   }

   public void removeListener(ChangeListener listener) {
      this.myEventDispatcher.removeListener(listener);
   }

   public String getProxyPassword() {
      return String.valueOf(this.myProxyPasswordField.getPassword());
   }

   private void createUIComponents() {
      this.myProxyPasswordLabel = new HyperlinkLabel() {
         protected void applyRenderingHints(Graphics g) {
         }
      };
   }

   public boolean isUseNative() {
      return this.getCredentialsType() == Credentials.Type.NtlmNative;
   }

   List<ValidationInfo> validate() {
      List<ValidationInfo> result = new ArrayList();
      if (StringUtil.isEmptyOrSpaces(this.getUrl())) {
         result.add(new ValidationInfo(TFSBundle.message("login.dialog.address.empty"), this.myAddressField));
      } else if (TfsUtil.getUrl(this.getUrl(), false, false) == null) {
         result.add(new ValidationInfo(TFSBundle.message("login.dialog.address.invalid"), this.myAddressField));
      }

      if (!this.isUseNative() && StringUtil.isEmptyOrSpaces(this.getUsername())) {
         result.add(new ValidationInfo(TFSBundle.message("login.dialog.username.empty"), this.myUsernameField));
      }

      return result;
   }

   private static void $$$reportNull$$$0(int index) {
      throw new IllegalArgumentException("Argument for  parameter must not be null");
   }

   private void $$$setupUI$$$() {
      org.jetbrains.tfsIntegration.ui.UiDesignerFallback.setup(this);
   }
}
