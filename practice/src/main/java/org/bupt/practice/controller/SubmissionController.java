package org.bupt.practice.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.bupt.common.exception.BusinessException;
import org.bupt.common.exception.ErrorCode;
import org.bupt.common.response.R;
import org.bupt.practice.dto.SubmitPracticeRequest;
import org.bupt.practice.service.SubmissionService;
import org.bupt.practice.vo.PracticeRankingView;
import org.bupt.practice.vo.PracticeStatisticsView;
import org.bupt.practice.vo.SubmissionResultView;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/practices/{practiceId}")
@PreAuthorize("hasAnyRole('STUDENT', 'TEACHER')")
public class SubmissionController {
    private final SubmissionService submissionService;

    public SubmissionController(SubmissionService submissionService) {
        this.submissionService = submissionService;
    }

    @PostMapping("/submissions")
    @PreAuthorize("hasRole('STUDENT')")
    public R<SubmissionResultView> submit(
            @PathVariable @Min(1) long practiceId,
            @Valid @RequestBody SubmitPracticeRequest request,
            Authentication authentication) {
        return R.ok(submissionService.submit(practiceId, currentUserId(authentication), request));
    }

    @GetMapping("/submissions/me")
    @PreAuthorize("hasRole('STUDENT')")
    public R<SubmissionResultView> mine(
            @PathVariable @Min(1) long practiceId,
            Authentication authentication) {
        return R.ok(submissionService.mine(practiceId, currentUserId(authentication)));
    }

    @GetMapping("/submissions/{submissionId}")
    @PreAuthorize("hasRole('TEACHER')")
    public R<SubmissionResultView> detail(
            @PathVariable @Min(1) long practiceId,
            @PathVariable @Min(1) long submissionId,
            Authentication authentication) {
        return R.ok(submissionService.detail(practiceId, submissionId, currentUserId(authentication)));
    }

    @GetMapping("/rankings")
    public R<Page<PracticeRankingView>> rankings(
            @PathVariable @Min(1) long practiceId,
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size, Authentication authentication) {
        return R.ok(submissionService.rankings(practiceId, currentUserId(authentication), page, size));
    }

    @GetMapping("/statistics")
    @PreAuthorize("hasRole('TEACHER')")
    public R<PracticeStatisticsView> statistics(
            @PathVariable @Min(1) long practiceId, Authentication authentication) {
        return R.ok(submissionService.statistics(practiceId, currentUserId(authentication)));
    }

    private long currentUserId(Authentication authentication) {
        if (authentication != null) {
            try {
                long id = Long.parseLong(authentication.getName());
                if (id > 0) {
                    return id;
                }
            } catch (NumberFormatException ignored) {
                // Invalid identity claims are authentication errors.
            }
        }
        throw new BusinessException(ErrorCode.UNAUTHORIZED);
    }
}
