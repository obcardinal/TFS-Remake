package org.jetbrains.tfsIntegration.core.tfs.modern;

import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ArrayOfChange;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ArrayOfItem;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Change;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ChangeType_type0;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Changeset;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.Item;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.ItemType;
import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.VersionControlLabel;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import org.jetbrains.tfsIntegration.tfvc.TfvcChange;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangeset;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetRef;
import org.jetbrains.tfsIntegration.tfvc.TfvcIdentity;
import org.jetbrains.tfsIntegration.tfvc.TfvcItem;
import org.jetbrains.tfsIntegration.tfvc.TfvcLabel;

public final class SoapTfvcMapper {
  private SoapTfvcMapper() {
  }

  public static Item toSoapItem(TfvcItem source, boolean generateDownloadUrl) {
    return toSoapItem(source, generateDownloadUrl, null);
  }

  public static Item toSoapItem(TfvcItem source, boolean generateDownloadUrl, Integer fallbackItemId) {
    if (source == null) {
      return null;
    }
    Item item = new Item();
    item.setItem(source.getPath());
    item.setItemid(source.getItemId() == null
        ? (fallbackItemId == null ? Integer.MIN_VALUE : fallbackItemId)
        : source.getItemId());
    item.setCs(source.getVersion());
    item.setDid(Integer.MIN_VALUE);
    item.setType(source.isFolder() ? ItemType.Folder : ItemType.File);
    item.setLen(source.getSize() == null ? 0L : source.getSize());
    if (source.getEncoding() != null) {
      item.setEnc(source.getEncoding().intValue());
    }
    if (generateDownloadUrl && !source.isFolder() && source.getPath() != null && source.getVersion() > 0) {
      item.setDurl(RestDownloadKey.create(source.getPath(), source.getVersion()));
    }
    return item;
  }

  public static Change toSoapChange(TfvcChange source, boolean generateDownloadUrl) {
    Change change = new Change();
    TfvcItem item = source == null ? null : source.getItem();
    change.setItem(toSoapItem(item, generateDownloadUrl));
    change.setType(toSoapChangeType(source == null ? null : source.getChangeType(), item));
    return change;
  }

  public static Changeset toSoapChangeset(TfvcChangesetRef source, List<TfvcChange> changes, boolean generateDownloadUrls) {
    Changeset changeset = new Changeset();
    changeset.setCset(source.getChangesetId());
    changeset.setComment(source.getComment() == null ? "" : source.getComment());
    changeset.setDate(toCalendar(source.getCreatedDate()));
    changeset.setOwner(identityName(source.getAuthor()));
    changeset.setOwnerdisp(identityDisplayName(source.getAuthor()));
    changeset.setCmtr(identityName(source.getCheckedInBy()));
    changeset.setCmtrdisp(identityDisplayName(source.getCheckedInBy()));

    ArrayOfChange array = new ArrayOfChange();
    List<TfvcChange> safeChanges = changes == null ? new ArrayList<TfvcChange>() : changes;
    Change[] soapChanges = new Change[safeChanges.size()];
    for (int i = 0; i < safeChanges.size(); i++) {
      soapChanges[i] = toSoapChange(safeChanges.get(i), generateDownloadUrls);
    }
    array.setChange(soapChanges);
    changeset.setChanges(array);
    return changeset;
  }

  public static Changeset toSoapChangeset(TfvcChangeset source, boolean generateDownloadUrls) {
    return toSoapChangeset(source, source.getChanges(), generateDownloadUrls);
  }

