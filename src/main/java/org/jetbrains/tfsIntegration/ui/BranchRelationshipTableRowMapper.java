package org.jetbrains.tfsIntegration.ui;

import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.BranchRelative;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Item;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

public final class BranchRelationshipTableRowMapper {
  private BranchRelationshipTableRowMapper() {
  }

  public static List<Item> selectMergeTargetPayloads(Collection<? extends BranchRelative> branches) {
    if (branches == null || branches.isEmpty()) {
      return Collections.emptyList();
    }

    BranchRelative subject = null;
    for (BranchRelative branch : branches) {
      if (branch != null && branch.getReqstd()) {
        subject = branch;
        break;
      }
    }
    if (subject == null) {
      return Collections.emptyList();
    }

    List<Item> result = new ArrayList<Item>();
    for (BranchRelative branch : branches) {
      if (branch == null) {
        continue;
      }
      if (branch.getRelfromid() != subject.getReltoid() && branch.getReltoid() != subject.getRelfromid()) {
        continue;
      }
      Item target = branch.getBranchToItem();
      if (target != null && target.getDid() == Integer.MIN_VALUE) {
        result.add(target);
      }
    }
    return result;
  }

  public static List<BranchRelationshipTableRow> fromLegacyTargetItems(List<? extends Item> items) {
    if (items == null || items.isEmpty()) {
      return Collections.emptyList();
    }
    List<BranchRelationshipTableRow> rows = new ArrayList<BranchRelationshipTableRow>(items.size());
    for (Item item : items) {
      rows.add(fromLegacyTargetItem(item));
    }
    return rows;
  }

  public static BranchRelationshipTableRow fromLegacyTargetItem(Item item) {
    return new BranchRelationshipTableRow(item != null ? item.getItem() : null);
  }
}
