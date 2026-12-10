package org.bupt.practice.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.bupt.common.response.R;
import org.bupt.practice.service.ExerciseService;
import org.bupt.practice.dto.CreateExerciseRequest;
import org.bupt.practice.vo.ExerciseKnowledgeView;
import org.bupt.practice.vo.ExerciseView;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.MediaType;

import java.util.List;

@RestController
@RequestMapping("/api/exercises")
@PreAuthorize("hasAnyRole('STUDENT', 'TEACHER')")
public class ExerciseController {
    private final ExerciseService exerciseService;

    public ExerciseController(ExerciseService exerciseService) {
        this.exerciseService = exerciseService;
    }

    @GetMapping("/chapters")
    public R<List<Integer>> chapters() {
        return R.ok(exerciseService.chapters());
    }

    @GetMapping("/knowledge")
    @PreAuthorize("hasRole('TEACHER')")
    public R<List<ExerciseKnowledgeView>> knowledge() {
        return R.ok(exerciseService.knowledge());
    }

    @GetMapping("/chapter/{chapterNo}/candidates")
    public R<List<ExerciseView>> candidates(@PathVariable @Min(1) @Max(32767) int chapterNo) {
        return R.ok(exerciseService.candidates(chapterNo));
    }

    @PostMapping
    @PreAuthorize("hasRole('TEACHER')")
    public R<ExerciseView> create(@Valid @RequestBody CreateExerciseRequest request) {
        return R.ok(exerciseService.create(request));
    }

    @PostMapping(path = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('TEACHER')")
    public R<Integer> importFile(@RequestParam("file") MultipartFile file) {
        return R.ok(exerciseService.importFile(file));
    }

    @GetMapping
    public R<Page<ExerciseView>> list(
            @RequestParam(required = false) @Min(1) Integer chapterNo,
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(defaultValue = "false") boolean includeAnswer,
            Authentication authentication) {
        return R.ok(exerciseService.list(chapterNo, page, size, needAnswer(authentication, includeAnswer)));
    }

    @GetMapping("/{id}")
    public R<ExerciseView> getById(
            @PathVariable @Min(1) long id,
            @RequestParam(defaultValue = "false") boolean includeAnswer,
            Authentication authentication) {
        return R.ok(exerciseService.getById(id, needAnswer(authentication, includeAnswer)));
    }

    private boolean needAnswer(Authentication authentication, boolean includeAnswer) {
        return includeAnswer || authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_TEACHER"));
    }
}
