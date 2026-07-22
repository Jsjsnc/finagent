<script setup lang="ts">
import { Check, LoaderCircle, Save, Settings2, SlidersHorizontal, X } from '@lucide/vue'
import { computed, onMounted, ref } from 'vue'

import { settingApi } from '../api'
import { ApiClientError } from '../api/http'
import type { ComplianceSettingDto } from '../api/types'
import PageHeader from '../components/PageHeader.vue'
import { authStore } from '../stores/auth'

const settings = ref<ComplianceSettingDto[]>([])
const drafts = ref<Record<string, string>>({})
const savingKey = ref('')
const savedKey = ref('')
const loading = ref(true)
const errorMessage = ref('')
const canManage = computed(() => authStore.hasPermission('setting:manage'))

async function load() {
  loading.value = true
  try {
    settings.value = await settingApi.list()
    drafts.value = Object.fromEntries(settings.value.map((item) => [item.key, item.value]))
  } catch (error) {
    errorMessage.value = error instanceof ApiClientError ? error.message : '系统设置加载失败'
  } finally { loading.value = false }
}

async function save(item: ComplianceSettingDto) {
  savingKey.value = item.key
  errorMessage.value = ''
  try {
    const updated = await settingApi.update(item.key, drafts.value[item.key], item.version)
    settings.value = settings.value.map((current) => current.key === item.key ? updated : current)
    savedKey.value = item.key
    window.setTimeout(() => { if (savedKey.value === item.key) savedKey.value = '' }, 1800)
  } catch (error) {
    errorMessage.value = error instanceof ApiClientError ? error.message : '设置保存失败'
  } finally { savingKey.value = '' }
}

onMounted(load)
</script>

<template><div class="page settings-page"><PageHeader eyebrow="SYSTEM SETTINGS" title="费用合规设置" description="这些参数直接控制下一次 Agent 预审。制度正文请在制度中心维护，避免参数与依据混淆。" /><div v-if="errorMessage" class="inline-error"><X :size="16" />{{ errorMessage }}</div><div v-if="loading" class="content-state"><LoaderCircle class="spin" />正在加载设置…</div><section v-else class="panel settings-panel"><div class="settings-intro"><span><SlidersHorizontal :size="22" /></span><div><strong>组织级可执行规则</strong><p>修改后由 Python Agent 通过 Java 内部接口读取，历史任务仍保留当时的报告与证据。</p></div></div><div class="setting-list"><article v-for="item in settings" :key="item.key"><span class="setting-icon"><Settings2 :size="18" /></span><div><strong>{{ item.displayName }}</strong><code>{{ item.key }}</code><p>{{ item.description }}</p></div><div class="setting-control"><input v-model="drafts[item.key]" :disabled="!canManage" /><small>{{ item.valueType === 'INTEGER' ? '整数' : item.valueType === 'DECIMAL' ? '数值' : '文本' }} · 版本 {{ item.version }}</small></div><button v-if="canManage" class="button button--secondary" :disabled="savingKey === item.key || drafts[item.key] === item.value" @click="save(item)"><LoaderCircle v-if="savingKey === item.key" class="spin" :size="15" /><Check v-else-if="savedKey === item.key" :size="15" /><Save v-else :size="15" />{{ savedKey === item.key ? '已保存' : '保存' }}</button></article></div><p v-if="!canManage" class="permission-note">当前账号只能查看设置，需要 setting:manage 权限才能修改。</p></section></div></template>
