<script setup lang="ts">
import { onMounted, ref } from 'vue'
import AssetTypeTable from '@/components/settings/AssetTypeTable.vue'
import HoldingTypeModal from '@/components/settings/HoldingTypeModal.vue'
import EmptyState from '@/components/ui/EmptyState.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import SegmentedTabs from '@/components/ui/SegmentedTabs.vue'
import {
  ASSET_TYPE_KIND_TABS,
  useAssetTypeActions,
  type AssetTypeKind,
} from '@/composables/useAssetTypeActions'
import { reloadWhenPortfolioChanges } from '@/stores/invalidatePortfolio'
import { useTypesListStore } from '@/stores/typesList'
import { useAuthStore } from '@/stores/auth'
import LoadError from '@/components/ui/LoadError.vue'

const typesListStore = useTypesListStore()
const auth = useAuthStore()

const activeKind = ref<AssetTypeKind>('type')
const {
  copy,
  types,
  holdingTypeModal,
  addType,
  renameType,
  confirmRemoveType,
  closeHoldingTypeModal,
} = useAssetTypeActions(activeKind)

reloadWhenPortfolioChanges(typesListStore.load)

onMounted(() => {
  typesListStore.revalidate()
})
</script>

<template>
  <div class="page">
    <b-loading :is-full-page="false" :model-value="typesListStore.loading" />

    <PageHeader
      title="Tipos"
      description="Gerencie os tipos e os segmentos usados no cadastro dos investimentos."
    />

    <div class="inv-controls">
      <SegmentedTabs v-model="activeKind" :options="ASSET_TYPE_KIND_TABS" list-label="Tipos" />

      <div v-if="auth.isAdmin" class="inv-toolbar">
        <b-button type="is-primary" icon-left="plus" @click="addType">
          {{ copy.newLabel }}
        </b-button>
      </div>
    </div>

    <p data-testid="settings-description" class="set-desc">{{ copy.description }}</p>

    <LoadError v-if="typesListStore.error" @retry="typesListStore.load()" />

    <EmptyState
      v-else-if="typesListStore.loaded && types.length === 0"
      icon="shape-outline"
      :title="copy.emptyTitle"
      :text="copy.emptyText"
    >
      <template v-if="auth.isAdmin" #action>
        <b-button type="is-primary" icon-left="plus" @click="addType">
          {{ copy.newLabel }}
        </b-button>
      </template>
    </EmptyState>

    <AssetTypeTable
      v-else
      :types="types"
      :noun="copy.noun"
      :editable="auth.isAdmin"
      :show-kinds="activeKind === 'type'"
      @rename="renameType"
      @remove="confirmRemoveType"
    />

    <HoldingTypeModal
      v-if="holdingTypeModal"
      :holding-type="holdingTypeModal.holdingType"
      @close="closeHoldingTypeModal"
    />
  </div>
</template>
