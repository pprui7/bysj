package org.bupt.kgraph.mapper;

import org.apache.ibatis.annotations.Param;
import org.bupt.kgraph.dto.GraphNode;
import org.bupt.kgraph.dto.KnowledgePointView;
import org.bupt.kgraph.dto.KnowledgeRelationEdge;
import org.bupt.kgraph.dto.CourseSourcePage;

import java.util.List;

public interface KnowledgeGraphMapper {
    List<GraphNode> selectAllNodes();
    List<KnowledgeRelationEdge> selectAllRelations();
    List<GraphNode> selectChapterNodes(@Param("chapterId") int chapterId);
    List<KnowledgeRelationEdge> selectChapterRelations(@Param("chapterId") int chapterId);
    KnowledgePointView selectKnowledgePoint(@Param("id") int id);
    List<CourseSourcePage> selectCourseSourcePages(@Param("knowledgePointId") int knowledgePointId);
    List<KnowledgePointView> selectPrerequisites(@Param("id") int id);
    List<KnowledgePointView> selectSuccessors(@Param("id") int id);
    List<KnowledgePointView> selectRelated(@Param("id") int id);
    List<KnowledgePointView> searchKnowledgePoints(@Param("keyword") String keyword,
                                                  @Param("chapterId") Integer chapterId);
    List<Integer> selectAdjacentIds(@Param("ids") List<Integer> ids);
    List<KnowledgePointView> selectPointsByIds(@Param("ids") List<Integer> ids);
    List<KnowledgeRelationEdge> selectRelationsBetween(@Param("ids") List<Integer> ids);
}
