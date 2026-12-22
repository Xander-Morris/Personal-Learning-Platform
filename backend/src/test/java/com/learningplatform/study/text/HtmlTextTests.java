package com.learningplatform.study.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class HtmlTextTests {

    @Test
    void keepsBlocksOnTheirOwnLines() {
        assertThat(HtmlText.read("""
                <h2>Exams</h2><p>One<br>two&nbsp;<b>bold</b> <a href="https://x.example">link</a></p>
                <table><tr><td>Exam 1</td><td>10/2</td></tr></table><ul><li>A<ul><li>B</li></ul></li></ul><p> </p>loose
                """)).isEqualTo("Exams\nOne\ntwo bold link\nExam 1 10/2\nA\nB\nloose");
    }
}
