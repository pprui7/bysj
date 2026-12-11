package org.bupt.kgraph.dto;

import java.util.List;

public record KnowledgeRelationsView(
        List<KnowledgePointView> prerequisites,
        List<KnowledgePointView> successors,
        List<KnowledgePointView> related) {
}
