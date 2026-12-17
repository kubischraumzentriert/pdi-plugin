package io.github.kubischraumzentriert.pdi.opcua;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/** Strict, offline reader for the Model Server's supported NodeSet2 instance subset. */
final class OpcUaModelNodeSet {
  static final String MACHINERY_URI = "http://opcfoundation.org/UA/Machinery/";
  static final String MODEL_URI = "urn:kubischraumzentriert:pdi:model-server:synthetic-v1";
  static final String MACHINERY_VERSION = "1.04.2";
  private static final String MODEL_RESOURCE = "/models/opcua-machinery-1.04.2/";
  private static final Map<String, String> DEPENDENCIES;
  static {
    Map<String, String> dependencies = new LinkedHashMap<>();
    dependencies.put("http://opcfoundation.org/UA/", "1.05.07");
    dependencies.put("http://opcfoundation.org/UA/DI/", "1.04.0");
    dependencies.put("http://opcfoundation.org/UA/IA/", "1.01.4");
    dependencies.put(MACHINERY_URI, MACHINERY_VERSION);
    DEPENDENCIES = Collections.unmodifiableMap(dependencies);
  }

  private final List<String> namespaceUris;
  private final List<ModelNode> nodes;

  private OpcUaModelNodeSet(List<String> namespaceUris, List<ModelNode> nodes) {
    this.namespaceUris = Collections.unmodifiableList(namespaceUris);
    this.nodes = Collections.unmodifiableList(nodes);
  }

  static OpcUaModelNodeSet load(Path path) throws Exception {
    if (path == null || !Files.isRegularFile(path)) {
      throw new IllegalArgumentException("NodeSet2 model file does not exist: " + path);
    }
    validateBundledDependencies();
    return parseNodeSet(Files.newInputStream(path));
  }

  static OpcUaModelNodeSet load(String location) throws Exception {
    String value = location == null ? "" : location.trim();
    if (value.startsWith("classpath:")) {
      String resource = value.substring("classpath:".length());
      if (!resource.startsWith("/")) resource = "/" + resource;
      validateBundledDependencies();
      try (InputStream input = OpcUaModelNodeSet.class.getResourceAsStream(resource)) {
        if (input == null) throw new IllegalArgumentException("NodeSet2 classpath resource was not found: " + resource);
        return parseNodeSet(input);
      }
    }
    return load(java.nio.file.Paths.get(value));
  }

  private static OpcUaModelNodeSet parseNodeSet(InputStream input) throws Exception {
    Document document = parse(input);
    Element root = document.getDocumentElement();
    if (!"UANodeSet".equals(root.getLocalName())) {
      throw new IllegalArgumentException("Model file root must be UANodeSet (NodeSet2 XML).");
    }
    List<String> uris = childrenText(first(root, "NamespaceUris"), "Uri");
    Map<String, String> modelVersions = modelVersions(root);
    Element models = first(root, "Models");
    if (models == null) throw new IllegalArgumentException("NodeSet2 file has no Models declaration.");
    for (Element model : children(models, "Model")) {
      NodeList required = model.getElementsByTagNameNS("*", "RequiredModel");
      for (int i = 0; i < required.getLength(); i++) {
        Element requiredModel = (Element) required.item(i);
        String uri = requiredModel.getAttribute("ModelUri");
        String version = requiredModel.getAttribute("Version");
        String available = DEPENDENCIES.get(uri);
        if (available == null || !available.equals(version)) {
          throw new IllegalArgumentException("Required model dependency '" + uri + "' version '"
              + version + "' is not bundled. Available pinned version: " + available + ".");
        }
      }
    }
    if (!modelVersions.containsKey(MODEL_URI) || !uris.contains(MACHINERY_URI)
        || !uris.contains("http://opcfoundation.org/UA/DI/")) {
      throw new IllegalArgumentException("NodeSet2 must declare its model, Machinery and DI namespaces.");
    }
    List<ModelNode> nodes = new ArrayList<>();
    NodeList children = root.getChildNodes();
    for (int i = 0; i < children.getLength(); i++) {
      Node child = children.item(i);
      if (!(child instanceof Element)) continue;
      Element element = (Element) child;
      String kind = element.getLocalName();
      if ("UAObject".equals(kind) || "UAVariable".equals(kind)) nodes.add(readNode(element, kind));
      else if (kind.startsWith("UA")) throw new IllegalArgumentException("Unsupported NodeSet2 construct '"
          + kind + "'. This Model Server supports only UAObject and UAVariable instances.");
    }
    validateReferences(uris, nodes);
    return new OpcUaModelNodeSet(uris, nodes);
  }

