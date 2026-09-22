/* eslint-disable @typescript-eslint/no-require-imports */
/**
 * **검색해서 고른 곡을 화면에 꺼내 놓는다** (S15P21A405-584).
 *
 * `reveal-layer` 가 "어느 겹이냐" 만 고른다면 여기는 그 뒤에 지도가 실제로 그리 가는지를 본다.
 * 셋 다 겉으로는 비슷해 보이지만 하는 일이 달라서, 하나가 조용히 안 돌면 "가끔 안 움직인다"
 * 로만 보인다.
 */
const { test } = require("node:test");
const assert = require("node:assert/strict");
const { MapEngine } = require("../src/components/map/engine/map-engine.ts");

const pt = (id, x, y) => ({
  musicId: id, pc: [x, y, x / 2, y / 2, ...Array(12).fill(0)],
  genreId: 1, weight: 1, title: `t${id}`, artist: "a", youtubeUrl: null, playable: true,
});
const songs = [];
for (let gx = -3, id = 1; gx <= 3; gx++) for (let gy = -3; gy <= 3; gy++) songs.push(pt(id++, gx * 0.7, gy * 0.7));
const HERE = 25; // 격자 한가운데
const WANT = 4; // 찾을 곡

function engine() {
  const e = new MapEngine();
  e.setSize(1280, 800);
  e.setLayerSongs(0, songs);
  e.frame(performance.now());
  return e;
}
const frame = (e, layer, subset) => ({ layer, cam: { ...e.cam }, subset, entryS: e.entryS });
/** 모프가 끝날 때까지 돌린다 */
function settle(e) {
  let t = performance.now();
  for (let k = 0; k < 200; k++) e.frame((t += 16));
}
/** 그 곡이 화면 한복판에서 몇 px 떨어졌나 */
function offCenter(e, id) {
  const w = e.worldOf(id);
  const s = e.worldToScreen(w.x, w.y);
  const fr = e.freeRect();
  return Math.hypot(s.px - fr.cx, s.py - fr.cy);
}
/** 겹 하나만 남기고 깊은 겹에 서 있는 상태로 만든다 */
function standDeep(e, layer, resident) {
  e.layer = layer;
  e.boxes = Array.from({ length: layer }, (_, l) => ({ layer: l, xMin: -3, xMax: 3, yMin: -3, yMax: 3 }));
  const deep = new Uint8Array(e.N);
  for (const id of resident) deep[e.index.get(id)] = 1;
  e.subset = deep;
  e.rebuildAliveIdx();
}

test("지금 겹에 있는 곡이면 겹을 안 옮기고 확대만 한다", () => {
  const e = engine();
  assert.equal(e.revealSong(WANT), "here");
  assert.equal(e.layer, 0);
});

/**
 * 최상위에서 어느 겹에도 없는 곡을 골랐다. **겹을 안 옮기고 그 자리에서 띄운다** —
 * 0겹은 아는 곡을 다 품으므로(S15P21A405-320) 상주로 켜 주면 바로 별이 된다.
 */
test("최상위면 겹을 안 옮기고 그 자리에서 띄운다", () => {
  const e = engine();
  const i = e.index.get(WANT);
  e.subset[i] = 0;
  e.rebuildAliveIdx();
  assert.equal(e.isAlive(WANT), false);

  assert.equal(e.revealSong(WANT), "top");
  assert.equal(e.layer, 0, "겹이 바뀌면 안 된다");
  assert.equal(e.isAlive(WANT), true, "별로 보여야 한다");
});

/**
 * 이게 이 이슈의 본론이다. 예전에는 무조건 0겹까지 뛰어서 파고들어 온 경로를 통째로 버렸다.
 */
test("올라가다 그 곡이 처음 나오는 겹에서 멈춘다", () => {
  const e = engine();
  const mid = new Uint8Array(e.N);
  mid[e.index.get(WANT)] = 1;
  mid[e.index.get(HERE)] = 1;
  e.stack.push(frame(e, 0, e.subset.slice()), frame(e, 1, mid));
  standDeep(e, 2, [HERE]);

  assert.equal(e.revealSong(WANT), "layer");
  assert.equal(e.anim.layer, 1, "0겹까지 뛰면 안 된다");
  settle(e);
  assert.equal(e.layer, 1);
  assert.equal(e.isAlive(WANT), true);
});

