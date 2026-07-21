<script setup lang="ts">
import { CircleCheck, CircleDashed, CircleX, UserRoundCheck } from '@lucide/vue'
import { computed } from 'vue'

import { stateLabels } from '../data/demo'
import type { AuditState } from '../types/domain'

const props = defineProps<{ state: AuditState }>()

const icon = computed(() => {
  if (props.state === 'COMPLETED') return CircleCheck
  if (props.state === 'FAILED') return CircleX
  if (props.state === 'WAITING_FOR_HUMAN') return UserRoundCheck
  return CircleDashed
})
</script>

<template>
  <span class="state-badge" :class="`state-badge--${state.toLowerCase()}`">
    <component :is="icon" :size="14" :stroke-width="2" />
    {{ stateLabels[state] }}
  </span>
</template>
