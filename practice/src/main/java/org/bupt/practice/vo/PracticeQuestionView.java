package org.bupt.practice.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.bupt.practice.entity.Exercise;
import org.bupt.practice.entity.PracticeQuestion;

import java.math.BigDecimal;

public record PracticeQuestionView(
        Long practiceQuestionId,
        Long exerciseId,
        Integer chapterNo,
        Integer sectionId,
        String sectionName,
        Integer questionNo,
        String questionType,
        String knowledgePoint,
        BigDecimal score,
        String stem,
        ExerciseView.Options options,
        @JsonInclude(JsonInclude.Include.NON_NULL) String answer) {

    public static PracticeQuestionView from(PracticeQuestion question, boolean includeAnswer) {
        Exercise exercise = question.getExercise();
        return new PracticeQuestionView(question.getId(), question.getExerciseId(),
                exercise.getChapterNo(), exercise.getSectionId(), exercise.getSectionName(),
                exercise.getQuestionNo(), exercise.getQuestionType(),
                exercise.getKnowledgePoint(), question.getScore(), exercise.getStem(),
                new ExerciseView.Options(exercise.getOptionA(), exercise.getOptionB(), exercise.getOptionC(), exercise.getOptionD()),
                includeAnswer ? exercise.getAnswer() : null);
    }
}
