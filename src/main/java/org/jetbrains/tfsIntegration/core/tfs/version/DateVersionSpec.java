package org.jetbrains.tfsIntegration.core.tfs.version;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import javax.xml.namespace.QName;
import javax.xml.stream.XMLStreamException;
import org.apache.axiom.om.OMFactory;
import org.apache.axis2.databinding.utils.writer.MTOMAwareXMLStreamWriter;

public class DateVersionSpec extends VersionSpecBase {
  static SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ");
  public static SimpleDateFormat otextFormat = new SimpleDateFormat("dd.MM.yyyy HH:mm:ss");
  private static final DateFormat defaultDateFormat = new SimpleDateFormat();
  private final Date myDate;

  public DateVersionSpec(Date date) {
    myDate = date;
  }

  public Date getMyDate() {
    return myDate;
  }

  @Override
  protected void writeAttributes(QName parentQName, OMFactory factory, MTOMAwareXMLStreamWriter xmlWriter)
      throws XMLStreamException {
    writeVersionAttribute("", "xmlns:xsi", "http://www.w3.org/2001/XMLSchema-instance", xmlWriter);
    writeVersionAttribute("", "xsi:type", "DateVersionSpec", xmlWriter);
    writeVersionAttribute("", "date", getDateString(), xmlWriter);
    writeVersionAttribute("", "otext", getOTextString(), xmlWriter);
  }

  public String getOTextString() {
    return otextFormat.format(myDate);
  }

  public String getDateString() {
    String value = dateFormat.format(myDate);
    return value.substring(0, 22) + ':' + value.substring(22);
  }

  public Date getDate() {
    return myDate;
  }

  @Override
  public String getPresentableString() {
    return defaultDateFormat.format(myDate);
  }
}
