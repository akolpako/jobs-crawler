package io.github.akolpako.jobscrawler.adapter.out.cv;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** .docx files of a made-up CV, zipped from XML strings for the tests of the reader. */
final class TestDocx {

    static final String CONTENT_TYPES = "<?xml version=\"1.0\"?><Types/>";
    private static final String DOCUMENT_START = "<w:document xmlns:w=\"" + DocxPart.WORD + "\""
            + " xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\"><w:body>";
    private static final String DOCUMENT_END = "</w:body></w:document>";

    private final Map<String, byte[]> entries = new LinkedHashMap<>();

    private TestDocx() {}

    /** A Word document whose body is the given XML of the {@code w} namespace. */
    static TestDocx body(String bodyXml) {
        return new TestDocx()
                .with("[Content_Types].xml", CONTENT_TYPES)
                .with("word/document.xml", DOCUMENT_START + bodyXml + DOCUMENT_END);
    }

    static TestDocx empty() {
        return new TestDocx();
    }

    static String paragraph(String text) {
        return "<w:p><w:r><w:t>" + text + "</w:t></w:r></w:p>";
    }

    TestDocx with(String name, String xml) {
        return with(name, xml.getBytes(StandardCharsets.UTF_8));
    }

    TestDocx with(String name, byte[] content) {
        entries.put(name, content);
        return this;
    }

    /** A header or footer part with one paragraph. */
    TestDocx withPart(String name, String root, String text) {
        return with(name, "<w:" + root + " xmlns:w=\"" + DocxPart.WORD + "\">" + paragraph(text) + "</w:" + root + ">");
    }

    byte[] zip() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue());
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }
}
