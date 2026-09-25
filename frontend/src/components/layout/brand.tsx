"use client";

import Logo from "@/components/common/logo";
import LayerStepper from "./layer-stepper";
import LayerSummary from "./layer-summary";
import ViewModeCrumb from "./view-mode-crumb";

/**
 * #brand — 좌상단: 로켓 마크(`common/logo`, 파비콘과 같은 얼굴) + 워드마크 + 레이어 자취 + 뷰 모드.
 *
 * `별지도 · 8 레이어` 꼬리표는 걷어냈다 (S15P21A405-477) — 여덟 겹이라는 건 바로 아래 자취가
 * 이미 말하고, 첫 화면에서만 잠깐 쓸모 있던 설명이 계속 자리를 차지했다.
 */
export default function Brand() {
  return (
    <div
      /*
        뒤에 반투명 검정 판 (S15P21A405-651). 별·성운이 밝은 자리에서 로고와 레이어 글씨가 묻혔다.
        `before` 로 깔고 안쪽으로 넣지 않는 이유: 지도 엔진이 `[data-hud]` 의 rect 를 재서 그만큼 비우는데
        (`map-view.tsx` setObstacles) 패딩을 주면 그 상자가 커져 지도가 더 물러난다. 의사 요소는 rect 에 안 잡힌다.
      */
      className="pointer-events-none absolute top-hud-t left-[18px] z-20 flex flex-col gap-[14px] before:absolute before:-inset-x-3 before:-inset-y-2.5 before:-z-10 before:rounded-[18px] before:bg-black/45 before:backdrop-blur-[6px] before:content-[''] max-tablet:left-gutter-sm"
      data-hud
    >
      {/*
        `self-start` 는 좁은 화면에서만 건다 (S15P21A405-417). 이 줄은 `flex-col` 의 자식이라
        **아래 레이어 자취만큼 가로로 늘어난다** — 워드마크를 감춰 보이는 건 마크 26px 뿐인데
        상자는 128px 이었다. 상자가 커지면 지도 엔진이 `[data-hud]` 를 재서 그만큼 넓게 비운다
        (`map-view.tsx` 의 `setObstacles`). 데스크톱에 걸면 그쪽 상자도 420→149 로 바뀌므로 안 건다.
      */}
      <div className="pointer-events-auto flex items-center gap-2.5 max-tablet:self-start">
        <Logo size={26} radius={22} className="shadow-[0_0_22px_-4px_rgba(92,157,255,.75)]" />
        {/*
          좁은 화면에서는 워드마크를 접는다 (S15P21A405-417). 375px 한 줄에 브랜드(128) ·
          검색(104) · 레일(222) 이 다 서려면 454px 이 필요해 79px 이 모자란다. 워드마크가
          102px 이고 **`pointer-events-none` 장식**이라 — 앱 이름은 탭 제목과 스플래시가
          이미 말한다 — 여기서 가장 먼저 접을 것이다. 마크는 남으므로 자리표시는 유지된다.
        */}
        {/* 자간 0 — 0.26em 은 26px 마크 옆에서 글자가 따로 노는 것으로 읽혔다 (S15P21A405-651) */}
        <span className="font-display text-2xl leading-none font-bold tracking-normal max-tablet:hidden">ODY</span>
      </div>
      {/* 자취와 그 설명은 한 덩어리다 — 붙여 두어야 설명이 무엇에 대한 말인지 바로 읽힌다 */}
      <div className="flex flex-col gap-[2px]">
        <LayerStepper />
        <LayerSummary />
      </div>
      <ViewModeCrumb />
    </div>
  );
}
