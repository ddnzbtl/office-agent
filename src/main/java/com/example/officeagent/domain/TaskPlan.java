package com.example.officeagent.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * 显式任务计划卡（课件第四章：Plan-and-Execute 可视化落地）。
 *
 * <p>由 {@code TaskPlanService} 生成，经 SSE {@code plan} 推到前端，并注入本轮 Prompt。
 * 字段含义：
 * <ul>
 *   <li>{@code goal} — 本轮目标摘要（通常截自用户原话）</li>
 *   <li>{@code steps} — 有序可读步骤，如 {@code querySalesData：按月份取数}</li>
 *   <li>{@code strategy} — {@code ReAct}（预期调工具）或 {@code Direct}（直答）</li>
 * </ul>
 */
public class TaskPlan {

    /** 目标摘要，展示在计划卡标题区 */
    private String goal;
    /** 有序步骤文案（工具名：说明） */
    private List<String> steps = new ArrayList<>();
    /** 规划策略：ReAct / Direct */
    private String strategy;

    public TaskPlan() {
    }

    public TaskPlan(String goal, List<String> steps, String strategy) {
        this.goal = goal;
        this.steps = steps == null ? new ArrayList<>() : new ArrayList<>(steps);
        this.strategy = strategy;
    }

    public String getGoal() { return goal; }
    public void setGoal(String goal) { this.goal = goal; }
    public List<String> getSteps() { return steps; }
    public void setSteps(List<String> steps) {
        this.steps = steps == null ? new ArrayList<>() : steps;
    }
    public String getStrategy() { return strategy; }
    public void setStrategy(String strategy) { this.strategy = strategy; }
}
