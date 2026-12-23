package com.javanix.blog.media.internal;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

/**
 * Keeps an SVG a picture: an allow-list of elements and attributes, no scripts, styles, foreign content, event handlers, external
 * references or DOCTYPE (so no entity expansion). Anything not listed is dropped, not rejected, except a document that is not an
 * SVG at all. The result is re-serialized from the DOM, so none of the original markup survives unchecked.
 */
final class SvgSanitizer {

    static final String NS = "http://www.w3.org/2000/svg";
    private static final String XLINK = "http://www.w3.org/1999/xlink";
    private static final int MAX_NODES = 20_000;
    private static final int MAX_DEPTH = 64;
    private static final int MAX_USES = 50;

    private static final Set<String> ELEMENTS = Set.of("svg", "g", "defs", "symbol", "use", "title", "desc", "path", "rect",
            "circle", "ellipse", "line", "polyline", "polygon", "text", "tspan", "linearGradient", "radialGradient", "stop",
            "clipPath", "mask", "pattern", "filter", "feGaussianBlur", "feOffset", "feBlend", "feColorMatrix", "feFlood",
            "feMerge", "feMergeNode", "feComposite", "feDropShadow");

    private static final Set<String> ATTRIBUTES = Set.of("id", "class", "d", "x", "y", "x1", "x2", "y1", "y2", "cx", "cy", "r",
            "rx", "ry", "fx", "fy", "width", "height", "viewBox", "preserveAspectRatio", "points", "transform", "fill",
            "fill-opacity", "fill-rule", "stroke", "stroke-width", "stroke-opacity", "stroke-linecap", "stroke-linejoin",
            "stroke-miterlimit", "stroke-dasharray", "stroke-dashoffset", "opacity", "offset", "stop-color", "stop-opacity",
            "gradientUnits", "gradientTransform", "spreadMethod", "clip-path", "clip-rule", "clipPathUnits", "mask",
            "maskUnits", "maskContentUnits", "pattern", "patternUnits", "patternContentUnits", "patternTransform", "filter",
            "filterUnits", "primitiveUnits", "font-family", "font-size", "font-weight", "font-style", "text-anchor",
            "dominant-baseline", "letter-spacing", "dx", "dy", "version", "stdDeviation", "in", "in2", "result", "mode",
            "values", "type", "flood-color", "flood-opacity", "operator", "k1", "k2", "k3", "k4", "display", "visibility",
            "color", "vector-effect", "shape-rendering", "xml:space");

    private static final Set<String> REFERENCE_ATTRIBUTES = Set.of("fill", "stroke", "clip-path", "mask", "filter");
    private static final Pattern FRAGMENT_ONLY_URL = Pattern.compile("url\\(\\s*['\"]?#[^)'\"]*['\"]?\\s*\\)");
    private static final Pattern NUMBER = Pattern.compile("^\\s*([0-9]*\\.?[0-9]+)\\s*(px)?\\s*$");

    /** @param bytes sanitized document; width/height are the displayed size inside the 1024x728 box */
    record Result(byte[] bytes, int width, int height) { }

    /** The input is not an SVG document the sanitizer can make safe and measurable. */
    static class InvalidSvgException extends RuntimeException {
        InvalidSvgException(String message) { super(message); }
    }

    private SvgSanitizer() { }

    static Result sanitize(Path file, int maxWidth, int maxHeight) throws IOException {
        byte[] input = Files.readAllBytes(file);
        Document document = parse(input);
        Element root = document.getDocumentElement();
        if (!NS.equals(root.getNamespaceURI()) || !"svg".equals(root.getLocalName())) {
            throw new InvalidSvgException("the root element is not an SVG element");
        }
        int[] nodes = {0};
        clean(root, 0, nodes);
        checkUseReferences(root);
        int[] size = fit(root, maxWidth, maxHeight);
        root.setAttribute("width", Integer.toString(size[0]));
        root.setAttribute("height", Integer.toString(size[1]));
        return new Result(serialize(document), size[0], size[1]);
    }

    private static Document parse(byte[] input) {
        try {
            var factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            return factory.newDocumentBuilder().parse(new ByteArrayInputStream(input));
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException("XML parser configuration", e);
        } catch (SAXException | IOException e) {
            throw new InvalidSvgException("the file is not well-formed SVG");
        }
    }

    private static void clean(Element element, int depth, int[] nodes) {
        if (depth > MAX_DEPTH || ++nodes[0] > MAX_NODES) throw new InvalidSvgException("the SVG is too complex");
        cleanAttributes(element);
        Node child = element.getFirstChild();
        while (child != null) {
            Node next = child.getNextSibling();
            switch (child.getNodeType()) {
                case Node.ELEMENT_NODE -> {
                    Element e = (Element) child;
                    if (NS.equals(e.getNamespaceURI()) && ELEMENTS.contains(e.getLocalName())) clean(e, depth + 1, nodes);
                    else element.removeChild(child);
                }
                case Node.TEXT_NODE, Node.CDATA_SECTION_NODE -> { }
                default -> element.removeChild(child); // comments, processing instructions, entity references
            }
            child = next;
        }
    }

