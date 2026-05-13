package org.jetbrains.tfsIntegration.core;

public final class RestTfvcVerifiedLocalVersionEntry {
  private String serverUri;
  private String workspaceName;
  private String workspaceOwner;
  private String serverPath;
  private String localPath;
  private int itemId;
  private int localVersion;
  private int changesetId;
  private int encoding;
  private long fileLength;
  private String localContentSha256;
  private String serverHashValue;
  private long fileLastModifiedMillis;
  private long verifiedAtMillis;

  public RestTfvcVerifiedLocalVersionEntry() {
  }

  public RestTfvcVerifiedLocalVersionEntry(String serverUri,
                                           String workspaceName,
                                           String workspaceOwner,
                                           String serverPath,
                                           String localPath,
                                           int itemId,
                                           int localVersion,
                                           int changesetId,
                                           int encoding,
                                           long fileLength,
                                           String localContentSha256,
                                           String serverHashValue,
                                           long verifiedAtMillis) {
    this(serverUri,
        workspaceName,
        workspaceOwner,
        serverPath,
        localPath,
        itemId,
        localVersion,
        changesetId,
        encoding,
        fileLength,
        localContentSha256,
        serverHashValue,
        0L,
        verifiedAtMillis);
  }

  public RestTfvcVerifiedLocalVersionEntry(String serverUri,
                                           String workspaceName,
                                           String workspaceOwner,
                                           String serverPath,
                                           String localPath,
                                           int itemId,
                                           int localVersion,
                                           int changesetId,
                                           int encoding,
                                           long fileLength,
                                           String localContentSha256,
                                           String serverHashValue,
                                           long fileLastModifiedMillis,
                                           long verifiedAtMillis) {
    this.serverUri = clean(serverUri);
    this.workspaceName = clean(workspaceName);
    this.workspaceOwner = clean(workspaceOwner);
    this.serverPath = clean(serverPath);
    this.localPath = clean(localPath);
    this.itemId = itemId;
    this.localVersion = localVersion;
    this.changesetId = changesetId;
    this.encoding = encoding;
    this.fileLength = fileLength;
    this.localContentSha256 = clean(localContentSha256);
    this.serverHashValue = clean(serverHashValue);
    this.fileLastModifiedMillis = fileLastModifiedMillis;
    this.verifiedAtMillis = verifiedAtMillis;
  }

  public String getServerUri() {
    return serverUri;
  }

  public void setServerUri(String serverUri) {
    this.serverUri = clean(serverUri);
  }

  public String getWorkspaceName() {
    return workspaceName;
  }

  public void setWorkspaceName(String workspaceName) {
    this.workspaceName = clean(workspaceName);
  }

  public String getWorkspaceOwner() {
    return workspaceOwner;
  }

  public void setWorkspaceOwner(String workspaceOwner) {
    this.workspaceOwner = clean(workspaceOwner);
  }

  public String getServerPath() {
    return serverPath;
  }

  public void setServerPath(String serverPath) {
    this.serverPath = clean(serverPath);
  }

  public String getLocalPath() {
    return localPath;
  }

  public void setLocalPath(String localPath) {
    this.localPath = clean(localPath);
  }

  public int getItemId() {
    return itemId;
  }

  public void setItemId(int itemId) {
    this.itemId = itemId;
  }

  public int getLocalVersion() {
    return localVersion;
  }

  public void setLocalVersion(int localVersion) {
    this.localVersion = localVersion;
  }

  public int getChangesetId() {
    return changesetId;
  }

  public void setChangesetId(int changesetId) {
    this.changesetId = changesetId;
  }

  public int getEncoding() {
    return encoding;
  }

  public void setEncoding(int encoding) {
    this.encoding = encoding;
  }

  public long getFileLength() {
    return fileLength;
  }

  public void setFileLength(long fileLength) {
    this.fileLength = fileLength;
  }

  public String getLocalContentSha256() {
    return localContentSha256;
  }

  public void setLocalContentSha256(String localContentSha256) {
    this.localContentSha256 = clean(localContentSha256);
  }

  public String getServerHashValue() {
    return serverHashValue;
  }

  public void setServerHashValue(String serverHashValue) {
    this.serverHashValue = clean(serverHashValue);
  }

  public long getVerifiedAtMillis() {
    return verifiedAtMillis;
  }

  public long getFileLastModifiedMillis() {
    return fileLastModifiedMillis;
  }

  public void setFileLastModifiedMillis(long fileLastModifiedMillis) {
    this.fileLastModifiedMillis = fileLastModifiedMillis;
  }

  public void setVerifiedAtMillis(long verifiedAtMillis) {
    this.verifiedAtMillis = verifiedAtMillis;
  }

  public RestTfvcVerifiedLocalVersionEntry copy() {
    return new RestTfvcVerifiedLocalVersionEntry(
        serverUri,
        workspaceName,
        workspaceOwner,
        serverPath,
        localPath,
        itemId,
        localVersion,
        changesetId,
        encoding,
        fileLength,
        localContentSha256,
        serverHashValue,
        fileLastModifiedMillis,
        verifiedAtMillis);
  }

  boolean hasRequiredTuple() {
    return notBlank(serverUri)
        && notBlank(workspaceName)
        && notBlank(workspaceOwner)
        && notBlank(serverPath)
        && notBlank(localPath)
        && (notBlank(localContentSha256) || fileLastModifiedMillis > 0)
        && itemId >= RestTfvcVerifiedLocalVersionStore.UNKNOWN_ITEM_ID
        && localVersion > 0
        && changesetId > 0
        && fileLength >= 0;
  }

  private static boolean notBlank(String value) {
    return value != null && !value.trim().isEmpty();
  }

  private static String clean(String value) {
    return value == null ? null : value.trim();
  }
}
