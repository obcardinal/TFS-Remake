package org.jetbrains.tfsIntegration.checkin;

import org.jdom.Element;

import java.util.List;

public class XMLMemento implements Memento {
  private Element myElement;

  public XMLMemento(Element element) {
    myElement = element;
  }

  public Memento createChild(String name) {
    Element child = new Element(name);
    myElement.addContent(child);
    return new XMLMemento(child);
  }

  public Memento copyChild(Memento child) {
    Element childElement = ((XMLMemento) child).myElement.clone();
    myElement.addContent(childElement);
    return new XMLMemento(childElement);
  }

  public Memento getChild(String name) {
    Element child = myElement.getChild(name);
    return child != null ? new XMLMemento(child) : null;
  }

  public Memento[] getChildren(String name) {
    List children = myElement.getChildren(name);
    Memento[] result = new Memento[children.size()];
    for (int i = 0; i < children.size(); i++) {
      result[i] = new XMLMemento((Element) children.get(i));
    }
    return result;
  }

  public String getName() {
    return myElement.getName();
  }

  public Double getDouble(String key) {
    String value = myElement.getAttributeValue(key);
    if (value == null) {
      return null;
    }
    try {
      return new Double(value);
    }
    catch (NumberFormatException e) {
      return null;
    }
  }

  public Float getFloat(String key) {
    String value = myElement.getAttributeValue(key);
    if (value == null) {
      return null;
    }
    try {
      return new Float(value);
    }
    catch (NumberFormatException e) {
      return null;
    }
  }

  public Integer getInteger(String key) {
    String value = myElement.getAttributeValue(key);
    if (value == null) {
      return null;
    }
    try {
      return new Integer(value);
    }
    catch (NumberFormatException e) {
      return null;
    }
  }

  public Long getLong(String key) {
    String value = myElement.getAttributeValue(key);
    if (value == null) {
      return null;
    }
    try {
      return new Long(value);
    }
    catch (NumberFormatException e) {
      return null;
    }
  }

  public String getString(String key) {
    return myElement.getAttributeValue(key);
  }

  public Boolean getBoolean(String key) {
    String value = myElement.getAttributeValue(key);
    return value != null ? Boolean.valueOf(value) : null;
  }

  public String getTextData() {
    String text = myElement.getText();
    return text.length() > 0 ? text : null;
  }

  public void putDouble(String key, double value) {
    myElement.setAttribute(key, String.valueOf(value));
  }

  public void putFloat(String key, float value) {
    myElement.setAttribute(key, String.valueOf(value));
  }

  public void putInteger(String key, int value) {
    myElement.setAttribute(key, String.valueOf(value));
  }

  public void putLong(String key, long value) {
    myElement.setAttribute(key, String.valueOf(value));
  }

  public void putMemento(Memento memento) {
    myElement = ((XMLMemento) memento).myElement.clone();
  }

  public void putString(String key, String value) {
    myElement.setAttribute(key, value);
  }

  public void putBoolean(String key, boolean value) {
    myElement.setAttribute(key, String.valueOf(value));
  }

  public void putTextData(String data) {
    myElement.setText(data);
  }

  public Element getElement() {
    return myElement;
  }
}
