package com.example.officeagent.domain;

/**
 * 知识库引用片段，供前端展示溯源。
 */
public class Citation {

    private int index;
    private String source;
    private double score;
    private String excerpt;

    public Citation() {
    }

    public Citation(int index, String source, double score, String excerpt) {
        this.index = index;
        this.source = source;
        this.score = score;
        this.excerpt = excerpt;
    }

    public int getIndex() { return index; }
    public void setIndex(int index) { this.index = index; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public double getScore() { return score; }
    public void setScore(double score) { this.score = score; }
    public String getExcerpt() { return excerpt; }
    public void setExcerpt(String excerpt) { this.excerpt = excerpt; }
}
