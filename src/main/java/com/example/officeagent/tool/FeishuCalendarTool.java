package com.example.officeagent.tool;

import com.example.officeagent.agent.RequestContext;
import com.example.officeagent.agent.StepLogContext;
import com.example.officeagent.config.OfficeAgentProperties;
import com.example.officeagent.domain.Models.CalendarEventView;
import com.example.officeagent.domain.Models.Employee;
import com.example.officeagent.integration.feishu.FeishuOpenApiClient;
import com.example.officeagent.repository.OfficeRepository;
import com.example.officeagent.service.ContactDirectoryService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
public class FeishuCalendarTool {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter MINUTE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private final OfficeRepository repository;
    private final ContactDirectoryService contactDirectoryService;
    private final OfficeAgentProperties properties;
    private final FeishuOpenApiClient feishuOpenApiClient;

    public FeishuCalendarTool(OfficeRepository repository,
                              ContactDirectoryService contactDirectoryService,
                              OfficeAgentProperties properties,
                              FeishuOpenApiClient feishuOpenApiClient) {
        this.repository = repository;
        this.contactDirectoryService = contactDirectoryService;
        this.properties = properties;
        this.feishuOpenApiClient = feishuOpenApiClient;
    }

    /**
     * 查询指定日期范围内的企业日程（本地 + 可选飞书远端）。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 包装后调用 doList</li>
     *   <li>解析起止日期，从 OfficeRepository 拉取本地日程并格式化</li>
     *   <li>若飞书真实 API 就绪且配置了 calendar-id，追加远端日程列表</li>
     * </ol>
     */
    @Tool(description = "查询指定日期范围内的企业日程。优先合并本地日历库；飞书真实 API 就绪且配置 calendar-id 时会拉取远端日程并标注。")
    public String listCalendar(
            @ToolParam(description = "开始日期 yyyy-MM-dd") String startDate,
            @ToolParam(description = "结束日期 yyyy-MM-dd") String endDate) {
        return StepLogContext.run("listCalendar", startDate + "~" + endDate, () -> doList(startDate, endDate));
    }

    /**
     * 创建日程并可选同步至飞书日历。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 包装后调用 doCreate</li>
     *   <li>校验时间格式与先后关系，检测冲突并解析组织者</li>
     *   <li>写入本地日历库；API 就绪时同步创建飞书事件并回写 event_id</li>
     * </ol>
     */
    @Tool(description = "创建日程：始终写入本地日历库；若飞书真实 API 就绪且配置了 calendar-id，会同步创建飞书事件。")
    public String createEvent(
            @ToolParam(description = "会议主题") String title,
            @ToolParam(description = "开始时间 yyyy-MM-dd HH:mm") String startTime,
            @ToolParam(description = "结束时间 yyyy-MM-dd HH:mm") String endTime,
            @ToolParam(description = "参与人，逗号分隔") String attendees,
            @ToolParam(description = "组织者姓名，可空") String organizer) {
        return StepLogContext.run("createEvent", title + "@" + startTime,
                () -> doCreate(title, startTime, endTime, attendees, organizer));
    }

