package com.ssafy.backend.taste.analysis;

import java.util.List;

import org.springframework.stereotype.Component;

import com.ssafy.backend.taste.dto.TasteAnalysisResponse;

@Component
public class TasteFallbackRenderer {

    /**
     * 표본이 적다는 안내는 문장에 넣지 않는다. {@code report.level} 로 화면이 배지를 붙인다 [S15P21A405-634].
     * 요약이 "나를 설명하는 한 문장"이어야 한다는 FE 요청이다.
     */
    public RenderedReport render(String level, List<TasteFinding> findings) {
        TasteFinding first = findings.get(0);
        String summary = isBalanced(first)
                ? first.axisPhrase() + "이 보여요."
                : phrase(first) + " 음악을 즐기는 모습이 보여요.";
        List<TasteAnalysisResponse.Narrative> narratives = findings.stream()
                .map(finding -> new TasteAnalysisResponse.Narrative(
                        finding.id(), sentence(finding), finding.evidence()))
                .toList();
        return new RenderedReport(summary, narratives);
    }

    /** BOTH 축은 "A 곡부터 B" 로 편다. 한쪽으로 기운 축은 그대로 쓴다. */
    private static String phrase(TasteFinding finding) {
        List<String> phrases = finding.requiredPhrases();
        return phrases.size() == 2 ? phrases.get(0) + " 곡부터 " + phrases.get(1) : phrases.get(0);
    }

    private static String sentence(TasteFinding finding) {
        return switch (finding.type()) {
            case "CONSISTENT_BIAS" -> finding.axisPhrase() + " 쪽에 비교적 일관되게 모여 있어요.";
            case "BIAS" -> finding.axisPhrase() + " 쪽으로 기울어 있지만 취향의 폭도 함께 보여요.";
            case "DIVERSE" -> phrase(finding) + " 곡까지 폭넓게 듣는 편이에요.";
            case "BALANCED" -> "어느 한쪽으로 뚜렷하게 치우친 축 없이 고르게 퍼져 있어요.";
            default -> finding.axisPhrase() + " 쪽이 보여요.";
        };
    }

    /**
     * 뚜렷한 축이 하나도 없을 때. 이 finding 의 axisPhrase 는 한쪽 극의 이름이 아니라 "여러 특성을 고르게 듣는 경향"
     * 이라는 <b>설명문</b>이라, 다른 유형처럼 "… 음악을 즐기는" · "…을 고르게 듣는" 틀에 끼우면 문장이 깨진다
     * (2026-09-26 운영: "…경향 음악을 즐기는 모습", "…경향을 고르게 듣는 편") [S15P21A405-634].
     */
    private static boolean isBalanced(TasteFinding finding) {
        return "BALANCED".equals(finding.type());
    }

    public record RenderedReport(
            String summary,
            List<TasteAnalysisResponse.Narrative> narratives) {
    }
}
