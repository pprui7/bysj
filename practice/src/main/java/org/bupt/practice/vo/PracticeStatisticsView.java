package org.bupt.practice.vo;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

public record PracticeStatisticsView(
        long submissionCount, List<ChapterAccuracy> chapters,
        List<ScoreBucket> scoreBuckets, List<WrongQuestion> wrongTop5) {
    @Getter
    @Setter
    public static class ChapterAccuracy {
        private Integer chapterNo;
        private Long correctCount;
        private Long attemptCount;
        private Integer accuracyPercent;
    }

    @Getter
    @Setter
    public static class ScoreBucket {
        private Integer bucket;
        private Long studentCount;
        private Integer sharePercent;
    }

    @Getter
    @Setter
    public static class WrongQuestion {
        private Long practiceQuestionId;
        private Long wrongCount;
        private Integer wrongRatePercent;
    }
}