  ModelNode findNode(String namespaceUri, String typedNodeId) {
    for (ModelNode node : nodes) {
      if (namespaceUri.equals(namespaceUriFor(node.nodeId, namespaceUris))
          && identifier(node.nodeId).equals(typedNodeId)) return node;
    }
    return null;
  }

  static String modelTreePath(String namespaceUri, String typedNodeId) {
    return typedNodeId.startsWith("s=") ? typedNodeId.substring(2) : namespaceUri + "/" + typedNodeId;
  }

  static String dataTypeName(String typeId) {
    if (typeId.startsWith("i=")) {
      switch (typeId) {
        case "i=1": return "Boolean";
        case "i=2": return "SByte";
        case "i=3": return "Byte";
        case "i=4": return "Int16";
        case "i=5": return "UInt16";
        case "i=6": return "Int32";
        case "i=7": return "UInt32";
        case "i=8": return "Int64";
        case "i=9": return "UInt64";
        case "i=10": return "Float";
        case "i=11": return "Double";
        case "i=12": return "String";
        case "i=21": return "LocalizedText";
      }
    }
    return typeId;
  }

  private static boolean supportedDataType(String name) {
    return "String".equals(name) || "Boolean".equals(name) || "Float".equals(name)
        || "Double".equals(name) || "Int32".equals(name) || "UInt32".equals(name)
        || "LocalizedText".equals(name);
  }

  List<String> getNamespaceUris() { return namespaceUris; }
  List<ModelNode> getNodes() { return nodes; }

  private static void validateBundledDependencies() throws Exception {
    String[][] files = {
      {"Opc.Ua.NodeSet2.xml", "http://opcfoundation.org/UA/", "1.05.07"},
      {"Opc.Ua.Di.NodeSet2.xml", "http://opcfoundation.org/UA/DI/", "1.04.0"},
      {"Opc.Ua.IA.NodeSet2.xml", "http://opcfoundation.org/UA/IA/", "1.01.4"},
      {"Opc.Ua.Machinery.NodeSet2.xml", MACHINERY_URI, MACHINERY_VERSION}
    };
    for (String[] file : files) {
      try (InputStream input = OpcUaModelNodeSet.class.getResourceAsStream(MODEL_RESOURCE + file[0])) {
        if (input == null) throw new IllegalStateException("Bundled NodeSet dependency is missing: " + file[0]);
        Document document = parse(input);
        Map<String, String> versions = modelVersions(document.getDocumentElement());
        if (!file[2].equals(versions.get(file[1]))) {
          throw new IllegalStateException("Bundled NodeSet dependency " + file[0]
              + " has wrong model version; expected " + file[2] + ".");
        }
      }
    }
  }

  private static Document parse(InputStream input) throws Exception {
    try (InputStream in = input) {
      DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
      factory.setNamespaceAware(true);
      factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
      factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
      factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
      factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
      factory.setXIncludeAware(false);
      factory.setExpandEntityReferences(false);
      javax.xml.parsers.DocumentBuilder builder = factory.newDocumentBuilder();
      builder.setErrorHandler(new org.xml.sax.helpers.DefaultHandler() {
        @Override public void fatalError(org.xml.sax.SAXParseException error) throws org.xml.sax.SAXException { throw error; }
        @Override public void error(org.xml.sax.SAXParseException error) throws org.xml.sax.SAXException { throw error; }
      });
      return builder.parse(in);
    }
  }

  private static ModelNode readNode(Element element, String kind) {
    String id = required(element, "NodeId");
    String browseName = required(element, "BrowseName");
    String dataType = "UAVariable".equals(kind) ? required(element, "DataType") : "";
    if ("UAVariable".equals(kind) && !supportedDataType(dataTypeName(dataType))) {
      throw new IllegalArgumentException("Unsupported NodeSet2 variable DataType '" + dataType
          + "' on node '" + id + "'. Supported V1 scalar types are String, Boolean, Float, Double, Int32 and UInt32.");
    }
    String valueRank = "UAVariable".equals(kind) ? element.getAttribute("ValueRank") : "";
    String typeDefinition = "";
    List<ModelReference> references = new ArrayList<>();
    Element refs = first(element, "References");
    for (Element reference : children(refs, "Reference")) {
      String refType = required(reference, "ReferenceType");
      String target = reference.getTextContent().trim();
      if (target.isEmpty()) throw new IllegalArgumentException("Empty reference target in node '" + id + "'.");
      boolean forward = !"false".equalsIgnoreCase(reference.getAttribute("IsForward"));
      if ("HasTypeDefinition".equals(refType) || "i=40".equals(refType)) typeDefinition = target;
      references.add(new ModelReference(refType, target, forward));
    }
    if (typeDefinition.isEmpty()) throw new IllegalArgumentException("Node '" + id + "' has no HasTypeDefinition reference.");
    String display = text(first(element, "DisplayName"));
    String description = text(first(element, "Description"));
    Object value = scalarValue(first(element, "Value"));
    return new ModelNode(kind, id, browseName, display, description, dataType,
        valueRank.isEmpty() ? "-1" : valueRank, typeDefinition, value, references);
  }

