package org.jetbrains.tfsIntegration.core.tfs.version;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import javax.xml.namespace.QName;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamWriter;
import org.apache.axis2.databinding.utils.writer.MTOMAwareXMLSerializer;

public final class VersionSpecSerializationTestRunner {
  private static final String VERSION_CONTROL_NS =
      "http://schemas.microsoft.com/TeamFoundation/2005/06/VersionControl/ClientServices/03";

  private VersionSpecSerializationTestRunner() {
  }

  public static void main(String[] args) throws Exception {
    assertSerializes(LatestVersionSpec.INSTANCE, "LatestVersionSpec");
    assertSerializes(new ChangesetVersionSpec(123), "ChangesetVersionSpec");
    assertSerializes(new DateVersionSpec(new Date(0L)), "DateVersionSpec");
    assertSerializes(new LabelVersionSpec("Nightly", "$/Project"), "LabelVersionSpec");
    assertSerializes(new WorkspaceVersionSpec("workspace", "owner"), "WorkspaceVersionSpec");
    assertSourceAvoidsRawColonAttributeWrite();

    System.out.println("All VersionSpec serialization tests passed");
  }

  private static void assertSerializes(VersionSpecBase spec, String typeName) throws Exception {
    String xml = serialize(spec);
    if (!xml.contains("xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\"")) {
      throw new AssertionError(typeName + " serialization is missing xsi namespace: " + xml);
    }
    if (!xml.contains("xsi:type=\"" + typeName + "\"")) {
      throw new AssertionError(typeName + " serialization is missing xsi:type: " + xml);
    }
  }

  private static String serialize(VersionSpecBase spec) throws Exception {
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    XMLStreamWriter streamWriter = XMLOutputFactory.newFactory().createXMLStreamWriter(output, "UTF-8");
    MTOMAwareXMLSerializer serializer = new MTOMAwareXMLSerializer(streamWriter);
    spec.serialize(new QName(VERSION_CONTROL_NS, "version", ""), null, serializer);
    serializer.flush();
    serializer.close();
    return output.toString(StandardCharsets.UTF_8.name());
  }

  private static void assertSourceAvoidsRawColonAttributeWrite() throws Exception {
    String source = new String(java.nio.file.Files.readAllBytes(
        java.nio.file.Path.of("src/main/java/org/jetbrains/tfsIntegration/core/tfs/version/VersionSpecBase.java")),
        StandardCharsets.UTF_8);
    if (!source.contains("writer.writeNamespace(localName, value)")) {
      throw new AssertionError("VersionSpecBase should write xmlns:xsi through writeNamespace");
    }
    if (!source.contains("writer.writeAttribute(prefix, attributeNamespace, localName, value)")) {
      throw new AssertionError("VersionSpecBase should write prefixed attributes with prefix/local name");
    }
  }
}
