import { defineStore } from 'pinia'
import { ref } from 'vue'
import { incomeApi } from '@/api/income'
import type { IncomeRow } from '@/types'

const DEFAULT_PAGE_SIZE = 10

export const useIncomeStore = defineStore('income', () => {
  const rows = ref<IncomeRow[]>([])
  const page = ref(0)
  const pageSize = ref(DEFAULT_PAGE_SIZE)
  const totalElements = ref(0)
  const loading = ref(false)
  const loaded = ref(false)

  async function load(pageNumber = 0, size = pageSize.value) {
    loading.value = true
    page.value = pageNumber
    pageSize.value = size
    try {
      const result = await incomeApi.findAll({ page: pageNumber, size })
      rows.value = result.content
      totalElements.value = result.page.totalElements
    } finally {
      loading.value = false
      loaded.value = true
    }
  }

  async function refresh() {
    await load(page.value)
    if (rows.value.length === 0 && page.value > 0) await load(page.value - 1)
  }

  function reset() {
    rows.value = []
    page.value = 0
    pageSize.value = DEFAULT_PAGE_SIZE
    totalElements.value = 0
    loading.value = false
    loaded.value = false
  }

  return { rows, page, pageSize, totalElements, loading, loaded, load, refresh, reset }
})
