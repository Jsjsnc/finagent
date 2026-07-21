<script setup lang="ts">
import type { RiskLevel } from '../types/domain'

defineProps<{ level: RiskLevel; dot?: boolean }>()

const labels: Record<RiskLevel, string> = {
  LOW: '低风险',
  MEDIUM: '中风险',
  HIGH: '高风险',
}
</script>

<template>
  <span class="risk-badge" :class="`risk-badge--${level.toLowerCase()}`">
    <span v-if="dot" class="risk-badge__dot"></span>
    {{ labels[level] }}
  </span>
</template>
