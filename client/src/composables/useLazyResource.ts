import { ref, type Ref } from 'vue'
import { useGuardedRequest } from '@/composables/useGuardedRequest'

export function useLazyResource<Value>(
  fetchValue: () => Promise<Value>,
  initialValue: () => Value,
) {
  const data = ref(initialValue()) as Ref<Value>
  const request = useGuardedRequest(fetchValue, (value) => {
    data.value = value
  })

  function set(value: Value) {
    request.settle()
    data.value = value
  }

  function reset() {
    request.reset()
    data.value = initialValue()
  }

  return {
    data,
    loaded: request.loaded,
    loading: request.loading,
    error: request.error,
    load: request.load,
    revalidate: request.revalidate,
    refresh: request.refresh,
    invalidate: request.invalidate,
    set,
    reset,
  }
}
