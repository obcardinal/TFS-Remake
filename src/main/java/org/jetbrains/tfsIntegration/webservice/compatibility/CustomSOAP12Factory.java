package org.jetbrains.tfsIntegration.webservice.compatibility;

import javax.xml.namespace.QName;
import org.apache.axiom.om.OMXMLParserWrapper;
import org.apache.axiom.soap.SOAPBody;
import org.apache.axiom.soap.SOAPFactory;
import org.apache.axiom.soap.SOAPFault;
import org.apache.axiom.soap.SOAPFaultDetail;
import org.apache.axiom.soap.SOAPProcessingException;
import org.apache.axiom.soap.impl.llom.soap12.SOAP12Factory;
import org.apache.axiom.soap.impl.llom.soap12.SOAP12FaultImpl;

public class CustomSOAP12Factory extends SOAP12Factory {
   public CustomSOAP12Factory() {
   }

   public SOAPFault createSOAPFault(SOAPBody parent, Exception e) throws SOAPProcessingException {
      return new CustomSOAP12Factory.CustomSOAP12FaultImpl(parent, e, this);
   }

   public SOAPFault createSOAPFault(SOAPBody parent) throws SOAPProcessingException {
      return new CustomSOAP12Factory.CustomSOAP12FaultImpl(parent, this);
   }

   public SOAPFault createSOAPFault() throws SOAPProcessingException {
      return new CustomSOAP12Factory.CustomSOAP12FaultImpl(this);
   }

   public SOAPFault createSOAPFault(SOAPBody parent, OMXMLParserWrapper builder) {
      return new CustomSOAP12Factory.CustomSOAP12FaultImpl(parent, builder, this);
   }

   private static class CustomSOAP12FaultImpl extends SOAP12FaultImpl {
      CustomSOAP12FaultImpl(SOAPFactory factory) {
         super(factory);
      }

      CustomSOAP12FaultImpl(SOAPBody parent, Exception e, SOAPFactory factory) throws SOAPProcessingException {
         super(parent, e, factory);
      }

      CustomSOAP12FaultImpl(SOAPBody parent, OMXMLParserWrapper builder, SOAPFactory factory) {
         super(parent, builder, factory);
      }

      CustomSOAP12FaultImpl(SOAPBody parent, SOAPFactory factory) throws SOAPProcessingException {
         super(parent, factory);
      }

      public SOAPFaultDetail getDetail() {
         SOAPFaultDetail detail = super.getDetail();
         if (detail == null) {
            detail = (SOAPFaultDetail)this.getFirstChildWithName(new QName("Detail"));
         }

         if (detail != null) {
            detail.addChild(detail.cloneOMElement());
         }

         return detail;
      }
   }
}
