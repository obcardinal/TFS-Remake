package org.jetbrains.tfsIntegration.ui;

import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Conflict;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ConflictType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import org.jetbrains.tfsIntegration.core.tfs.VersionControlPath;

public final class ConflictsTableRowMapper {
  private static final Comparator<Conflict> CONFLICT_DISPLAY_ORDER = new Comparator<Conflict>() {
    @Override
    public int compare(Conflict first, Conflict second) {
      return displayName(first).compareTo(displayName(second));
    }
  };

  private ConflictsTableRowMapper() {
  }

  public static List<Conflict> sortedPayload(Iterable<? extends Conflict> conflicts) {
    if (conflicts == null) {
      return Collections.emptyList();
    }
    List<Conflict> result = new ArrayList<Conflict>();
    for (Conflict conflict : conflicts) {
      if (conflict != null) {
        result.add(conflict);
      }
    }
    Collections.sort(result, CONFLICT_DISPLAY_ORDER);
    return result;
  }

  public static List<ConflictTableRow> fromLegacyConflicts(List<Conflict> conflicts) {
    if (conflicts == null || conflicts.isEmpty()) {
      return Collections.emptyList();
    }
    List<ConflictTableRow> rows = new ArrayList<ConflictTableRow>(conflicts.size());
    for (Conflict conflict : conflicts) {
      rows.add(fromLegacyConflict(conflict));
    }
    return rows;
  }

  public static ConflictTableRow fromLegacyConflict(Conflict conflict) {
    return new ConflictTableRow(displayName(conflict));
  }

  public static String displayName(Conflict conflict) {
    if (conflict == null) {
      return "";
    }
    String path;
    if (conflict.getCtype() == ConflictType.Merge) {
      path = conflict.getTgtlitem() != null ? conflict.getTgtlitem() : conflict.getSrclitem();
    } else {
      path = conflict.getSrclitem() != null ? conflict.getSrclitem() : conflict.getTgtlitem();
    }
    return VersionControlPath.localPathFromTfsRepresentation(path);
  }
}
