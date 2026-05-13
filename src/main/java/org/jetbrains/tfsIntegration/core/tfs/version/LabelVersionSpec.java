package org.jetbrains.tfsIntegration.core.tfs.version;

import javax.xml.namespace.QName;
import javax.xml.stream.XMLStreamException;
import org.apache.axiom.om.OMFactory;
import org.apache.axis2.databinding.utils.writer.MTOMAwareXMLStreamWriter;

public class LabelVersionSpec extends VersionSpecBase {
  private final String myLabel;
  private final String myScope;

  public LabelVersionSpec(String label, String scope) {
    myLabel = label;
    myScope = scope;
  }

  @Override
  protected void writeAttributes(QName parentQName, OMFactory factory, MTOMAwareXMLStreamWriter xmlWriter)
      throws XMLStreamException {
    writeVersionAttribute("", "xmlns:xsi", "http://www.w3.org/2001/XMLSchema-instance", xmlWriter);
    writeVersionAttribute("", "xsi:type", "LabelVersionSpec", xmlWriter);
    writeVersionAttribute("", "label", myLabel, xmlWriter);
    if (myScope != null) {
      writeVersionAttribute("", "scope", myScope, xmlWriter);
    }
  }

  @Override
  public String getPresentableString() {
    return myScope != null ? myLabel + '@' + myScope : myLabel;
  }

  public String getLabel() {
    return myLabel;
  }

  public String getScope() {
    return myScope;
  }

  public static LabelVersionSpec fromStringRepresentation(String value) {
    int at = value.indexOf('@');
    if (at != -1) {
      return new LabelVersionSpec(value.substring(0, at), value.substring(at + 1));
    }
    return new LabelVersionSpec(value, null);
  }
}
