package org.jetbrains.tfsIntegration.core.tfs.version;

import com.microsoft.schemas.teamfoundation._2005._06.versioncontrol.clientservices._03.VersionSpec;
import javax.xml.namespace.NamespaceContext;
import javax.xml.namespace.QName;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;
import org.apache.axiom.om.OMFactory;
import org.apache.axis2.databinding.utils.BeanUtil;
import org.apache.axis2.databinding.utils.writer.MTOMAwareXMLStreamWriter;

public abstract class VersionSpecBase extends VersionSpec {
  private static final String VERSION_CONTROL_NS =
      "http://schemas.microsoft.com/TeamFoundation/2005/06/VersionControl/ClientServices/03";
  private static final String XSI_PREFIX = "xsi";
  private static final String XMLNS_PREFIX = "xmlns";
  private static final String XSI_NS = "http://www.w3.org/2001/XMLSchema-instance";

  @Override
  public void serialize(QName parentQName, OMFactory factory, MTOMAwareXMLStreamWriter xmlWriter)
      throws XMLStreamException {
    String prefix = parentQName.getPrefix();
    String namespace = parentQName.getNamespaceURI();
    if (namespace != null) {
      String existingPrefix = xmlWriter.getPrefix(namespace);
      if (existingPrefix != null) {
        xmlWriter.writeStartElement(namespace, parentQName.getLocalPart());
      } else {
        if (prefix == null) {
          prefix = genPrefix(namespace);
        }
        xmlWriter.writeStartElement(prefix, parentQName.getLocalPart(), namespace);
        xmlWriter.writeNamespace(prefix, namespace);
        xmlWriter.setPrefix(prefix, namespace);
      }
    } else {
      xmlWriter.writeStartElement(parentQName.getLocalPart());
    }
    writeAttributes(parentQName, factory, xmlWriter);
    xmlWriter.writeEndElement();
  }

  private static String genPrefix(String namespace) {
    return VERSION_CONTROL_NS.equals(namespace) ? "" : BeanUtil.getUniquePrefix();
  }

  protected abstract void writeAttributes(QName parentQName, OMFactory factory, MTOMAwareXMLStreamWriter xmlWriter)
      throws XMLStreamException;

  protected static void writeVersionAttribute(String namespace, String name, String value, XMLStreamWriter writer)
      throws XMLStreamException {
    if (namespace.length() == 0) {
      int colon = name.indexOf(':');
      if (colon > 0) {
        String prefix = name.substring(0, colon);
        String localName = name.substring(colon + 1);
        if (XMLNS_PREFIX.equals(prefix)) {
          writer.writeNamespace(localName, value);
          writer.setPrefix(localName, value);
          return;
        }
        String attributeNamespace = XSI_PREFIX.equals(prefix) ? XSI_NS : writer.getNamespaceContext().getNamespaceURI(prefix);
        writer.writeAttribute(prefix, attributeNamespace, localName, value);
        return;
      }
      writer.writeAttribute(name, value);
    } else {
      regPrefix(writer, namespace);
      writer.writeAttribute(namespace, name, value);
    }
  }

  private static String regPrefix(XMLStreamWriter writer, String namespace) throws XMLStreamException {
    String prefix = writer.getPrefix(namespace);
    if (prefix == null) {
      prefix = genPrefix(namespace);
      NamespaceContext namespaceContext = writer.getNamespaceContext();
      while (namespaceContext.getNamespaceURI(prefix) != null) {
        prefix = BeanUtil.getUniquePrefix();
      }
      writer.writeNamespace(prefix, namespace);
      writer.setPrefix(prefix, namespace);
    }
    return prefix;
  }

  public abstract String getPresentableString();
}
