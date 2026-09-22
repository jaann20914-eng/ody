/* eslint-disable @typescript-eslint/no-require-imports */
/**
 * **검색한 곡이 있는 겹을 어떻게 고르는가** (S15P21A405-584).
 *
 * 틀려도 오류가 안 난다 — 겹만 엉뚱하게 바뀐다. 한 칸이면 될 것을 0겹까지 뛰면 파고들어 온
 * 경로가 통째로 날아가는데, 화면만 봐서는 "원래 그런가 보다" 로 읽힌다.
 */
const { test } = require("node:test");
const assert = require("node:assert/strict");
const { nearestLayerWith } = require("../src/components/map/engine/reveal-layer.ts");

/** `stack[0]` 이 0겹. 얕은 것부터 쌓인다 */
const frame = (layer, present) => ({ layer, subset: Uint8Array.from(present) });

test("올라가다 처음 만나는 겹에서 멈춘다", () => {
  // 0겹과 2겹 둘 다 그 곡을 갖고 있다. 지금은 3겹이라 2겹이 더 가깝다
  const stack = [frame(0, [1, 1]), frame(1, [1, 0]), frame(2, [0, 1])];
  assert.equal(nearestLayerWith(stack, 1), 2);
});

test("가까운 겹에 없으면 더 올라간다", () => {
  const stack = [frame(0, [1, 1]), frame(1, [1, 0]), frame(2, [1, 0])];
  assert.equal(nearestLayerWith(stack, 1), 0, "1겹·2겹에 없으니 0겹까지");
});

test("어느 겹에도 없으면 null — 부른 쪽이 최상위에서 띄운다", () => {
  const stack = [frame(0, [1, 0]), frame(1, [1, 0])];
  assert.equal(nearestLayerWith(stack, 1), null);
});

test("쌓인 겹이 없으면 null — 아직 한 번도 파고들지 않았다", () => {
  assert.equal(nearestLayerWith([], 0), null);
});

/**
 * 그 겹을 떠난 **뒤에** 편입된 곡이다 (검색해서 고른 곡이 그렇다). 마스크는 떠날 때 크기라
 * 뒤쪽 인덱스가 아예 없다 — 그때 거기 없었던 것이 맞으므로 없는 것으로 본다.
 */
test("마스크 길이를 벗어난 곡은 그 겹에 없던 것으로 본다", () => {
  const stack = [frame(0, [1, 1])];
  assert.equal(nearestLayerWith(stack, 5), null);
});