  private static Object scalarValue(Element value) {
    if (value == null) return null;
    for (Node node = value.getFirstChild(); node != null; node = node.getNextSibling()) {
      if (!(node instanceof Element)) continue;
      Element scalar = (Element) node;
      String type = scalar.getLocalName();
      String content = scalar.getTextContent();
      try {
        switch (type) {
          case "String": return content;
          case "LocalizedText": {
            Element localeElement = first(scalar, "Locale");
            Element textElement = first(scalar, "Text");
            String locale = localeElement == null ? "" : localeElement.getTextContent();
            String localized = textElement == null ? "" : textElement.getTextContent();
            return new org.eclipse.milo.opcua.stack.core.types.builtin.LocalizedText(locale, localized);
          }
          case "Double": return Double.valueOf(content);
          case "Float": return Float.valueOf(content);
          case "Int32": return Integer.valueOf(content);
          case "UInt32": return org.eclipse.milo.opcua.stack.core.types.builtin.unsigned.Unsigned.uint(Long.parseLong(content));
          case "Boolean": return Boolean.valueOf(content);
          default: throw new IllegalArgumentException("Unsupported NodeSet2 value encoding 'uax:" + type + "'.");
        }
      } catch (NumberFormatException e) {
        throw new IllegalArgumentException("Invalid scalar value in NodeSet2: " + content, e);
      }
    }
    return null;
  }

  private static void validateReferences(List<String> uris, List<ModelNode> nodes) {
    Map<String, ModelNode> byId = new LinkedHashMap<>();
    for (ModelNode node : nodes) {
      parseNodeId(node.nodeId, uris);
      if (byId.put(node.nodeId, node) != null) throw new IllegalArgumentException("Duplicate NodeId '" + node.nodeId + "'.");
    }
    for (ModelNode node : nodes) {
      if (!supportedTypeDefinition(node.typeDefinition, uris)) {
        throw new IllegalArgumentException("Unsupported or unavailable type definition '"
            + node.typeDefinition + "' on node '" + node.nodeId + "'. Required model dependency/type is not loaded.");
      }
      for (ModelReference ref : node.references) {
        if (!isBuiltinReference(ref.type)) throw new IllegalArgumentException("Unsupported ReferenceType '" + ref.type + "'.");
        if (ref.target.startsWith("ns=")) parseNodeId(ref.target, uris);
      }
    }
    for (ModelNode node : nodes) {
      for (ModelReference ref : node.references) {
        if ("HasComponent".equals(ref.type) || "HasProperty".equals(ref.type)) {
          if (!ref.target.startsWith("ns=") || !byId.containsKey(ref.target)) {
            throw new IllegalArgumentException("Unresolved child reference '" + ref.target + "' from '" + node.nodeId + "'.");
          }
        }
      }
    }
    validateMachineryIdentificationRequirements(uris, nodes, byId);
  }

  private static void validateMachineryIdentificationRequirements(List<String> uris,
      List<ModelNode> nodes, Map<String, ModelNode> byId) {
    for (ModelNode node : nodes) {
      String typeId = node.typeDefinition;
      if (!typeId.startsWith("ns=") || !MACHINERY_URI.equals(namespaceUriFor(typeId, uris))) continue;
      String typeIdentifier = identifier(typeId);
      boolean machine = "i=1012".equals(typeIdentifier);
      boolean component = "i=1005".equals(typeIdentifier);
      if (!machine && !component) continue;
      requireIdentificationProperty(node, "Manufacturer", "LocalizedText", uris, byId);
      requireIdentificationProperty(node, "SerialNumber", "String", uris, byId);
      requireIdentificationProperty(node, "ProductInstanceUri", "String", uris, byId);
    }
  }

  private static void requireIdentificationProperty(ModelNode owner, String name, String dataType,
      List<String> uris, Map<String, ModelNode> byId) {
    for (ModelReference reference : owner.references) {
      if (!reference.forward || !"HasProperty".equals(reference.type)) continue;
      ModelNode property = byId.get(reference.target);
      if (property == null || !localBrowseName(property.browseName).equals(name)) continue;
      if (!"UAVariable".equals(property.kind) || !dataType.equals(dataTypeName(property.dataType))) {
        throw new IllegalArgumentException("Machinery identification property '" + name
            + "' on '" + owner.nodeId + "' must be a " + dataType + " variable.");
      }
      return;
    }
    throw new IllegalArgumentException("Machinery identification node '" + owner.nodeId
        + "' is missing mandatory property '" + name + "'.");
  }

