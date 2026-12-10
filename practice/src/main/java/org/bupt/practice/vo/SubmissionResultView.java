package org.bupt.practice.vo;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public record SubmissionResultView(
        Long submissionId, Long practiceId, Long studentId,
        Integer questionCount, Integer correctCount, Integer unansweredCount,
        BigDecimal score, BigDecimal maxScore, OffsetDateTime submittedAt,
        List<ChapterAccuracy> chapters, List<AnswerView> answers) {

    public record ChapterAccuracy(
            Integer chapterNo, long correctCount,
            long questionCount, int accuracyPercent) {
    }

    public record AnswerView(
            Long practiceQuestionId, String answer, boolean isCorrect, BigDecimal score,
            @JsonInclude(JsonInclude.Include.NON_NULL) String correctAnswer) {
    }
}
