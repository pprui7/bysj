package org.bupt.practice.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.bupt.common.exception.BusinessException;
import org.bupt.common.exception.ErrorCode;
import org.bupt.common.response.R;
import org.bupt.practice.service.ExerciseService;
import org.bupt.practice.service.WrongQuestionService;
import org.bupt.practice.vo.ExerciseKnowledgeView;
import org.bupt.practice.vo.WrongQuestionView;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/wrong-questions")
@PreAuthorize("hasRole('STUDENT')")
public class WrongQuestionController {
    private final WrongQuestionService wrongQuestionService;
    private final ExerciseService exerciseService;

    public WrongQuestionController(WrongQuestionService wrongQuestionService, ExerciseService exerciseService) {
        this.wrongQuestionService = wrongQuestionService;
        this.exerciseService = exerciseService;
    }

    @GetMapping("/filters")
    public R<List<ExerciseKnowledgeView>> filters() {
        return R.ok(exerciseService.knowledge());
    }

    @GetMapping
    public R<Page<WrongQuestionView>> list(
            @RequestParam(required = false) @Min(1) Integer chapterNo,
            @RequestParam(required = false) @Min(1) Integer sectionId,
            @RequestParam(required = false) @Min(1) Integer knowledgePointId,
            @RequestParam(defaultValue = "count") String sort,
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size,
            Authentication authentication) {
        long studentId;
        try { studentId = Long.parseLong(authentication.getName()); }
        catch (RuntimeException exception) { throw new BusinessException(ErrorCode.UNAUTHORIZED); }
        if (studentId < 1) throw new BusinessException(ErrorCode.UNAUTHORIZED);
        return R.ok(wrongQuestionService.list(studentId, chapterNo, sectionId, knowledgePointId, sort, page, size));
    }
}
