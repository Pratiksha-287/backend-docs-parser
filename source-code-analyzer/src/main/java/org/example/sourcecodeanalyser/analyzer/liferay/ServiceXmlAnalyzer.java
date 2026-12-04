package org.example.sourcecodeanalyser.analyzer.liferay;

import org.example.sourcecodeanalyser.model.liferay.ServiceBuilderAnalysis;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads a Liferay Service Builder descriptor ({@code service.xml}). The DOCTYPE is accepted but the external DTD is
 * never loaded, so the analysis works offline and cannot be used to read other files.
 */
public final class ServiceXmlAnalyzer {

    private static final int MAX_ENTITIES = 300;
    private static final int MAX_COLUMNS = 150;

    public ServiceBuilderAnalysis analyze(String filePath, String xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);

            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setEntityResolver((publicId, systemId) -> new InputSource(new StringReader("")));
            builder.setErrorHandler(new org.xml.sax.helpers.DefaultHandler() {
                @Override
                public void fatalError(org.xml.sax.SAXParseException exception) throws org.xml.sax.SAXException {
                    throw exception;
                }
            });
            Document document = builder.parse(new InputSource(new StringReader(xml)));

            Element root = document.getDocumentElement();
            if (root == null || !"service-builder".equals(root.getTagName())) {
                return failed(filePath, "Root element is not service-builder");
            }

            List<ServiceBuilderAnalysis.Entity> entities = new ArrayList<>();
            List<String> exceptions = new ArrayList<>();
            for (Element child : children(root)) {
                switch (child.getTagName()) {
                    case "entity" -> {
                        if (entities.size() < MAX_ENTITIES) {
                            entities.add(entity(child));
                        }
                    }
                    case "exceptions" -> {
                        for (Element exception : children(child)) {
                            String text = exception.getTextContent().strip();
                            if (!text.isEmpty()) {
                                exceptions.add(text);
                            }
                        }
                    }
                    default -> {
                    }
                }
            }

            return new ServiceBuilderAnalysis(
                    filePath,
                    attr(root, "package-path"),
                    text(root, "namespace"),
                    text(root, "author"),
                    entities,
                    exceptions,
                    null);
        } catch (Exception exception) {
            return failed(filePath, firstLine(exception.getMessage()));
        }
    }

    private ServiceBuilderAnalysis.Entity entity(Element element) {

        List<ServiceBuilderAnalysis.Column> columns = new ArrayList<>();
        List<ServiceBuilderAnalysis.Finder> finders = new ArrayList<>();
        List<String> references = new ArrayList<>();
        List<String> order = new ArrayList<>();
        String direction = null;

        for (Element child : children(element)) {
            switch (child.getTagName()) {
                case "column" -> {
                    if (columns.size() < MAX_COLUMNS) {
                        columns.add(new ServiceBuilderAnalysis.Column(
                                attr(child, "name"),
                                attr(child, "type"),
                                bool(child, "primary"),
                                attr(child, "db-name"),
                                attr(child, "entity"),
                                attr(child, "mapping-table"),
                                bool(child, "localized")));
                    }
                }
                case "finder" -> {
                    List<String> finderColumns = new ArrayList<>();
                    for (Element column : children(child)) {
                        if ("finder-column".equals(column.getTagName()) && attr(column, "name") != null) {
                            finderColumns.add(attr(column, "name"));
                        }
                    }
                    finders.add(new ServiceBuilderAnalysis.Finder(
                            attr(child, "name"), attr(child, "return-type"), bool(child, "unique"), finderColumns));
                }
                case "order" -> {
                    direction = attr(child, "by");
                    for (Element column : children(child)) {
                        if ("order-column".equals(column.getTagName()) && attr(column, "name") != null) {
                            String name = attr(column, "name");
                            String asc = attr(column, "order-by");
                            order.add(asc == null ? name : name + " " + asc);
                        }
                    }
                }
                case "reference" -> {
                    String pkg = attr(child, "package-path");
                    String entity = attr(child, "entity");
                    if (entity != null) {
                        references.add(pkg == null ? entity : pkg + "." + entity);
                    }
                }
                default -> {
                }
            }
        }

        String orderText = order.isEmpty() ? null : String.join(", ", order)
                + (direction == null || order.stream().anyMatch(o -> o.contains(" ")) ? "" : " " + direction);

        return new ServiceBuilderAnalysis.Entity(
                attr(element, "name"),
                attr(element, "table"),
                attr(element, "data-source"),
                bool(element, "local-service"),
                bool(element, "remote-service"),
                bool(element, "uuid"),
                bool(element, "cache-enabled"),
                bool(element, "json-enabled"),
                bool(element, "trash-enabled"),
                columns,
                finders,
                orderText,
                references);
    }

    private static ServiceBuilderAnalysis failed(String filePath, String message) {
        return new ServiceBuilderAnalysis(filePath, null, null, null, null, null, message);
    }

    private static List<Element> children(Element element) {
        List<Element> result = new ArrayList<>();
        NodeList nodes = element.getChildNodes();
        for (int i = 0; i < nodes.getLength(); i++) {
            Node node = nodes.item(i);
            if (node instanceof Element child) {
                result.add(child);
            }
        }
        return result;
    }

    private static String text(Element parent, String tag) {
        for (Element child : children(parent)) {
            if (tag.equals(child.getTagName())) {
                String text = child.getTextContent().strip();
                return text.isEmpty() ? null : text;
            }
        }
        return null;
    }

    private static String attr(Element element, String name) {
        String value = element.getAttribute(name);
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static boolean bool(Element element, String name) {
        return "true".equalsIgnoreCase(element.getAttribute(name).strip());
    }

    private static String firstLine(String message) {
        if (message == null) {
            return "Invalid service.xml";
        }
        String line = message.lines().findFirst().orElse(message);
        return line.length() > 200 ? line.substring(0, 199) + "…" : line;
    }
}
