package com.example.officeagent.service;

import com.example.officeagent.domain.TaskPlan;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 显式任务规划器（课件第四章 §4.2：任务拆解）。
 *
 * <p><b>定位</b>：在模型真正选 Tool 之前，先用关键词启发式生成「可读计划卡」。
 * 这不是死板工作流引擎——步骤只是软引导，注入 Prompt 后仍由 Spring AI ReAct 决定实际 Action。
 *
 * <p><b>策略字段</b>：
 * <ul>
 *   <li>{@code ReAct}：匹配到业务关键词，预期会走工具调用</li>
 *   <li>{@code Direct}：无匹配，提示直接答复（闲聊/看图说明等）</li>
 * </ul>
 *
 * <p><b>与评测的关系</b>：{@link #expectedTools(TaskPlan)} 从步骤文案抽出工具名，
 * 供 50 案评测对齐「计划里写了啥 / 实际调了啥」。
 */
@Service
public class TaskPlanService {

    /**
     * 根据用户指令启发式生成显式任务计划。
     *
     * @param userMessage 用户自然语言指令（如王牌口令「查销售 + 汇报 + 发给总监」）
     * @return goal（目标摘要）+ steps（有序可读步骤）+ strategy（ReAct / Direct）
     */
    public TaskPlan plan(String userMessage) {
        String msg = userMessage == null ? "" : userMessage.trim();
        // LinkedHashSet：保序 + 去重，避免「销售+PPT」重复塞两次同类步骤
        Set<String> steps = new LinkedHashSet<>();
        String strategy = "ReAct";

        // —— 指标口径（必须先解释，防止胡编公式）——
        if (containsAny(msg, "毛利率", "怎么算", "口径", "指标释义")) {
            steps.add("explainMetric：先讲清指标口径");
        }

        // —— 制度 / FAQ 知识库 ——
        if (containsAny(msg, "制度", "请假", "采购", "出差", "FAQ", "需要哪些")
                || (containsAny(msg, "报销") && !containsAny(msg, "审批草稿", "审批"))) {
            steps.add("knowledgeSearch：检索企业制度知识库");
        }

        // —— 数据智能：异常雷达 / What-if ——
        if (containsAny(msg, "异常", "雷达", "掉量", "流失", "预警")) {
            steps.add("runAnomalyRadar：扫描异常并可选推送");
        }
        if (containsAny(msg, "what-if", "whatif", "再涨", "模拟", "涨 10", "涨10")) {
            steps.add("whatIfSimulate：区域涨跌 What-if 模拟");
        }

        // —— 销售取数（王牌链路第一步常落在这里）——
        if (containsAny(msg, "趋势", "近几个月", "最近几个月")) {
            steps.add("querySalesTrend：查询近几个月销售趋势");
        }
        if (containsAny(msg, "top", "Top", "销量榜", "Top 产品", "top产品")) {
            steps.add("queryTopProducts：查询销量 Top 产品");
        }
        if (containsAny(msg, "销售", "业绩", "订单", "区域", "本月", "华东", "华北", "华南", "同比", "环比")) {
            if (!containsAny(msg, "毛利率怎么算", "趋势", "top", "Top")) {
                steps.add("querySalesData：按月份/区域取真实销售数据");
            } else if (containsAny(msg, "查", "多少", "汇总", "业绩", "金额") && !containsAny(msg, "趋势", "Top", "top")) {
                steps.add("querySalesData：按月份/区域取真实销售数据");
            }
        }

        // —— 产物：对比 PPT / 文生图 / 看图 / 汇报包 / 通用 PPT ——
        if (containsAny(msg, "标红", "标绿")
                || (containsAny(msg, "对比") && containsAny(msg, "ppt", "PPT", "上月", "销售"))) {
            steps.add("generateCompareSalesPptx：生成本月 vs 上月对比 PPT");
        }
        if (containsAny(msg, "画一张", "画一幅", "文生图", "生成图片", "生成一张图", "做张配图", "生成配图")
                || (containsAny(msg, "生成") && containsAny(msg, "插图", "封面图", "海报"))) {
            steps.add("generateAiImage：按描述文生图");
        }
        if (containsAny(msg, "这张图", "图片里", "图中", "看图", "识别图片", "上传的图", "画面里")
                || containsAny(msg, "askAboutImage", "视觉识别结果")) {
            steps.add("askAboutImage：视觉理解/追问已上传图片");
        }
        if (containsAny(msg, "汇报包", "一键")) {
            steps.add("generateReportPack：一键生成 MD+PPT+图表+邮件草稿");
        } else if (containsAny(msg, "ppt", "PPT", "幻灯片", "演示文稿")) {
            // 销售场景走数据 PPT；培训/方案等走「按描述生成」通用 PPT
            if (containsAny(msg, "销售", "业绩", "本月", "区域", "对比")) {
                steps.add("generateSalesPptx：基于销售数据生成汇报 PPT");
            } else if (containsAny(msg, "培训", "大纲", "入职", "方案", "介绍", "关于", "描述", "做一份", "做一个")) {
                steps.add("generatePptFromDescription：按自然语言描述生成通用 PPT");
            } else if (containsAny(msg, "汇报材料") && containsAny(msg, "销售", "业绩")) {
                steps.add("generateSalesPptx：基于销售数据生成汇报 PPT");
            } else {
                steps.add("generatePptFromDescription：按自然语言描述生成通用 PPT");
            }
        } else if (containsAny(msg, "汇报材料") && containsAny(msg, "销售", "业绩")) {
            steps.add("generateSalesPptx：基于销售数据生成汇报 PPT");
        }
        if (containsAny(msg, "图表", "柱状", "趋势图") && !containsAny(msg, "画一张", "文生图", "生成图片")) {
            steps.add("generateSalesChartImage：生成本地图表 PNG");
        }
        if (containsAny(msg, "markdown", "落库", "Markdown")
                || (containsAny(msg, "生成") && containsAny(msg, "汇报", "报告")
                && !containsAny(msg, "汇报包", "PPT", "ppt", "润色"))) {
            // 第四章 §4.3.2：汇报做成 Tool，便于单测与审计落库
            steps.add("generateSalesReport：生成 Markdown 汇报并落库");
        }

        // —— 触达：通讯录 → 邮件 / 飞书（王牌链路后半段）——
        if (containsAny(msg, "邮箱", "通讯录", "查一下") && containsAny(msg, "邮箱", "联系方式", "总监", "李明", "王芳")) {
            steps.add("resolveContact：解析收件人通讯录");
        }
        if (containsAny(msg, "邮件", "发邮件", "邮箱发给") || (containsAny(msg, "发给") && containsAny(msg, "邮件", "业绩", "汇报"))) {
            if (!steps.stream().anyMatch(s -> s.startsWith("resolveContact"))) {
                steps.add("resolveContact：解析收件人通讯录");
            }
            steps.add("sendEmail：二次确认后发送（confirm=true）");
        } else if (containsAny(msg, "发给") && containsAny(msg, "总监") && containsAny(msg, "邮件", "发")) {
            if (!steps.stream().anyMatch(s -> s.startsWith("resolveContact"))) {
                steps.add("resolveContact：解析收件人通讯录");
            }
            steps.add("sendEmail：二次确认后发送（confirm=true）");
        }
        if (containsAny(msg, "飞书", "消息")) {
            steps.add("resolveContact：解析飞书收件人");
            steps.add("sendFeishuMessage：确认后发送飞书消息");
        }

        // —— 日程 / 待办 / 审批 / 工作区 / 剧本 / 跨系统 / 润色 / 治理 ——
        if (containsAny(msg, "日程", "会议", "约个")) {
            steps.add("listCalendar / createEvent：查询或创建日程");
        }
        if (containsAny(msg, "列出", "我的待办", "待办任务") && containsAny(msg, "待办", "任务")) {
            steps.add("listOfficeTasks：列出办公待办");
        } else if (containsAny(msg, "待办", "分配给", "Action Item", "催办", "建一个待办")) {
            steps.add("createOfficeTask：创建办公待办");
        }
        if (containsAny(msg, "审批", "报销单", "请假单")) {
            steps.add("submitApprovalDraft：创建审批草稿（PENDING）");
        }
        if (containsAny(msg, "工作区", "固定")) {
            steps.add("setSessionWorkspace：固定会话主题上下文");
        }
        if (containsAny(msg, "剧本", "经营会")) {
            steps.add("getScenarioPlaybook：加载场景剧本步骤");
        }
        if (containsAny(msg, "ERP", "CRM", "考勤", "跨系统")) {
            steps.add("queryCrossSystem：查询模拟 ERP/CRM/考勤");
        }
        if (containsAny(msg, "润色", "话术", "对上汇报口径")) {
            steps.add("polishContent：长文润色/口径转换");
        }
        if (containsAny(msg, "审计", "回放", "requestId", "黑匣子")) {
            steps.add("replayAudit：按 requestId 回放工具轨迹");
        }
        if (containsAny(msg, "合规", "身份证", "脱敏", "扫描这段")) {
            steps.add("scanCompliance：合规/脱敏扫描");
        }
        if (containsAny(msg, "权限", "沙箱", "能看")) {
            steps.add("explainDataScope：说明当前数据权限沙箱");
        }
        if (containsAny(msg, "入职", "第 1 天", "第1天", "onboarding")) {
            steps.add("onboardingDayPlan：生成入职日计划");
        }
        if (containsAny(msg, "diff", "新旧版本", "制度对比", "对比报销制度")) {
            steps.add("diffPolicy：制度版本 diff");
        }

        // 无关键词命中 → Direct 直答；有命中则追加「整合」收尾步（对应 4.2.2 面向人说话）
        if (steps.isEmpty()) {
            steps.add("理解指令并直接答复（必要时再选工具）");
            strategy = "Direct";
        } else {
            steps.add("校验工具结果 → 中文汇总关键结论与下载链接");
        }

        // goal 截短，方便计划卡标题与评测展示
        String goal = msg.length() > 60 ? msg.substring(0, 60) + "…" : msg;
        return new TaskPlan(goal, new ArrayList<>(steps), strategy);
    }

    /**
     * 从计划步骤文案抽出期望工具名（评测对齐用）。
     * <p>步骤格式约定：{@code toolName：中文说明}；复合步可用 {@code a / b：说明}。
     */
    public List<String> expectedTools(TaskPlan plan) {
        List<String> tools = new ArrayList<>();
        if (plan == null || plan.getSteps() == null) return tools;
        for (String s : plan.getSteps()) {
            int idx = s.indexOf('：');
            if (idx < 0) idx = s.indexOf(':');
            String head = idx > 0 ? s.substring(0, idx) : s;
            if (head.contains("/")) {
                for (String p : head.split("/")) {
                    String t = p.trim();
                    if (looksLikeTool(t)) tools.add(t);
                }
            } else if (looksLikeTool(head.trim())) {
                tools.add(head.trim());
            }
        }
        return tools;
    }

    /** 形如 camelCase、首字母小写的标识才视为工具名（过滤「理解指令并直接答复」这类说明句）。 */
    private static boolean looksLikeTool(String t) {
        if (!StringUtils.hasText(t) || t.length() < 4) return false;
        return Character.isLowerCase(t.charAt(0)) && !t.contains(" ");
    }

    /** 大小写不敏感的关键词命中（中英文混写指令都可）。 */
    private static boolean containsAny(String msg, String... keys) {
        String m = msg.toLowerCase(Locale.ROOT);
        for (String k : keys) {
            if (m.contains(k.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }
}
