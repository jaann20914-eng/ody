/**
 * **검색한 곡이 있는 겹을 고른다** (S15P21A405-584).
 *
 * 겹은 위로 갈수록 넓고 아래로 갈수록 좁다. 지금 겹에 없는 곡을 보려면 넓은 쪽으로 되짚어야
 * 하는데, **아무 겹이나 0겹까지 뛰면 파고들어 온 경로를 통째로 버린다.** 한 칸만 올라가면
 * 되는 곡인데 우주 전체로 튕겨 나가는 셈이다.
 *
 * 그래서 올라가면서 처음 만나는 겹에서 멈춘다.
 */
export interface StackFrame {
  /** 이 프레임이 떠나온 겹 번호 */
  layer: number;
  /** 그 겹의 상주 마스크. 곡 인덱스로 찾는다 */
  subset: ArrayLike<number>;
}

/**
 * 위로 올라가며 `songIndex` 가 상주하는 **가장 가까운 겹**. 없으면 null.
 *
 * `stack` 은 얕은 겹부터 쌓인다 (`stack[0]` 이 0겹). 지금 겹은 그 전부보다 깊으므로
 * **뒤에서부터** 보는 것이 곧 "가까운 것부터" 다.
 *
 * **길이를 벗어난 인덱스는 없는 것으로 본다.** 그 겹을 떠난 뒤에 편입된 곡이라 그때 거기
 * 없었던 게 맞다 — `subset` 은 떠날 때 크기 그대로라 뒤쪽 인덱스가 아예 비어 있다.
 */
export function nearestLayerWith(stack: readonly StackFrame[], songIndex: number): number | null {
  for (let k = stack.length - 1; k >= 0; k--) {
    if (stack[k].subset[songIndex]) return stack[k].layer;
  }
  return null;
}
