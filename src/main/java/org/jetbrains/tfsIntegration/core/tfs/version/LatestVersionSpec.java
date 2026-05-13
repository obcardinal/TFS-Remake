package org.jetbrains.tfsIntegration.core.tfs.version;

import javax.xml.namespace.QName;
import javax.xml.stream.XMLStreamException;
import org.apache.axiom.om.OMFactory;
import org.apache.axis2.databinding.utils.writer.MTOMAwareXMLStreamWriter;

public class LatestVersionSpec extends VersionSpecBase {
  public static final LatestVersionSpec INSTANCE = new LatestVersionSpec();

  private LatestVersionSpec() {
  }

  @Override
  protected void writeAttributes(QName parentQName, OMFactory factory, MTOMAwareXMLStreamWriter xmlWriter)
      throws XMLStreamException {
    writeVersionAttribute("", "xmlns:xsi", "http://www.w3.org/2001/XMLSchema-instance", xmlWriter);
    writeVersionAttribute("", "xsi:type", "LatestVersionSpec", xmlWriter);
  }

  @Override
  public String getPresentableString() {
    return "Latest";
  }
}
