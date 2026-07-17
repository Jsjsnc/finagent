<script setup lang="ts">
const services = [
  {
    name: 'Java 业务平台',
    description: '负责权限、文件、审核任务、人工复核和业务状态。',
    endpoint: 'http://localhost:8080/api/v1/health',
  },
  {
    name: 'Python Agent 服务',
    description: '负责 LangGraph 状态机、工具编排和财务数据处理。',
    endpoint: 'http://localhost:8000/api/v1/health',
  },
]
</script>

<template>
  <main class="page-shell">
    <section class="hero">
      <p class="eyebrow">FINANCIAL AUDIT AGENT</p>
      <h1>FinAgent</h1>
      <p class="summary">
        基于 Spring Boot 与 LangGraph 的可追踪、可恢复、可人工介入的财务数据审核平台。
      </p>
      <span class="phase">Phase 0 · 工程骨架</span>
    </section>

    <section aria-labelledby="services-title" class="services">
      <div class="section-heading">
        <p>System foundation</p>
        <h2 id="services-title">服务状态入口</h2>
      </div>

      <div class="service-grid">
        <article v-for="service in services" :key="service.name" class="service-card">
          <div class="status-dot" aria-label="等待服务启动"></div>
          <h3>{{ service.name }}</h3>
          <p>{{ service.description }}</p>
          <a :href="service.endpoint" target="_blank" rel="noreferrer">查看健康检查</a>
        </article>
      </div>
    </section>
  </main>
</template>

