package org.bupt.practice.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.bupt.practice.entity.Exercise;

public record ExerciseView(
        Long id,
        Integer chapterNo,
        Integer sectionId,
        String sectionName,
        Integer questionNo,
        String questionType,
        String knowledgePoint,
        String stem,
        Options options,
        @JsonInclude(JsonInclude.Include.NON_NULL) String answer) {

    public static ExerciseView from(Exercise exercise, boolean includeAnswer) {
        return new ExerciseView(
                exercise.getId(), exercise.getChapterNo(), exercise.getSectionId(), exercise.getSectionName(),
                exercise.getQuestionNo(), exercise.getQuestionType(),
                exercise.getKnowledgePoint(), exercise.getStem(),
                new Options(exercise.getOptionA(), exercise.getOptionB(), exercise.getOptionC(), exercise.getOptionD()),
                includeAnswer ? exercise.getAnswer() : null);
    }

    public record Options(
            @JsonProperty("A") String a,
            @JsonProperty("B") String b,
            @JsonProperty("C") String c,
            @JsonProperty("D") String d) {
    }
}
