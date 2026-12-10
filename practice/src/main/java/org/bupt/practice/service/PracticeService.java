package org.bupt.practice.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.bupt.common.exception.BusinessException;
import org.bupt.common.exception.ErrorCode;
import org.bupt.practice.dto.PublishPracticeRequest;
import org.bupt.practice.dto.CreateSelfStudyRequest;
import org.bupt.practice.entity.Exercise;
import org.bupt.practice.entity.Practice;
import org.bupt.practice.entity.PracticeQuestion;
import org.bupt.practice.mapper.ExerciseMapper;
import org.bupt.practice.mapper.PracticeMapper;
import org.bupt.practice.mapper.PracticeQuestionMapper;
import org.bupt.practice.vo.PracticeDetailView;
import org.bupt.practice.vo.PracticeQuestionView;
import org.bupt.practice.vo.PracticeSummaryView;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class PracticeService {
    private static final BigDecimal MAX_SCORE = new BigDecimal("99999999.99");
    private static final Set<String> ANSWERS = Set.of("A", "B", "C", "D");
    private static final int INSERT_BATCH_SIZE = 200;

    private final ExerciseMapper exerciseMapper;
    private final PracticeMapper practiceMapper;
    private final PracticeQuestionMapper questionMapper;
    private final TransactionTemplate transactions;

    public PracticeService(ExerciseMapper exerciseMapper, PracticeMapper practiceMapper,
                           PracticeQuestionMapper questionMapper,
                           @Qualifier("practiceTransactions") TransactionTemplate transactions) {
        this.exerciseMapper = exerciseMapper;
        this.practiceMapper = practiceMapper;
        this.questionMapper = questionMapper;
        this.transactions = transactions;
    }

    public PracticeSummaryView publish(PublishPracticeRequest request, long publisherId) {
        // Repeatable-read keeps the selected question set stable during publication.
        // The template rolls back the practice row if any question association insert fails.
        return transactions.execute(status -> {
            OffsetDateTime publishedAt = OffsetDateTime.now(ZoneOffset.UTC).withNano(0);
            if (request.deadline() != null && !request.deadline().isAfter(OffsetDateTime.now(ZoneOffset.UTC))) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "截止时间必须晚于发布时间");
            }
            List<Integer> chapters = request.chapterNos().stream().distinct().sorted().toList();
            Set<Long> selectedIds = new HashSet<>(request.exerciseIds());
            if (selectedIds.size() != request.exerciseIds().size()) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "发布题目不能重复选择");
            }
            List<Exercise> exercises = exerciseMapper.selectList(Wrappers.<Exercise>lambdaQuery()
                    .in(Exercise::getId, selectedIds)
                    .orderByAsc(Exercise::getChapterNo, Exercise::getQuestionNo, Exercise::getId));
            if (exercises.size() != selectedIds.size() || exercises.stream()
                    .anyMatch(exercise -> !chapters.contains(exercise.getChapterNo()))) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "所选题目不存在或不属于所选章节");
            }
            validateExercises(chapters, exercises);

            Map<Long, BigDecimal> questionScores = resolveScores(exercises, request.questionScores());
            BigDecimal totalScore = questionScores.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            if (totalScore.compareTo(MAX_SCORE) > 0) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "练习满分超过允许范围，请减少题目或每题分值");
            }
            Practice practice = new Practice();
            practice.setTitle(request.title().strip());
            practice.setDescription(request.description());
            practice.setSelectionMode("CHAPTER");
            practice.setPracticeType(1);
            practice.setChapterNos(chapters.stream().map(Integer::shortValue).toArray(Short[]::new));
            practice.setPublisherId(publisherId);
            practice.setQuestionCount(exercises.size());
            practice.setTotalScore(totalScore);
            practice.setPublishedAt(publishedAt);
            practice.setDeadline(request.deadline());
            practiceMapper.insertPractice(practice);

            insertQuestions(practice.getId(), exercises, questionScores);
            return practiceMapper.selectSummary(practice.getId(), null);
        });
    }

    public PracticeSummaryView createSelfStudy(CreateSelfStudyRequest request, long studentId) {
        if (studentId < 1) {
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        }
        return transactions.execute(status -> {
            List<Integer> chapters = request.chapterNos().stream().distinct().sorted().toList();
            Set<Long> selectedIds = new HashSet<>(request.exerciseIds());
            if (selectedIds.size() != request.exerciseIds().size()) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "练习题目不能重复选择");
            }
            List<Exercise> exercises = exerciseMapper.selectList(Wrappers.<Exercise>lambdaQuery()
                    .in(Exercise::getId, selectedIds)
                    .orderByAsc(Exercise::getChapterNo, Exercise::getQuestionNo, Exercise::getId));
            if (exercises.size() != selectedIds.size() || exercises.stream()
                    .anyMatch(exercise -> !chapters.contains(exercise.getChapterNo()))) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "所选题目不存在或不属于所选章节");
            }
            validateExercises(chapters, exercises);
            Practice practice = new Practice();
            practice.setTitle(request.title().strip());
            practice.setSelectionMode("CHAPTER");
            practice.setPracticeType(0);
            practice.setChapterNos(chapters.stream().map(Integer::shortValue).toArray(Short[]::new));
            practice.setPublisherId(studentId);
            practice.setQuestionCount(exercises.size());
            practice.setTotalScore(BigDecimal.valueOf(exercises.size()));
            practice.setPublishedAt(OffsetDateTime.now(ZoneOffset.UTC).withNano(0));
            practice.setDeadline(null);
            practiceMapper.insertPractice(practice);
            Map<Long, BigDecimal> scores = exercises.stream()
                    .collect(Collectors.toMap(Exercise::getId, ignored -> BigDecimal.ONE));
            insertQuestions(practice.getId(), exercises, scores);
            return practiceMapper.selectSummary(practice.getId(), studentId);
        });
    }

    public Page<PracticeSummaryView> list(int page, int size, Long studentId, int practiceType) {
        if (page < 1 || size < 1 || size > 100) {
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        }
        if (practiceType < 0 || practiceType > 1 || practiceType == 0 && studentId == null) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return practiceMapper.selectSummaryPage(new Page<>(page, size), studentId, practiceType);
    }

    public PracticeDetailView getById(long id, Long studentId, boolean includeAnswer) {
        if (id < 1) {
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        }
        PracticeSummaryView practice = practiceMapper.selectSummary(id, studentId);
        if (practice == null) {
            throw new BusinessException(ErrorCode.PRACTICE_NOT_FOUND);
        }
        if (practice.getPracticeType() == 0 && (studentId == null ||
                !practice.getPublisherId().equals(studentId))) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        List<PracticeQuestionView> questions = questionMapper.selectByPracticeId(id).stream()
                .map(question -> PracticeQuestionView.from(question, includeAnswer))
                .toList();
        return PracticeDetailView.from(practice, questions);
    }

    private void insertQuestions(long practiceId, List<Exercise> exercises, Map<Long, BigDecimal> scores) {
        List<PracticeQuestion> batch = new ArrayList<>(INSERT_BATCH_SIZE);
        for (Exercise exercise : exercises) {
            PracticeQuestion question = new PracticeQuestion();
            question.setPracticeId(practiceId);
            question.setExerciseId(exercise.getId());
            question.setScore(scores.get(exercise.getId()));
            batch.add(question);
            if (batch.size() == INSERT_BATCH_SIZE) {
                questionMapper.insertQuestions(batch);
                batch.clear();
            }
        }
        if (!batch.isEmpty()) questionMapper.insertQuestions(batch);
    }

    private Map<Long, BigDecimal> resolveScores(List<Exercise> exercises,
                                               List<PublishPracticeRequest.QuestionScore> overrides) {
        Map<Long, BigDecimal> scores = new HashMap<>();
        for (Exercise exercise : exercises) {
            scores.put(exercise.getId(), BigDecimal.ONE);
        }
        Set<Long> overriddenIds = new HashSet<>();
        for (PublishPracticeRequest.QuestionScore override : overrides) {
            Long exerciseId = override.exerciseId();
            if (!scores.containsKey(exerciseId)) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        "自定义分值的习题不在本次发布范围内：ID=" + exerciseId);
            }
            if (!overriddenIds.add(exerciseId)) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        "同一习题不能重复指定分值：ID=" + exerciseId);
            }
            scores.put(exerciseId, override.score());
        }
        return scores;
    }

    private void validateExercises(List<Integer> chapters, List<Exercise> exercises) {
        Set<Integer> presentChapters = new HashSet<>();
        List<String> invalidQuestions = new ArrayList<>();
        for (Exercise exercise : exercises) {
            presentChapters.add(exercise.getChapterNo());
            List<String> reasons = new ArrayList<>();
            if (!"single_choice".equals(exercise.getQuestionType())) {
                reasons.add("不是单选题");
            }
            if (blank(exercise.getStem())) {
                reasons.add("题干为空");
            }
            if (blank(exercise.getOptionA()) || blank(exercise.getOptionB())
                    || blank(exercise.getOptionC()) || blank(exercise.getOptionD())) {
                reasons.add("选项不完整");
            }
            if (exercise.getAnswer() == null || !ANSWERS.contains(exercise.getAnswer())) {
                reasons.add("标准答案缺失或无效");
            }
            if (!reasons.isEmpty()) {
                invalidQuestions.add("第" + exercise.getChapterNo() + "章第" + exercise.getQuestionNo()
                        + "题(ID=" + exercise.getId() + ")：" + String.join("、", reasons));
            }
        }
        String emptyChapters = chapters.stream().filter(chapter -> !presentChapters.contains(chapter))
                .map(String::valueOf).collect(Collectors.joining("、"));
        if (!emptyChapters.isEmpty() || !invalidQuestions.isEmpty()) {
            List<String> problems = new ArrayList<>();
            if (!emptyChapters.isEmpty()) {
                problems.add("以下章节不存在或没有习题：" + emptyChapters);
            }
            problems.addAll(invalidQuestions);
            throw new BusinessException(ErrorCode.BAD_REQUEST, "发布失败；" + String.join("；", problems));
        }
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
