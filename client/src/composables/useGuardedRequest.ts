import { ref } from 'vue'

export function useGuardedRequest<Value>(
  fetchValue: () => Promise<Value>,
  commit: (value: Value) => void,
  fail: () => void = () => {},
) {
  const loaded = ref(false)
  const loading = ref(false)
  const error = ref<unknown>(null)
  let sequence = 0
  let inFlight: Promise<void> | undefined

  async function send(request: number): Promise<void> {
    try {
      const value = await fetchValue()
      if (request !== sequence) return inFlight
      commit(value)
      loaded.value = true
    } catch (caughtError) {
      if (request !== sequence) return inFlight
      error.value = caughtError
      loaded.value = false
      fail()
    }
    loading.value = false
  }

  function refresh(): Promise<void> {
    loading.value = true
    error.value = null
    inFlight = send(++sequence)
    return inFlight
  }

  function revalidate(): Promise<void> {
    return loading.value && inFlight ? inFlight : refresh()
  }

  function load(): Promise<void> {
    return loaded.value && !loading.value ? Promise.resolve() : revalidate()
  }

  function invalidate() {
    sequence += 1
    inFlight = undefined
    loading.value = false
    loaded.value = false
  }

  function reset() {
    invalidate()
    error.value = null
  }

  function settle() {
    reset()
    loaded.value = true
  }

  return { loaded, loading, error, load, revalidate, refresh, invalidate, reset, settle }
}
