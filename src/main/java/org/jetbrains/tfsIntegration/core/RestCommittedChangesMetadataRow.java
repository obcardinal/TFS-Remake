package org.jetbrains.tfsIntegration.core;

import java.time.format.DateTimeFormatter;
import org.jetbrains.tfsIntegration.tfvc.SecretRedactor;
import org.jetbrains.tfsIntegration.tfvc.TfvcChangesetRef;
import org.jetbrains.tfsIntegration.tfvc.TfvcIdentity;

public final class RestCommittedChangesMetadataRow {
  private final int changesetId;
  private final String date;
  private final String author;
  private final String comment;
  private final String url;

  public RestCommittedChangesMetadataRow(int changesetId, String date, String author, String comment, String url) {
    this.changesetId = changesetId;
    this.date = safe(date);
    this.author = safe(author);
    this.comment = safe(comment);
    this.url = safe(url);
  }

  public static RestCommittedChangesMetadataRow from(TfvcChangesetRef changeset) {
    if (changeset == null) {
      return new RestCommittedChangesMetadataRow(0, "", "", "", "");
    }
    return new RestCommittedChangesMetadataRow(
        changeset.getChangesetId(),
        changeset.getCreatedDate() == null
            ? ""
            : DateTimeFormatter.ISO_INSTANT.format(changeset.getCreatedDate()),
        identityText(changeset.getCheckedInBy() == null ? changeset.getAuthor() : changeset.getCheckedInBy()),
        changeset.getComment(),
        changeset.getUrl());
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

  public String getComment() {
    return comment;
  }

  public String getUrl() {
    return url;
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
