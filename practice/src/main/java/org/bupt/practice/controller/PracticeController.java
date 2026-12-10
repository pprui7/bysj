package org.bupt.practice.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.bupt.common.exception.BusinessException;
import org.bupt.common.exception.ErrorCode;
import org.bupt.common.response.R;
import org.bupt.practice.dto.PublishPracticeRequest;
import org.bupt.practice.dto.CreateSelfStudyRequest;
import org.bupt.practice.service.PracticeService;
import org.bupt.practice.vo.PracticeDetailView;
import org.bupt.practice.vo.PracticeSummaryView;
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
@RequestMapping("/api/practices")
@PreAuthorize("hasAnyRole('STUDENT', 'TEACHER')")
public class PracticeController {
    private final PracticeService practiceService;

    public PracticeController(PracticeService practiceService) {
        this.practiceService = practiceService;
    }

    @PostMapping
    @PreAuthorize("hasRole('TEACHER')")
    public R<PracticeSummaryView> publish(
            @Valid @RequestBody PublishPracticeRequest request,
            Authentication authentication) {
        return R.ok(practiceService.publish(request, currentUserId(authentication)));
    }

    @PostMapping("/self-study")
    @PreAuthorize("hasRole('STUDENT')")
    public R<PracticeSummaryView> createSelfStudy(
            @Valid @RequestBody CreateSelfStudyRequest request,
            Authentication authentication) {
        return R.ok(practiceService.createSelfStudy(request, currentUserId(authentication)));
    }

    @GetMapping
    public R<Page<PracticeSummaryView>> list(
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(defaultValue = "1") @Min(0) @Max(1) int type,
            Authentication authentication) {
        boolean teacher = isTeacher(authentication);
        if (teacher && type == 0) throw new BusinessException(ErrorCode.FORBIDDEN);
        Long studentId = teacher ? null : currentUserId(authentication);
        return R.ok(practiceService.list(page, size, studentId, type));
    }

    @GetMapping("/{id}")
    public R<PracticeDetailView> getById(@PathVariable @Min(1) long id, Authentication authentication) {
        boolean teacher = isTeacher(authentication);
        Long studentId = teacher ? null : currentUserId(authentication);
        // Exercise bank answers are separately available via includeAnswer=true.
        // Published practice detail keeps its agreed student-facing projection.
        return R.ok(practiceService.getById(id, studentId, teacher));
    }

    private boolean isTeacher(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_TEACHER".equals(authority.getAuthority()));
    }

    private long currentUserId(Authentication authentication) {
        if (authentication == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        try {
            long id = Long.parseLong(authentication.getName());
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException ignored) {
            // Treat malformed identity claims as invalid authentication, not a server error.
        }
        throw new BusinessException(ErrorCode.UNAUTHORIZED);
    }
}
