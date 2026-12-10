package org.bupt.practice.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.bupt.common.exception.BusinessException;
import org.bupt.common.exception.ErrorCode;
import org.bupt.practice.dto.SubmitPracticeRequest;
import org.bupt.practice.entity.Exercise;
import org.bupt.practice.entity.Practice;
import org.bupt.practice.entity.PracticeAnswer;
import org.bupt.practice.entity.PracticeQuestion;
import org.bupt.practice.entity.PracticeSubmission;
import org.bupt.practice.mapper.PracticeAnswerMapper;
import org.bupt.practice.mapper.PracticeMapper;
import org.bupt.practice.mapper.PracticeQuestionMapper;
import org.bupt.practice.mapper.PracticeSubmissionMapper;
import org.bupt.practice.vo.PracticeRankingView;
import org.bupt.practice.vo.PracticeStatisticsView;
import org.bupt.practice.vo.SubmissionResultView;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

@Service
public class SubmissionService {
    private static final Set<String> OPTIONS = Set.of("A", "B", "C", "D");
    private static final int BATCH_SIZE = 200;
    private final PracticeMapper practiceMapper;
    private final PracticeQuestionMapper questionMapper;
    private final PracticeSubmissionMapper submissionMapper;
    private final PracticeAnswerMapper answerMapper;
    private final TransactionTemplate transactions;

    public SubmissionService(PracticeMapper practiceMapper, PracticeQuestionMapper questionMapper,
                             PracticeSubmissionMapper submissionMapper, PracticeAnswerMapper answerMapper,
                             @Qualifier("practiceTransactions") TransactionTemplate transactions) {
        this.practiceMapper = practiceMapper;
        this.questionMapper = questionMapper;
        this.submissionMapper = submissionMapper;
        this.answerMapper = answerMapper;
        this.transactions = transactions;
    }

    public SubmissionResultView submit(long practiceId, long studentId, SubmitPracticeRequest request) {
        try {
            return transactions.execute(status -> submitOnce(practiceId, studentId, request));
        } catch (DuplicateKeyException exception) {
            // The entire losing transaction has rolled back. A fresh transaction can
            // now see the winner, even when it was invisible to repeatable-read.
            return transactions.execute(status -> {
                PracticeSubmission existing = findSubmission(practiceId, studentId);
                if (existing == null) {
                    throw exception;
                }
                throw new BusinessException(ErrorCode.ALREADY_SUBMITTED);
            });
        }
    }

    private SubmissionResultView submitOnce(long practiceId, long studentId, SubmitPracticeRequest request) {
        Practice practice = requirePractice(practiceId);
        requireStudentAccess(practice, studentId);
        PracticeSubmission existing = findSubmission(practiceId, studentId);
        if (existing != null) {
            throw new BusinessException(ErrorCode.ALREADY_SUBMITTED);
        }
        Map<Long, String> requestedAnswers = normalize(request);
        OffsetDateTime submittedAt = OffsetDateTime.now(ZoneOffset.UTC);
        if (!Integer.valueOf(0).equals(practice.getPracticeType()) &&
                practice.getDeadline() != null && !submittedAt.isBefore(practice.getDeadline())) {
            throw new BusinessException(ErrorCode.PRACTICE_CLOSED);
        }

        List<PracticeQuestion> questions = questionMapper.selectByPracticeId(practiceId);
        Set<Long> questionIds = new HashSet<>();
        BigDecimal maxScore = BigDecimal.ZERO;
        for (PracticeQuestion question : questions) {
            questionIds.add(question.getId());
            validateGradable(question);
            maxScore = maxScore.add(question.getScore());
        }
        if (questions.isEmpty() || questions.size() != practice.getQuestionCount()
                || questionIds.size() != questions.size() || maxScore.compareTo(practice.getTotalScore()) != 0) {
            throw new BusinessException(ErrorCode.PRACTICE_NOT_GRADABLE);
        }
        validateMembership(questionIds, requestedAnswers);

        List<PracticeAnswer> answers = new ArrayList<>(questions.size());
        BigDecimal totalScore = BigDecimal.ZERO;
        int correctCount = 0;
        for (PracticeQuestion question : questions) {
            String selected = requestedAnswers.get(question.getId());
            String correctAnswer = question.getExercise().getAnswer();
            boolean correct = selected != null && selected.equals(correctAnswer);
            PracticeAnswer answer = new PracticeAnswer();
            answer.setPracticeQuestionId(question.getId());
            answer.setAnswer(selected);
            answer.setCorrect(correct);
            answer.setScore(correct ? question.getScore() : BigDecimal.ZERO);
            answer.setCorrectAnswer(correctAnswer);
            answers.add(answer);
            totalScore = totalScore.add(answer.getScore());
            if (correct) {
                correctCount++;
            }
        }
        PracticeSubmission submission = new PracticeSubmission();
        submission.setPracticeId(practiceId);
        submission.setStudentId(studentId);
        submission.setTotalScore(totalScore);
        submission.setCorrectCount(correctCount);
        submission.setSubmittedAt(submittedAt);
        // uq_practice_submission(practice_id, student_id) arbitrates concurrent requests.
        submissionMapper.insert(submission);
        for (PracticeAnswer answer : answers) {
            answer.setSubmissionId(submission.getId());
        }
        for (int offset = 0; offset < answers.size(); offset += BATCH_SIZE) {
            answerMapper.insertAnswers(answers.subList(offset, Math.min(offset + BATCH_SIZE, answers.size())));
        }
        return toResult(practice, submission, answers);
    }

