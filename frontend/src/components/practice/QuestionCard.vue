<script setup lang="ts">
import { choices } from '../../types/practice'
import type { Choice, Exercise, PracticeQuestion, SubmittedAnswer } from '../../types/practice'
const props = defineProps<{
  question: Exercise | PracticeQuestion
  index?: number
  modelValue?: Choice | null
  editable?: boolean
  disabled?: boolean
  result?: SubmittedAnswer
}>()
const emit = defineEmits<{ 'update:modelValue': [value: Choice | null] }>()

function selectChoice(choice: Choice) {
  if (!props.editable || props.disabled) return
  emit('update:modelValue', props.modelValue === choice ? null : choice)
}
</script>

<template>
  <article class="panel question-card">
    <div class="question-meta"><span>第 {{ question.chapterNo }} 章 · {{ question.sectionName || (question.sectionId ? `节 ID ${question.sectionId}` : '未分节') }}</span><span v-if="question.knowledgePoint">{{ question.knowledgePoint }}</span><span v-if="'score' in question">{{ question.score }} 分</span><span v-else>题库 ID {{ question.id }}</span></div>
    <fieldset :disabled="disabled || !editable">
      <legend class="question-stem"><span v-if="index !== undefined" class="question-number">{{ index + 1 }}.</span>{{ question.stem }}</legend>
      <div class="question-options">
        <label v-for="choice in choices" :key="choice" class="question-option" :class="{ selected: (result ? result.answer : modelValue) === choice, 'is-correct': result?.isCorrect && result.answer === choice, 'is-wrong': result && !result.isCorrect && result.answer === choice }">
          <input v-if="editable" type="radio" :name="`answer-${'practiceQuestionId' in question ? question.practiceQuestionId : question.id}`" :value="choice" :checked="modelValue === choice" @click="selectChoice(choice)" />
          <span class="option-letter">{{ choice }}</span><span>{{ question.options[choice] ?? '（选项为空）' }}</span>
        </label>
      </div>
    </fieldset>
    <div v-if="result" class="answer-feedback" :class="{ incorrect: !result.isCorrect }"><span>正确答案：{{ result.correctAnswer || '暂不可用' }}</span><span>你的选择：{{ result.answer || '未答' }}</span><span>得分：{{ result.score }}</span></div>
    <p v-else-if="question.answer" class="answer-feedback">参考答案：{{ question.answer }}</p>
    <slot />
  </article>
</template>
