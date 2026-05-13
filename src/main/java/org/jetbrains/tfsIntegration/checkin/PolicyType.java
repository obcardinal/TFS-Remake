package org.jetbrains.tfsIntegration.checkin;

public final class PolicyType {
  public static final String DEFAULT_INSTALLATION_INSTRUCTIONS = "(No installation instructions provided)";
  public static final String DEFAULT_DESCRIPTION = "(No description)";

  private final String myId;
  private final String myName;
  private final String myDescription;
  private final String myInstallationInstructions;

  public PolicyType(String id, String name, String description, String installationInstructions) {
    if (id == null) {
      throw new IllegalArgumentException("id must not be null");
    }
    if (name == null) {
      throw new IllegalArgumentException("name must not be null");
    }
    myId = id;
    myName = name;
    myDescription = description;
    myInstallationInstructions = installationInstructions;
  }

  public String getId() {
    return myId;
  }

  public String getName() {
    return myName;
  }

  public String getDescription() {
    return myDescription != null ? myDescription : DEFAULT_DESCRIPTION;
  }

  public String getInstallationInstructions() {
    return myInstallationInstructions != null
        ? myInstallationInstructions
        : DEFAULT_INSTALLATION_INSTRUCTIONS;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    PolicyType that = (PolicyType) o;
    return myId.equals(that.myId);
  }

  @Override
  public int hashCode() {
    return myId.hashCode();
  }
}
