<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import KpiCard from '@/components/ui/KpiCard.vue'
import type { MdiIconName } from '@/components/ui/mdiIcons'
import { useAuthStore } from '@/stores/auth'
import { useGoalsStore } from '@/stores/goals'
import { goalCards } from '@/utils/goalProgress'
import type { Strategy } from '@/types'

interface GoalMessage {
  key: string
  type: 'is-warning' | 'is-info'
  icon: MdiIconName
  title: string
  text: string
  settingsLink: boolean
}

const props = defineProps<{ strategy: Strategy }>()

const router = useRouter()
const authStore = useAuthStore()
const goalsStore = useGoalsStore()

const detail = computed(() =>
  goalsStore.strategyId === props.strategy.id && goalsStore.current?.goal
    ? goalsStore.current
    : null,
)
const cards = computed(() => (detail.value ? goalCards(detail.value) : []))

function warning(key: string, title: string, admin: string, others: string): GoalMessage {
  return {
    key,
    type: 'is-warning',
    icon: 'alert-outline',
    title,
    text: authStore.isAdmin ? admin : others,
    settingsLink: authStore.isAdmin,
  }
}

const messages = computed<GoalMessage[]>(() => {
  const goal = detail.value
  if (!goal) return []
  const list: GoalMessage[] = []

  if (!goal.ipca.lastMonth && !goal.ipca.syncEnabled) {
    list.push(
      warning(
        'ipca-off',
        'Sincronização do IPCA inativa',
        'Ative-a em Preços e Moedas.',
        'Peça a um administrador para ativá-la.',
      ),
    )
  }
  if (!goal.ipca.lastMonth && goal.ipca.syncEnabled) {
    list.push({
      key: 'ipca-pending',
      type: 'is-warning',
      icon: 'alert-outline',
      title: 'IPCA ainda não carregado',
      text: 'A série aparece depois da próxima sincronização.',
      settingsLink: false,
    })
  }
  if (!goal.recording) {
    list.push(
      warning(
        'recording-off',
        'Registro diário desativado',
        'A curva realizada não é atualizada. Ative em Preços e Moedas.',
        'A curva realizada não é atualizada. Peça a um administrador para ativá-lo.',
      ),
    )
  }
  if (!goal.firstRecordDate && goal.recording) {
    list.push({
      key: 'no-history',
      type: 'is-info',
      icon: 'information-outline',
      title: 'Ainda sem histórico',
      text: 'O valor desta estratégia passa a ser registrado toda noite, e a curva realizada aparece a partir de amanhã.',
      settingsLink: false,
    })
  }
  return list
})
</script>

<template>
  <b-message
    v-for="message in messages"
    :key="message.key"
    :type="message.type"
    :icon="message.icon"
    has-icon
    class="mb-0"
    :data-testid="`goal-message-${message.key}`"
  >
    <div
      class="is-flex is-align-items-center is-justify-content-space-between is-gap-3 is-flex-wrap-wrap"
    >
      <div>
        <strong>{{ message.title }}</strong
        ><br />
        {{ message.text }}
      </div>
      <b-button
        v-if="message.settingsLink"
        type="is-warning"
        icon-left="cog-outline"
        @click="router.push({ name: 'settings-price-currencies' })"
      >
        Preços e Moedas
      </b-button>
    </div>
  </b-message>

  <div
    v-if="cards.length"
    data-testid="goal-cards"
    class="fixed-grid has-1-cols-mobile mb-0"
    :class="cards.length === 4 ? 'has-2-cols-tablet has-4-cols-desktop' : 'has-3-cols'"
  >
    <div class="grid">
      <div v-for="card in cards" :key="card.key" class="cell">
        <KpiCard
          :label="card.label"
          :value="card.value"
          :value-class="card.valueClass"
          :value-test-id="`goal-card-${card.key}`"
        >
          <template #foot>
            <span class="kpi-sub">{{ card.foot }}</span>
          </template>
        </KpiCard>
      </div>
    </div>
  </div>
</template>
