package org.bupt.practice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.List;

public record SubmitPracticeRequest(@NotNull List<@NotNull @Valid Answer> answers) {
    public record Answer(
            @NotNull @Min(1) Long practiceQuestionId,
            @Pattern(regexp = "[ABCD]") String answer) {
    }
}
