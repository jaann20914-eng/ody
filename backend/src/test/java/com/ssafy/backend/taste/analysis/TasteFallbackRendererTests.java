package com.ssafy.backend.taste.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class TasteFallbackRendererTests {

    private final TasteFallbackRenderer renderer = new TasteFallbackRenderer();

    @Test
    void initialReport_leavesTentativeWordingToTheScreen() {
        TasteFinding finding = new TasteFinding(
                "pc1-high", "BIAS", 1, "HIGH", 20, "근거", "강렬한");

        TasteFallbackRenderer.RenderedReport report = renderer.render("INITIAL", List.of(finding));

        // 잠정 안내는 문장이 아니라 report.level 배지로 간다 [S15P21A405-634].
        // spec 009 FR-013·SC-008 은 아직 문장 안 안내를 요구한다 — 기획 확인 대기.
        assertThat(report.summary()).doesNotContain("잠정");
        assertThat(report.summary()).startsWith("강렬한");
        assertThat(report.narratives()).singleElement()
                .extracting(narrative -> narrative.findingId())
                .isEqualTo("pc1-high");
    }

    /**
     * 뚜렷한 축이 없을 때의 문장. 다른 유형의 틀에 끼우면 "…경향 음악을 즐기는", "…경향을 고르게 듣는"
     * 처럼 깨졌다(2026-09-26 운영) [S15P21A405-634].
     */
    @Test
    void balancedReport_readsAsNaturalKorean() {
        TasteFinding balanced = new TasteFinding(
                "balanced", "BALANCED", null, "CENTER", 0, "근거", "여러 특성을 고르게 듣는 경향");

        TasteFallbackRenderer.RenderedReport report = renderer.render("STANDARD", List.of(balanced));

        assertThat(report.summary()).isEqualTo("여러 특성을 고르게 듣는 경향이 보여요.");
        assertThat(report.narratives()).singleElement().satisfies(narrative -> {
            assertThat(narrative.findingId()).isEqualTo("balanced");
            assertThat(narrative.text()).isEqualTo("어느 한쪽으로 뚜렷하게 치우친 축 없이 고르게 퍼져 있어요.");
        });
        assertThat(report.summary() + report.narratives().get(0).text())
                .doesNotContain("경향 음악", "경향을 고르게");
    }
}
