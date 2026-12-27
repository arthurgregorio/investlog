import { computed, type Ref } from 'vue'

interface Resource {
  loaded: Ref<boolean>
  loading: Ref<boolean>
  error: Ref<unknown>
  load: () => Promise<void>
  revalidate: () => Promise<void>
  refresh: () => Promise<void>
  invalidate: () => void
  reset: () => void
}

export function useCombinedResources(resources: Resource[]) {
  const loaded = computed({
    get: () => resources.every((resource) => resource.loaded.value),
    set: (value) => resources.forEach((resource) => (resource.loaded.value = value)),
  })
  const loading = computed({
    get: () => resources.some((resource) => resource.loading.value),
    set: (value) => resources.forEach((resource) => (resource.loading.value = value)),
  })
  const error = computed({
    get: () => resources.find((resource) => resource.error.value)?.error.value ?? null,
    set: (value) => resources.forEach((resource) => (resource.error.value = value)),
  })

  async function load() {
    await Promise.all(resources.map((resource) => resource.load()))
  }

  async function revalidate() {
    await Promise.all(resources.map((resource) => resource.revalidate()))
  }

  async function refresh() {
    await Promise.all(resources.map((resource) => resource.refresh()))
  }

  function invalidate() {
    resources.forEach((resource) => resource.invalidate())
  }

  function reset() {
    resources.forEach((resource) => resource.reset())
  }

  return { loaded, loading, error, load, revalidate, refresh, invalidate, reset }
}
