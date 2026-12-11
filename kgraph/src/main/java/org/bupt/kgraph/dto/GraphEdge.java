package org.bupt.kgraph.dto;

public record GraphEdge(
        String id,
        String source,
        String target,
        String edgeType,
        Integer relationType) {
}
