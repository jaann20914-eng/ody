"use client";

import { useMapStore } from "@/stores/use-map-store";

/**
 * 이 곡이 지금 겹에 없을 때만 뜨는 한 줄 안내 (MAP-12).
 * 이동은 큰 동작이라 자동으로 하지 않고 여기서 누르게 한다 — 자리는 최소로 쓴다.
 *
 * **0겹으로 뛰지 않는다** (S15P21A405-584). 올라가다 그 곡이 처음 나오는 겹에서 멈춘다 —
 * 한 칸만 올라가면 되는 곡 때문에 파고들어 온 경로를 통째로 버릴 이유가 없다.
 */
export default function SongElsewhereNote({ musicId }: { musicId: number }) {
  const focusMusic = useMapStore((s) => s.focusMusic);

  return (
    <div className="flex items-center justify-between gap-2 rounded-[13px] border border-dashed border-violet/35 bg-violet/[.06] px-2.5 py-1.5">
      <span className="text-[11px] leading-[1.4] text-ink-2">이 겹에 없는 곡이에요</span>
      <button
        type="button"
        onClick={() => focusMusic(musicId)}
        className="shrink-0 rounded-pill bg-white/[.09] px-2.5 py-[4px] text-[11px] text-ink transition-colors hover:bg-white/[.16]"
      >
        그 자리로 가기
      </button>
    </div>
  );
}
