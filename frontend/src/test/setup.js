/**
 * 测试环境补齐 jsdom 缺失的浏览器 API。
 *
 * Element Plus 的表格 / 下拉依赖 ResizeObserver 与 matchMedia，jsdom 都没有实现，
 * 不补会在 mount 阶段直接抛错，让人误以为是业务代码的问题。
 */
class ResizeObserverStub {
  observe() {}

  unobserve() {}

  disconnect() {}
}

if (!globalThis.ResizeObserver) {
  globalThis.ResizeObserver = ResizeObserverStub
}

if (!window.matchMedia) {
  window.matchMedia = (query) => ({
    matches: false,
    media: query,
    onchange: null,
    addListener() {},
    removeListener() {},
    addEventListener() {},
    removeEventListener() {},
    dispatchEvent() {
      return false
    }
  })
}
