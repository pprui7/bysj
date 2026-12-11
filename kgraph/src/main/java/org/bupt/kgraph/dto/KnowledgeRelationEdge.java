package org.bupt.kgraph.dto;

public record KnowledgeRelationEdge(Long id, Integer sourceId, Integer targetId, Integer relationType) {
}
