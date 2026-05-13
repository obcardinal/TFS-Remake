package org.jetbrains.tfsIntegration.checkin;

import com.intellij.openapi.util.JDOMUtil;
import org.jdom.Document;
import org.jdom.Element;
import org.jdom.JDOMException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class StatefulPolicyParser {
  private static final String VERSION = "version";
  private static final String POLICY_ANNOTATION = "policy-annotation";
  private static final String CURRENT_VERSION = "1";
  private static final String POLICY_DEFINITION = "policy-definition";
  private static final String ENABLED = "enabled";
  private static final String PRIORITY = "priority";
  private static final String POLICY_TYPE = "policy-type";
  private static final String ID = "id";
  private static final String NAME = "name";
  private static final String SHORT_DESCRIPTION = "short-description";
  private static final String LONG_DESCRIPTION = "long-description";
  private static final String INSTALLATION_INSTRUCTIONS = "installation-instructions";
  private static final String CONFIGURATION_DATA = "configuration-data";
  private static final String SCOPE = "scope";

  public StatefulPolicyParser() {
  }

  public static List<StatefulPolicyDescriptor> parseDescriptors(String data) throws PolicyParseException {
    Element root;
    try {
      root = JDOMUtil.load((CharSequence) data);
    }
    catch (IOException | JDOMException e) {
      throw new PolicyParseException(e);
    }

    if (!POLICY_ANNOTATION.equals(root.getName())) {
      throw new PolicyParseException("Element expected: " + POLICY_ANNOTATION);
    }

    List<StatefulPolicyDescriptor> result = new ArrayList<StatefulPolicyDescriptor>();
    for (Object policyDefinitionObject : root.getChildren(POLICY_DEFINITION)) {
      Element policyDefinition = (Element) policyDefinitionObject;
      String enabled = policyDefinition.getAttributeValue(ENABLED);
      checkNotNull(enabled, ENABLED);
      String priority = policyDefinition.getAttributeValue(PRIORITY);
      checkNotNull(priority, PRIORITY);

      Element policyTypeElement = policyDefinition.getChild(POLICY_TYPE);
      checkNotNull(policyTypeElement, POLICY_TYPE);
      String id = policyTypeElement.getAttributeValue(ID);
      checkNotNull(id, ID);
      String name = policyTypeElement.getAttributeValue(NAME);
      checkNotNull(name, NAME);
      String shortDescription = policyTypeElement.getAttributeValue(SHORT_DESCRIPTION);
      String longDescription = policyTypeElement.getAttributeValue(LONG_DESCRIPTION);
      String installationInstructions = policyTypeElement.getAttributeValue(INSTALLATION_INSTRUCTIONS);

      Element configuration = policyDefinition.getChild(CONFIGURATION_DATA);
      checkNotNull(configuration, CONFIGURATION_DATA);

      List<String> scope = new ArrayList<String>();
      for (Object scopeObject : policyDefinition.getChildren(SCOPE)) {
        scope.add(((Element) scopeObject).getText());
      }

      PolicyType type = new PolicyType(id, name, shortDescription, installationInstructions);
      result.add(new StatefulPolicyDescriptor(type, Boolean.parseBoolean(enabled), configuration, scope, priority, longDescription));
    }
    return result;
  }

  public static Element createEmptyConfiguration() {
    return new Element(CONFIGURATION_DATA);
  }

  public static String saveDescriptors(List<? extends StatefulPolicyDescriptor> descriptors) {
    Element root = new Element(POLICY_ANNOTATION);
    root.setAttribute(VERSION, CURRENT_VERSION);

    for (StatefulPolicyDescriptor descriptor : descriptors) {
      Element policyDefinition = new Element(POLICY_DEFINITION);
      root.addContent(policyDefinition);
      policyDefinition.setAttribute(ENABLED, String.valueOf(descriptor.isEnabled()));
      policyDefinition.setAttribute(PRIORITY, descriptor.getPriority());
      policyDefinition.setAttribute(VERSION, CURRENT_VERSION);

      for (String scope : descriptor.getScope()) {
        Element scopeElement = new Element(SCOPE);
        scopeElement.setText(scope);
        policyDefinition.addContent(scopeElement);
      }

      Element policyType = new Element(POLICY_TYPE);
      policyType.setAttribute(ID, descriptor.getType().getId());
      policyType.setAttribute(INSTALLATION_INSTRUCTIONS, descriptor.getType().getInstallationInstructions());
      policyType.setAttribute(LONG_DESCRIPTION, descriptor.getLongDescription());
      policyType.setAttribute(NAME, descriptor.getType().getName());
      policyType.setAttribute(SHORT_DESCRIPTION, descriptor.getType().getDescription());
      policyDefinition.addContent(policyType);

      policyDefinition.addContent(descriptor.getConfiguration().clone());
    }

    return JDOMUtil.writeDocument(new Document(root), "");
  }

  private static void checkNotNull(Element element, String name) throws PolicyParseException {
    if (element == null) {
      throw new PolicyParseException("Element expected:" + name);
    }
  }

  private static void checkNotNull(String value, String name) throws PolicyParseException {
    if (value == null) {
      throw new PolicyParseException("Attribute expected:" + name);
    }
  }
}
