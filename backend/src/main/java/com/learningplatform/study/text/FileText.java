package com.learningplatform.study.text;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFGroupShape;
import org.apache.poi.xslf.usermodel.XSLFShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTable;
import org.apache.poi.xslf.usermodel.XSLFTextShape;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Gets the text out of course files, with the page or slide it is on. */
public final class FileText {
    private static final Logger log = LoggerFactory.getLogger(FileText.class);
    /** With less than this, a file is most likely a scan or a picture. */
    private static final int MIN_CHARACTERS = 100;

    private FileText() {}

    /** The pages that have text. Empty for a scan, a broken file, or a type that isn't supported. */
    public static List<Page> read(Path file, String name) {
        String type = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        try {
            List<Page> pages = switch (type) {
                case "pdf" -> pdf(file);
                case "pptx" -> slides(file);
                case "docx" -> document(file);
                default -> List.<Page>of();
            };
            pages = pages.stream().map(page -> new Page(page.number(), page.text().replace("\0", "").strip()))
                    .filter(page -> !page.text().isEmpty()).toList();
            return pages.stream().mapToInt(page -> page.text().length()).sum() < MIN_CHARACTERS ? List.of() : pages;
        } catch (IOException | RuntimeException | StackOverflowError e) {
            // The libraries throw all kinds of exceptions for damaged files.
            log.info("No text could be read from a .{} file: {}", type, e.toString());
            return List.of();
        }
    }

    private static List<Page> pdf(Path file) throws IOException {
        try (PDDocument document = Loader.loadPDF(file.toFile())) {
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            List<Page> pages = new ArrayList<>();
            for (int number = 1; number <= document.getNumberOfPages(); number++) {
                stripper.setStartPage(number);
                stripper.setEndPage(number);
                pages.add(new Page(number, stripper.getText(document)));
            }
            return pages;
        }
    }

    private static List<Page> slides(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file); XMLSlideShow show = new XMLSlideShow(in)) {
            List<Page> pages = new ArrayList<>();
            for (XSLFSlide slide : show.getSlides()) {
                List<String> texts = new ArrayList<>();
                slide.getShapes().forEach(shape -> addText(shape, texts));
                if (slide.getNotes() != null) {
                    slide.getNotes().getShapes().forEach(shape -> addText(shape, texts));
                }
                pages.add(new Page(slide.getSlideNumber(), String.join("\n", texts)));
            }
            return pages;
        }
    }

    private static void addText(XSLFShape shape, List<String> texts) {
        switch (shape) {
            case XSLFTextShape text -> texts.add(text.getText());
            case XSLFTable table -> table.getRows().forEach(row ->
                    row.getCells().forEach(cell -> texts.add(cell.getText())));
            case XSLFGroupShape group -> group.getShapes().forEach(child -> addText(child, texts));
            default -> { }
        }
    }

    /** Word doesn't store page numbers, so all of it counts as page 1. */
    private static List<Page> document(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file);
                XWPFWordExtractor extractor = new XWPFWordExtractor(new XWPFDocument(in))) {
            return List.of(new Page(1, extractor.getText()));
        }
    }
}
