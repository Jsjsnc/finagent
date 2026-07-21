<script setup lang="ts">
import { ChevronDown, CloudUpload, FileSpreadsheet, History, MoreHorizontal, Plus, Search, UploadCloud } from '@lucide/vue'
import { ref } from 'vue'

import PageHeader from '../components/PageHeader.vue'
import { files } from '../data/demo'

const uploadVisible = ref(false)
</script>

<template>
  <div class="page files-page">
    <PageHeader title="财务文件" description="集中管理审核源文件、不可变版本及历史上传记录。">
      <template #actions>
        <button class="button button--secondary"><History :size="17" />上传记录</button>
        <button class="button button--primary" @click="uploadVisible = !uploadVisible"><Plus :size="17" />上传财务文件</button>
      </template>
    </PageHeader>

    <Transition name="slide-fade">
      <section v-if="uploadVisible" class="upload-panel">
        <div class="upload-zone">
          <span><CloudUpload :size="25" /></span>
          <div><strong>拖拽 Excel 文件到这里，或点击选择文件</strong><p>支持 .xlsx / .xls，单个文件不超过 20 MB；源文件将以只读版本保存。</p></div>
          <button class="button button--secondary">选择文件</button>
        </div>
      </section>
    </Transition>

    <section class="file-stat-grid">
      <article><span class="file-stat-icon"><FileSpreadsheet :size="21" /></span><div><p>文件总数</p><strong>12</strong><small>共 27 个不可变版本</small></div></article>
      <article><span class="file-stat-icon file-stat-icon--teal"><UploadCloud :size="21" /></span><div><p>本月上传</p><strong>08</strong><small>较上月增加 3 个</small></div></article>
      <article><span class="file-stat-icon file-stat-icon--amber"><History :size="21" /></span><div><p>失败记录</p><strong>01</strong><small>格式与模板不匹配</small></div></article>
    </section>

    <section class="panel list-panel files-list-panel">
      <div class="panel__header panel__header--file">
        <div><p class="panel-kicker">SOURCE ASSETS</p><h3>文件与版本</h3></div>
        <div class="file-toolbar">
          <label class="input-with-icon"><Search :size="17" /><input type="search" placeholder="搜索文件" /></label>
          <button class="filter-button">全部部门<ChevronDown :size="14" /></button>
        </div>
      </div>
      <div class="table-wrap">
        <table class="data-table file-table">
          <thead><tr><th>文件</th><th>最新版本</th><th>所属部门</th><th>文件大小</th><th>上传人</th><th>更新时间</th><th class="align-right">操作</th></tr></thead>
          <tbody>
            <tr v-for="file in files" :key="file.id">
              <td>
                <div class="file-cell">
                  <span class="excel-icon">X</span>
                  <div><strong>{{ file.name }}</strong><small>{{ file.code }}</small></div>
                </div>
              </td>
              <td><span class="version-chip">v{{ file.latestVersion }}</span><small class="version-count">{{ file.versions }} 个版本</small></td>
              <td>{{ file.department }}</td>
              <td class="muted">{{ file.size }}</td>
              <td><span class="table-person">{{ file.owner.slice(0, 1) }}</span>{{ file.owner }}</td>
              <td class="muted">{{ file.updatedAt }}</td>
              <td class="align-right"><button class="icon-button icon-button--table" aria-label="文件操作"><MoreHorizontal :size="18" /></button></td>
            </tr>
          </tbody>
        </table>
      </div>
      <div class="pagination-bar"><span>显示 5 / 12 个文件</span><div><button disabled>上一页</button><button class="active">1</button><button>2</button><button>下一页</button></div></div>
    </section>
  </div>
</template>
