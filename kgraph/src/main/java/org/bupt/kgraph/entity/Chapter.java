package org.bupt.kgraph.entity;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName(value = "chapter", schema = "cskg")
public class Chapter {
    @TableId
    private Integer id;
    private String chapterName;

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public String getChapterName() { return chapterName; }
    public void setChapterName(String chapterName) { this.chapterName = chapterName; }
}
