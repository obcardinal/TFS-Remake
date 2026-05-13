package org.jetbrains.tfsIntegration.webservice.compatibility;

import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import org.apache.axiom.om.OMElement;
import org.apache.axiom.om.OMNamespace;
import org.apache.axiom.om.impl.OMNodeEx;
import org.apache.axiom.om.impl.exception.OMBuilderException;
import org.apache.axiom.soap.SOAP11Constants;
import org.apache.axiom.soap.SOAPFactory;
import org.apache.axiom.soap.SOAPFault;
import org.apache.axiom.soap.SOAPFaultCode;
import org.apache.axiom.soap.SOAPFaultReason;
import org.apache.axiom.soap.SOAPProcessingException;
import org.w3c.dom.Element;

public class CustomSOAP11BuilderHelper extends CustomSOAPBuilderHelper implements SOAP11Constants {
   private final SOAPFactory factory;
   private boolean faultcodePresent = false;
   private boolean faultstringPresent = false;

   public CustomSOAP11BuilderHelper(CustomStAXSOAPModelBuilder builder) {
      super(builder);
      this.factory = builder.getSoapFactory();
   }

   public OMElement handleEvent(XMLStreamReader parser, OMElement parent, int elementLevel) throws SOAPProcessingException {
      this.parser = parser;
      OMElement element = null;
      String localName = parser.getLocalName();
      if (elementLevel == 4) {
         if ("faultcode".equals(localName)) {
            SOAPFaultCode code = this.factory.createSOAPFaultCode((SOAPFault)parent, this.builder);
            this.processNamespaceData(code, false);
            this.processAttributes(code);
            this.processText(parser, code);
            ((OMNodeEx)code).setComplete(true);
            element = code;
            this.builder.adjustElementLevel(-1);
            this.faultcodePresent = true;
         } else if ("faultstring".equals(localName)) {
            SOAPFaultReason reason = this.factory.createSOAPFaultReason((SOAPFault)parent, this.builder);
            this.processNamespaceData(reason, false);
            this.processAttributes(reason);
            this.processText(parser, reason);
            ((OMNodeEx)reason).setComplete(true);
            element = reason;
            this.builder.adjustElementLevel(-1);
            this.faultstringPresent = true;
         } else if ("faultactor".equals(localName)) {
            element = this.factory.createSOAPFaultRole((SOAPFault)parent, this.builder);
            this.processNamespaceData((OMElement)element, false);
            this.processAttributes((OMElement)element);
         } else if ("detail".equals(localName)) {
            element = this.factory.createSOAPFaultDetail((SOAPFault)parent, this.builder);
            this.processNamespaceData((OMElement)element, false);
            this.processAttributes((OMElement)element);
         } else {
            element = this.factory.createOMElement(localName, (OMNamespace)null, parent, this.builder);
            this.processNamespaceData((OMElement)element, false);
            this.processAttributes((OMElement)element);
         }
      } else if (elementLevel == 5) {
         String parentTagName = "";
         if (parent instanceof Element) {
            parentTagName = ((Element)parent).getTagName();
         } else {
            parentTagName = parent.getLocalName();
         }

         if (parentTagName.equals("faultcode")) {
            throw new OMBuilderException("faultcode element should not have children");
         }

         if (parentTagName.equals("faultstring")) {
            throw new OMBuilderException("faultstring element should not have children");
         }

         if (parentTagName.equals("faultactor")) {
            throw new OMBuilderException("faultactor element should not have children");
         }

         element = this.factory.createOMElement(localName, (OMNamespace)null, parent, this.builder);
         this.processNamespaceData((OMElement)element, false);
         this.processAttributes((OMElement)element);
      } else if (elementLevel > 5) {
         element = this.factory.createOMElement(localName, (OMNamespace)null, parent, this.builder);
         this.processNamespaceData((OMElement)element, false);
         this.processAttributes((OMElement)element);
      }

      return (OMElement)element;
   }

   private void processText(XMLStreamReader parser, OMElement value) {
      try {
         for(int token = parser.next(); token != 2; token = parser.next()) {
            if (token == 4) {
               this.factory.createOMText(value, parser.getText());
            } else {
               if (token != 12) {
                  throw new SOAPProcessingException("Only Characters are allowed here");
               }

               this.factory.createOMText(value, parser.getText());
            }
         }

      } catch (XMLStreamException var4) {
         throw new SOAPProcessingException(var4);
      }
   }
}
