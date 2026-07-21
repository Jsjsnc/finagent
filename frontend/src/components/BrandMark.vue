<script setup lang="ts">
withDefaults(defineProps<{ compact?: boolean; light?: boolean }>(), {
  compact: false,
  light: false,
})
</script>

<template>
  <div class="brand" :class="{ 'brand--compact': compact, 'brand--light': light }">
    <span class="brand__mark" aria-hidden="true">
      <span></span>
      <span></span>
      <span></span>
    </span>
    <span v-if="!compact" class="brand__copy">
      <strong>FinAgent</strong>
      <small>INTELLIGENT AUDIT</small>
    </span>
  </div>
</template>
