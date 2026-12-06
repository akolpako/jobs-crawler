package io.github.akolpako.jobscrawler.adapter.out.cv;

import io.github.akolpako.jobscrawler.domain.cv.CvRefusal;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * The text and the layout of one XML part of a .docx, read with StAX in the order of the document. The parser reads
 * no DTD and no external entity, and a part that declares a DTD is refused: Word writes none.
 */
final class DocxPart {

    static final String WORD = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    private static final String COMPATIBILITY = "http://schemas.openxmlformats.org/markup-compatibility/2006";

    private final StringBuilder text = new StringBuilder();
    private final List<String> fonts = new ArrayList<>();
    private int pictures;
    private int columns = 1;
    private int tables;
    private int textBoxes;
    private boolean inText;
    private int fallbackDepth;

    private DocxPart() {}

    static DocxPart read(byte[] xml) {
        DocxPart part = new DocxPart();
        try {
            XMLStreamReader reader = factory().createXMLStreamReader(new ByteArrayInputStream(xml));
            try {
                while (reader.hasNext()) {
                    part.on(reader.next(), reader);
                }
            } finally {
                reader.close();
            }
        } catch (XMLStreamException e) {
            throw new InvalidValueException(CvRefusal.UNREADABLE.with(), e);
        }
        return part;
    }

    String text() {
        return text.toString();
    }

    List<String> fonts() {
        return List.copyOf(fonts);
    }

    int pictures() {
        return pictures;
    }

    int columns() {
        return columns;
    }

    int tables() {
        return tables;
    }

    int textBoxes() {
        return textBoxes;
    }

    private static XMLInputFactory factory() {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        return factory;
    }

    private void on(int event, XMLStreamReader reader) {
        switch (event) {
            case XMLStreamConstants.DTD -> throw new InvalidValueException(CvRefusal.UNREADABLE.with());
            case XMLStreamConstants.START_ELEMENT -> start(reader);
            case XMLStreamConstants.END_ELEMENT -> end(reader);
            case XMLStreamConstants.CHARACTERS, XMLStreamConstants.CDATA -> characters(reader);
            default -> {}
        }
    }

    private void start(XMLStreamReader reader) {
        if (isFallback(reader) || fallbackDepth > 0) {
            fallbackDepth++;
            return;
        }
        if (!WORD.equals(reader.getNamespaceURI())) {
            return;
        }
        switch (reader.getLocalName()) {
            case "t" -> inText = true;
            case "tab" -> text.append('\t');
            case "br", "cr" -> text.append('\n');
            case "tbl" -> tables++;
            case "txbxContent" -> textBoxes++;
            case "drawing", "pict" -> pictures++;
            case "cols" -> columns = Math.max(columns, number(reader.getAttributeValue(WORD, "num")));
            case "font" -> font(reader.getAttributeValue(WORD, "name"));
            default -> {}
        }
    }

    private void end(XMLStreamReader reader) {
        if (fallbackDepth > 0) {
            fallbackDepth--;
            return;
        }
        if (!WORD.equals(reader.getNamespaceURI())) {
            return;
        }
        switch (reader.getLocalName()) {
            case "t" -> inText = false;
            case "p" -> text.append('\n');
            case "tc" -> text.append('\t');
            default -> {}
        }
    }

    private void characters(XMLStreamReader reader) {
        if (inText && fallbackDepth == 0) {
            text.append(reader.getText());
        }
    }

    private void font(String name) {
        if (name != null && !name.isBlank()) {
            fonts.add(name);
        }
    }

    /** Word writes a text box twice, as a drawing and as its fallback; the fallback is read past. */
    private static boolean isFallback(XMLStreamReader reader) {
        return COMPATIBILITY.equals(reader.getNamespaceURI()) && "Fallback".equals(reader.getLocalName());
    }

    private static int number(String value) {
        if (value == null) {
            return 1;
        }
        try {
            return Math.max(1, Integer.parseInt(value.strip()));
        } catch (NumberFormatException e) {
            return 1;
        }
    }
}
