package com.learningplatform.study.text;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

class PiecesTests {

    @Test
    void keepsShortPagesTogetherAndMarksEach() {
        assertThat(Pieces.split(List.of(new Page(1, "Limits"), new Page(3, "Derivatives")))).singleElement()
                .satisfies(piece -> {
                    assertThat(piece.pages()).containsExactly(1, 3);
                    assertThat(piece.text()).isEqualTo("[Page 1]\nLimits\n\n[Page 3]\nDerivatives");
                });
    }

    @Test
    void startsANewPieceRatherThanCuttingAPage() {
        List<Piece> pieces = Pieces.split(IntStream.rangeClosed(1, 5)
                .mapToObj(number -> new Page(number, "x".repeat(5000))).toList());

        assertThat(pieces).extracting(piece -> List.copyOf(piece.pages()))
                .containsExactly(List.of(1, 2), List.of(3, 4), List.of(5));
        assertThat(pieces).allSatisfy(piece -> assertThat(piece.text()).hasSizeLessThanOrEqualTo(12_000));
    }

    @Test
    void cutsAHugePageWithoutLosingText() {
        String words = IntStream.range(0, 5000).mapToObj(i -> "w" + i).collect(Collectors.joining("\n"));
        String unbroken = "y".repeat(30_000);

        for (String text : List.of(words, unbroken)) {
            List<Piece> pieces = Pieces.split(List.of(new Page(7, text)));

            assertThat(pieces).hasSizeGreaterThan(1).allSatisfy(piece -> {
                assertThat(piece.pages()).containsExactly(7);
                assertThat(piece.text()).startsWith("[Page 7]\n").hasSizeLessThanOrEqualTo(12_000);
            });
            assertThat(pieces.stream().map(piece -> piece.text().substring("[Page 7]\n".length()))
                    .collect(Collectors.joining())).isEqualTo(text);
        }
    }

    @Test
    void hasNoPiecesWithoutText() {
        assertThat(Pieces.split(List.of())).isEmpty();
    }
}
