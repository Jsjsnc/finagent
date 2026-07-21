<script setup lang="ts">
import type { Component } from 'vue'

defineProps<{
  label: string
  value: string
  detail: string
  trend?: string
  icon: Component
  tone?: 'teal' | 'blue' | 'amber' | 'slate'
}>()
</script>

<template>
  <article class="metric-card">
    <div class="metric-card__top">
      <span class="metric-card__icon" :class="`metric-card__icon--${tone ?? 'slate'}`">
        <component :is="icon" :size="20" :stroke-width="1.8" />
      </span>
      <span v-if="trend" class="metric-card__trend">{{ trend }}</span>
    </div>
    <p>{{ label }}</p>
    <strong>{{ value }}</strong>
    <small>{{ detail }}</small>
  </article>
</template>
