<script setup lang="ts">
import { ArrowRight, CheckCircle2, Eye, EyeOff, LockKeyhole, ShieldCheck, Sparkles, UserRound } from '@lucide/vue'
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { ApiClientError } from '../api/http'
import BrandMark from '../components/BrandMark.vue'
import { authStore } from '../stores/auth'

const route = useRoute()
const router = useRouter()
const showPassword = ref(false)
const username = ref('admin')
const password = ref('')
const errorMessage = ref('')

const login = async () => {
  errorMessage.value = ''
  if (!username.value.trim() || !password.value) {
    errorMessage.value = '请输入用户名和密码'
    return
  }
  try {
    await authStore.login(username.value.trim(), password.value)
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    await router.push(redirect)
  } catch (error) {
    errorMessage.value = error instanceof ApiClientError ? error.message : '无法连接业务服务，请确认 Java 服务已启动'
  }
}
</script>

<template>
  <main class="login-page">
    <section class="login-visual">
      <div class="login-visual__grid"></div>
      <BrandMark light />
      <div class="login-visual__content">
        <span class="login-eyebrow"><Sparkles :size="15" /> AI-NATIVE FINANCIAL CONTROL</span>
        <h1>让每一次财务审核<br />都有迹可循。</h1>
        <p>由 Agent 执行数据审核，由制度与证据支撑判断，在关键风险处保留人的最终决定。</p>
        <div class="login-capabilities">
          <span><CheckCircle2 :size="16" />动态工具编排</span><span><CheckCircle2 :size="16" />全链路审计</span><span><CheckCircle2 :size="16" />高风险人工介入</span>
        </div>
      </div>
      <div class="login-flow-card">
        <div><span><ShieldCheck :size="18" /></span><div><small>当前工作流</small><strong>高风险审核 · 等待人工复核</strong></div></div>
        <div class="login-flow-line"><i></i><i></i><i></i><i></i><i></i><i class="active"></i><i></i></div>
      </div>
      <p class="login-copyright">© 2026 FinAgent · Intelligent Audit Platform</p>
    </section>
    <section class="login-form-side">
      <div class="login-form-wrap">
        <div class="login-mobile-brand"><BrandMark /></div>
        <p class="page-eyebrow">SECURE WORKSPACE</p>
        <h2>欢迎回来</h2>
        <p class="login-form-intro">登录企业财务智能审核控制台</p>
        <form @submit.prevent="login">
          <label><span>用户名</span><div class="auth-input"><UserRound :size="18" /><input v-model="username" autocomplete="username" /></div></label>
          <label><span>密码</span><div class="auth-input"><LockKeyhole :size="18" /><input v-model="password" :type="showPassword ? 'text' : 'password'" autocomplete="current-password" /><button type="button" @click="showPassword = !showPassword"><EyeOff v-if="showPassword" :size="18" /><Eye v-else :size="18" /></button></div></label>
          <div class="login-options"><label><input type="checkbox" checked disabled />仅在本次会话保持登录</label><span>JWT + RBAC</span></div>
          <p v-if="errorMessage" class="login-error" role="alert">{{ errorMessage }}</p>
          <button class="login-submit" :class="{ loading: authStore.state.loading }" type="submit" :disabled="authStore.state.loading"><span>{{ authStore.state.loading ? '正在验证身份…' : '安全登录' }}</span><ArrowRight v-if="!authStore.state.loading" :size="18" /></button>
        </form>
        <div class="demo-account"><ShieldCheck :size="17" /><p><strong>本地演示环境</strong>用户名默认为 admin，密码请使用未提交的本地环境配置。</p></div>
        <p class="login-security">受 JWT、RBAC 与组织级数据隔离保护</p>
      </div>
    </section>
  </main>
</template>
