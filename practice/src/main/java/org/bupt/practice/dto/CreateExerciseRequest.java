package org.bupt.practice.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record CreateExerciseRequest(
        @NotNull @Min(1) @Max(32767) Integer chapterNo,
        @NotNull @Min(1) Integer sectionId,
        @NotNull @Min(1) Integer knowledgePointId,
        @NotBlank String stem,
        @NotBlank String optionA,
        @NotBlank String optionB,
        @NotBlank String optionC,
        @NotBlank String optionD,
        @NotNull @Pattern(regexp = "[ABCD]") String answer) {
}
