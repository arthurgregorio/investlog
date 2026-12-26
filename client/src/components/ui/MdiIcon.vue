<script setup lang="ts">
import { computed } from 'vue'
import { MDI_ICONS, type MdiIconName } from './mdiIcons'

const props = defineProps<{ icon: [pack: string, name: string]; size?: string }>()

const path = computed(() => {
  const name = props.icon[1].slice('mdi-'.length)
  const drawing = MDI_ICONS[name as MdiIconName]
  if (!drawing && import.meta.env.DEV) throw new Error(`Icon "${name}" is missing from mdiIcons.ts`)
  return drawing
})
</script>

<template>
  <i class="mdi" :class="[icon[1], size]" aria-hidden="true">
    <svg viewBox="0 0 24 24"><path :d="path" /></svg>
  </i>
</template>

<style scoped>
/* The margins and the vertical-align give the svg the line box and baseline of a font glyph. */
.mdi > svg {
  width: 1em;
  height: 1em;
  margin-block: calc(0.5lh - 0.5em);
  vertical-align: calc(0.375em - 0.5lh);
  fill: currentcolor;
}

.mdi-18px > svg {
  font-size: 18px;
}

.mdi-24px > svg {
  font-size: 24px;
}

.mdi-36px > svg {
  font-size: 36px;
}

.mdi-48px > svg {
  font-size: 48px;
}

.mdi-spin > svg {
  animation: mdi-spin 2s infinite linear;
}

@keyframes mdi-spin {
  from {
    transform: rotate(0deg);
  }

  to {
    transform: rotate(359deg);
  }
}
</style>
