/* eslint-disable @typescript-eslint/no-require-imports */
/**
 * **재생 선언의 답이 비행을 자르지 않는다** (S15P21A405-579).
 *
 * 그 답은 "너는 이제 이 곡에 서 있다" 는 뜻이라 자리를 박는다. 그런데 답은 보통 비행이 끝나기
 * 한참 전에 오므로, 그대로 받으면 **1.5초짜리 비행이 시작하자마자 잘려** 표식이 순간이동한다.
 * 눈으로는 "가끔 안 날아간다" 로만 보여서 재현도 설명도 어렵다.
 */
const { test } = require("node:test");
const assert = require("node:assert/strict");
const { MapEngine } = require("../src/components/map/engine/map-engine.ts");
const { ME_FLIGHT } = require("../src/constants/map.ts");

const pt = (id, x, y) => ({ musicId: id, pc: [x, y, ...Array(14).fill(0)], genreId: 1, weight: 1, title: `t${id}`, artist: "a", youtubeUrl: null });
const songs = [];
for (let gx = -3, id = 1; gx <= 3; gx++) for (let gy = -3; gy <= 3; gy++) songs.push(pt(id++, gx * 0.7, gy * 0.7));
const HOME = 25; // 격자 한가운데 (0, 0)
const FAR = 4; // 왼쪽 끝 (-2.1, 0)

function engine() {
  const e = new MapEngine();
  e.setSize(1280, 800);
  e.setLayerSongs(0, songs);
  e.frame(performance.now());
  return e;
}
/** 내 표식이 그 곡 위에 서 있나 (월드 거리, px) */
const gap = (e, id) => { const w = e.worldOf(id); return Math.hypot(e.me.x - w.x, e.me.y - w.y) * e.cam.s; };

test("날아가는 중에 같은 곡 자리가 와도 비행이 안 잘린다", () => {
  const e = engine();
  e.setMy(HOME);
  e.travelTo(FAR);
  assert.equal(e.travelToId, FAR, "비행이 걸려 있어야 이 테스트가 뜻이 있다");

  // 재생 선언의 답이 도착한다 — 비행 한복판이다
  e.setMy(FAR);
  assert.equal(e.travelToId, FAR, "비행이 취소되면 안 된다");
  assert.ok(gap(e, FAR) > 1, "아직 도착하면 안 된다 — 자리를 박아 버린 것이다");
});

test("그래도 도착은 제대로 한다", () => {
  const e = engine();
  e.setMy(HOME);
  let t = performance.now();
  e.travelTo(FAR);
  e.meFlight.t0 = t; // 비행 시각을 이 테스트의 시계에 맞춘다
  e.setMy(FAR);
  for (let k = 0; k <= ME_FLIGHT.ms / 16 + 4; k++) e.frame((t += 16));
  assert.equal(e.travelToId, null, "비행이 끝나야 한다");
  assert.ok(gap(e, FAR) < 0.5, `도착지에서 ${gap(e, FAR).toFixed(1)}px 떨어져 있다`);
  assert.equal(e.myId, FAR);
});

/**
 * **다른 곡이면 예전 그대로다.** 탑승·하차·`RIDE_TRACK` 이 그 길이고, 그때는 서버가 준 자리가
 * 유일한 근거라 비행이 있든 없든 그리로 간다. 늦게 온 옛 자리를 거르는 일은 스토어가
 * `acceptsAnchor` 로 따로 한다 (S15P21A405-565).
 */
test("다른 곡 자리는 그대로 받아 그 자리에 세운다", () => {
  const e = engine();
  e.setMy(HOME);
  e.travelTo(FAR);
  e.setMy(HOME);
  assert.ok(gap(e, HOME) < 0.5, "그 곡 위에 서야 한다");
  assert.equal(e.myId, HOME);
});
