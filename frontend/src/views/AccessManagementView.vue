<script setup lang="ts">
import { Check, KeyRound, LoaderCircle, Save, ShieldCheck, UserRoundCog, X } from '@lucide/vue'
import { onMounted, ref } from 'vue'

import { accessApi } from '../api'
import { ApiClientError } from '../api/http'
import type { AccessRoleDto, AccessUserDto } from '../api/types'
import PageHeader from '../components/PageHeader.vue'

const users = ref<AccessUserDto[]>([])
const roles = ref<AccessRoleDto[]>([])
const drafts = ref<Record<number, string[]>>({})
const loading = ref(true)
const savingUser = ref<number | null>(null)
const errorMessage = ref('')

async function load() {
  loading.value = true
  try {
    const [userItems, roleItems] = await Promise.all([accessApi.users(), accessApi.roles()])
    users.value = userItems
    roles.value = roleItems
    drafts.value = Object.fromEntries(userItems.map((user) => [user.id, [...user.roles]]))
  } catch (error) {
    errorMessage.value = error instanceof ApiClientError ? error.message : '权限数据加载失败'
  } finally { loading.value = false }
}

function toggle(userId: number, roleCode: string) {
  const selected = new Set(drafts.value[userId] || [])
  if (selected.has(roleCode)) selected.delete(roleCode); else selected.add(roleCode)
  drafts.value[userId] = [...selected]
}

async function save(user: AccessUserDto) {
  savingUser.value = user.id
  try {
    const updated = await accessApi.updateRoles(user.id, drafts.value[user.id], user.version)
    users.value = users.value.map((item) => item.id === user.id ? updated : item)
    drafts.value[user.id] = [...updated.roles]
  } catch (error) {
    errorMessage.value = error instanceof ApiClientError ? error.message : '角色分配失败'
  } finally { savingUser.value = null }
}

onMounted(load)
</script>

<template><div class="page access-page"><PageHeader eyebrow="RBAC CONTROL" title="权限管理" description="身份、角色与权限码分层管理；人工复核、制度维护和系统参数修改均由后端强制鉴权。" /><div v-if="errorMessage" class="inline-error"><X :size="16" />{{ errorMessage }}</div><div v-if="loading" class="content-state"><LoaderCircle class="spin" />正在读取权限矩阵…</div><template v-else><section class="access-role-grid"><article v-for="role in roles" :key="role.id" class="panel role-card"><span><ShieldCheck :size="20" /></span><div><p>{{ role.code }}</p><h3>{{ role.name }}</h3><small>{{ role.description }}</small></div><ul><li v-for="permission in role.permissions" :key="permission.code"><Check :size="13" /><span>{{ permission.name }}</span><code>{{ permission.code }}</code></li></ul></article></section><section class="panel user-access-panel"><div class="panel__header"><div><p class="panel-kicker">USER ASSIGNMENTS</p><h3>用户角色分配</h3></div><span><KeyRound :size="16" />{{ users.length }} 个组织用户</span></div><div class="access-user-list"><article v-for="user in users" :key="user.id"><span class="avatar">{{ user.displayName.slice(0, 1) }}</span><div class="access-user-name"><strong>{{ user.displayName }}</strong><small>{{ user.username }} · {{ user.status }}</small></div><div class="role-toggle-group"><button v-for="role in roles" :key="role.code" :class="{ active: drafts[user.id]?.includes(role.code) }" @click="toggle(user.id, role.code)"><UserRoundCog :size="14" />{{ role.name }}</button></div><button class="button button--secondary" :disabled="savingUser === user.id || !drafts[user.id]?.length" @click="save(user)"><LoaderCircle v-if="savingUser === user.id" class="spin" :size="15" /><Save v-else :size="15" />保存</button></article></div></section></template></div></template>
