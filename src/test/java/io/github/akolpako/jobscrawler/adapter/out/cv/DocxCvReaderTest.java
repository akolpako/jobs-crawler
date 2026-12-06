package io.github.akolpako.jobscrawler.adapter.out.cv;

import static io.github.akolpako.jobscrawler.adapter.out.cv.TestDocx.paragraph;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.cv.CvExtract;
import io.github.akolpako.jobscrawler.domain.cv.CvFont;
import io.github.akolpako.jobscrawler.domain.cv.CvFormat;
import io.github.akolpako.jobscrawler.domain.cv.ReadFile;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class DocxCvReaderTest {

    private static final String UNREADABLE = "The file cannot be read: save it again as PDF or .docx";
    private static final String TABLE = "<w:tbl><w:tr>"
            + "<w:tc>" + paragraph("2020-2026") + "</w:tc>"
            + "<w:tc>" + paragraph("Java engineer, Example Systems AG") + "</w:tc>"
            + "</w:tr></w:tbl>";
    private static final String TEXT_BOX = "<w:p><w:r><mc:AlternateContent>"
            + "<mc:Choice><w:drawing><w:txbxContent>" + paragraph("Skills: Java") + "</w:txbxContent></w:drawing>"
            + "</mc:Choice>"
            + "<mc:Fallback><w:pict><w:txbxContent>" + paragraph("Skills: Java") + "</w:txbxContent></w:pict>"
            + "</mc:Fallback></mc:AlternateContent></w:r></w:p>";
    private static final String DTD_DOCUMENT = "<?xml version=\"1.0\"?>"
            + "<!DOCTYPE w:document [<!ENTITY secret SYSTEM \"file:///etc/hosts\">]>"
            + "<w:document xmlns:w=\"" + DocxPart.WORD + "\"><w:body><w:p><w:r><w:t>&secret;</w:t></w:r></w:p>"
            + "</w:body></w:document>";

    private final CvFileReader reader = new CvFileReader();

    @Test
    void read_paragraphs_givesTextInOrder() {
        ReadFile read = reader.read(TestDocx.body(paragraph("Alex Example") + paragraph("Java engineer"))
                .zip());

        assertThat(read.format()).isEqualTo(CvFormat.DOCX);
        assertThat(read.extract().text()).isEqualTo("Alex Example\nJava engineer\n");
        assertThat(read.extract().pages()).isNull();
    }

    @Test
    void read_table_keepsCellsInPlaceAndCountsIt() {
        CvExtract extract = reader.read(
                        TestDocx.body(paragraph("Experience") + TABLE).zip())
                .extract();

        assertThat(extract.text()).isEqualTo("Experience\n2020-2026\n\tJava engineer, Example Systems AG\n\t");
        assertThat(extract.tables()).isOne();
    }

    @Test
    void read_textBox_readsItOnceAndCountsIt() {
        CvExtract extract = reader.read(TestDocx.body(TEXT_BOX).zip()).extract();

        assertThat(extract.text()).isEqualTo("Skills: Java\n\n");
        assertThat(extract.textBoxes()).isOne();
        assertThat(extract.pictures()).isOne();
    }

    @Test
    void read_footerWithMail_givesItApartFromText() {
        CvExtract extract = reader.read(TestDocx.body(paragraph("Alex Example"))
                        .withPart("word/footer1.xml", "ftr", "alex@example.com")
                        .withPart("word/header1.xml", "hdr", "Curriculum vitae")
                        .zip())
                .extract();

        assertThat(extract.footer()).isEqualTo("alex@example.com");
        assertThat(extract.header()).isEqualTo("Curriculum vitae");
        assertThat(extract.text()).isEqualTo("Alex Example\n");
    }

    @Test
    void read_fontTableAndColumns_givesFontsAndColumns() {
        CvExtract extract = reader.read(TestDocx.body(
                                paragraph("Alex Example") + "<w:sectPr><w:cols w:num=\"2\"/></w:sectPr>")
                        .with(
                                "word/fontTable.xml",
                                "<w:fonts xmlns:w=\"" + DocxPart.WORD + "\"><w:font w:name=\"Calibri\"/></w:fonts>")
                        .zip())
                .extract();

        assertThat(extract.fonts()).containsExactly(new CvFont("Calibri", true));
        assertThat(extract.columns()).isEqualTo(2);
    }

    @Test
    void read_zipBomb_isRefusedAsUnreadable() {
        String inflated = paragraph(" ".repeat((int) DocxEntries.MAX_ENTRY_BYTES));

        byte[] bomb = TestDocx.body(inflated).zip();

        assertThat(bomb.length).isLessThan(1024 * 1024);
        assertThatThrownBy(() -> reader.read(bomb))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage(UNREADABLE);
    }

    @Test
    void read_tooManyEntries_isRefusedAsUnreadable() {
        TestDocx docx = TestDocx.body(paragraph("Alex Example"));
        IntStream.range(0, DocxEntries.MAX_ENTRIES).forEach(i -> docx.with("media/" + i + ".txt", "x"));

        assertThatThrownBy(() -> reader.read(docx.zip()))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage(UNREADABLE);
    }

    @Test
    void read_dtd_isRefusedAsUnreadable() {
        byte[] docx = TestDocx.empty()
                .with("[Content_Types].xml", TestDocx.CONTENT_TYPES)
                .with("word/document.xml", DTD_DOCUMENT)
                .zip();

        assertThatThrownBy(() -> reader.read(docx))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage(UNREADABLE);
    }

    @Test
    void read_zipThatIsNoWordDocument_isRefusedAsUnsupported() {
        byte[] odt = TestDocx.empty().with("content.xml", "<office:document/>").zip();

        assertThatThrownBy(() -> reader.read(odt))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("The server reads a CV in PDF or .docx only: save it as PDF or .docx");
    }

    @Test
    void read_otherFormat_isRefusedAsUnsupported() {
        byte[] rtf = "{\\rtf1 Alex Example}".getBytes(java.nio.charset.StandardCharsets.US_ASCII);

        assertThatThrownBy(() -> reader.read(rtf))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("The server reads a CV in PDF or .docx only: save it as PDF or .docx");
    }
}
