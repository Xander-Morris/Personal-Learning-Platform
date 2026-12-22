package com.learningplatform.study.text;

import java.util.stream.Collectors;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;

/** Gets the text out of HTML written in Canvas, with each paragraph, list item or table row on its own line. */
public final class HtmlText {
    private HtmlText() {}

    public static String read(String html) {
        Element body = Jsoup.parseBodyFragment(html).body();
        body.select("td, th").forEach(cell -> cell.appendText(" "));
        body.select("p, div, li, tr, h1, h2, h3, h4, h5, h6, pre, blockquote, hr").forEach(block -> {
            block.prependText("\n");
            block.appendText("\n");
        });
        return body.wholeText().lines().map(line -> line.replace('\u00a0', ' ').strip())
                .filter(line -> !line.isEmpty()).collect(Collectors.joining("\n"));
    }
}
