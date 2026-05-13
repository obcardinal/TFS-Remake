package org.jetbrains.tfsIntegration.webservice.compatibility;

import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import org.apache.axiom.om.OMElement;
import org.apache.axiom.om.impl.builder.StAXBuilder;
import org.apache.axiom.om.util.DetachableInputStream;
import org.apache.axiom.om.util.StAXUtils;
import org.apache.axiom.soap.SOAPEnvelope;
import org.apache.axis2.AxisFault;
import org.apache.axis2.builder.Builder;
import org.apache.axis2.builder.BuilderUtil;
import org.apache.axis2.context.MessageContext;

public class CustomSOAPBuilder implements Builder {
   public CustomSOAPBuilder() {
   }

   public OMElement processDocument(InputStream inputStream, String contentType, MessageContext messageContext) throws AxisFault {
      try {
         String charSetEncoding = (String)messageContext.getProperty("CHARACTER_SET_ENCODING");
         DetachableInputStream is = new DetachableInputStream(inputStream);
         messageContext.setProperty("org.apache.axiom.om.util.DetachableInputStream", is);
         PushbackInputStream pis = BuilderUtil.getPushbackInputStream(is);
         String actualCharSetEncoding = BuilderUtil.getCharSetEncoding(pis, charSetEncoding);
         XMLStreamReader streamReader = StAXUtils.createXMLStreamReader(pis, actualCharSetEncoding);
         StAXBuilder builder = new CustomStAXSOAPModelBuilder(streamReader);
         SOAPEnvelope envelope = (SOAPEnvelope)builder.getDocumentElement();
         BuilderUtil.validateSOAPVersion(BuilderUtil.getEnvelopeNamespace(contentType), envelope);
         BuilderUtil.validateCharSetEncoding(charSetEncoding, builder.getDocument().getCharsetEncoding(), envelope.getNamespace().getNamespaceURI());
         return envelope;
      } catch (IOException var11) {
         throw AxisFault.makeFault(var11);
      } catch (XMLStreamException var12) {
         throw AxisFault.makeFault(var12);
      }
   }
}