  private static String localBrowseName(String browseName) {
    int separator = browseName.indexOf(':');
    return separator < 0 ? browseName : browseName.substring(separator + 1);
  }

  private static boolean supportedTypeDefinition(String nodeId, List<String> uris) {
    return "i=58".equals(nodeId) || "i=61".equals(nodeId) || "i=63".equals(nodeId)
        || "i=68".equals(nodeId) || ("i=1005".equals(identifier(nodeId))
            || "i=1012".equals(identifier(nodeId)))
            && MACHINERY_URI.equals(namespaceUriFor(nodeId, uris));
  }

  private static boolean isBuiltinReference(String name) {
    return "Organizes".equals(name) || "HasComponent".equals(name) || "HasProperty".equals(name)
        || "HasTypeDefinition".equals(name) || name.matches("i=([0-9]+)");
  }

  static String namespaceUriFor(String nodeId, List<String> uris) {
    int ns = namespaceIndex(nodeId);
    return ns == 0 ? "http://opcfoundation.org/UA/" : uris.get(ns - 1);
  }

  static String identifier(String nodeId) {
    int separator = nodeId.indexOf(';');
    if (separator >= 0) return nodeId.substring(separator + 1);
    if (nodeId.startsWith("ns=")) return nodeId.substring(nodeId.indexOf(';') + 1);
    return nodeId;
  }

  static int namespaceIndex(String nodeId) {
    if (!nodeId.startsWith("ns=")) return 0;
    int end = nodeId.indexOf(';');
    if (end < 0) throw new IllegalArgumentException("Invalid NodeId '" + nodeId + "'.");
    try { return Integer.parseInt(nodeId.substring(3, end)); }
    catch (NumberFormatException e) { throw new IllegalArgumentException("Invalid NodeId namespace index '" + nodeId + "'.", e); }
  }

  private static void parseNodeId(String nodeId, List<String> uris) {
    int index = namespaceIndex(nodeId);
    if (index > uris.size()) throw new IllegalArgumentException("NodeId '" + nodeId + "' refers to missing namespace index " + index + ".");
    String identifier = identifier(nodeId);
    if (!(identifier.startsWith("i=") || identifier.startsWith("s=") || identifier.startsWith("g=") || identifier.startsWith("b="))) {
      throw new IllegalArgumentException("NodeId must use typed i=, s=, g= or b= identifier: '" + nodeId + "'.");
    }
  }

  private static Map<String, String> modelVersions(Element root) {
    Map<String, String> versions = new LinkedHashMap<>();
    for (Element model : children(first(root, "Models"), "Model")) {
      versions.put(model.getAttribute("ModelUri"), model.getAttribute("Version"));
    }
    return versions;
  }

  private static List<String> childrenText(Element parent, String name) {
    List<String> values = new ArrayList<>();
    for (Element child : children(parent, name)) values.add(child.getTextContent().trim());
    return values;
  }
  private static List<Element> children(Element parent, String name) {
    List<Element> values = new ArrayList<>();
    if (parent == null) return values;
    NodeList nodes = parent.getChildNodes();
    for (int i = 0; i < nodes.getLength(); i++) {
      Node node = nodes.item(i);
      if (node instanceof Element && name.equals(node.getLocalName())) values.add((Element) node);
    }
    return values;
  }
  private static Element first(Element parent, String name) {
    List<Element> matches = children(parent, name);
    return matches.isEmpty() ? null : matches.get(0);
  }
  private static String text(Element element) { return element == null ? "" : element.getTextContent().trim(); }
  private static String required(Element element, String attribute) {
    String value = element.getAttribute(attribute);
    if (value == null || value.trim().isEmpty()) throw new IllegalArgumentException("NodeSet2 element '" + element.getLocalName() + "' lacks '" + attribute + "'.");
    return value.trim();
  }

  static final class ModelNode {
    final String kind, nodeId, browseName, displayName, description, dataType, valueRank, typeDefinition;
    final Object value;
    final List<ModelReference> references;
    ModelNode(String kind, String nodeId, String browseName, String displayName, String description,
        String dataType, String valueRank, String typeDefinition, Object value, List<ModelReference> references) {
      this.kind = kind; this.nodeId = nodeId; this.browseName = browseName; this.displayName = displayName;
      this.description = description; this.dataType = dataType; this.valueRank = valueRank;
      this.typeDefinition = typeDefinition; this.value = value;
      this.references = Collections.unmodifiableList(references);
    }
  }
  static final class ModelReference {
    final String type, target; final boolean forward;
    ModelReference(String type, String target, boolean forward) { this.type = type; this.target = target; this.forward = forward; }
  }
}
