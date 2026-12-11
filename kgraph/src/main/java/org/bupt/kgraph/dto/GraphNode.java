package org.bupt.kgraph.dto;

public record GraphNode(
        String id,
        String name,
        String nodeType,
        Integer chapterId,
        String chapterName,
        Integer sectionId,
        String sectionName) {
}
