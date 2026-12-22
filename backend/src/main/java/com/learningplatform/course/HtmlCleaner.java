package com.learningplatform.course;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.TextNode;
import org.jsoup.safety.Cleaner;
import org.jsoup.safety.Safelist;

/** Makes HTML written in Canvas safe to show on our own site, and keeps its links working there. */
final class HtmlCleaner {
    private static final Cleaner CLEANER = new Cleaner(Safelist.relaxed()
            .removeTags("img")
            .addTags("hr", "s")
            .addEnforcedAttribute("a", "target", "_blank")
            .addEnforcedAttribute("a", "rel", "noopener noreferrer"));

    private HtmlCleaner() {}

    static String clean(String html, String canvasOrigin) {
        if (html == null) {
            return null;
        }
        // The address completes links such as "/courses/1/files/2".
        Document document = Jsoup.parseBodyFragment(html, canvasOrigin + "/");
        document.select("img[data-equation-content]").forEach(equation ->
                equation.replaceWith(new Element("code").text(equation.attr("data-equation-content"))));
        // Pictures and videos need a Canvas login to load, so link to them instead.
        document.select("img").forEach(image -> replaceWithLink(image, "Image", image.attr("alt")));
        document.select("iframe").forEach(frame -> replaceWithLink(frame, "Embedded", frame.attr("title")));

        Document cleaned = CLEANER.clean(document);
        cleaned.outputSettings().prettyPrint(false);
        return cleaned.body().html().strip();
    }

    private static void replaceWithLink(Element element, String kind, String description) {
        String text = description.isBlank() ? kind : kind + ": " + description.strip();
        if (element.closest("a") != null) {
            // Links can't be nested, and the outer one already leads somewhere.
            element.replaceWith(new TextNode(text));
        } else {
            element.replaceWith(new Element("a").attr("href", element.absUrl("src")).text(text));
        }
    }
}
