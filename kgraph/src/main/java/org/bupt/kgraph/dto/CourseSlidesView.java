package org.bupt.kgraph.dto;

import java.util.List;

public record CourseSlidesView(
        List<SourceFileSlides> sourceFiles) {
    public record SourceFileSlides(
            String sourceFile,
            List<Integer> pages) {
    }
}
