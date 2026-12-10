package org.bupt.practice.vo;

import java.time.LocalDate;
import java.util.List;

public record WrongQuestionView(
        ExerciseView question,
        long wrongCount,
        List<Occurrence> practices) {
    public record Occurrence(
            long practiceId,
            String title,
            LocalDate submittedDate) {
    }
}
