package org.jetbrains.tfsIntegration.webservice.compatibility;

import javax.xml.stream.XMLStreamReader;
import org.apache.axiom.om.OMAbstractFactory;
import org.apache.axiom.om.OMContainer;
import org.apache.axiom.om.OMDocument;
import org.apache.axiom.om.OMElement;
import org.apache.axiom.om.OMException;
import org.apache.axiom.om.OMNamespace;
import org.apache.axiom.om.OMNode;
import org.apache.axiom.om.impl.OMContainerEx;
import org.apache.axiom.om.impl.OMNodeEx;
import org.apache.axiom.om.impl.builder.CustomBuilder;
import org.apache.axiom.om.impl.builder.StAXOMBuilder;
import org.apache.axiom.soap.SOAPBody;
import org.apache.axiom.soap.SOAPEnvelope;
import org.apache.axiom.soap.SOAPFactory;
import org.apache.axiom.soap.SOAPHeader;
import org.apache.axiom.soap.SOAPMessage;
import org.apache.axiom.soap.SOAPProcessingException;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

public class CustomStAXSOAPModelBuilder extends StAXOMBuilder {
   SOAPMessage soapMessage;
   private SOAPEnvelope envelope;
   private OMNamespace envelopeNamespace;
   private String namespaceURI;
   private SOAPFactory soapFactory;
   private boolean headerPresent = false;
   private boolean bodyPresent = false;
   private static final Log log = LogFactory.getLog(CustomStAXSOAPModelBuilder.class);
   private boolean processingFault = false;
   private boolean processingDetailElements = false;
   private CustomSOAPBuilderHelper builderHelper;
   private String parserVersion = null;
   private static final boolean isDebugEnabled;

   public CustomStAXSOAPModelBuilder(XMLStreamReader parser, String soapVersion) {
      super(parser);
      this.parserVersion = parser.getVersion();
      this.identifySOAPVersion(soapVersion);
   }

   public CustomStAXSOAPModelBuilder(XMLStreamReader parser) {
      super(parser);
      this.parserVersion = parser.getVersion();
      SOAPEnvelope soapEnvelope = this.getSOAPEnvelope();
      this.envelopeNamespace = soapEnvelope.getNamespace();
   }

   public CustomStAXSOAPModelBuilder(XMLStreamReader parser, SOAPFactory factory, String soapVersion) {
      super(factory, parser);
      this.soapFactory = factory;
      this.parserVersion = parser.getVersion();
      this.identifySOAPVersion(soapVersion);
   }

   protected void identifySOAPVersion(String soapVersionURIFromTransport) {
      SOAPEnvelope soapEnvelope = this.getSOAPEnvelope();
      if (soapEnvelope == null) {
         throw new SOAPProcessingException("SOAP Message does not contain an Envelope", "VersionMismatch");
      } else {
         this.envelopeNamespace = soapEnvelope.getNamespace();
         if (soapVersionURIFromTransport != null) {
            String namespaceName = this.envelopeNamespace.getNamespaceURI();
            if (!soapVersionURIFromTransport.equals(namespaceName)) {
               throw new SOAPProcessingException("Transport level information does not match with SOAP Message namespace URI", this.envelopeNamespace.getPrefix() + ":" + "VersionMismatch");
            }
         }

      }
   }

   public SOAPEnvelope getSOAPEnvelope() throws OMException {
      while(this.envelope == null && !this.done) {
         this.next();
      }

      return this.envelope;
   }

   protected OMNode createNextOMElement() {
      OMNode newElement = null;
      if (this.elementLevel == 3 && this.customBuilderForPayload != null) {
         OMNode parent = this.lastNode;
         if (parent != null && parent.isComplete()) {
            parent = (OMNode)this.lastNode.getParent();
         }

         if (parent instanceof SOAPBody) {
            newElement = this.createWithCustomBuilder(this.customBuilderForPayload, this.soapFactory);
         }
      }

      if (newElement == null && this.customBuilders != null && this.elementLevel <= this.maxDepthForCustomBuilders) {
         String namespace = this.parser.getNamespaceURI();
         String localPart = this.parser.getLocalName();
         CustomBuilder customBuilder = this.getCustomBuilder(namespace, localPart);
         if (customBuilder != null) {
            newElement = this.createWithCustomBuilder(customBuilder, this.soapFactory);
         }
      }

      if (newElement == null) {
         newElement = this.createOMElement();
      } else {
         --this.elementLevel;
      }

      return newElement;
   }