    /**
     * A {@code <use>} may be instanced a bounded number of times and may not point at something that itself contains a
     * {@code <use>} (or at itself): nested instancing multiplies, so a few hundred bytes can ask a renderer for billions of shapes.
     */
    private static void checkUseReferences(Element root) {
        var uses = root.getElementsByTagNameNS(NS, "use");
        if (uses.getLength() > MAX_USES) throw new InvalidSvgException("the SVG has too many <use> elements");
        for (int i = 0; i < uses.getLength(); i++) {
            Element use = (Element) uses.item(i);
            String href = use.hasAttribute("xlink:href") ? use.getAttribute("xlink:href") : use.getAttribute("href");
            if (!href.startsWith("#")) continue; // an unusable reference was already dropped
            Element target = byId(root, href.substring(1));
            if (target == null) continue;
            boolean nested = "use".equals(target.getLocalName()) || target.getElementsByTagNameNS(NS, "use").getLength() > 0;
            if (nested) throw new InvalidSvgException("a <use> may not reference an element that contains <use>");
        }
    }

    private static Element byId(Element root, String id) {
        var all = root.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            Element e = (Element) all.item(i);
            if (id.equals(e.getAttribute("id"))) return e;
        }
        return root.getAttribute("id").equals(id) ? root : null;
    }

    private static void cleanAttributes(Element element) {
        NamedNodeMap attributes = element.getAttributes();
        List<String> drop = new ArrayList<>();
        for (int i = 0; i < attributes.getLength(); i++) {
            Node attribute = attributes.item(i);
            String name = attribute.getNodeName();
            String value = attribute.getNodeValue();
            if (!keep(element, attribute, name, value)) drop.add(name);
        }
        drop.forEach(element::removeAttribute);
    }

    private static boolean keep(Element element, Node attribute, String name, String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        if (name.equals("href") || name.equals("xlink:href")) {
            // only <use> and gradients/patterns may point somewhere, and only to an id of this document
            return value.startsWith("#") && (XLINK.equals(attribute.getNamespaceURI()) || attribute.getNamespaceURI() == null);
        }
        if (name.equals("xmlns")) return value.equals(NS);
        if (name.equals("xmlns:xlink")) return value.equals(XLINK);
        if (name.startsWith("xmlns") || name.startsWith("on")) return false;
        if (name.equals("style")) return false; // inline CSS is dropped; presentation attributes carry the look
        if (!ATTRIBUTES.contains(name)) return false;
        if (lower.contains("javascript:") || lower.contains("data:") || lower.contains("expression(")) return false;
        if (lower.contains("url(")) {
            // a reference is allowed on the paint/effect attributes, and only to an id of this document
            String rest = FRAGMENT_ONLY_URL.matcher(lower).replaceAll("");
            return REFERENCE_ATTRIBUTES.contains(name) && !rest.contains("url(");
        }
        return true;
    }

    /** The drawn size inside the box: from viewBox (or width/height), shrunk to fit, never enlarged beyond the box. */
    private static int[] fit(Element root, int maxWidth, int maxHeight) {
        double width = 0;
        double height = 0;
        String viewBox = root.getAttribute("viewBox");
        if (!viewBox.isBlank()) {
            String[] parts = viewBox.strip().split("[\\s,]+");
            if (parts.length == 4) {
                try {
                    width = Double.parseDouble(parts[2]);
                    height = Double.parseDouble(parts[3]);
                } catch (NumberFormatException e) {
                    throw new InvalidSvgException("the viewBox is not numeric");
                }
            }
        }
        if (width <= 0 || height <= 0) {
            width = length(root.getAttribute("width"));
            height = length(root.getAttribute("height"));
        }
        if (!(width > 0) || !(height > 0) || Double.isInfinite(width) || Double.isInfinite(height)) {
            throw new InvalidSvgException("the SVG has no usable size (viewBox, or width and height in pixels)");
        }
        // a drawing smaller than the box keeps its own size; a larger one is shrunk to fit
        double scale = Math.min(1.0, Math.min(maxWidth / width, maxHeight / height));
        int w = (int) Math.max(1, Math.min(maxWidth, Math.round(width * scale)));
        int h = (int) Math.max(1, Math.min(maxHeight, Math.round(height * scale)));
        return new int[] {w, h};
    }

    private static double length(String value) {
        var m = NUMBER.matcher(value);
        return m.matches() ? Double.parseDouble(m.group(1)) : 0;
    }

    private static byte[] serialize(Document document) {
        try {
            var factory = TransformerFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
            var transformer = factory.newTransformer();
            transformer.setOutputProperty(OutputKeys.ENCODING, StandardCharsets.UTF_8.name());
            transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "no");
            var out = new ByteArrayOutputStream();
            transformer.transform(new DOMSource(document), new StreamResult(out));
            return out.toByteArray();
        } catch (TransformerException e) {
            throw new IllegalStateException("SVG serialization", e);
        }
    }
}
