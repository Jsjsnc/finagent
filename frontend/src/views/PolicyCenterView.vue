<script setup lang="ts">
import { BookOpenCheck, FilePlus2, History, LoaderCircle, Plus, ShieldCheck, X } from '@lucide/vue'
import { computed, onMounted, ref } from 'vue'

import { policyApi } from '../api'
import { ApiClientError } from '../api/http'
import type { PolicyDocumentDto } from '../api/types'
import PageHeader from '../components/PageHeader.vue'
import { authStore } from '../stores/auth'
import { formatDateTime } from '../utils/presentation'

const policies = ref<PolicyDocumentDto[]>([])
const selectedId = ref<number | null>(null)
const editorOpen = ref(false)
const editorMode = ref<'create' | 'version'>('create')
const loading = ref(true)
const saving = ref(false)
const errorMessage = ref('')
const form = ref({
  policyCode: 'FIN-EXP-001',
  title: '费用报销管理制度',
  category: '费用报销',
  effectiveFrom: '2026-01-01',
  expiresOn: '',
  changeSummary: '初始发布版本',
  status: 'PUBLISHED' as PolicyDocumentDto['status'],
  contentMarkdown: '# 费用报销管理制度\n\n## 发票与重复报销\n报销必须提供有效发票，同一发票不得重复报销。\n\n## 提交期限\n费用应在发生后30个自然日内提交。\n\n## 分类限额\n住宿费500元，餐饮费200元，通讯费300元，交通费1000元。\n\n## 禁止拆分报销\n不得拆分同一事项以规避费用限额或审批要求。',
})

const selected = computed(() => policies.value.find((item) => item.id === selectedId.value) || policies.value[0] || null)
const canManage = computed(() => authStore.hasPermission('policy:manage'))

function openCreateEditor() {
  editorMode.value = 'create'
  form.value = {
    policyCode: 'FIN-EXP-001',
    title: '费用报销管理制度',
    category: '费用报销',
    effectiveFrom: new Date().toISOString().slice(0, 10),
    expiresOn: '',
    changeSummary: '初始发布版本',
    status: 'PUBLISHED',
    contentMarkdown: '# 费用报销管理制度\n\n## 发票与重复报销\n报销必须提供有效发票，同一发票不得重复报销。\n\n## 提交期限\n费用应在发生后30个自然日内提交。\n\n## 分类限额\n住宿费500元，餐饮费200元，通讯费300元，交通费1000元。\n\n## 禁止拆分报销\n不得拆分同一事项以规避费用限额或审批要求。',
  }
  editorOpen.value = true
}

function openVersionEditor() {
  if (!selected.value) return
  const currentVersion = selected.value.versions[0]
  editorMode.value = 'version'
  form.value = {
    policyCode: selected.value.policyCode,
    title: selected.value.title,
    category: selected.value.category,
    effectiveFrom: currentVersion?.effectiveFrom || new Date().toISOString().slice(0, 10),
    expiresOn: currentVersion?.expiresOn || '',
    changeSummary: '',
    status: selected.value.status,
    contentMarkdown: currentVersion?.contentMarkdown || '',
  }
  editorOpen.value = true
}

async function load() {
  loading.value = true
  errorMessage.value = ''
  try {
    policies.value = await policyApi.list()
    if (!selectedId.value && policies.value.length) selectedId.value = policies.value[0].id
  } catch (error) {
    errorMessage.value = error instanceof ApiClientError ? error.message : '制度列表加载失败'
  } finally {
    loading.value = false
  }
}

