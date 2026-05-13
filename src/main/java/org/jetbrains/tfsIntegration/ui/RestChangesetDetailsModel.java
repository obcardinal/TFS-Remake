package org.jetbrains.tfsIntegration.ui;

import com.intellij.util.text.DateFormatUtil;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcChange;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangeset;
import org.jetbrains.tfsIntegration.tfvc.TfvcIdentity;

public final class RestChangesetDetailsModel {
  private final int changesetId;
  private final String date;
  private final String author;
  private final String checkedInBy;
  private final String comment;
  private final List<RestChangesetChangedItemModel> changedItems;
  private final boolean truncated;

  public RestChangesetDetailsModel(int changesetId,
                                   String date,
                                   String author,
                                   String checkedInBy,
                                   String comment,
                                   List<RestChangesetChangedItemModel> changedItems,
                                   boolean truncated) {
    this.changesetId = changesetId;
    this.date = safe(date);
    this.author = safe(author);
    this.checkedInBy = safe(checkedInBy);
    this.comment = safe(comment);
    this.changedItems = changedItems == null
        ? Collections.<RestChangesetChangedItemModel>emptyList()
        : Collections.unmodifiableList(new ArrayList<RestChangesetChangedItemModel>(changedItems));
    this.truncated = truncated;
  }

  public static RestChangesetDetailsModel from(TfvcChangeset changeset,
                                               List<TfvcChange> changes,
                                               boolean truncated) {
    List<RestChangesetChangedItemModel> items = new ArrayList<RestChangesetChangedItemModel>();
    if (changes != null) {
      for (TfvcChange change : changes) {
        items.add(RestChangesetChangedItemModel.from(change));
      }
    }
    if (changeset == null) {
      return new RestChangesetDetailsModel(0, "", "", "", "", items, truncated);
    }
    return new RestChangesetDetailsModel(
        changeset.getChangesetId(),
        changeset.getCreatedDate() == null ? "" : DateFormatUtil.formatDateTime(Date.from(changeset.getCreatedDate())),
        identityText(changeset.getAuthor()),
        identityText(changeset.getCheckedInBy()),
        changeset.getComment(),
        items,
        truncated);
  }

  public int getChangesetId() {
    return changesetId;
  }

  public String getDate() {
    return date;
  }

  public String getAuthor() {
    return author;
  }

  public String getCheckedInBy() {
    return checkedInBy;
  }

  public String getComment() {
    return comment;
  }

  public List<RestChangesetChangedItemModel> getChangedItems() {
    return changedItems;
  }

  public boolean isTruncated() {
    return truncated;
  }

  private static String identityText(TfvcIdentity identity) {
    if (identity == null) {
      return "";
    }
    if (hasText(identity.getDisplayName())) {
      return identity.getDisplayName();
    }
    return stripDomain(identity.getUniqueName());
  }

  private static String stripDomain(String value) {
    if (value == null) {
      return "";
    }
    int slash = value.indexOf('\\');
    return slash >= 0 && slash + 1 < value.length() ? value.substring(slash + 1) : value;
  }

  private static String safe(String value) {
    return value == null ? "" : SecretRedactor.redact(value);
  }

  private static boolean hasText(String value) {
    return value != null && !value.trim().isEmpty();
  }
}
