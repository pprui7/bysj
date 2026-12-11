<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { practiceApi } from '../../api/practice'
import { ApiError, errorMessage } from '../../api/http'
import { useRemote } from '../../composables/useRemote'
import { choices, type Choice } from '../../types/practice'
import { Download, Upload } from 'lucide-vue-next'

const knowledge = useRemote(signal => practiceApi.knowledge(signal))
void knowledge.load()
const chapterNo = ref(0)
const sectionId = ref(0)
const knowledgePointId = ref(0)
const stem = ref('')
const options = ref<Record<Choice, string>>({ A: '', B: '', C: '', D: '' })
const answer = ref<Choice | ''>('')
const saving = ref(false)
const error = ref('')
const created = ref<{ id: string | number; questionNo: number } | null>(null)
const fileInput = ref<HTMLInputElement | null>(null)
const selectedFile = ref<File | null>(null)
const importing = ref(false)
const importError = ref('')
const importCount = ref<number | null>(null)
const importUncertain = ref(false)
const chapters = computed(() => (knowledge.data.value || []).filter((item, index, items) =>
  items.findIndex(other => other.chapterNo === item.chapterNo) === index))
const sections = computed(() => (knowledge.data.value || []).filter((item, index, items) =>
  item.chapterNo === chapterNo.value && item.sectionId !== null &&
  items.findIndex(other => other.chapterNo === item.chapterNo && other.sectionId === item.sectionId) === index))
const points = computed(() => (knowledge.data.value || []).filter(item =>
  item.chapterNo === chapterNo.value && item.sectionId === sectionId.value && item.knowledgePointId !== null))
watch(chapterNo, () => { sectionId.value = 0; knowledgePointId.value = 0 })
watch(sectionId, () => { knowledgePointId.value = 0 })

async function save() {
  if (saving.value) return
  error.value = ''
  created.value = null
  const point = points.value.find(item => item.knowledgePointId === knowledgePointId.value)
  if (!point || !answer.value) { error.value = '请选择知识点和正确答案'; return }
  saving.value = true
  try {
    const result = await practiceApi.createExercise({
      chapterNo: chapterNo.value, sectionId: sectionId.value, knowledgePointId: knowledgePointId.value,
      stem: stem.value.trim(), optionA: options.value.A.trim(), optionB: options.value.B.trim(),
      optionC: options.value.C.trim(), optionD: options.value.D.trim(), answer: answer.value,
    })
    created.value = { id: result.id, questionNo: result.questionNo }
    stem.value = ''
    options.value = { A: '', B: '', C: '', D: '' }
    answer.value = ''
  } catch (cause) { error.value = errorMessage(cause) }
  finally { saving.value = false }
}

function downloadTemplate() {
  const content = '\uFEFF章,节,知识点,题目,A,B,C,D,正确答案\r\n'
  const url = URL.createObjectURL(new Blob([content], { type: 'text/csv;charset=utf-8' }))
  const link = document.createElement('a')
  link.href = url
  link.download = '题目批量导入模板.csv'
  link.click()
  window.setTimeout(() => URL.revokeObjectURL(url), 1000)
}

function chooseFile(event: Event) {
  selectedFile.value = (event.target as HTMLInputElement).files?.[0] || null
  importError.value = ''
  importCount.value = null
}

async function importFile() {
  if (importing.value || importUncertain.value) return
  importError.value = ''
  importCount.value = null
  if (!selectedFile.value) { importError.value = '请选择导入文件'; return }
  importing.value = true
  try {
    importCount.value = await practiceApi.importExercises(selectedFile.value)
    selectedFile.value = null
    if (fileInput.value) fileInput.value.value = ''
  } catch (cause) {
    importError.value = errorMessage(cause)
    if (cause instanceof ApiError && (cause.status === 0 || cause.status === 408 || cause.status >= 500)) {
      importUncertain.value = true
      importError.value += '。导入结果暂不确定，请先到题目管理核对，避免重复导入。'
    }
  } finally { importing.value = false }
}
</script>