   protected OMNode createOMElement() throws OMException {
      String elementName = this.parser.getLocalName();
      OMElement node;
      if (this.lastNode == null) {
         node = this.constructNode((OMElement)null, elementName, true);
         this.setSOAPEnvelope(node);
      } else if (this.lastNode.isComplete()) {
         OMContainer parent = this.lastNode.getParent();
         if (parent == this.document) {
            this.lastNode = null;
            node = this.constructNode((OMElement)null, elementName, true);
            this.setSOAPEnvelope(node);
         } else {
            node = this.constructNode((OMElement)parent, elementName, false);
            ((OMNodeEx)this.lastNode).setNextOMSibling(node);
            ((OMNodeEx)node).setPreviousOMSibling(this.lastNode);
         }
      } else {
         OMContainerEx e = (OMContainerEx)this.lastNode;
         node = this.constructNode((OMElement)this.lastNode, elementName, false);
         e.setFirstChild(node);
      }

      if (isDebugEnabled) {
         log.debug("Build the OMElement " + node.getLocalName() + " by the StaxSOAPModelBuilder");
      }

      return node;
   }

   protected void setSOAPEnvelope(OMElement node) {
      this.soapMessage.setSOAPEnvelope((SOAPEnvelope)node);
      this.soapMessage.setXMLVersion(this.parserVersion);
      this.soapMessage.setCharsetEncoding(this.charEncoding);
   }

   protected OMElement constructNode(OMElement parent, String elementName, boolean isEnvelope) {
      Object element;
      if (parent == null) {
         if (!elementName.equals("Envelope")) {
            throw new SOAPProcessingException("First Element must contain the local name, Envelope , but found " + elementName, "");
         }

         if (this.soapFactory == null) {
            this.namespaceURI = this.parser.getNamespaceURI();
            if ("http://www.w3.org/2003/05/soap-envelope".equals(this.namespaceURI)) {
               this.soapFactory = OMAbstractFactory.getSOAP12Factory();
               if (isDebugEnabled) {
                  log.debug("Starting to process SOAP 1.2 message");
               }
            } else {
               if (!"http://schemas.xmlsoap.org/soap/envelope/".equals(this.namespaceURI)) {
                  throw new SOAPProcessingException("Only SOAP 1.1 or SOAP 1.2 messages are supported in the system", "VersionMismatch");
               }

               this.soapFactory = OMAbstractFactory.getSOAP11Factory();
               if (isDebugEnabled) {
                  log.debug("Starting to process SOAP 1.1 message");
               }
            }
         } else {
            this.namespaceURI = this.soapFactory.getSoapVersionURI();
         }

         this.soapMessage = this.soapFactory.createSOAPMessage(this);
         this.document = this.soapMessage;
         if (this.charEncoding != null) {
            this.document.setCharsetEncoding(this.charEncoding);
         }

         this.envelope = this.soapFactory.createSOAPEnvelope(this);
         element = this.envelope;
         this.processNamespaceData((OMElement)element, true);
         this.processAttributes((OMElement)element);
      } else if (this.elementLevel != 2) {
         if (this.elementLevel == 3 && parent.getLocalName().equals("Header")) {
            try {
               element = this.soapFactory.createSOAPHeaderBlock(elementName, (OMNamespace)null, (SOAPHeader)parent, this);
            } catch (SOAPProcessingException var6) {
               throw new SOAPProcessingException("Can not create SOAPHeader block", this.getReceiverFaultCode(), var6);
            }

            this.processNamespaceData((OMElement)element, false);
            this.processAttributes((OMElement)element);
         } else if (this.elementLevel == 3 && parent.getLocalName().equals("Body") && elementName.equals("Fault")) {
            element = this.soapFactory.createSOAPFault((SOAPBody)parent, this);
            this.processNamespaceData((OMElement)element, false);
            this.processAttributes((OMElement)element);
            this.processingFault = true;
            if ("http://www.w3.org/2003/05/soap-envelope".equals(this.envelopeNamespace.getNamespaceURI())) {
               this.builderHelper = new CustomSOAP12BuilderHelper(this);
            } else if ("http://schemas.xmlsoap.org/soap/envelope/".equals(this.envelopeNamespace.getNamespaceURI())) {
               this.builderHelper = new CustomSOAP11BuilderHelper(this);
            }
         } else if (this.elementLevel > 3 && this.processingFault) {
            element = this.builderHelper.handleEvent(this.parser, parent, this.elementLevel);
         } else {
            element = this.soapFactory.createOMElement(elementName, (OMNamespace)null, parent, this);
            this.processNamespaceData((OMElement)element, false);
            this.processAttributes((OMElement)element);
         }
      } else {
         String elementNS = this.parser.getNamespaceURI();
         if (!this.namespaceURI.equals(elementNS) && (!this.bodyPresent || !"http://schemas.xmlsoap.org/soap/envelope/".equals(this.namespaceURI))) {
            throw new SOAPProcessingException("Disallowed element found inside Envelope : {" + elementNS + "}" + elementName);
         }

         if (elementName.equals("Header")) {
            if (this.headerPresent) {
               throw new SOAPProcessingException("Multiple headers encountered!", this.getSenderFaultCode());
            }

            if (this.bodyPresent) {
               throw new SOAPProcessingException("Header Body wrong order!", this.getSenderFaultCode());
            }

            this.headerPresent = true;
            element = this.soapFactory.createSOAPHeader((SOAPEnvelope)parent, this);
            this.processNamespaceData((OMElement)element, true);
            this.processAttributes((OMElement)element);
         } else {
            if (!elementName.equals("Body")) {
               throw new SOAPProcessingException(elementName + " is not supported here. Envelope can not have elements other than Header and Body.", this.getSenderFaultCode());
            }

            if (this.bodyPresent) {
               throw new SOAPProcessingException("Multiple body elements encountered", this.getSenderFaultCode());
            }

            this.bodyPresent = true;
            element = this.soapFactory.createSOAPBody((SOAPEnvelope)parent, this);
            this.processNamespaceData((OMElement)element, true);
            this.processAttributes((OMElement)element);
         }
      }

      return (OMElement)element;
   }

