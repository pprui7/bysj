package org.bupt.kgraph.dto;

import java.util.List;

public record KnowledgeGraphView(List<GraphNode> nodes, List<GraphEdge> edges) {
}
