package org.jetbrains.tfsIntegration.checkin;

public interface Memento {
  Memento createChild(String name);

  Memento copyChild(Memento child);

  Memento getChild(String name);

  Memento[] getChildren(String name);

  String getName();

  Double getDouble(String key);

  Float getFloat(String key);

  Integer getInteger(String key);

  Long getLong(String key);

  String getString(String key);

  Boolean getBoolean(String key);

  String getTextData();

  void putDouble(String key, double value);

  void putFloat(String key, float value);

  void putInteger(String key, int value);

  void putLong(String key, long value);

  void putMemento(Memento memento);

  void putString(String key, String value);

  void putBoolean(String key, boolean value);

  void putTextData(String data);
}
