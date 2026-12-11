package org.bupt.kgraph.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.bupt.common.exception.BusinessException;
import org.bupt.common.exception.ErrorCode;
import org.bupt.kgraph.dto.ChapterView;
import org.bupt.kgraph.dto.CourseSlidesView;
import org.bupt.kgraph.dto.GraphEdge;
import org.bupt.kgraph.dto.GraphNode;
import org.bupt.kgraph.dto.KnowledgeGraphView;
import org.bupt.kgraph.dto.KnowledgePointView;
import org.bupt.kgraph.dto.KnowledgeRelationEdge;
import org.bupt.kgraph.dto.KnowledgeRelationsView;
import org.bupt.kgraph.entity.Chapter;
import org.bupt.kgraph.mapper.ChapterMapper;
import org.bupt.kgraph.mapper.KnowledgeGraphMapper;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class KnowledgeGraphService {
    private final ChapterMapper chapterMapper;
    private final KnowledgeGraphMapper graphMapper;
    private final Path coursePptDirectory;

    public KnowledgeGraphService(ChapterMapper chapterMapper, KnowledgeGraphMapper graphMapper,
                                 @Value("${kgraph.course-ppt.directory:./data/course-ppt}") String coursePptDirectory) {
        this.chapterMapper = chapterMapper;
        this.graphMapper = graphMapper;
        this.coursePptDirectory = Path.of(coursePptDirectory).toAbsolutePath().normalize();
    }

    public List<ChapterView> chapters() {
        return chapterMapper.selectList(Wrappers.<Chapter>query().select("id", "chapter_name").orderByAsc("id"))
                .stream().map(chapter -> new ChapterView(chapter.getId(), chapter.getChapterName())).toList();
    }

    public KnowledgeGraphView allGraph(boolean includeRelations) {
        List<GraphNode> nodes = graphMapper.selectAllNodes();
        List<GraphEdge> edges = containmentEdges(nodes);
        if (includeRelations) {
            edges.addAll(graphMapper.selectAllRelations().stream().map(this::toGraphEdge).toList());
        }
        return new KnowledgeGraphView(nodes, edges);
    }

    public KnowledgeGraphView chapterGraph(int chapterId, boolean includeRelations) {
        if (chapterMapper.selectById(chapterId) == null) {
            throw new BusinessException(ErrorCode.CHAPTER_NOT_FOUND);
        }
        List<GraphNode> nodes = graphMapper.selectChapterNodes(chapterId);
        List<GraphEdge> edges = containmentEdges(nodes);
        if (includeRelations) {
            edges.addAll(graphMapper.selectChapterRelations(chapterId).stream().map(this::toGraphEdge).toList());
        }
        return new KnowledgeGraphView(nodes, edges);
    }

    public KnowledgePointView knowledgePoint(int id) {
        KnowledgePointView point = graphMapper.selectKnowledgePoint(id);
        if (point == null) throw new BusinessException(ErrorCode.KNOWLEDGE_POINT_NOT_FOUND);
        return point;
    }

    public CourseSlidesView courseSlides(int knowledgePointId) {
        knowledgePoint(knowledgePointId);
        List<CourseSlidesView.SourceFileSlides> sourceFiles = graphMapper.selectCourseSourcePages(knowledgePointId)
                .stream().collect(Collectors.groupingBy(org.bupt.kgraph.dto.CourseSourcePage::sourceFile,
                        LinkedHashMap::new, Collectors.mapping(org.bupt.kgraph.dto.CourseSourcePage::page,
                                Collectors.toList())))
                .entrySet().stream().map(entry -> new CourseSlidesView.SourceFileSlides(entry.getKey(), entry.getValue()))
                .toList();
        return new CourseSlidesView(sourceFiles);
    }

    public Path coursePptx(String sourceFile) {
        if (sourceFile == null || sourceFile.isBlank() || sourceFile.contains("/") || sourceFile.contains("\\")
                || (sourceFile.contains(".") && !sourceFile.toLowerCase().endsWith(".pptx"))) {
            throw new BusinessException(ErrorCode.COURSE_PPT_NOT_FOUND);
        }
        String filename = sourceFile.endsWith(".pptx") ? sourceFile : sourceFile + ".pptx";
        Path file = coursePptDirectory.resolve(filename).normalize();
        if (!file.startsWith(coursePptDirectory) || !Files.isRegularFile(file)) {
            throw new BusinessException(ErrorCode.COURSE_PPT_NOT_FOUND);
        }
        return file;
    }

    public KnowledgeRelationsView relations(int id) {
        knowledgePoint(id);
        return new KnowledgeRelationsView(
                graphMapper.selectPrerequisites(id),
                graphMapper.selectSuccessors(id),
                graphMapper.selectRelated(id));
    }

    public List<KnowledgePointView> search(String keyword, Integer chapterId) {
        return graphMapper.searchKnowledgePoints(keyword.trim(), chapterId);
    }

    public KnowledgeGraphView subgraph(int id, int depth) {
        knowledgePoint(id);
        LinkedHashSet<Integer> discovered = new LinkedHashSet<>();
        discovered.add(id);
        List<Integer> frontier = List.of(id);
        for (int level = 0; level < depth && !frontier.isEmpty() && discovered.size() < 500; level++) {
            List<Integer> next = graphMapper.selectAdjacentIds(frontier).stream()
                    .filter(idValue -> !discovered.contains(idValue))
                    .limit(500 - discovered.size())
                    .filter(discovered::add)
                    .toList();
            frontier = next;
        }
        List<Integer> ids = List.copyOf(discovered);
        List<KnowledgePointView> points = graphMapper.selectPointsByIds(ids);
        Map<String, GraphNode> nodes = new LinkedHashMap<>();
        for (KnowledgePointView point : points) {
            nodes.putIfAbsent("C:" + point.chapterId(), new GraphNode("C:" + point.chapterId(),
                    point.chapterName(), "CHAPTER", point.chapterId(), point.chapterName(), null, null));
            nodes.putIfAbsent("S:" + point.sectionId(), new GraphNode("S:" + point.sectionId(),
                    point.sectionName(), "SECTION", point.chapterId(), point.chapterName(),
                    point.sectionId(), point.sectionName()));
            nodes.put("K:" + point.id(), new GraphNode("K:" + point.id(), point.name(),
                    "KNOWLEDGE_POINT", point.chapterId(), point.chapterName(),
                    point.sectionId(), point.sectionName()));
        }
        List<GraphEdge> edges = containmentEdges(new ArrayList<>(nodes.values()));
        edges.addAll(graphMapper.selectRelationsBetween(ids).stream().map(this::toGraphEdge).toList());
        return new KnowledgeGraphView(List.copyOf(nodes.values()), edges);
    }

    private List<GraphEdge> containmentEdges(List<GraphNode> nodes) {
        Map<Integer, GraphNode> chapters = new LinkedHashMap<>();
        Map<Integer, GraphNode> sections = new LinkedHashMap<>();
        List<GraphEdge> edges = new ArrayList<>();
        for (GraphNode node : nodes) {
            if ("CHAPTER".equals(node.nodeType())) chapters.put(node.chapterId(), node);
            if ("SECTION".equals(node.nodeType())) sections.put(node.sectionId(), node);
        }
        for (GraphNode node : nodes) {
            if ("SECTION".equals(node.nodeType())) {
                GraphNode chapter = chapters.get(node.chapterId());
                if (chapter != null) edges.add(new GraphEdge("C:" + node.chapterId() + "-S:" + node.sectionId(),
                        chapter.id(), node.id(), "CONTAINS", null));
            } else if ("KNOWLEDGE_POINT".equals(node.nodeType())) {
                GraphNode section = sections.get(node.sectionId());
                if (section != null) edges.add(new GraphEdge("S:" + node.sectionId() + "-K:" + node.id().substring(2),
                        section.id(), node.id(), "CONTAINS", null));
            }
        }
        return edges;
    }

    private GraphEdge toGraphEdge(KnowledgeRelationEdge relation) {
        String edgeType = relation.relationType() == 0 ? "PREREQUISITE" : "RELATED";
        return new GraphEdge("R:" + relation.id(), "K:" + relation.sourceId(), "K:" + relation.targetId(),
                edgeType, relation.relationType());
    }
}
