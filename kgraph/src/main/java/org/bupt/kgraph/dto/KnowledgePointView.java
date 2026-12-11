package org.bupt.kgraph.dto;

public record KnowledgePointView(
        Integer id,
        String name,
        Integer chapterId,
        String chapterName,
        Integer sectionId,
        String sectionName) {
}
