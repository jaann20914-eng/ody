"use client";

import { useCallback } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { API_ENDPOINTS, QUERY_KEYS } from "@/constants";
import { getMapEngine } from "@/components/map/engine/engine-registry";
import { api } from "@/lib/api";
import { useMapStore } from "@/stores/use-map-store";
import type { NearbyResponse } from "@/types";

/**
 * **검색해서 고른 곡을 지도에 꺼내 놓는다** (S15P21A405-584).
 *
 * 지도를 옮기는 일 자체는 [`focusMusic`](../stores/use-map-store.ts) 이 한다. 여기서 하는 일은
 * 그 앞의 한 걸음, **엔진에게 그 곡의 좌표를 알려 주는 것**이다.
 *
 * 검색 결과에는 좌표가 없고(id·제목·아티스트뿐), 엔진은 지금 겹의 상주 집합으로 받은 곡만
 * 안다. 한 겹에 올라오는 것은 재생수 상위 일부라 **검색으로 찾는 곡은 대개 엔진이 모르는
 * 곡**이고, 그러면 `focusMusic` 이 고스트별조차 못 띄우고 조용히 빠져나갔다 — 화면에서는
 * "눌렀는데 아무 일도 안 일어남" 이었다.
 *
 * 좌표는 **주변곡 조회에서 얻는다.** 그 응답의 `center` 가 곧 이 곡의 지도 점이고, 검색
 * 응답에 좌표를 넣는 것은 백엔드 일이라 이번 범위가 아니다. 같은 쿼리 키를 쓰므로 나중에
 * 주변 탐색을 켜도 요청이 다시 나가지 않는다.
 */
export function useRevealMusic(): (musicId: number) => Promise<void> {
  const qc = useQueryClient();
  const focusMusic = useMapStore((s) => s.focusMusic);

  return useCallback(
    async (musicId: number) => {
      const engine = getMapEngine();
      if (engine && !engine.pointOf(musicId)) {
        try {
          const nearby = await qc.fetchQuery({
            queryKey: QUERY_KEYS.map.nearby(musicId),
            queryFn: () => api<NearbyResponse>(API_ENDPOINTS.map.nearby(musicId)),
            staleTime: 5 * 60 * 1000,
          });
          engine.adopt([nearby.center]);
        } catch {
          /**
           * 좌표를 못 받았다. **그래도 아래로 간다** — `focusMusic` 이 그 곡을 모르는 채로
           * 조용히 비켜나고, 우측 상세는 이미 열려 있다. 여기서 멈추면 그것마저 없던 일이 된다.
           */
        }
      }
      focusMusic(musicId);
    },
    [qc, focusMusic],
  );
}
