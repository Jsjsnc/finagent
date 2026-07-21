<script setup lang="ts">
import { computed } from 'vue'

import type { RiskLevel } from '../types/domain'

const props = defineProps<{ level: RiskLevel | null; dot?: boolean }>()

const labels: Record<RiskLevel, string> = {
  LOW: '低风险',
  MEDIUM: '中风险',
  HIGH: '高风险',
}

const label = computed(() => (props.level ? labels[props.level] : '待判定'))
const tone = computed(() => (props.level ? props.level.toLowerCase() : 'unknown'))
</script>

<template>
  <span class="risk-badge" :class="`risk-badge--${tone}`">
    <span v-if="dot" class="risk-badge__dot"></span>
    {{ label }}
  </span>
</template>