<template>
  <div>
    <RouterLink class="back-link" to="/teacher/practices">← 返回练习管理</RouterLink>
    <div class="page-heading"><div><p class="eyebrow">TEACHER / QUESTION BANK</p><h1>插入题目</h1></div></div>
    <section class="panel practice-section create-exercise-panel">
      <div v-if="knowledge.loading.value" class="muted-copy" role="status">正在加载知识点…</div>
      <div v-else-if="knowledge.error.value" class="chapter-picker-error" role="alert"><span>{{ knowledge.error.value }}</span><button class="button secondary" @click="knowledge.load">重试</button></div>
      <p v-else-if="!chapters.length" class="info-banner">暂无可选的章节。</p>
      <form v-else class="form-grid" @submit.prevent="save">
        <div class="create-exercise-selects">
          <label class="form-field"><span>章 <b>*</b></span><select v-model.number="chapterNo" class="form-input" required><option :value="0" disabled>选择章</option><option v-for="chapter in chapters" :key="String(chapter.chapterNo ?? chapter.chapterName)" :value="chapter.chapterNo">{{ chapter.chapterName }}（ID {{ chapter.chapterNo }}）</option></select></label>
          <label class="form-field"><span>节 <b>*</b></span><select v-model.number="sectionId" class="form-input" required :disabled="!chapterNo"><option :value="0" disabled>选择节</option><option v-for="section in sections" :key="String(section.sectionId ?? section.sectionName)" :value="section.sectionId">{{ section.sectionName }}（ID {{ section.sectionId }}）</option></select></label>
          <label class="form-field"><span>知识点 <b>*</b></span><select v-model.number="knowledgePointId" class="form-input" required :disabled="!sectionId"><option :value="0" disabled>选择知识点</option><option v-for="point in points" :key="String(point.knowledgePointId ?? point.knowledgePointName)" :value="point.knowledgePointId">{{ point.knowledgePointName }}（ID {{ point.knowledgePointId }}）</option></select></label>
        </div>
        <label class="form-field"><span>题目 <b>*</b></span><textarea v-model="stem" class="form-input" rows="4" required /></label>
        <div class="create-exercise-options"><label v-for="choice in choices" :key="choice" class="form-field"><span>选项 {{ choice }} <b>*</b></span><input v-model="options[choice]" class="form-input" required /></label></div>
        <label class="form-field create-exercise-answer"><span>正确答案 <b>*</b></span><select v-model="answer" class="form-input short-input" required><option value="" disabled>选择答案</option><option v-for="choice in choices" :key="choice" :value="choice">{{ choice }}</option></select></label>
        <p v-if="error" class="error-banner" role="alert">{{ error }}</p>
        <p v-if="created" class="info-banner" role="status">题目已插入：第 {{ chapterNo }} 章第 {{ created.questionNo }} 题（题库 ID {{ created.id }}）。</p>
        <div class="form-actions"><button class="button primary" type="submit" :disabled="saving">{{ saving ? '正在保存…' : '保存题目' }}</button></div>
      </form>
    </section>
    <section class="panel practice-section create-exercise-panel exercise-import-panel">
      <div class="practice-toolbar"><div><h2>批量导入</h2><p class="muted-copy">前三列填写章、节、知识点的名称或对应 ID；每次最多 500 题，文件不超过 5 MB。</p></div><button type="button" class="button secondary" @click="downloadTemplate"><Download :size="16" />下载 CSV 模板</button></div>
      <form class="exercise-import-form" @submit.prevent="importFile">
        <label class="form-field" for="exercise-import-file"><span>题目文件</span><input id="exercise-import-file" ref="fileInput" class="form-input" type="file" accept=".csv,.xlsx,.xls" :disabled="importing" @change="chooseFile" /><small>支持 CSV、XLSX 和 XLS；Excel 使用第一个工作表。</small></label>
        <button class="button primary" type="submit" :disabled="importing || importUncertain"><Upload :size="16" />{{ importing ? '正在导入…' : '导入题目' }}</button>
      </form>
      <p v-if="importError" class="error-banner exercise-import-error" role="alert">{{ importError }}</p>
      <p v-if="importCount !== null" class="info-banner" role="status">已导入 {{ importCount }} 道题目。</p>
      <div v-if="importUncertain" class="exercise-import-recovery"><RouterLink to="/teaching/questions" target="_blank" rel="noopener" class="text-link">打开题目管理核对</RouterLink><button type="button" class="button secondary" @click="importUncertain = false">已确认未导入，允许重试</button></div>
    </section>
  </div>
</template>
