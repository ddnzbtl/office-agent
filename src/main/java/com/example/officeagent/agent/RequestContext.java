package com.example.officeagent.agent;

/**
 * 单次请求上下文（课件第四章多步任务：让 Tool 知道「现在是哪个会话/请求/人」）。
 *
 * <p>Tool 发邮件、写审计、落产物时需要 sessionId / requestId / userEmpNo，
 * 但不能把这些塞进每个 Tool 方法参数（会污染 @Tool 签名）。
 * 因此在进入 Agent 轮次时写入 ThreadLocal，Tool 内用静态方法读取。
 */
public final class RequestContext {

    private static final ThreadLocal<String> SESSION = new ThreadLocal<>();
    private static final ThreadLocal<String> REQUEST = new ThreadLocal<>();
    private static final ThreadLocal<String> USER = new ThreadLocal<>();

    private RequestContext() {
    }

    /**
     * 绑定当前请求的会话、请求与用户工号到 ThreadLocal。
     * <p>核心流程：
     * <ol>
     *   <li>将 sessionId 写入 SESSION</li>
     *   <li>将 requestId 写入 REQUEST</li>
     *   <li>将 userEmpNo 写入 USER</li>
     * </ol>
     */
    public static void set(String sessionId, String requestId, String userEmpNo) {
        SESSION.set(sessionId);
        REQUEST.set(requestId);
        USER.set(userEmpNo);
    }

    /**
     * 获取当前请求绑定的会话 ID，供 Tool 关联 outbound 等操作。
     * <p>核心流程：
     * <ol>
     *   <li>从 SESSION ThreadLocal 读取值</li>
     *   <li>未绑定时返回 null</li>
     * </ol>
     */
    public static String sessionId() {
        return SESSION.get();
    }

    /**
     * 获取当前请求的唯一 requestId，用于审计与追踪。
     * <p>核心流程：
     * <ol>
     *   <li>从 REQUEST ThreadLocal 读取值</li>
     *   <li>未绑定时返回 null</li>
     * </ol>
     */
    public static String requestId() {
        return REQUEST.get();
    }

    /**
     * 获取当前请求的用户工号，用于权限与数据沙箱。
     * <p>核心流程：
     * <ol>
     *   <li>从 USER ThreadLocal 读取值</li>
     *   <li>未绑定时返回 null</li>
     * </ol>
     */
    public static String userEmpNo() {
        return USER.get();
    }

    /**
     * 清除当前线程的请求上下文，防止 ThreadLocal 泄漏。
     * <p>核心流程：
     * <ol>
     *   <li>依次 remove SESSION、REQUEST、USER</li>
     * </ol>
     */
    public static void clear() {
        SESSION.remove();
        REQUEST.remove();
        USER.remove();
    }
}
