package org.jetbrains.tfsIntegration.exceptions;

import javax.xml.namespace.QName;
import org.apache.axiom.om.OMElement;
import org.apache.axis2.AxisFault;

public class IdentityNotFoundException extends TfsException {
  private static final long serialVersionUID = 1L;
  public static final String CODE = "IdentityNotFoundException";

  private final String myIdentityName;

  public IdentityNotFoundException(AxisFault cause) {
    super(cause);
    OMElement detail = cause.getDetail();
    myIdentityName = detail != null ? detail.getAttributeValue(new QName("IdentityName")) : null;
  }

  public String getIdentityName() {
    return myIdentityName;
  }
}
