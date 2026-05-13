package org.jetbrains.tfsIntegration.checkin;

public class PolicyDescriptor {
  private boolean myEnabled;
  private final PolicyType myType;

  public PolicyDescriptor(PolicyType type, boolean enabled) {
    if (type == null) {
      throw new IllegalArgumentException("type must not be null");
    }
    myEnabled = enabled;
    myType = type;
  }

  public boolean isEnabled() {
    return myEnabled;
  }

  public void setEnabled(Boolean enabled) {
    myEnabled = enabled.booleanValue();
  }

  public PolicyType getType() {
    return myType;
  }
}
