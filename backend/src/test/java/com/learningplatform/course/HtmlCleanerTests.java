package com.learningplatform.course;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class HtmlCleanerTests {

    @Test
    void removesAnythingThatCouldRun() {
        String cleaned = clean("""
                <script>alert(1)</script><p onclick="alert(1)">Read <a href="javascript:alert(1)">this</a></p>
                """);

        assertThat(cleaned).contains("Read").contains("this").doesNotContain("alert", "onclick", "javascript");
    }

    @Test
    void completesCanvasLinks() {
        assertThat(clean("<a href='/courses/1/files/2'>Slides</a>"))
                .contains("href=\"https://canvas.example.edu/courses/1/files/2\"");
    }

    @Test
    void turnsPicturesIntoLinks() {
        assertThat(clean("<img src='/x.png' alt='Graph'>"))
                .contains("href=\"https://canvas.example.edu/x.png\"")
                .contains(">Image: Graph</a>")
                .doesNotContain("<img");
        assertThat(clean("<a href='/page'><img src='/x.png' alt=''></a>")).containsOnlyOnce("<a ").contains(">Image</a>");
    }

    @Test
    void turnsEmbeddedVideosIntoLinks() {
        assertThat(clean("<iframe src='https://video.example.com/1' title='Lecture 1'></iframe>"))
                .contains("href=\"https://video.example.com/1\"").contains("Embedded: Lecture 1");
    }

    @Test
    void keepsEquationsReadable() {
        assertThat(clean("<img class='equation_image' src='/eq' data-equation-content='x^2 &lt; 4'>"))
                .isEqualTo("<code>x^2 &lt; 4</code>");
    }

    @Test
    void keepsNothingAsNothing() {
        assertThat(HtmlCleaner.clean(null, "https://canvas.example.edu")).isNull();
    }

    private static String clean(String html) {
        return HtmlCleaner.clean(html, "https://canvas.example.edu");
    }
}