    public SubmissionResultView mine(long practiceId, long studentId) {
        Practice practice = requirePractice(practiceId);
        requireStudentAccess(practice, studentId);
        PracticeSubmission submission = findSubmission(practiceId, studentId);
        if (submission == null) {
            throw new BusinessException(ErrorCode.SUBMISSION_NOT_FOUND);
        }
        return toResult(practice, submission, answerMapper.selectBySubmissionId(submission.getId()));
    }

    public SubmissionResultView detail(long practiceId, long submissionId, long teacherId) {
        Practice practice = requirePractice(practiceId);
        requirePublisher(practice, teacherId);
        PracticeSubmission submission = submissionMapper.selectOne(Wrappers.<PracticeSubmission>lambdaQuery()
                .eq(PracticeSubmission::getId, submissionId)
                .eq(PracticeSubmission::getPracticeId, practiceId));
        if (submission == null) {
            throw new BusinessException(ErrorCode.SUBMISSION_NOT_FOUND);
        }
        return toResult(practice, submission, answerMapper.selectBySubmissionId(submissionId));
    }

    public Page<PracticeRankingView> rankings(long practiceId, long userId, int page, int size) {
        Practice practice = requirePractice(practiceId);
        if (Integer.valueOf(0).equals(practice.getPracticeType())) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        validatePage(page, size);
        Page<PracticeRankingView> result = new Page<>(page, size);
        // Keep the derived-table/window query intact when constructing the count SQL.
        result.setOptimizeCountSql(false);
        Page<PracticeRankingView> rankings = submissionMapper.selectRankingPage(result, practiceId, userId);
        if (!Objects.equals(practice.getPublisherId(), userId)) {
            rankings.getRecords().forEach(row -> row.setSubmissionId(null));
        }
        return rankings;
    }

    public PracticeStatisticsView statistics(long practiceId, long teacherId) {
        return transactions.execute(status -> {
            requirePublisher(requirePractice(practiceId), teacherId);
            List<PracticeStatisticsView.ChapterAccuracy> chapters = submissionMapper.selectChapterAccuracy(practiceId);
            List<PracticeStatisticsView.ScoreBucket> recordedBuckets = submissionMapper.selectScoreBuckets(practiceId);
            List<PracticeStatisticsView.WrongQuestion> wrongTop5 = submissionMapper.selectWrongTop5(practiceId);
            long submissionCount = recordedBuckets.stream().mapToLong(PracticeStatisticsView.ScoreBucket::getStudentCount).sum();
            chapters.forEach(chapter -> chapter.setAccuracyPercent(
                    percentage(chapter.getCorrectCount(), chapter.getAttemptCount())));
            Map<Integer, PracticeStatisticsView.ScoreBucket> bucketByIndex = new HashMap<>();
            recordedBuckets.forEach(bucket -> bucketByIndex.put(bucket.getBucket(), bucket));
            List<PracticeStatisticsView.ScoreBucket> buckets = new ArrayList<>(5);
            for (int index = 0; index < 5; index++) {
                PracticeStatisticsView.ScoreBucket bucket = bucketByIndex.get(index);
                if (bucket == null) {
                    bucket = new PracticeStatisticsView.ScoreBucket();
                    bucket.setBucket(index);
                    bucket.setStudentCount(0L);
                }
                bucket.setSharePercent(percentage(bucket.getStudentCount(), submissionCount));
                buckets.add(bucket);
            }
            wrongTop5.forEach(question -> question.setWrongRatePercent(
                    percentage(question.getWrongCount(), submissionCount)));
            return new PracticeStatisticsView(submissionCount, chapters, buckets, wrongTop5);
        });
    }

