package org.jetbrains.tfsIntegration.ui;

import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;

public class ItemInfoForm {
   private final RestItemInfoResult result;
   private final JPanel panel;

   public ItemInfoForm(RestItemInfoResult result) {
      this.result = result == null
          ? RestItemInfoResult.failed("Item metadata is not available.", null)
          : result;
      this.panel = new JPanel(new BorderLayout(8, 8));
      buildUi();
   }

   public JComponent getPanel() {
      return this.panel;
   }

   private void buildUi() {
      RestItemInfoModel model = result.getModel();
      JPanel fields = new JPanel(new GridBagLayout());
      addRow(fields, 0, "Status:", result.getKind().getDisplayText());
      addRow(fields, 1, "Message:", result.getMessage());
      addRow(fields, 2, "Server path:", model == null ? "" : model.getServerPath());
      addRow(fields, 3, "Local path:", model == null ? result.getLocalPath() : model.getLocalPath());
      addRow(fields, 4, "Item id:", model == null ? "" : model.getItemIdText());
      addRow(fields, 5, "Version:", model == null ? "" : model.getVersionText());
      addRow(fields, 6, "Type:", model == null ? "" : model.getItemTypeText());
      addRow(fields, 7, "Content length:", model == null ? "" : model.getContentLengthText());
      addRow(fields, 8, "Encoding:", model == null ? "" : model.getEncodingText());
      addRow(fields, 9, "Hash:", model == null ? "" : model.getHashText());
      addRow(fields, 10, "Deleted:", model == null ? "" : model.getDeletionText());
      addRow(fields, 11, "REST URL:", model == null ? "" : model.getRedactedUrlText());
      addRow(fields, 12, "Branch metadata:", model == null ? "" : model.getBranchMetadataText());
      this.panel.add(fields, BorderLayout.NORTH);

      JTextArea details = new JTextArea(result.getDiagnosticMessage() == null ? "" : result.getDiagnosticMessage());
      details.setEditable(false);
      details.setLineWrap(true);
      details.setWrapStyleWord(true);
      details.setOpaque(false);
      this.panel.add(details, BorderLayout.CENTER);
   }

   private static void addRow(JPanel panel, int row, String label, String value) {
      GridBagConstraints labelConstraints = new GridBagConstraints();
      labelConstraints.gridx = 0;
      labelConstraints.gridy = row;
      labelConstraints.anchor = GridBagConstraints.WEST;
      labelConstraints.insets = new Insets(2, 2, 2, 8);
      panel.add(new JLabel(label), labelConstraints);

      GridBagConstraints valueConstraints = new GridBagConstraints();
      valueConstraints.gridx = 1;
      valueConstraints.gridy = row;
      valueConstraints.weightx = 1.0;
      valueConstraints.fill = GridBagConstraints.HORIZONTAL;
      valueConstraints.anchor = GridBagConstraints.WEST;
      valueConstraints.insets = new Insets(2, 2, 2, 2);
      panel.add(new JLabel(value == null ? "" : value), valueConstraints);
   }
}
