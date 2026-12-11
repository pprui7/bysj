package org.bupt.kgraph.controller;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.bupt.common.response.R;
import org.bupt.kgraph.dto.ChapterView;
import org.bupt.kgraph.dto.CourseSlidesView;
import org.bupt.kgraph.dto.KnowledgeGraphView;
import org.bupt.kgraph.dto.KnowledgePointView;
import org.bupt.kgraph.dto.KnowledgeRelationsView;
import org.bupt.kgraph.service.KnowledgeGraphService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.util.List;

@RestController
@RequestMapping("/api/knowledge-graph")
@PreAuthorize("hasAnyRole('STUDENT', 'TEACHER')")
@Validated
public class KnowledgeGraphController {
    private final KnowledgeGraphService service;

    public KnowledgeGraphController(KnowledgeGraphService service) {
        this.service = service;
    }

    @GetMapping
    public R<KnowledgeGraphView> allGraph(
            @RequestParam(defaultValue = "true") boolean includeRelations) {
        return R.ok(service.allGraph(includeRelations));
    }

    @GetMapping("/chapters")
    public R<List<ChapterView>> chapters() {
        return R.ok(service.chapters());
    }

    @GetMapping("/chapters/{chapterId}")
    public R<KnowledgeGraphView> chapterGraph(
            @PathVariable @Min(1) @Max(32767) int chapterId,
            @RequestParam(defaultValue = "true") boolean includeRelations) {
        return R.ok(service.chapterGraph(chapterId, includeRelations));
    }

    @GetMapping("/nodes/search")
    public R<List<KnowledgePointView>> search(
            @RequestParam @NotBlank @Size(max = 255) String keyword,
            @RequestParam(required = false) @Min(1) @Max(32767) Integer chapterId) {
        return R.ok(service.search(keyword, chapterId));
    }

    @GetMapping("/nodes/{knowledgePointId}")
    public R<KnowledgePointView> knowledgePoint(@PathVariable @Min(1) @Max(2147483647) int knowledgePointId) {
        return R.ok(service.knowledgePoint(knowledgePointId));
    }

    @GetMapping("/nodes/{knowledgePointId}/slides")
    public R<CourseSlidesView> courseSlides(@PathVariable @Min(1) @Max(2147483647) int knowledgePointId) {
        return R.ok(service.courseSlides(knowledgePointId));
    }

    @GetMapping(value = "/pptx", produces = "application/vnd.openxmlformats-officedocument.presentationml.presentation")
    public ResponseEntity<Resource> coursePptx(@RequestParam @NotBlank @Size(max = 255) String sourceFile) {
        var file = service.coursePptx(sourceFile);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.presentationml.presentation"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=course.pptx")
                .body(new FileSystemResource(file));
    }

    @GetMapping("/nodes/{knowledgePointId}/relations")
    public R<KnowledgeRelationsView> relations(@PathVariable @Min(1) @Max(2147483647) int knowledgePointId) {
        return R.ok(service.relations(knowledgePointId));
    }

    @GetMapping("/nodes/{knowledgePointId}/subgraph")
    public R<KnowledgeGraphView> subgraph(
            @PathVariable @Min(1) @Max(2147483647) int knowledgePointId,
            @RequestParam(defaultValue = "1") @Min(1) @Max(3) int depth) {
        return R.ok(service.subgraph(knowledgePointId, depth));
    }
}