  public static VersionControlLabel toSoapLabel(TfvcLabel source, List<TfvcItem> items, boolean generateDownloadUrls) {
    VersionControlLabel label = new VersionControlLabel();
    if (source == null) {
      return label;
    }
    label.setName(nullToEmpty(source.getName()));
    label.setScope(nullToEmpty(source.getLabelScope()));
    label.setComment(nullToEmpty(source.getDescription()));
    label.setDate(toCalendar(source.getModifiedDate()));
    label.setOwner(identityName(source.getOwner()));
    label.setOwnerdisp(identityDisplayName(source.getOwner()));
    label.setOwneruniq(identityName(source.getOwner()));
    Integer id = integerOrNull(source.getId());
    if (id != null) {
      label.setLid(id.intValue());
    }
    if (items != null) {
      ArrayOfItem array = new ArrayOfItem();
      Item[] soapItems = new Item[items.size()];
      for (int i = 0; i < items.size(); i++) {
        soapItems[i] = toSoapItem(items.get(i), generateDownloadUrls);
      }
      array.setItem(soapItems);
      label.setItems(array);
    }
    return label;
  }

  private static ChangeType toSoapChangeType(String value, TfvcItem item) {
    List<ChangeType_type0> values = new ArrayList<ChangeType_type0>();
    String normalized = value == null ? "" : value.toLowerCase(Locale.ROOT);
    String tokenText = normalized.replaceAll("[^a-z]+", " ");
    String compact = tokenText.replace(" ", "");
    addIfTokenPresent(values, tokenText, "rename", ChangeType_type0.Rename);
    addIfTokenPresent(values, tokenText, "delete", ChangeType_type0.Delete);
    addIfTokenPresent(values, tokenText, "undelete", ChangeType_type0.Undelete);
    addIfTokenPresent(values, tokenText, "branch", ChangeType_type0.Branch);
    addIfTokenPresent(values, tokenText, "merge", ChangeType_type0.Merge);
    addIfTokenPresent(values, tokenText, "lock", ChangeType_type0.Lock);
    addIfTokenPresent(values, tokenText, "rollback", ChangeType_type0.Rollback);
    if (compact.contains("sourcerename")) {
      values.add(ChangeType_type0.SourceRename);
    }
    addIfTokenPresent(values, tokenText, "property", ChangeType_type0.Property);

    if (containsToken(tokenText, "add")) {
      values.add(ChangeType_type0.Add);
      values.add(ChangeType_type0.Encoding);
      if (item == null || !item.isFolder()) {
        values.add(ChangeType_type0.Edit);
      }
    } else if (containsToken(tokenText, "edit") || values.isEmpty()) {
      values.add(ChangeType_type0.Edit);
    }

    ChangeType changeType = new ChangeType();
    changeType.setChangeType_type0(values.toArray(new ChangeType_type0[0]));
    return changeType;
  }

  private static void addIfTokenPresent(List<ChangeType_type0> values, String tokenText, String token, ChangeType_type0 value) {
    if (containsToken(tokenText, token)) {
      values.add(value);
    }
  }

  private static boolean containsToken(String tokenText, String token) {
    return (" " + tokenText + " ").contains(" " + token + " ");
  }

  private static Calendar toCalendar(Instant instant) {
    GregorianCalendar calendar = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
    calendar.setTimeInMillis((instant == null ? Instant.EPOCH : instant).toEpochMilli());
    return calendar;
  }

  private static String identityName(TfvcIdentity identity) {
    if (identity == null) {
      return "";
    }
    if (identity.getUniqueName() != null && !identity.getUniqueName().trim().isEmpty()) {
      return identity.getUniqueName();
    }
    return identity.getDisplayName() == null ? "" : identity.getDisplayName();
  }

  private static String identityDisplayName(TfvcIdentity identity) {
    if (identity == null) {
      return "";
    }
    return identity.getDisplayName() == null ? identityName(identity) : identity.getDisplayName();
  }

  private static String nullToEmpty(String value) {
    return value == null ? "" : value;
  }

  private static Integer integerOrNull(String value) {
    if (value == null || value.trim().isEmpty()) {
      return null;
    }
    try {
      return Integer.valueOf(value.trim());
    } catch (NumberFormatException ignored) {
      return null;
    }
  }
}
