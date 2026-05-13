package org.jetbrains.tfsIntegration.checkin;

import org.jdom.Element;
import org.jetbrains.annotations.NotNull;

public abstract class MementoStoredPolicyBase extends PolicyBase {
  protected abstract void loadConfiguration(Memento memento);

  protected abstract void saveConfiguration(Memento memento);

  public final void loadState(@NotNull Element element) {
    loadConfiguration(new XMLMemento(checkNotNullParameter(element, "loadState")));
  }

  public final void saveState(@NotNull Element element) {
    saveConfiguration(new XMLMemento(checkNotNullParameter(element, "saveState")));
  }

  private static <T> T checkNotNullParameter(T value, String methodName) {
    if (value == null) {
      throw new IllegalArgumentException(String.format(
          "Argument for @NotNull parameter '%s' of %s.%s must not be null",
          "element",
          "org/jetbrains/tfsIntegration/checkin/MementoStoredPolicyBase",
          methodName
      ));
    }
    return value;
  }
}