async function savePolicy() {
  if (!form.value.policyCode.trim() || !form.value.title.trim() || !form.value.contentMarkdown.trim()) return
  saving.value = true
  errorMessage.value = ''
  try {
    const payload = {
      ...form.value,
      expiresOn: form.value.expiresOn || null,
      effectiveFrom: form.value.effectiveFrom || null,
    }
    const created = editorMode.value === 'version' && selected.value
      ? await policyApi.addVersion(selected.value.id, payload)
      : await policyApi.create(payload)
    editorOpen.value = false
    await load()
    selectedId.value = created.id
  } catch (error) {
    errorMessage.value = error instanceof ApiClientError ? error.message : '制度保存失败'
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page policy-page">
    <PageHeader eyebrow="POLICY CENTER" title="费用制度中心" description="维护组织适用的费用报销制度、不可变版本和生效范围；Agent 只引用已发布版本。">
      <template #actions><button v-if="canManage" class="button button--primary" @click="openCreateEditor"><Plus :size="17" />新增制度</button></template>
    </PageHeader>

    <div v-if="errorMessage" class="inline-error"><X :size="16" />{{ errorMessage }}</div>
    <div v-if="loading" class="content-state"><LoaderCircle class="spin" :size="23" />正在读取制度…</div>
    <div v-else class="policy-layout">
      <section class="panel policy-list-panel">
        <div class="panel__header"><div><p class="panel-kicker">CONTROLLED DOCUMENTS</p><h3>制度目录</h3></div><span>{{ policies.length }} 项</span></div>
        <button v-for="policy in policies" :key="policy.id" class="policy-list-item" :class="{ active: selected?.id === policy.id }" @click="selectedId = policy.id">
          <span><BookOpenCheck :size="19" /></span><div><strong>{{ policy.title }}</strong><small>{{ policy.policyCode }} · V{{ policy.currentVersionNumber }}</small></div><i :class="policy.status.toLowerCase()">{{ policy.status === 'PUBLISHED' ? '已发布' : policy.status === 'DRAFT' ? '草稿' : '停用' }}</i>
        </button>
        <div v-if="!policies.length" class="policy-empty"><FilePlus2 :size="28" /><strong>尚未录入公司制度</strong><p>管理员可以粘贴公司的非敏感费用制度，发布后供 Agent 引用。</p><button v-if="canManage" class="button button--secondary" @click="openCreateEditor">创建第一份制度</button></div>
      </section>

      <section v-if="selected" class="panel policy-detail-panel">
        <header><div><span class="policy-code">{{ selected.policyCode }}</span><h2>{{ selected.title }}</h2><p>{{ selected.category }} · 当前版本 V{{ selected.currentVersionNumber }}</p></div><div class="policy-detail-actions"><span class="policy-published"><ShieldCheck :size="16" />{{ selected.status === 'PUBLISHED' ? 'Agent 可引用' : '暂不参与检索' }}</span><button v-if="canManage" class="button button--secondary" @click="openVersionEditor"><FilePlus2 :size="15" />新增版本</button></div></header>
        <div class="policy-metadata"><div><span>版本数量</span><strong>{{ selected.versions.length }}</strong></div><div><span>最后更新</span><strong>{{ formatDateTime(selected.updatedAt) }}</strong></div><div><span>组织范围</span><strong>当前组织</strong></div></div>
        <article v-if="selected.versions[0]" class="policy-content"><pre>{{ selected.versions[0].contentMarkdown }}</pre></article>
        <div class="policy-version-list"><h3><History :size="17" />版本记录</h3><div v-for="version in selected.versions" :key="version.id"><span>V{{ version.versionNumber }}</span><strong>{{ version.changeSummary || '未填写变更说明' }}</strong><small>{{ version.effectiveFrom || '未设置生效日' }} · {{ version.createdByName }}</small></div></div>
      </section>
      <section v-else class="panel policy-detail-panel policy-detail-panel--empty"><BookOpenCheck :size="34" /><h3>选择或创建费用制度</h3><p>制度正文使用 Markdown 标题拆分为可引用条款。</p></section>
    </div>

    <Teleport to="body"><div v-if="editorOpen" class="modal-backdrop" @click.self="editorOpen = false"><section class="review-modal policy-editor-modal"><header><div><span class="modal-icon"><FilePlus2 :size="21" /></span><div><p>POLICY VERSION</p><h2>{{ editorMode === 'create' ? '新增费用制度' : `新增 ${selected?.policyCode} 版本` }}</h2></div></div><button class="icon-button" @click="editorOpen = false"><X :size="19" /></button></header><div class="policy-form-grid"><label><span>制度编号</span><input v-model="form.policyCode" :disabled="editorMode === 'version'" /></label><label><span>制度名称</span><input v-model="form.title" /></label><label><span>制度分类</span><input v-model="form.category" /></label><label><span>生效日期</span><input v-model="form.effectiveFrom" type="date" /></label><label><span>版本状态</span><select v-model="form.status"><option value="DRAFT">草稿</option><option value="PUBLISHED">发布并供 Agent 引用</option><option value="INACTIVE">停用</option></select></label><label><span>变更说明</span><input v-model="form.changeSummary" :placeholder="editorMode === 'version' ? '请说明本次制度调整' : '初始发布版本'" /></label></div><label class="policy-content-input"><span>制度正文（使用 ## 作为条款标题）</span><textarea v-model="form.contentMarkdown" rows="14"></textarea></label><footer><button class="button button--secondary" @click="editorOpen = false">取消</button><button class="button button--primary" :disabled="saving" @click="savePolicy"><LoaderCircle v-if="saving" class="spin" :size="16" />{{ editorMode === 'create' ? '创建制度' : '保存新版本' }}</button></footer></section></div></Teleport>
  </div>
</template>
