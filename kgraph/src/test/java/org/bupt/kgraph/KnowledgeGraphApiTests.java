package org.bupt.kgraph;

import org.bupt.kgraph.dto.KnowledgeGraphView;
import org.bupt.kgraph.dto.KnowledgeRelationsView;
import org.bupt.kgraph.service.KnowledgeGraphService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class KnowledgeGraphApiTests {
    @Autowired JdbcTemplate jdbc;
    @Autowired KnowledgeGraphService service;

    @BeforeEach
    void seed() {
        jdbc.update("DELETE FROM cskg.knowledge_point_relation");
        jdbc.update("DELETE FROM cskg.course_chunks");
        jdbc.update("DELETE FROM cskg.knowledge_point");
        jdbc.update("DELETE FROM cskg.section");
        jdbc.update("DELETE FROM cskg.chapter");
        jdbc.update("INSERT INTO cskg.chapter (id, chapter_name) VALUES (1, '计算基础')");
        jdbc.update("INSERT INTO cskg.chapter (id, chapter_name) VALUES (2, '数据处理')");
        jdbc.update("INSERT INTO cskg.section (id, chapter_id, section_name) VALUES (11, 1, '程序设计基础'), (21, 2, '数据结构')");
        jdbc.update("INSERT INTO cskg.knowledge_point (id, chapter_id, section_id, knowledge_point_name) VALUES (101, 1, 11, '变量'), (102, 1, 11, '数据类型'), (201, 2, 21, '数组')");
        jdbc.update("INSERT INTO cskg.knowledge_point_relation (type, source_id, target_id) VALUES (0, 101, 102), (1, 101, 102), (0, 102, 201)");
        jdbc.update("INSERT INTO cskg.course_chunks (id, chapter, section, knowledge_point, page, source_file, chapter_id, section_id, knowledge_point_id) VALUES (1, '计算基础', '程序设计基础', '变量', 4, '第1章 计算与计算思维', 1, 11, 101), (2, '计算基础', '程序设计基础', '变量', 7, '第1章 计算与计算思维', 1, 11, 101), (3, '计算基础', '程序设计基础', '变量', 3, '第4章 网络化思维', 1, 11, 101), (4, '计算基础', '程序设计基础', '变量', 8, '第4章 网络化思维', 1, 11, 101), (5, '计算基础', '程序设计基础', '数据类型', 4, '第1章 计算与计算思维', 1, 11, 102)");
    }

    @Test
    void allGraphIncludesEveryChapterAndCrossChapterRelations() {
        KnowledgeGraphView graph = service.allGraph(true);
        assertEquals(7, graph.nodes().size());
        assertEquals(8, graph.edges().size());
        assertTrue(graph.edges().stream().anyMatch(edge -> edge.source().equals("K:102")
                && edge.target().equals("K:201") && edge.edgeType().equals("PREREQUISITE")));
    }

    @Test
    void chapterGraphContainsHierarchyAndKnowledgeRelations() {
        KnowledgeGraphView graph = service.chapterGraph(1, true);
        assertEquals(4, graph.nodes().size());
        assertEquals(5, graph.edges().size());
        assertTrue(graph.edges().stream().anyMatch(edge -> edge.edgeType().equals("PREREQUISITE")));
        assertTrue(graph.edges().stream().anyMatch(edge -> edge.edgeType().equals("RELATED")));
    }

    @Test
    void nodeRelationsExposePrerequisiteDirectionAndUndirectedRelatedNode() {
        KnowledgeRelationsView relations = service.relations(102);
        assertEquals(101, relations.prerequisites().getFirst().id());
        assertEquals(101, relations.related().getFirst().id());
    }

    @Test
    void searchFindsKnowledgePointsByNameAndChapter() {
        var results = service.search("数据", 1);
        assertEquals(1, results.size());
        assertEquals(102, results.getFirst().id());
    }

    @Test
    void subgraphStopsAtRequestedDepth() {
        KnowledgeGraphView graph = service.subgraph(101, 1);
        assertEquals(2, graph.nodes().stream().filter(node -> node.nodeType().equals("KNOWLEDGE_POINT")).count());
        assertEquals(3, graph.edges().stream().filter(edge -> edge.edgeType().equals("CONTAINS")).count());
    }

    @Test
    void courseSlidesReturnDistinctPagesForKnowledgePoint() {
        var slides = service.courseSlides(101);
        assertEquals(2, slides.sourceFiles().size());
        assertEquals("第1章 计算与计算思维", slides.sourceFiles().getFirst().sourceFile());
        assertEquals(java.util.List.of(4, 7), slides.sourceFiles().getFirst().pages());
        assertEquals("第4章 网络化思维", slides.sourceFiles().get(1).sourceFile());
        assertEquals(java.util.List.of(3, 8), slides.sourceFiles().get(1).pages());
    }
}
