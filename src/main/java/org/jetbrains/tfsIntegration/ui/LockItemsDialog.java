package org.jetbrains.tfsIntegration.ui;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.LockLevel;
import org.jetbrains.tfsIntegration.core.tfs.locks.LockItemModel;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JComponent;
import java.awt.event.ActionEvent;
import java.util.List;

public class LockItemsDialog extends DialogWrapper {
  public static final int LOCK_EXIT_CODE = 2;
  public static final int UNLOCK_EXIT_CODE = 3;

  private final LockItemsForm myLockItemsForm;
  private final Action myLockAction;
  private final Action myUnlockAction;

  public LockItemsDialog(Project project, List<LockItemModel> items) {
    super(project, false);
    myLockItemsForm = new LockItemsForm(items);
    setTitle("Lock/Unlock");
    myLockAction = new LockAction();
    myUnlockAction = new UnlockAction();
    init();
    myLockItemsForm.addListener(new LockItemsTableModel.Listener() {
      @Override
      public void selectionChanged() {
        updateControls();
      }
    });
    updateControls();
  }

  @Override
  protected JComponent createCenterPanel() {
    return myLockItemsForm.getContentPane();
  }

  @Override
  protected Action[] createActions() {
    return new Action[]{getLockAction(), getUnlockAction(), getCancelAction()};
  }

  private Action getLockAction() {
    return myLockAction;
  }

  private Action getUnlockAction() {
    return myUnlockAction;
  }

  private void setLockActionEnabled(boolean enabled) {
    myLockAction.setEnabled(enabled);
    myLockItemsForm.setRadioButtonsEnabled(enabled);
  }

  private void setUnlockActionEnabled(boolean enabled) {
    myUnlockAction.setEnabled(enabled);
  }

  private void updateControls() {
    List<LockItemModel> selectedItems = getSelectedItems();
    setLockActionEnabled(!selectedItems.isEmpty() && canAllBeLocked(selectedItems));
    setUnlockActionEnabled(!selectedItems.isEmpty() && canAllBeUnlocked(selectedItems));
  }

  private static boolean canAllBeLocked(List<LockItemModel> items) {
    for (LockItemModel item : items) {
      if (!item.canBeLocked()) {
        return false;
      }
    }
    return true;
  }

  private static boolean canAllBeUnlocked(List<LockItemModel> items) {
    for (LockItemModel item : items) {
      if (!item.canBeUnlocked()) {
        return false;
      }
    }
    return true;
  }

  public List<LockItemModel> getSelectedItems() {
    return myLockItemsForm.getSelectedItems();
  }

  public LockLevel getLockLevel() {
    return myLockItemsForm.getLockLevel();
  }

  @Override
  protected String getDimensionServiceKey() {
    return "TFS.LockItems";
  }

  private class LockAction extends AbstractAction {
    private LockAction() {
      super("Lock");
      putValue(DEFAULT_ACTION, Boolean.TRUE);
    }

    @Override
    public void actionPerformed(ActionEvent e) {
      if (myPerformAction) {
        return;
      }
      try {
        myPerformAction = true;
        if (myLockAction.isEnabled()) {
          close(LOCK_EXIT_CODE);
        }
      } finally {
        myPerformAction = false;
      }
    }
  }

  private class UnlockAction extends AbstractAction {
    private UnlockAction() {
      super("Unlock");
    }

    @Override
    public void actionPerformed(ActionEvent e) {
      if (myPerformAction) {
        return;
      }
      try {
        myPerformAction = true;
        if (myUnlockAction.isEnabled()) {
          close(UNLOCK_EXIT_CODE);
        }
      } finally {
        myPerformAction = false;
      }
    }
  }
}
