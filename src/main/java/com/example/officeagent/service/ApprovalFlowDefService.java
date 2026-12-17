package com.example.officeagent.service;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 可视化审批流定义（JSON 节点），Agent 可按流程推进。
 */
@Service
public class ApprovalFlowDefService {

    private final Map<String, Map<String, Object>> flows = new ConcurrentHashMap<>();

    public ApprovalFlowDefService() {
        flows.put("expense-default", defaultExpenseFlow());
    }

    public List<Map<String, Object>> listFlows() {
        return new ArrayList<>(flows.values());
    }

    public Map<String, Object> get(String flowId) {
        return flows.get(flowId);
    }

    public Map<String, Object> save(String flowId, String name, List<Map<String, Object>> nodes) {
        String id = (flowId == null || flowId.isBlank())
                ? "flow-" + UUID.randomUUID().toString().substring(0, 8)
                : flowId.trim();
        Map<String, Object> flow = new LinkedHashMap<>();
        flow.put("id", id);
        flow.put("name", name == null ? id : name);
        flow.put("nodes", nodes == null ? List.of() : nodes);
        flows.put(id, flow);
        return flow;
    }

    public String advanceHint(String flowId, String currentNodeId) {
        Map<String, Object> flow = flows.getOrDefault(flowId, defaultExpenseFlow());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> nodes = (List<Map<String, Object>>) flow.get("nodes");
        if (nodes == null || nodes.isEmpty()) {
            return "流程无节点。";
        }
        int idx = 0;
        if (currentNodeId != null) {
            for (int i = 0; i < nodes.size(); i++) {
                if (currentNodeId.equals(nodes.get(i).get("id"))) {
                    idx = i + 1;
                    break;
                }
            }
        }
        if (idx >= nodes.size()) {
            return "流程「" + flow.get("name") + "」已结束。";
        }
        Map<String, Object> next = nodes.get(idx);
        return "【审批流推进】流程=" + flow.get("name") + " → 下一节点「"
                + next.get("name") + "」（类型 " + next.get("type")
                + "，角色 " + next.get("role") + "）。建议调用 submitApprovalDraft / decideApproval。";
    }

    public String listText() {
        StringBuilder sb = new StringBuilder("【审批流定义】\n");
        for (Map<String, Object> f : listFlows()) {
            sb.append("- ").append(f.get("id")).append(" · ").append(f.get("name"));
            @SuppressWarnings("unchecked")
            List<?> nodes = (List<?>) f.get("nodes");
            sb.append("（").append(nodes == null ? 0 : nodes.size()).append(" 节点）\n");
        }
        sb.append("可在 /flow-editor 拖拽编辑。");
        return sb.toString().trim();
    }

    private Map<String, Object> defaultExpenseFlow() {
        List<Map<String, Object>> nodes = new ArrayList<>();
        nodes.add(node("n1", "起草", "START", "EMPLOYEE"));
        nodes.add(node("n2", "部门经理审批", "APPROVE", "MANAGER"));
        nodes.add(node("n3", "财务复核", "APPROVE", "FINANCE"));
        nodes.add(node("n4", "归档", "END", "SYSTEM"));
        Map<String, Object> flow = new LinkedHashMap<>();
        flow.put("id", "expense-default");
        flow.put("name", "报销标准流");
        flow.put("nodes", nodes);
        return flow;
    }

    private static Map<String, Object> node(String id, String name, String type, String role) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("name", name);
        m.put("type", type);
        m.put("role", role);
        return m;
    }
}