    private SubmissionResultView toResult(Practice practice, PracticeSubmission submission,
                                           List<PracticeAnswer> answers) {
        Map<Long, PracticeAnswer> answersByQuestion = new HashMap<>();
        for (PracticeAnswer answer : answers) {
            answersByQuestion.put(answer.getPracticeQuestionId(), answer);
        }
        Map<Integer, long[]> chapters = new TreeMap<>();
        List<PracticeAnswer> orderedAnswers = new ArrayList<>(answers.size());
        for (PracticeQuestion question : questionMapper.selectByPracticeId(practice.getId())) {
            int chapterNo = question.getExercise().getChapterNo();
            long[] counts = chapters.computeIfAbsent(chapterNo, ignored -> new long[2]);
            counts[1]++;
            PracticeAnswer answer = answersByQuestion.remove(question.getId());
            if (answer != null) {
                orderedAnswers.add(answer);
                if (Boolean.TRUE.equals(answer.getCorrect())) {
                    counts[0]++;
                }
            }
        }
        answersByQuestion.values().stream()
                .sorted(java.util.Comparator.comparing(PracticeAnswer::getPracticeQuestionId))
                .forEach(orderedAnswers::add);
        List<SubmissionResultView.ChapterAccuracy> chapterViews = chapters.entrySet().stream()
                .map(entry -> new SubmissionResultView.ChapterAccuracy(entry.getKey(), entry.getValue()[0],
                        entry.getValue()[1], percentage(entry.getValue()[0], entry.getValue()[1])))
                .toList();
        int unansweredCount = (int) answers.stream().filter(answer -> answer.getAnswer() == null).count();
        List<SubmissionResultView.AnswerView> views = orderedAnswers.stream()
                .map(answer -> new SubmissionResultView.AnswerView(answer.getPracticeQuestionId(), answer.getAnswer(),
                        Boolean.TRUE.equals(answer.getCorrect()), answer.getScore(), answer.getCorrectAnswer()))
                .toList();
        return new SubmissionResultView(submission.getId(), practice.getId(), submission.getStudentId(),
                answers.size(), submission.getCorrectCount(), unansweredCount,
                submission.getTotalScore(), practice.getTotalScore(), submission.getSubmittedAt(), chapterViews, views);
    }

    private int percentage(long numerator, long denominator) {
        return denominator == 0 ? 0 : (int) Math.round(numerator * 100.0 / denominator);
    }

    private Map<Long, String> normalize(SubmitPracticeRequest request) {
        Map<Long, String> answers = new HashMap<>();
        if (request == null || request.answers() == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        }
        for (SubmitPracticeRequest.Answer answer : request.answers()) {
            if (answer == null || answer.practiceQuestionId() == null || answer.practiceQuestionId() < 1
                    || (answer.answer() != null && !OPTIONS.contains(answer.answer()))) {
                throw new BusinessException(ErrorCode.BAD_REQUEST);
            }
            // containsKey is deliberate: a duplicate with a null answer is also invalid.
            if (answers.containsKey(answer.practiceQuestionId())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        "同一题目不能重复提交：practiceQuestionId=" + answer.practiceQuestionId());
            }
            answers.put(answer.practiceQuestionId(), answer.answer());
        }
        return answers;
    }

    private void validateMembership(Set<Long> questionIds, Map<Long, String> answers) {
        for (Long id : answers.keySet()) {
            if (!questionIds.contains(id)) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "题目不属于本次练习：practiceQuestionId=" + id);
            }
        }
    }

    private void validateGradable(PracticeQuestion question) {
        Exercise exercise = question.getExercise();
        if (exercise == null || !"single_choice".equals(exercise.getQuestionType())
                || exercise.getAnswer() == null || !OPTIONS.contains(exercise.getAnswer())
                || blank(exercise.getStem()) || blank(exercise.getOptionA()) || blank(exercise.getOptionB())
                || blank(exercise.getOptionC()) || blank(exercise.getOptionD())
                || question.getScore() == null || question.getScore().signum() <= 0) {
            throw new BusinessException(ErrorCode.PRACTICE_NOT_GRADABLE);
        }
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private Practice requirePractice(long id) {
        if (id < 1) {
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        }
        Practice practice = practiceMapper.selectById(id);
        if (practice == null) {
            throw new BusinessException(ErrorCode.PRACTICE_NOT_FOUND);
        }
        return practice;
    }

    private PracticeSubmission findSubmission(long practiceId, long studentId) {
        return submissionMapper.selectOne(Wrappers.<PracticeSubmission>lambdaQuery()
                .eq(PracticeSubmission::getPracticeId, practiceId)
                .eq(PracticeSubmission::getStudentId, studentId));
    }

    private void requirePublisher(Practice practice, long teacherId) {
        if (Integer.valueOf(0).equals(practice.getPracticeType()) ||
                !Objects.equals(practice.getPublisherId(), teacherId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
    }

    private void requireStudentAccess(Practice practice, long studentId) {
        if (Integer.valueOf(0).equals(practice.getPracticeType()) &&
                !Objects.equals(practice.getPublisherId(), studentId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
    }

    private void validatePage(int page, int size) {
        if (page < 1 || size < 1 || size > 100) {
            throw new BusinessException(ErrorCode.BAD_REQUEST);
        }
    }
}
