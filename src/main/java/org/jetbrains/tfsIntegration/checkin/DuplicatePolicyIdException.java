package org.jetbrains.tfsIntegration.checkin;

public class DuplicatePolicyIdException extends Exception {
  private final String myId;

  public DuplicatePolicyIdException(String duplicateId) {
    myId = duplicateId;
  }

  public String getDuplicateId() {
    return myId;
  }
}
