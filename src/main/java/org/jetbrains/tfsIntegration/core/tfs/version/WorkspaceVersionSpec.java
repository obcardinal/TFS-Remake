package org.jetbrains.tfsIntegration.core.tfs.version;

import javax.xml.namespace.QName;
import javax.xml.stream.XMLStreamException;
import org.apache.axiom.om.OMFactory;
import org.apache.axis2.databinding.utils.writer.MTOMAwareXMLStreamWriter;

public class WorkspaceVersionSpec extends VersionSpecBase {
  private final String workspaceName;
  private final String workspaceOwnerName;

  public WorkspaceVersionSpec(String workspaceName, String workspaceOwnerName) {
    this.workspaceName = workspaceName;
    this.workspaceOwnerName = workspaceOwnerName;
  }

  @Override
  protected void writeAttributes(QName parentQName, OMFactory factory, MTOMAwareXMLStreamWriter xmlWriter)
      throws XMLStreamException {
    writeVersionAttribute("", "xmlns:xsi", "http://www.w3.org/2001/XMLSchema-instance", xmlWriter);
    writeVersionAttribute("", "xsi:type", "WorkspaceVersionSpec", xmlWriter);
    writeVersionAttribute("", "name", workspaceName, xmlWriter);
    writeVersionAttribute("", "owner", workspaceOwnerName, xmlWriter);
  }

  public String getWorkspaceName() {
    return workspaceName;
  }

  public String getWorkspaceOwnerName() {
    return workspaceOwnerName;
  }

  @Override
  public String getPresentableString() {
    return workspaceName + ';' + workspaceOwnerName;
  }
}
