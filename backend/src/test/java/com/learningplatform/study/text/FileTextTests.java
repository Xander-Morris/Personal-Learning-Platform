package com.learningplatform.study.text;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Rectangle;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTable;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FileTextTests {
    private static final String LONG = "Eigenvalues tell how far a matrix stretches a vector that keeps its direction. ".repeat(2);

    @TempDir
    private Path folder;

    @Test
    void numbersThePagesOfAPdf() throws IOException {
        assertThat(FileText.read(pdf(LONG, "", "Diagonalization"), "Notes.PDF"))
                .extracting(Page::number, page -> page.text().strip())
                .containsExactly(org.assertj.core.groups.Tuple.tuple(1, LONG.strip()),
                        org.assertj.core.groups.Tuple.tuple(3, "Diagonalization"));
    }

    @Test
    void readsSlidesWithTablesAndNotes() throws IOException {
        Path file = folder.resolve("slides");
        try (XMLSlideShow show = new XMLSlideShow(); OutputStream out = Files.newOutputStream(file)) {
            text(show.createSlide(), LONG);
            XSLFSlide second = show.createSlide();
            text(second, "Recursion");
            XSLFTable table = second.createTable(1, 2);
            table.getCell(0, 0).setText("Base case");
            table.getCell(0, 1).setText("Stops the calls");
            show.getNotesSlide(second).getPlaceholder(1).setText("Mention the stack");
            show.write(out);
        }

        Page second = FileText.read(file, "Lecture.pptx").get(1);

        assertThat(second.number()).isEqualTo(2);
        assertThat(second.text()).contains("Recursion", "Base case", "Stops the calls", "Mention the stack");
    }

    @Test
    void readsAWordDocumentAsOnePage() throws IOException {
        Path file = folder.resolve("review");
        try (XWPFDocument document = new XWPFDocument(); OutputStream out = Files.newOutputStream(file)) {
            document.createParagraph().createRun().setText(LONG);
            document.createTable(1, 1).getRow(0).getCell(0).setText("In a table");
            document.write(out);
        }

        assertThat(FileText.read(file, "Review.docx")).singleElement()
                .satisfies(page -> assertThat(page.text()).contains("Eigenvalues", "In a table"))
                .extracting(Page::number).isEqualTo(1);
    }

    @Test
    void findsNothingInScansBrokenFilesAndOtherTypes() throws IOException {
        Path broken = Files.writeString(folder.resolve("broken"), "not a real file");

        assertThat(FileText.read(pdf("", ""), "Scan.pdf")).isEmpty();
        assertThat(FileText.read(pdf("Page 1"), "Nearly empty.pdf")).isEmpty();
        assertThat(FileText.read(broken, "a.pdf")).isEmpty();
        assertThat(FileText.read(broken, "a.pptx")).isEmpty();
        assertThat(FileText.read(broken, "a.docx")).isEmpty();
        assertThat(FileText.read(broken, "a.zip")).isEmpty();
        assertThat(FileText.read(folder.resolve("missing"), "a.pdf")).isEmpty();
    }

    private Path pdf(String... pages) throws IOException {
        Path file = Files.createTempFile(folder, "file", "");
        try (PDDocument document = new PDDocument()) {
            for (String text : pages) {
                PDPage page = new PDPage();
                document.addPage(page);
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    content.beginText();
                    content.setFont(new PDType1Font(FontName.HELVETICA), 4);
                    content.newLineAtOffset(20, 700);
                    content.showText(text);
                    content.endText();
                }
            }
            document.save(file.toFile());
        }
        return file;
    }

    private static void text(XSLFSlide slide, String text) {
        var box = slide.createTextBox();
        box.setAnchor(new Rectangle(10, 10, 300, 50));
        box.setText(text);
    }
}