    /**
     * 列出本地与飞书日历事件的核心实现。
     * <p>核心流程：
     * <ol>
     *   <li>解析 yyyy-MM-dd 起止日期，查询本地 CalendarEventView 列表</li>
     *   <li>拼接【日程-本地】段落；无记录时标注「无本地日程」</li>
     *   <li>飞书 API 可用时换算 epoch 秒拉取远端事件，失败则附加错误说明</li>
     * </ol>
     */
    private String doList(String startDate, String endDate) {
        try {
            LocalDate start = LocalDate.parse(startDate, DAY);
            LocalDate end = LocalDate.parse(endDate, DAY);
            List<CalendarEventView> events = repository.listEvents(
                    start.atStartOfDay(), end.plusDays(1).atStartOfDay());
            StringBuilder sb = new StringBuilder("【日程-本地】").append(startDate).append(" ~ ").append(endDate);
            if (events.isEmpty()) {
                sb.append(" 无本地日程\n");
            } else {
                sb.append(" 共 ").append(events.size()).append(" 条\n");
                for (CalendarEventView e : events) {
                    sb.append("- ").append(e.startTime().format(MINUTE)).append(" ~ ")
                            .append(e.endTime().format(MINUTE))
                            .append(" | ").append(e.title())
                            .append(" | 组织人=").append(e.organizerName())
                            .append(" | 参与=").append(e.attendees())
                            .append(" | 地点=").append(e.location()).append("\n");
                }
            }

            if (feishuOpenApiClient.isRealApiReady()
                    && properties.getFeishu().getCalendarId() != null
                    && !properties.getFeishu().getCalendarId().isBlank()) {
                try {
                    long startSec = start.atStartOfDay(ZONE).toEpochSecond();
                    long endSec = end.plusDays(1).atStartOfDay(ZONE).toEpochSecond();
                    List<Map<String, String>> remote = feishuOpenApiClient.listCalendarEvents(startSec, endSec);
                    sb.append("【日程-飞书】共 ").append(remote.size()).append(" 条\n");
                    for (Map<String, String> r : remote) {
                        sb.append("- eventId=").append(r.get("eventId"))
                                .append(" | ").append(r.get("summary"))
                                .append(" | start=").append(r.get("start"))
                                .append(" | end=").append(r.get("end")).append("\n");
                    }
                } catch (Exception ex) {
                    sb.append("【日程-飞书】拉取失败：").append(ex.getMessage()).append("\n");
                }
            } else {
                sb.append("（飞书日历未启用真实同步：mock 或未配置 calendar-id）");
            }
            return sb.toString().trim();
        } catch (Exception e) {
            return "日期格式错误，请使用 yyyy-MM-dd：" + e.getMessage();
        }
    }

    /**
     * 创建日程并同步飞书的核心实现。
     * <p>核心流程：
     * <ol>
     *   <li>解析 yyyy-MM-dd HH:mm 起止时间，校验结束晚于开始</li>
     *   <li>查询时段冲突、解析组织者 ID，insertEvent 写入本地库</li>
     *   <li>飞书 API 就绪时 createCalendarEvent 并 updateEventFeishuId；返回创建结果与冲突警告</li>
     * </ol>
     */
    private String doCreate(String title, String startTime, String endTime, String attendees, String organizer) {
        try {
            LocalDateTime start = LocalDateTime.parse(startTime, MINUTE);
            LocalDateTime end = LocalDateTime.parse(endTime, MINUTE);
            if (!end.isAfter(start)) {
                return "结束时间必须晚于开始时间。";
            }
            List<CalendarEventView> conflicts = repository.listEvents(start, end);
            String organizerName = (organizer == null || organizer.isBlank()) ? "张总监" : organizer;
            Optional<Employee> org = contactDirectoryService.resolve(organizerName);
            long orgId = org.map(Employee::id).orElse(1L);

            String warn = conflicts.isEmpty() ? "" :
                    "警告：与 " + conflicts.size() + " 条已有日程冲突（例如「" + conflicts.get(0).title() + "」）。";

            long id = repository.insertEvent(title, start, end, orgId,
                    attendees == null ? "" : attendees, "线上飞书");

            String remote = "";
            if (feishuOpenApiClient.isRealApiReady()
                    && properties.getFeishu().getCalendarId() != null
                    && !properties.getFeishu().getCalendarId().isBlank()) {
                try {
                    String eventId = feishuOpenApiClient.createCalendarEvent(
                            title,
                            start.atZone(ZONE).toInstant().toString(),
                            end.atZone(ZONE).toInstant().toString(),
                            "attendees=" + attendees);
                    repository.updateEventFeishuId(id, eventId);
                    remote = " 飞书 event_id=" + eventId + "。";
                } catch (Exception ex) {
                    remote = " 飞书同步失败（本地已建）：" + ex.getMessage() + "。";
                }
            } else if (!properties.getFeishu().isMockEnabled()) {
                remote = " 未配置 calendar-id，仅完成本地创建。";
            }

            return (feishuOpenApiClient.isRealApiReady() ? "" : "【Mock】")
                    + "已创建日程 #" + id + "：" + title + " @ " + startTime + " ~ " + endTime
                    + "，组织人=" + org.map(Employee::name).orElse(organizerName)
                    + "，参与人=" + attendees + "。" + warn + remote
                    + " session=" + RequestContext.sessionId();
        } catch (Exception e) {
            return "创建日程失败，请检查时间格式 yyyy-MM-dd HH:mm：" + e.getMessage();
        }
    }
}
