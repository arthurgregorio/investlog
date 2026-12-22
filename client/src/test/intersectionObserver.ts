import { vi } from 'vitest'

export interface FakeObserver {
  root: Element | Document | null | undefined
  target: Element | null
  intersect: (isIntersecting?: boolean) => void
}

export function stubIntersectionObserver() {
  const observers: FakeObserver[] = []

  class FakeIntersectionObserver implements FakeObserver {
    root: Element | Document | null | undefined
    target: Element | null = null
    private readonly callback: IntersectionObserverCallback

    constructor(callback: IntersectionObserverCallback, options?: IntersectionObserverInit) {
      this.callback = callback
      this.root = options?.root
      observers.push(this)
    }

    observe(target: Element) {
      this.target = target
    }

    disconnect() {
      this.target = null
    }

    intersect(isIntersecting = true) {
      this.callback(
        [{ isIntersecting } as IntersectionObserverEntry],
        this as unknown as IntersectionObserver,
      )
    }
  }

  vi.stubGlobal('IntersectionObserver', FakeIntersectionObserver)

  return {
    active: () => observers.filter((observer) => observer.target !== null),
    scrollIntoView: () =>
      observers
        .filter((observer) => observer.target !== null)
        .forEach((observer) => observer.intersect()),
  }
}
