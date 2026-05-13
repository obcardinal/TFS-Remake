package org.jetbrains.tfsIntegration.exceptions;

import javax.xml.namespace.QName;
import org.apache.axis2.AxisFault;

public class ItemNotFoundException extends TfsException {
  public static final String CODE = "ItemNotFoundException";

  private final String myServerItem;

  public ItemNotFoundException(AxisFault cause) {
    super(cause);
    myServerItem = cause.getDetail().getAttributeValue(new QName("ServerItem"));
  }

  public String getServerItem() {
    return myServerItem;
  }
}
