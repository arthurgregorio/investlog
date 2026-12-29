<script setup lang="ts">
import { computed } from 'vue'
import Card from '@/components/ui/Card.vue'
import CardBody from '@/components/ui/CardBody.vue'
import { fmt } from '@/composables/useFormat'
import {
  goalBarClass,
  goalBarValue,
  goalIcon,
  goalOutlook,
  goalRowCaption,
  goalRowSubtitle,
} from '@/utils/goalList'
import type { GoalListEntry } from '@/types'

interface GoalsCardRow {
  goal: GoalListEntry
  name: string
  color: string
}

const props = defineProps<{ rows: GoalsCardRow[] }>()
const emit = defineEmits<{ view: [strategyId: string] }>()

const outlined = computed(() =>
  props.rows.map((row) => ({ ...row, outlook: goalOutlook(row.goal) })),
)
</script>

<template>
  <Card>
    <CardBody>
      <div
        v-for="(row, index) in outlined"
        :key="row.goal.strategyId"
        class="month-row"
        data-testid="goal-row"
      >
        <div
          class="columns is-mobile is-multiline is-vcentered"
          :class="{ 'mb-0': index < outlined.length - 1 }"
        >
          <div class="column is-9-mobile is-3-tablet">
            <div class="is-flex is-align-items-center is-gap-1">
              <span data-testid="type-icon" class="type-ic" :style="{ background: row.color }">
                <b-icon :icon="goalIcon(row.goal.type)" />
              </span>
              <div class="goal-name">
                <div data-testid="type-name" class="type-name">{{ row.name }}</div>
                <div class="is-size-7 has-text-muted">{{ goalRowSubtitle(row.goal) }}</div>
              </div>
            </div>
          </div>
          <div class="column is-3-mobile is-hidden-tablet has-text-right">
            <div class="type-value">{{ fmt.quantity(row.goal.percentage) }}%</div>
          </div>
          <div class="column is-12-mobile">
            <progress
              class="progress is-small mb-1"
              :class="goalBarClass(row.goal.status)"
              max="100"
              :value="goalBarValue(row.goal.percentage)"
            />
            <div class="is-size-7 has-text-muted">{{ goalRowCaption(row.goal) }}</div>
          </div>
          <div class="column is-1-tablet is-hidden-mobile has-text-right">
            <div class="type-value">{{ fmt.quantity(row.goal.percentage) }}%</div>
          </div>
          <div class="column is-12-mobile is-3-tablet">
            <div class="is-flex is-align-items-center is-justify-content-space-between is-gap-2">
              <div data-testid="goal-outlook">
                <div v-if="row.outlook.label" data-testid="result-label" class="result-label">
                  {{ row.outlook.label }}
                </div>
                <div class="is-flex is-flex-wrap-wrap is-align-items-center is-gap-2">
                  <span class="result-value">{{ row.outlook.value }}</span>
                  <span
                    v-if="row.outlook.tag"
                    data-testid="outlook-tag"
                    class="tag is-light"
                    :class="row.outlook.tag.type"
                    >{{ row.outlook.tag.label }}</span
                  >
                </div>
              </div>
              <b-button
                class="overview-link"
                type="is-ghost"
                size="is-small"
                icon-right="chevron-right"
                @click="emit('view', row.goal.strategyId)"
                >Ver</b-button
              >
            </div>
          </div>
        </div>
      </div>
    </CardBody>
  </Card>
</template>

<style scoped>
.goal-name {
  min-width: 0;
  overflow-wrap: anywhere;
}
</style>
