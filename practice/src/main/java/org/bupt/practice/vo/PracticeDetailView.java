package org.bupt.practice.vo;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public record PracticeDetailView(
        Long id, String title, String description, String selectionMode, Integer practiceType, Short[] chapterNos,
        Long publisherId, Integer questionCount, BigDecimal totalScore,
        OffsetDateTime publishedAt, OffsetDateTime deadline, Boolean submitted, BigDecimal myScore,
        List<PracticeQuestionView> questions) {

    public static PracticeDetailView from(PracticeSummaryView practice, List<PracticeQuestionView> questions) {
        return new PracticeDetailView(practice.getId(), practice.getTitle(), practice.getDescription(),
                practice.getSelectionMode(), practice.getPracticeType(), practice.getChapterNos(), practice.getPublisherId(),
                practice.getQuestionCount(), practice.getTotalScore(), practice.getPublishedAt(),
                practice.getDeadline(), practice.getSubmitted(), practice.getMyScore(), List.copyOf(questions));
    }
}
