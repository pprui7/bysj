package org.bupt.practice.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateSelfStudyRequest(
        @NotBlank @Size(max = 200) String title,
        @NotEmpty @Size(max = 100) List<@NotNull @Min(1) @Max(32767) Integer> chapterNos,
        @NotEmpty @Size(max = 5000) List<@NotNull @Min(1) Long> exerciseIds) {
}
