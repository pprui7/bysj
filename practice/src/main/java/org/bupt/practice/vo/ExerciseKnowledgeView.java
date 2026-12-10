package org.bupt.practice.vo;

public record ExerciseKnowledgeView(
        Integer chapterNo, String chapterName,
        Integer sectionId, String sectionName,
        Integer knowledgePointId, String knowledgePointName) {
}