test("가까운 겹에 없으면 더 올라간다", () => {
  const e = engine();
  const mid = new Uint8Array(e.N);
  mid[e.index.get(HERE)] = 1; // 1겹에는 찾는 곡이 없다
  e.stack.push(frame(e, 0, e.subset.slice()), frame(e, 1, mid));
  standDeep(e, 2, [HERE]);

  assert.equal(e.revealSong(WANT), "layer");
  settle(e);
  assert.equal(e.layer, 0);
  assert.ok(offCenter(e, WANT) < 1, "찾던 곡이 화면 한복판에 와야 한다");
});

/**
 * 깊은 겹에서 **새로 편입한** 곡이다 — 검색해서 고른 곡이 늘 이렇다.
 *
 * 저장해 둔 0겹 마스크에는 그 인덱스가 아예 없다(떠날 때 크기 그대로다). 그래서 쌓인 겹
 * 어디에도 없는 것으로 나오고 최상위까지 올라간다. **거기서 보여야 한다** — 예전에는 그
 * 낡은 마스크를 그대로 써서 올라와도 상주가 아니었고, 찾아온 곡이 끝내 안 보였다.
 */
test("깊은 겹에서 편입한 곡도 최상위까지 올라가면 보인다", () => {
  const e = engine();
  e.stack.push(frame(e, 0, e.subset.slice()));
  standDeep(e, 1, [HERE]);
  e.adopt([pt(9001, 2.8, 2.8)]); // 깊은 겹에서 편입 — 상주가 아니다
  assert.equal(e.isAlive(9001), false);

  assert.equal(e.revealSong(9001), "top");
  settle(e);
  assert.equal(e.layer, 0);
  assert.equal(e.isAlive(9001), true, "0겹은 아는 곡을 다 품는다");
  assert.ok(offCenter(e, 9001) < 1, "찾던 곡이 화면 한복판에 와야 한다");
});

test("따라가는 중에는 지도를 안 옮긴다", () => {
  const e = engine();
  e.follow = { leader: { email: "L" } };
  assert.equal(e.revealSong(WANT), "none");
});

/**
 * **찾아간 뒤에도 돌아올 수 있어야 한다** (내 위치로 가기, MAP-08).
 *
 * 검색은 겹을 옮기고 누적 범위를 갈아엎는다. 그 과정에서 돌아갈 자리를 잃으면 버튼이
 * 꺼지고, 사용자는 파고들어 온 자리로 되짚을 길이 없어진다.
 */
test("최상위로 올라간 뒤에도 내 위치로 가기가 살아 있다", () => {
  const e = engine();
  e.setMy(HERE);
  assert.equal(e.canGoHome(), true);

  e.stack.push(frame(e, 0, e.subset.slice()));
  standDeep(e, 1, [HERE]);
  e.adopt([pt(9002, 2.8, -2.8)]);
  e.revealSong(9002);
  settle(e);

  assert.equal(e.canGoHome(), true, "돌아갈 자리를 잃으면 안 된다");
  assert.equal(e.goHome(), "moved");
});

/**
 * **패널이 열리는 동안에도 한복판을 지킨다** (S15P21A405-584).
 *
 * 검색 결과를 고르면 우측 상세가 같이 열린다. 목표를 한 번 재고 날아가면, 도착할 즈음에는
 * 보이는 영역이 패널만큼 좁아져 있어서 **찾아온 곡이 패널 뒤로 밀린다.** 별을 눌렀을 때
 * 같은 일을 `viewSong` 이 이미 막고 있었는데(S15P21A405-409) 검색 쪽만 빠져 있었다.
 *
 * 브라우저 실측(1280x800, 우측 패널 376px)과 같은 값이 나온다 — 고치기 전 188.8px.
 */
test("상세가 열려도 찾아간 곡이 보이는 영역 한복판에 선다", () => {
  const e = engine();
  e.setOcclusion({ left: 0, right: 0, top: 0, bottom: 0 }, "now");
  settle(e);

  e.focusSong(WANT);
  // 고른 직후부터 패널이 열린다 — 목표를 잰 뒤에 영역이 좁아진다
  e.setOcclusion({ left: 0, right: 376, top: 58, bottom: 92 });
  settle(e);

  assert.equal(e.centerHoldId, WANT, "그 곡을 붙들고 있어야 한다");
  assert.ok(offCenter(e, WANT) < 1, `보이는 영역 한복판에서 ${offCenter(e, WANT).toFixed(1)}px 벗어났다`);
});
