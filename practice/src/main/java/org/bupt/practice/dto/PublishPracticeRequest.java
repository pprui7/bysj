package org.bupt.practice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public record PublishPracticeRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 10000) String description,
        @NotEmpty @Size(max = 100) List<@NotNull @Min(1) @Max(32767) Integer> chapterNos,
        @NotEmpty @Size(max = 5000) List<@NotNull @Min(1) Long> exerciseIds,
        List<@NotNull @Valid QuestionScore> questionScores,
        @Future OffsetDateTime deadline) {
    public PublishPracticeRequest {
        if (questionScores == null) {
            questionScores = List.of();
        }
    }

    public record QuestionScore(
            @NotNull @Min(1) Long exerciseId,
            @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal score) {
    }
}