   private String getSenderFaultCode() {
      return this.envelope.getVersion().getSenderFaultCode().getLocalPart();
   }

   private String getReceiverFaultCode() {
      return this.envelope.getVersion().getReceiverFaultCode().getLocalPart();
   }

   public void endElement() {
      if (this.lastNode.isComplete()) {
         OMElement parent = (OMElement)this.lastNode.getParent();
         ((OMNodeEx)parent).setComplete(true);
         this.lastNode = parent;
      } else {
         OMNode e = this.lastNode;
         ((OMNodeEx)e).setComplete(true);
      }

   }

   protected OMNode createDTD() throws OMException {
      throw new OMException("SOAP message MUST NOT contain a Document Type Declaration(DTD)");
   }

   protected OMNode createPI() throws OMException {
      throw new OMException("SOAP message MUST NOT contain Processing Instructions(PI)");
   }

   public OMElement getDocumentElement() {
      return this.envelope != null ? this.envelope : this.getSOAPEnvelope();
   }

   protected void processNamespaceData(OMElement node, boolean isSOAPElement) {
      super.processNamespaceData(node);
      if (isSOAPElement && node.getNamespace() != null && !node.getNamespace().getNamespaceURI().equals("http://schemas.xmlsoap.org/soap/envelope/") && !node.getNamespace().getNamespaceURI().equals("http://www.w3.org/2003/05/soap-envelope")) {
         throw new SOAPProcessingException("invalid SOAP namespace URI. Only http://schemas.xmlsoap.org/soap/envelope/ and http://www.w3.org/2003/05/soap-envelope are supported.", "Sender");
      }
   }

   public OMNamespace getEnvelopeNamespace() {
      return this.envelopeNamespace;
   }

   public boolean isProcessingDetailElements() {
      return this.processingDetailElements;
   }

   public void setProcessingDetailElements(boolean value) {
      this.processingDetailElements = value;
   }

   public SOAPMessage getSoapMessage() {
      return this.soapMessage;
   }

   public OMDocument getDocument() {
      return this.soapMessage;
   }

   protected SOAPFactory getSoapFactory() {
      return this.soapFactory;
   }

   void adjustElementLevel(int value) {
      this.elementLevel += value;
   }

   static {
      isDebugEnabled = log.isDebugEnabled();
   }
}
