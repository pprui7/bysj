export type Id = number | string
export type Choice = 'A' | 'B' | 'C' | 'D'
export const choices: Choice[] = ['A', 'B', 'C', 'D']

export interface BackendPage<T> {
  records: T[]
  current: number
  size: number
  total: number
  pages?: number
}

export interface Exercise {
  id: Id
  chapterNo: number
  sectionId: number | null
  sectionName: string | null
  questionNo: number
  questionType: string
  knowledgePoint: string | null
  stem: string
  options: Record<Choice, string | null>
  answer?: string
}

export interface ExerciseKnowledge {
  chapterNo: number
  chapterName: string
  sectionId: number | null
  sectionName: string | null
  knowledgePointId: number | null
  knowledgePointName: string | null
}

export interface WrongQuestion {
  question: Exercise
  wrongCount: number
  practices: { practiceId: Id; title: string; submittedDate: string }[]
}

export interface CreateExercise {
  chapterNo: number
  sectionId: number
  knowledgePointId: number
  stem: string
  optionA: string
  optionB: string
  optionC: string
  optionD: string
  answer: Choice
}

export interface PracticeSummary {
  id: Id
  title: string
  description: string | null
  selectionMode: string
  practiceType: 0 | 1
  chapterNos: number[]
  publisherId: Id
  questionCount: number
  totalScore: number
  publishedAt: string
  deadline: string | null
  submitted: boolean | null
  myScore: number | null
}

export interface PracticeQuestion extends Omit<Exercise, 'id'> {
  practiceQuestionId: Id
  exerciseId: Id
  score: number
}

export interface PracticeDetail extends PracticeSummary { questions: PracticeQuestion[] }

export interface PublishPractice {
  title: string
  description?: string
  chapterNos: number[]
  exerciseIds: Id[]
  questionScores?: { exerciseId: Id; score: number }[]
  deadline?: string
}

export interface SubmittedAnswer {
  practiceQuestionId: Id
  answer: Choice | null
  isCorrect: boolean
  score: number
  correctAnswer?: string | null
}

export interface SubmissionResult {
  submissionId: Id
  practiceId: Id
  studentId: Id
  questionCount: number
  correctCount: number
  unansweredCount: number
  score: number
  maxScore: number
  submittedAt: string
  chapters: { chapterNo: number; correctCount: number; questionCount: number; accuracyPercent: number }[]
  answers: SubmittedAnswer[]
}

export interface Ranking { rank: number; displayName: string; score: number | null; isMe: boolean; submissionId?: Id | null }

export interface PracticeStatistics {
  submissionCount: number
  chapters: { chapterNo: number; correctCount: number; attemptCount: number; accuracyPercent: number }[]
  scoreBuckets: { bucket: number; studentCount: number; sharePercent: number }[]
  wrongTop5: { practiceQuestionId: Id; wrongCount: number; wrongRatePercent: number }[]
}
