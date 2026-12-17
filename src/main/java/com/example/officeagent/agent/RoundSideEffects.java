package com.example.officeagent.agent;

import com.example.officeagent.domain.ArtifactAttachment;
import com.example.officeagent.domain.Citation;
import com.example.officeagent.domain.InlineCard;
import com.example.officeagent.domain.PendingWriteAction;
import com.example.officeagent.domain.ThinkingPhase;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 单轮对话的「副作用」收集器（课件第四章：结果整合的附属产物）。
 *
 * <p>Tool 在执行过程中除了返回给模型的 Observation 文本外，还会往这里塞：
 * 待确认写操作、知识库引用、附件、内联卡片、思考链节点。
 * 轮末由 {@code OfficeAgentService} 读出并挂到 {@code AgentResponse}，供前端分区展示。
 *
 * <p>与 {@link StepLogContext} 一样使用 ThreadLocal，请求结束必须 {@link #clear()}。
 */
public final class RoundSideEffects {

    private static final ThreadLocal<List<PendingWriteAction>> PENDING = ThreadLocal.withInitial(ArrayList::new);
    private static final ThreadLocal<List<Citation>> CITATIONS = ThreadLocal.withInitial(ArrayList::new);
    private static final ThreadLocal<List<ArtifactAttachment>> ATTACHMENTS = ThreadLocal.withInitial(ArrayList::new);
    private static final ThreadLocal<List<InlineCard>> CARDS = ThreadLocal.withInitial(ArrayList::new);
    private static final ThreadLocal<List<ThinkingPhase>> THINKING = ThreadLocal.withInitial(ArrayList::new);

    private RoundSideEffects() {
    }

    /**
     * 初始化当前线程的轮次副作用容器，为新一轮对话清空各列表。
     * <p>核心流程：
     * <ol>
     *   <li>为 PENDING、CITATIONS、ATTACHMENTS、CARDS、THINKING 各创建空 ArrayList</li>
     *   <li>分别 set 到对应 ThreadLocal</li>
     * </ol>
     */
    public static void start() {
        PENDING.set(new ArrayList<>());
        CITATIONS.set(new ArrayList<>());
        ATTACHMENTS.set(new ArrayList<>());
        CARDS.set(new ArrayList<>());
        THINKING.set(new ArrayList<>());
    }

    /**
     * 登记一条待用户确认的写操作（如发邮件、审批等）。
     * <p>核心流程：
     * <ol>
     *   <li>获取当前线程 PENDING 列表</li>
     *   <li>将 PendingWriteAction 追加到列表末尾</li>
     * </ol>
     */
    public static void addPending(PendingWriteAction action) {
        PENDING.get().add(action);
    }

    /**
     * 替换当前轮次的知识库引用列表。
     * <p>核心流程：
     * <ol>
     *   <li>若入参为 null 则使用空列表，否则复制一份</li>
     *   <li>写入 CITATIONS ThreadLocal</li>
     * </ol>
     */
    public static void setCitations(List<Citation> citations) {
        CITATIONS.set(citations == null ? new ArrayList<>() : new ArrayList<>(citations));
    }

    /**
     * 追加一个产物附件（如 PPT、图片下载信息）。
     * <p>核心流程：
     * <ol>
     *   <li>校验 attachment 非空</li>
     *   <li>追加到当前线程 ATTACHMENTS 列表</li>
     * </ol>
     */
    public static void addAttachment(ArtifactAttachment attachment) {
        if (attachment != null) {
            ATTACHMENTS.get().add(attachment);
        }
    }

    /**
     * 追加一张内联卡片（确认框、产物展示等）。
     * <p>核心流程：
     * <ol>
     *   <li>校验 card 非空</li>
     *   <li>追加到当前线程 CARDS 列表</li>
     * </ol>
     */
    public static void addCard(InlineCard card) {
        if (card != null) {
            CARDS.get().add(card);
        }
    }

    /**
     * 追加一个思考链阶段（规划/选工具/校验/确认等）。
     * <p>核心流程：
     * <ol>
     *   <li>校验 phase 非空</li>
     *   <li>追加到当前线程 THINKING 列表</li>
     * </ol>
     */
    public static void addThinking(ThinkingPhase phase) {
        if (phase != null) {
            THINKING.get().add(phase);
        }
    }

    public static List<PendingWriteAction> getPending() {
        return Collections.unmodifiableList(new ArrayList<>(PENDING.get()));
    }

    public static List<Citation> getCitations() {
        return Collections.unmodifiableList(new ArrayList<>(CITATIONS.get()));
    }

    public static List<ArtifactAttachment> getAttachments() {
        return Collections.unmodifiableList(new ArrayList<>(ATTACHMENTS.get()));
    }

    public static List<InlineCard> getCards() {
        return Collections.unmodifiableList(new ArrayList<>(CARDS.get()));
    }

    public static List<ThinkingPhase> getThinking() {
        return Collections.unmodifiableList(new ArrayList<>(THINKING.get()));
    }

    /**
     * 清除当前线程全部轮次副作用，防止 ThreadLocal 泄漏。
     * <p>核心流程：
     * <ol>
     *   <li>依次 remove PENDING、CITATIONS、ATTACHMENTS、CARDS、THINKING</li>
     * </ol>
     */
    public static void clear() {
        PENDING.remove();
        CITATIONS.remove();
        ATTACHMENTS.remove();
        CARDS.remove();
        THINKING.remove();
    }
}
