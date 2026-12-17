(function () {
  const chatBox = document.getElementById('chatBox');
  const stepsList = document.getElementById('stepsList');
  const messageInput = document.getElementById('messageInput');
  const sendBtn = document.getElementById('sendBtn');
  const sessionIdInput = document.getElementById('sessionIdInput');
  const userEmpNoInput = document.getElementById('userEmpNoInput');
  const newSessionBtn = document.getElementById('newSessionBtn');
  const metaLine = document.getElementById('metaLine');
  const useStreamInput = document.getElementById('useStreamInput');
  const citationPanel = document.getElementById('citationPanel');
  const confirmPanel = document.getElementById('confirmPanel');
  const attachmentPanel = document.getElementById('attachmentPanel');
  const notifBadge = document.getElementById('notifBadge');
  const notifList = document.getElementById('notifList');
  const workspaceChips = document.getElementById('workspaceChips');
  const thinkingRail = document.getElementById('thinkingRail');
  const thinkingPhases = document.getElementById('thinkingPhases');
  const planCard = document.getElementById('planCard');
  const planSteps = document.getElementById('planSteps');
  const planStrategy = document.getElementById('planStrategy');
  const identityName = document.getElementById('identityName');
  const identityRole = document.getElementById('identityRole');
  const composerDropzone = document.getElementById('composerDropzone');
  let liveSteps = [];
  let canOverrideEmpNo = false;
  const uploadHint = document.getElementById('uploadHint');
  const fileInput = document.getElementById('fileInput');
  const attachBtn = document.getElementById('attachBtn');
  const voiceBtn = document.getElementById('voiceBtn');
  const wsBindSalesBtn = document.getElementById('wsBindSalesBtn');
  const wsClearBtn = document.getElementById('wsClearBtn');

  const WELCOME_HTML = chatBox ? chatBox.innerHTML : '';
  let lastPendingWrites = [];
  let hasConversation = false;
  let recognizing = false;
  const chatScroll = document.getElementById('chatScroll');
  const sessionListEl = document.getElementById('sessionList');
  const refreshSessionsBtn = document.getElementById('refreshSessionsBtn');
  const ACTIVE_SESSION_KEY = 'oa.chat.activeSession';

  function uid() {
    return 'sess-' + Math.random().toString(36).slice(2, 10) + Date.now().toString(36).slice(-4);
  }

  function persistActiveSession(sid) {
    try {
      if (sid) localStorage.setItem(ACTIVE_SESSION_KEY, sid);
    } catch (e) {}
  }

  function restoreActiveSession() {
    try {
      return localStorage.getItem(ACTIVE_SESSION_KEY) || '';
    } catch (e) {
      return '';
    }
  }

  if (sessionIdInput) {
    const saved = restoreActiveSession();
    sessionIdInput.value = saved || sessionIdInput.value || uid();
    persistActiveSession(sessionIdInput.value);
  }

  function scrollChatToBottom() {
    const el = chatScroll || chatBox;
    if (el) el.scrollTop = el.scrollHeight;
  }

  function escapeHtml(s) {
    return String(s || '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;');
  }

  function renderInlineMarkdown(escapedLine) {
    let s = escapedLine;
    // 行内代码 `code`
    s = s.replace(/`([^`]+)`/g, '<code>$1</code>');
    // Markdown 链接 [文本](url)，仅放行 http/https/站内路径防 XSS
    s = s.replace(/\[([^\]]+)\]\(([^)\s]+)\)/g, function (_, label, url) {
      if (/^(https?:\/\/|\/)/i.test(url)) {
        return '<a href="' + url + '" target="_blank" rel="noopener noreferrer">' + label + '</a>';
      }
      return label;
    });
    // 裸露的 /api/artifacts/.../download 链接
    s = s.replace(/(^|[\s(])(\/api\/artifacts\/[A-Za-z0-9_-]+\/download)/g, function (_, pre, url) {
      return pre + '<a href="' + url + '" target="_blank" rel="noopener noreferrer">' + url + '</a>';
    });
    // 加粗 **text**
    s = s.replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>');
    // 斜体 *text*
    s = s.replace(/\*([^*]+)\*/g, '<em>$1</em>');
    return s;
  }

  function linkifyArtifactUrls(text) {
    const src = String(text || '').replace(/\r\n?/g, '\n');
    if (!src.trim()) return '';
    // 先提取围栏代码块 ```...```，避免内部被行内规则误解析
    const codeBlocks = [];
    const withPlaceholders = src.replace(/```([a-zA-Z0-9_-]*)\n([\s\S]*?)```/g, function (_, lang, code) {
      const idx = codeBlocks.length;
      codeBlocks.push('<pre class="md-pre"><code>' + escapeHtml(code.replace(/\n$/, '')) + '</code></pre>');
      return '\n@@CODEBLOCK_' + idx + '@@\n';
    });

    const lines = withPlaceholders.split('\n');
    const out = [];
    let inUl = false;
    let inOl = false;
    function closeLists() {
      if (inUl) { out.push('</ul>'); inUl = false; }
      if (inOl) { out.push('</ol>'); inOl = false; }
    }

    for (let i = 0; i < lines.length; i++) {
      const trimmed = lines[i].trim();
      const cbMatch = /^@@CODEBLOCK_(\d+)@@$/.exec(trimmed);
      if (cbMatch) {
        closeLists();
        out.push(codeBlocks[Number(cbMatch[1])]);
        continue;
      }
      if (!trimmed) {
        closeLists();
        continue;
      }
      if (/^([-*_])\1{2,}$/.test(trimmed)) {
        closeLists();
        out.push('<hr class="md-hr">');
        continue;
      }
      const hMatch = /^(#{1,4})\s+(.+)$/.exec(trimmed);
      if (hMatch) {
        closeLists();
        const level = Math.min(hMatch[1].length + 1, 5);
        out.push('<h' + level + ' class="md-h">' + renderInlineMarkdown(escapeHtml(hMatch[2])) + '</h' + level + '>');
        continue;
      }
      const ulMatch = /^[-*•]\s+(.+)$/.exec(trimmed);
      if (ulMatch) {
        if (inOl) { out.push('</ol>'); inOl = false; }
        if (!inUl) { out.push('<ul class="md-list">'); inUl = true; }
        out.push('<li>' + renderInlineMarkdown(escapeHtml(ulMatch[1])) + '</li>');
        continue;
      }
      const olMatch = /^\d+\.\s+(.+)$/.exec(trimmed);
      if (olMatch) {
        if (inUl) { out.push('</ul>'); inUl = false; }
        if (!inOl) { out.push('<ol class="md-list">'); inOl = true; }
        out.push('<li>' + renderInlineMarkdown(escapeHtml(olMatch[1])) + '</li>');
        continue;
      }
      closeLists();
      out.push('<p class="md-p">' + renderInlineMarkdown(escapeHtml(trimmed)) + '</p>');
    }
    closeLists();
    return out.join('');
  }

  function bindWelcomeChips() {
    document.querySelectorAll('#chatWelcome .chip[data-question]').forEach(function (el) {
      el.addEventListener('click', function () {
        send(el.getAttribute('data-question'));
      });
    });
  }

  function showWelcome() {
    if (!chatBox) return;
    chatBox.innerHTML = WELCOME_HTML;
    hasConversation = false;
    bindWelcomeChips();
  }

  function clearWelcome() {
    const welcome = document.getElementById('chatWelcome');
    if (welcome) welcome.remove();
    hasConversation = true;
  }

  function activateTab(name) {
    document.querySelectorAll('.side-tabs .tab').forEach(function (t) {
      t.classList.toggle('active', t.getAttribute('data-tab') === name);
    });
    document.querySelectorAll('.side-tabs .tab-panel').forEach(function (p) {
      p.classList.toggle('active', p.id === 'panel-' + name);
    });
  }

  function appendMsg(role, text) {
    clearWelcome();
    const div = document.createElement('div');
    div.className = 'msg ' + role;
    div.innerHTML = '<div class="role">' + (role === 'user' ? '我' : 'Agent') + '</div>';
    const body = document.createElement('div');
    body.className = 'msg-body';
    if (role === 'assistant') {
      body.innerHTML = linkifyArtifactUrls(text || '');
    } else {
      body.textContent = text || '';
    }
    div.appendChild(body);
    const cardsHost = document.createElement('div');
    cardsHost.className = 'inline-cards';
    div.appendChild(cardsHost);
    chatBox.appendChild(div);
    scrollChatToBottom();
    return { body: body, cardsHost: cardsHost, root: div };
  }

  function emptyHint(text) {
    return '<div class="empty-hint">' + escapeHtml(text) + '</div>';
  }

  function renderWorkspace(ws) {
    if (!workspaceChips) return;
    if (!ws || !(ws.topic || ws.focusMonth || ws.focusRegion || ws.focusCustomer)) {
      workspaceChips.innerHTML = '<span class="ws-empty muted">未固定主题 · 可说「固定本月销售」或点右侧按钮</span>';
      return;
    }
    const parts = [];
    if (ws.topic) parts.push('<span class="ws-chip">' + escapeHtml(ws.topic) + '</span>');
    if (ws.focusMonth) parts.push('<span class="ws-chip">' + escapeHtml(ws.focusMonth) + '</span>');
    if (ws.focusRegion) parts.push('<span class="ws-chip">' + escapeHtml(ws.focusRegion) + '</span>');
    if (ws.focusCustomer) parts.push('<span class="ws-chip">客户·' + escapeHtml(ws.focusCustomer) + '</span>');
    workspaceChips.innerHTML = parts.join('');
  }

  function renderThinking(phases) {
    if (!thinkingRail || !thinkingPhases) return;
    if (!phases || !phases.length) {
      thinkingRail.hidden = true;
      thinkingPhases.innerHTML = '';
      return;
    }
    thinkingRail.hidden = false;
    thinkingPhases.innerHTML = phases.map(function (p, i) {
      const st = p.status || 'done';
      return '<div class="think-phase ' + escapeHtml(st) + '" style="animation-delay:' + (i * 0.08) + 's">'
        + '<div class="think-dot"></div>'
        + '<div class="think-body">'
        + '<div class="think-label">' + escapeHtml(p.label || p.phase) + '</div>'
        + '<div class="think-detail">' + escapeHtml(p.detail || '') + '</div>'
        + '</div></div>';
    }).join('');
  }

  function renderInlineCards(host, cards) {
    if (!host) return;
    host.innerHTML = '';
    if (!cards || !cards.length) return;
    cards.forEach(function (c) {
      const el = document.createElement('div');
      el.className = 'inline-card type-' + (c.type || 'GENERIC').toLowerCase();
      let html = '<div class="ic-head"><strong>' + escapeHtml(c.title || '') + '</strong>'
        + (c.subtitle ? '<span class="meta">' + escapeHtml(c.subtitle) + '</span>' : '')
        + '</div>';
      const p = c.payload || {};
      if (c.type === 'KPI') {
        html += '<div class="ic-metrics">'
          + '<div><span>销售额</span><b>' + escapeHtml(String(p.salesAmount != null ? p.salesAmount : '-')) + '</b></div>'
          + '<div><span>订单</span><b>' + escapeHtml(String(p.orderCount != null ? p.orderCount : '-')) + '</b></div>'
          + '<div><span>TOP</span><b>' + escapeHtml(String(p.topProduct || '-')) + '</b></div>'
          + '</div>';
      } else if (c.type === 'CONFIRM') {
        html += '<div class="excerpt">' + escapeHtml(p.contentPreview || '') + '</div>';
        if (p.attachmentRef) html += '<div class="meta">附件 ' + escapeHtml(p.attachmentRef) + '</div>';
        html += '<button type="button" class="btn btn-sm ic-confirm">确认发送</button>';
      } else if (c.type === 'ARTIFACT') {
        const url = p.url || ('/api/artifacts/' + p.artifactNo + '/download');
        const isImg = (p.mimeType || '').indexOf('image/') === 0 || (p.kind || '').indexOf('PNG') === 0;
        if (isImg) {
          html += '<a href="' + escapeHtml(url) + '" target="_blank" rel="noopener">'
            + '<img class="ic-thumb" src="' + escapeHtml(url) + '" alt="preview"></a>';
        }
        html += '<a class="btn btn-secondary btn-sm" href="' + escapeHtml(url)
          + '" target="_blank" rel="noopener">' + escapeHtml(c.primaryLabel || '下载 / 预览') + '</a>';
      }
      el.innerHTML = html;
      if (c.type === 'CONFIRM') {
        const btn = el.querySelector('.ic-confirm');
        if (btn) {
          btn.addEventListener('click', function () {
            const hint = p.confirmHint || ('确认发送给 ' + (p.receiver || ''));
            const attach = p.attachmentRef
              ? ' 请务必在 sendEmail 中原样传入附件编号：' + p.attachmentRef + '。'
              : '';
            send('请确认执行写操作：' + hint + attach
              + ' 请以 confirm=true 重新调用对应工具完成发送，正文预览：'
              + (p.contentPreview || ''));
          });
        }
      }
      host.appendChild(el);
    });
  }

  function renderPlan(plan) {
    if (!planCard || !planSteps) return;
    if (!plan || !plan.steps || !plan.steps.length) {
      planCard.hidden = true;
      return;
    }
    planCard.hidden = false;
    if (planStrategy) planStrategy.textContent = plan.strategy || 'ReAct';
    planSteps.innerHTML = plan.steps.map(function (s) {
      return '<li>' + escapeHtml(s) + '</li>';
    }).join('');
  }

  function appendLiveStep(step) {
    if (!step) return;
    liveSteps.push(step);
    renderSteps(liveSteps);
  }

  function renderSteps(steps) {
    if (!stepsList) return;
    if (!steps || !steps.length) {
      stepsList.innerHTML = emptyHint('本轮未触发工具调用');
      return;
    }
    stepsList.innerHTML = steps.map(function (s, i) {
      const cls = s.success === false ? 'step fail' : 'step';
      return '<div class="' + cls + '">'
        + '<div class="name">' + (i + 1) + '. ' + escapeHtml(s.toolName || '-') + '</div>'
        + '<div class="meta">' + escapeHtml(s.paramsSummary || '') + '</div>'
        + '<div class="meta">' + (s.durationMs || 0) + ' ms · ' + (s.success === false ? '失败' : '成功') + '</div>'
        + '</div>';
    }).join('');
    activateTab('steps');
  }

  function renderCitations(citations) {
    if (!citationPanel) return;
    if (!citations || !citations.length) {
      citationPanel.innerHTML = emptyHint('本轮无知识库引用');
      return;
    }
    citationPanel.innerHTML = citations.map(function (c) {
      return '<div class="citation-item">'
        + '<span class="citation-badge">[' + c.index + ']</span> '
        + '<strong>' + escapeHtml(c.source || '-') + '</strong>'
        + '<div class="meta">score=' + (c.score == null ? '-' : Number(c.score).toFixed(3)) + '</div>'
        + '<div class="excerpt">' + escapeHtml(c.excerpt || '') + '</div>'
        + '</div>';
    }).join('');
    activateTab('cite');
  }

  function renderConfirmCards(pending) {
    lastPendingWrites = pending || [];
    if (!confirmPanel) return;
    if (!lastPendingWrites.length) {
      confirmPanel.innerHTML = emptyHint('无待确认写操作');
      return;
    }
    confirmPanel.innerHTML = lastPendingWrites.map(function (p, idx) {
      return '<div class="confirm-card">'
        + '<div><strong>' + escapeHtml(p.channel || p.toolName) + '</strong> → ' + escapeHtml(p.receiver || '-') + '</div>'
        + (p.subject ? '<div class="meta">主题：' + escapeHtml(p.subject) + '</div>' : '')
        + (p.attachmentRef ? '<div class="meta">附件：' + escapeHtml(p.attachmentRef) + '</div>' : '')
        + '<div class="excerpt">' + escapeHtml(p.contentPreview || '') + '</div>'
        + '<button type="button" class="btn confirm-btn" data-idx="' + idx + '">确认发送</button>'
        + '</div>';
    }).join('');
    confirmPanel.querySelectorAll('.confirm-btn').forEach(function (btn) {
      btn.addEventListener('click', function () {
        const item = lastPendingWrites[Number(btn.getAttribute('data-idx'))];
        if (!item) return;
        const hint = item.confirmHint || ('确认发送给 ' + item.receiver);
        const attach = item.attachmentRef
          ? ' 请务必在 sendEmail 中原样传入附件编号：' + item.attachmentRef + '。'
          : '';
        send('请确认执行写操作：' + hint + attach
          + ' 请以 confirm=true 重新调用对应工具完成发送，正文预览：'
          + (item.contentPreview || ''));
      });
    });
    activateTab('confirm');
  }

  function renderAttachments(attachments) {
    if (!attachmentPanel) return;
    if (!attachments || !attachments.length) {
      attachmentPanel.innerHTML = emptyHint('本轮无生成附件');
      return;
    }
    attachmentPanel.innerHTML = attachments.map(function (a) {
      const url = a.url || ('/api/artifacts/' + a.artifactNo + '/download');
      const isImg = (a.mimeType || '').indexOf('image/') === 0 || (a.kind || '').indexOf('PNG') === 0;
      let html = '<div class="attachment-item">'
        + '<div class="name">' + escapeHtml(a.title || a.fileName || a.artifactNo) + '</div>'
        + '<div class="meta">' + escapeHtml(a.kind || '') + ' · ' + escapeHtml(a.artifactNo || '') + '</div>';
      if (isImg) {
        html += '<a href="' + escapeHtml(url) + '" target="_blank" rel="noopener">'
          + '<img class="attachment-thumb" src="' + escapeHtml(url) + '" alt="preview"></a>';
      }
      html += '<a class="btn btn-secondary attachment-dl" href="' + escapeHtml(url)
        + '" target="_blank" rel="noopener">下载</a></div>';
      return html;
    }).join('');
    activateTab('attach');
  }

  function applyResult(data, msgRefs) {
    if (msgRefs && msgRefs.body) {
      msgRefs.body.innerHTML = linkifyArtifactUrls(data.answer || '(空响应)');
    } else {
      msgRefs = appendMsg('assistant', data.answer || '(空响应)');
    }
    renderInlineCards(msgRefs.cardsHost, data.cards || []);
    renderPlan(data.plan || null);
    renderThinking(data.thinking || []);
    renderWorkspace(data.workspace);
    liveSteps = data.steps ? data.steps.slice() : [];
    renderSteps(data.steps || []);
    renderCitations(data.citations || []);
    renderConfirmCards(data.pendingWrites || []);
    renderAttachments(data.attachments || []);
    if (data.pendingWrites && data.pendingWrites.length) {
      activateTab('confirm');
    } else if (data.attachments && data.attachments.length) {
      activateTab('attach');
    }
    metaLine.textContent = '完成 · ' + (data.requestId || '-')
      + (data.truncated ? ' · 接近步数上限' : '');
    if (data.sessionId) {
      sessionIdInput.value = data.sessionId;
      persistActiveSession(data.sessionId);
    }
    refreshNotifications();
    loadSessionList();
  }

  async function sendJson(text) {
    const res = await fetch('/api/agent/chat', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        sessionId: sessionIdInput.value,
        userEmpNo: userEmpNoInput.value || '',
        message: text
      })
    });
    if (!res.ok) throw new Error('HTTP ' + res.status);
    return res.json();
  }

  async function loadIdentity() {
    try {
      const res = await fetch('/api/agent/me');
      if (!res.ok) return;
      const me = await res.json();
      if (identityName) identityName.textContent = me.displayName || me.username || '-';
      if (identityRole) identityRole.textContent = (me.roleCode || '') + (me.canOverrideEmpNo ? ' · 可代查' : '');
      if (userEmpNoInput) {
        userEmpNoInput.value = me.empNo || '';
        canOverrideEmpNo = !!me.canOverrideEmpNo;
        userEmpNoInput.readOnly = !canOverrideEmpNo;
        userEmpNoInput.title = canOverrideEmpNo
          ? '管理员可切换工号做沙箱对照'
          : '工号已与登录账号绑定';
      }
    } catch (e) {}
  }

  async function sendStream(text) {
    metaLine.textContent = '执行中…';
    liveSteps = [];
    stepsList.innerHTML = emptyHint('等待计划与工具步骤…');
    if (planCard) planCard.hidden = true;
    renderThinking([
      { phase: 'PLAN', label: '规划', detail: '生成显式计划卡…', status: 'running' },
      { phase: 'TOOL', label: '选工具', detail: '准备逐步执行…', status: 'pending' },
      { phase: 'VERIFY', label: '校验', detail: '等待结果', status: 'pending' },
      { phase: 'CONFIRM', label: '确认', detail: '等待完成', status: 'pending' }
    ]);
    activateTab('steps');
    const msgRefs = appendMsg('assistant', '');
    const res = await fetch('/api/agent/chat/stream', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'Accept': 'text/event-stream' },
      body: JSON.stringify({
        sessionId: sessionIdInput.value,
        userEmpNo: userEmpNoInput.value || '',
        message: text
      })
    });
    if (!res.ok) throw new Error('HTTP ' + res.status);
    const reader = res.body.getReader();
    const decoder = new TextDecoder('utf-8');
    let buffer = '';
    let eventName = 'message';
    let dataLines = [];
    let finalResult = null;

    function flushEvent() {
      if (!dataLines.length) {
        eventName = 'message';
        return;
      }
      const raw = dataLines.join('\n');
      dataLines = [];
      const name = eventName;
      eventName = 'message';
      if (name === 'token') {
        msgRefs.streamedText = (msgRefs.streamedText || '') + raw;
        msgRefs.body.innerHTML = linkifyArtifactUrls(msgRefs.streamedText);
        scrollChatToBottom();
      } else if (name === 'plan') {
        try {
          const plan = JSON.parse(raw);
          renderPlan(plan);
          renderThinking([
            { phase: 'PLAN', label: '规划', detail: (plan.strategy || 'ReAct') + ' · ' + (plan.steps || []).length + ' 步', status: 'done' },
            { phase: 'TOOL', label: '选工具', detail: '按计划调用工具…', status: 'running' },
            { phase: 'VERIFY', label: '校验', detail: '等待结果', status: 'pending' },
            { phase: 'CONFIRM', label: '确认', detail: '等待完成', status: 'pending' }
          ]);
        } catch (e) {}
      } else if (name === 'step') {
        try { appendLiveStep(JSON.parse(raw)); } catch (e) {}
      } else if (name === 'status') {
        try {
          const st = JSON.parse(raw);
          metaLine.textContent = '执行中 · ' + (st.phase || raw);
        } catch (e) {
          metaLine.textContent = '执行中 · ' + raw;
        }
      } else if (name === 'steps') {
        try {
          const all = JSON.parse(raw);
          liveSteps = all;
          renderSteps(all);
        } catch (e) {}
      } else if (name === 'result') {
        finalResult = JSON.parse(raw);
      } else if (name === 'error') {
        throw new Error(raw);
      }
    }

    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      buffer += decoder.decode(value, { stream: true });
      const parts = buffer.split(/\r?\n/);
      buffer = parts.pop();
      for (let i = 0; i < parts.length; i++) {
        const line = parts[i];
        if (line.startsWith('event:')) {
          eventName = line.slice(6).trim();
        } else if (line.startsWith('data:')) {
          dataLines.push(line.slice(5).trim());
        } else if (line === '') {
          flushEvent();
        }
      }
    }
    flushEvent();
    if (!finalResult) throw new Error('SSE 未返回 result');
    applyResult(finalResult, msgRefs);
  }

  async function uploadFile(file) {
    if (!file) return;
    metaLine.textContent = '上传并识别中…';
    const fd = new FormData();
    fd.append('file', file);
    fd.append('sessionId', sessionIdInput.value || '');
    const res = await fetch('/api/agent/upload', { method: 'POST', body: fd });
    const data = await res.json();
    if (!data.ok) {
      appendMsg('assistant', '上传失败：' + (data.error || res.status));
      metaLine.textContent = '上传失败';
      return;
    }
    const summary = data.summary || '文件已解析';
    let preview = '📎 上传：' + (data.fileName || file.name) + '\n' + summary;
    if (data.kind === 'IMAGE' && data.extractedText) {
      const t = String(data.extractedText);
      preview += '\n\n识别预览：' + (t.length > 280 ? t.slice(0, 280) + '…' : t);
      if (data.downloadUrl) {
        preview += '\n预览：' + data.downloadUrl;
      }
    }
    appendMsg('user', preview);
    const prompt = data.suggestedPrompt || ('请基于我刚上传的文件继续处理：' + (data.fileName || ''));
    await send(prompt);
  }

  async function loadWorkspace() {
    const sid = sessionIdInput.value;
    if (!sid) return;
    try {
      const res = await fetch('/api/agent/sessions/' + encodeURIComponent(sid) + '/workspace');
      if (res.ok) renderWorkspace(await res.json());
    } catch (e) {}
  }

  async function putWorkspace(body) {
    const sid = sessionIdInput.value;
    const res = await fetch('/api/agent/sessions/' + encodeURIComponent(sid) + '/workspace', {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body)
    });
    if (res.ok) renderWorkspace(await res.json());
  }

  async function clearWorkspace() {
    const sid = sessionIdInput.value;
    const res = await fetch('/api/agent/sessions/' + encodeURIComponent(sid) + '/workspace', { method: 'DELETE' });
    if (res.ok) renderWorkspace(await res.json());
  }

  function formatSessionTime(iso) {
    if (!iso) return '';
    try {
      const d = new Date(iso);
      if (isNaN(d.getTime())) return String(iso).slice(0, 16);
      const pad = function (n) { return n < 10 ? '0' + n : '' + n; };
      return (d.getMonth() + 1) + '/' + d.getDate() + ' ' + pad(d.getHours()) + ':' + pad(d.getMinutes());
    } catch (e) {
      return String(iso).slice(0, 16);
    }
  }

  function highlightActiveSession() {
    if (!sessionListEl) return;
    const sid = sessionIdInput.value;
    sessionListEl.querySelectorAll('.session-item').forEach(function (btn) {
      btn.classList.toggle('active', btn.getAttribute('data-sid') === sid);
    });
  }

  async function loadSessionList() {
    if (!sessionListEl) return;
    try {
      const res = await fetch('/api/agent/sessions?limit=40');
      if (!res.ok) {
        sessionListEl.innerHTML = emptyHint('会话列表加载失败');
        return;
      }
      const rows = await res.json();
      const sid = sessionIdInput.value;
      if (!rows || !rows.length) {
        sessionListEl.innerHTML = emptyHint('暂无历史会话，发一条消息后会出现在这里');
        return;
      }
      const hasCurrent = rows.some(function (r) { return r.sessionId === sid; });
      let html = '';
      if (!hasCurrent && sid) {
        html += '<button type="button" class="session-item active" data-sid="' + escapeHtml(sid) + '">'
          + '<span class="session-item-title">当前会话（尚未落库）</span>'
          + '<span class="session-item-meta">发送消息后写入历史</span></button>';
      }
      html += rows.map(function (r) {
        const id = r.sessionId || '';
        const title = r.title || '未命名对话';
        const meta = formatSessionTime(r.updatedAt) + ' · ' + (r.messageCount || 0) + ' 轮';
        const active = id === sid ? ' active' : '';
        return '<button type="button" class="session-item' + active + '" data-sid="' + escapeHtml(id) + '">'
          + '<span class="session-item-title">' + escapeHtml(title) + '</span>'
          + '<span class="session-item-meta">' + escapeHtml(meta) + '</span></button>';
      }).join('');
      sessionListEl.innerHTML = html;
      sessionListEl.querySelectorAll('.session-item').forEach(function (btn) {
        btn.addEventListener('click', function () {
          switchSession(btn.getAttribute('data-sid'));
        });
      });
    } catch (e) {
      sessionListEl.innerHTML = emptyHint('会话列表暂不可用');
    }
  }

  async function switchSession(sid) {
    if (!sid || sid === sessionIdInput.value) {
      highlightActiveSession();
      return;
    }
    sessionIdInput.value = sid;
    persistActiveSession(sid);
    resetSidePanels();
    metaLine.textContent = '正在加载历史对话…';
    await loadHistory();
    await loadWorkspace();
    highlightActiveSession();
    metaLine.textContent = '已切换会话 · 可继续追问';
    messageInput && messageInput.focus();
  }

  async function loadHistory() {
    const sid = sessionIdInput.value;
    if (!sid) return;
    try {
      const res = await fetch('/api/agent/sessions/' + encodeURIComponent(sid) + '/messages?limit=200');
      if (!res.ok) return;
      const rows = await res.json();
      if (!rows || !rows.length) {
        showWelcome();
        return;
      }
      chatBox.innerHTML = '';
      hasConversation = true;
      rows.forEach(function (r) {
        const role = (r.role || r.ROLE || '').toLowerCase() === 'user' ? 'user' : 'assistant';
        appendMsg(role, r.content || r.CONTENT || '');
      });
      scrollChatToBottom();
    } catch (e) {}
  }

  async function refreshNotifications() {
    const emp = userEmpNoInput.value || 'E0001';
    try {
      const [countRes, listRes] = await Promise.all([
        fetch('/api/notifications/unread-count?userEmpNo=' + encodeURIComponent(emp)),
        fetch('/api/notifications?userEmpNo=' + encodeURIComponent(emp) + '&limit=8')
      ]);
      if (countRes.ok && notifBadge) {
        const c = await countRes.json();
        notifBadge.textContent = String(c.count || 0);
      }
      if (listRes.ok && notifList) {
        const list = await listRes.json();
        if (!list.length) {
          notifList.innerHTML = emptyHint('暂无通知');
        } else {
          notifList.innerHTML = list.map(function (n) {
            return '<div class="notif-item' + (n.readFlag ? '' : ' unread') + '">'
              + '<div class="name">' + escapeHtml(n.title || '-') + '</div>'
              + '<div class="meta">' + escapeHtml(n.type || '') + ' · ' + escapeHtml(n.createdAt || '') + '</div>'
              + '</div>';
          }).join('');
        }
      }
    } catch (e) {}
  }

  function resetSidePanels() {
    liveSteps = [];
    if (planCard) planCard.hidden = true;
    if (stepsList) stepsList.innerHTML = emptyHint('发送指令后，这里展示工具调用时间线');
    if (citationPanel) citationPanel.innerHTML = emptyHint('知识库问答会展示制度来源与摘要');
    if (confirmPanel) confirmPanel.innerHTML = emptyHint('发邮件等写操作需确认时，在这里一键确认');
    if (attachmentPanel) attachmentPanel.innerHTML = emptyHint('生成的 PPT / 图片会出现在这里，可预览下载');
    renderThinking([]);
    activateTab('steps');
  }

  async function send(message) {
    const text = (message || messageInput.value || '').trim();
    if (!text) return;
    messageInput.value = '';
    autoGrow();
    appendMsg('user', text);
    sendBtn.disabled = true;
    metaLine.textContent = '执行中，请稍候…';
    if (stepsList) stepsList.innerHTML = emptyHint('Agent 规划与工具调用中…');
    activateTab('steps');

    try {
      if (useStreamInput && useStreamInput.checked) {
        await sendStream(text);
      } else {
        const data = await sendJson(text);
        applyResult(data);
      }
    } catch (e) {
      appendMsg('assistant', '请求失败：' + e.message);
      metaLine.textContent = '失败';
      if (stepsList) stepsList.innerHTML = emptyHint('本轮失败，可重试或换一种说法');
    } finally {
      sendBtn.disabled = false;
      messageInput.focus();
    }
  }

  function autoGrow() {
    if (!messageInput || messageInput.tagName !== 'TEXTAREA') return;
    messageInput.style.height = 'auto';
    messageInput.style.height = Math.min(messageInput.scrollHeight, 140) + 'px';
  }

  function setupVoice() {
    if (!voiceBtn) return;
    const canMic = !!(navigator.mediaDevices && navigator.mediaDevices.getUserMedia);
    const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!canMic) {
      voiceBtn.disabled = true;
      voiceBtn.title = '浏览器无法访问麦克风';
      voiceBtn.textContent = '无麦克风';
      return;
    }

    let pressActive = false;
    let baseText = '';
    let finalText = '';
    let mediaStream = null;
    let mediaRecorder = null;
    let audioChunks = [];
    let rec = null;
    let mimeType = 'audio/webm';

    function setIdleUi(msg) {
      recognizing = false;
      pressActive = false;
      voiceBtn.classList.remove('recording');
      voiceBtn.setAttribute('aria-pressed', 'false');
      voiceBtn.textContent = '按住说话';
      if (msg && metaLine) metaLine.textContent = msg;
    }

    function setRecordingUi() {
      recognizing = true;
      voiceBtn.classList.add('recording');
      voiceBtn.setAttribute('aria-pressed', 'true');
      voiceBtn.textContent = '松开结束';
      if (metaLine) metaLine.textContent = '正在录音识别…请说话';
    }

    function writeText(finalPart, interimPart) {
      messageInput.value = baseText + (finalPart || '') + (interimPart || '');
      autoGrow();
    }

    function cleanupStream() {
      if (rec) {
        try { rec.onresult = null; rec.onerror = null; rec.onend = null; rec.stop(); } catch (e) {}
        rec = null;
      }
      if (mediaRecorder && mediaRecorder.state !== 'inactive') {
        try { mediaRecorder.stop(); } catch (e) {}
      }
      mediaRecorder = null;
      if (mediaStream) {
        mediaStream.getTracks().forEach(function (t) { try { t.stop(); } catch (e) {} });
      }
      mediaStream = null;
    }

    function startBrowserStt() {
      if (!SR) return;
      try {
        rec = new SR();
        rec.lang = 'zh-CN';
        rec.interimResults = true;
        rec.continuous = true;
        rec.onresult = function (ev) {
          let interim = '';
          for (let i = ev.resultIndex; i < ev.results.length; i++) {
            const item = ev.results[i];
            const piece = item[0] ? item[0].transcript : '';
            if (item.isFinal) finalText += piece;
            else interim += piece;
          }
          writeText(finalText, interim);
        };
        rec.onerror = function () { /* 国内常失败，走云端 ASR */ };
        rec.onend = function () {
          if (pressActive && rec) {
            try { rec.start(); } catch (e) {}
          }
        };
        rec.start();
      } catch (e) {
        rec = null;
      }
    }

    function collectAudioBlob() {
      return new Promise(function (resolve) {
        if (!mediaRecorder) {
          resolve(null);
          return;
        }
        if (mediaRecorder.state === 'inactive') {
          resolve(audioChunks.length ? new Blob(audioChunks, { type: mimeType }) : null);
          return;
        }
        mediaRecorder.onstop = function () {
          resolve(audioChunks.length ? new Blob(audioChunks, { type: mimeType }) : null);
        };
        try { mediaRecorder.stop(); } catch (e) { resolve(null); }
      });
    }

    async function cloudAsr(blob) {
      if (!blob || blob.size < 500) return null;
      const fd = new FormData();
      const ext = mimeType.indexOf('mp4') >= 0 ? 'm4a' : (mimeType.indexOf('ogg') >= 0 ? 'ogg' : 'webm');
      fd.append('file', blob, 'voice-' + Date.now() + '.' + ext);
      const res = await fetch('/api/agent/asr', { method: 'POST', body: fd });
      const data = await res.json();
      if (data && data.ok && data.text) return String(data.text).trim();
      if (data && data.error && metaLine) metaLine.textContent = data.error;
      return null;
    }

    async function startRec(e) {
      if (e) { e.preventDefault(); e.stopPropagation(); }
      if (e && e.pointerType === 'mouse' && e.button !== 0) return;
      if (pressActive) return;

      pressActive = true;
      baseText = (messageInput.value || '').replace(/\s+$/, '');
      if (baseText) baseText += ' ';
      finalText = '';
      audioChunks = [];
      setRecordingUi();

      try {
        mediaStream = await navigator.mediaDevices.getUserMedia({
          audio: { echoCancellation: true, noiseSuppression: true }
        });
      } catch (err) {
        setIdleUi('无法打开麦克风，请允许权限后重试');
        return;
      }

      mimeType = 'audio/webm';
      if (window.MediaRecorder) {
        if (MediaRecorder.isTypeSupported('audio/webm;codecs=opus')) mimeType = 'audio/webm;codecs=opus';
        else if (MediaRecorder.isTypeSupported('audio/mp4')) mimeType = 'audio/mp4';
        try {
          mediaRecorder = new MediaRecorder(mediaStream, { mimeType: mimeType });
        } catch (err) {
          mediaRecorder = new MediaRecorder(mediaStream);
          mimeType = mediaRecorder.mimeType || 'audio/webm';
        }
        mediaRecorder.ondataavailable = function (ev) {
          if (ev.data && ev.data.size > 0) audioChunks.push(ev.data);
        };
        mediaRecorder.start(250);
      }

      startBrowserStt();
    }

    async function stopRec(e) {
      if (e) { e.preventDefault(); e.stopPropagation(); }
      if (!pressActive) return;
      pressActive = false;
      voiceBtn.textContent = '识别中…';
      if (metaLine) metaLine.textContent = '正在转写语音…';

      if (rec) {
        try { rec.onend = null; rec.stop(); } catch (err) {}
        rec = null;
      }

      const localText = (finalText || (messageInput.value || '').slice(baseText.length) || '').trim();
      let blob = null;
      try { blob = await collectAudioBlob(); } catch (err) { blob = null; }
      cleanupStream();

      if (localText) {
        writeText(localText, '');
        setIdleUi('语音已识别，可点发送');
        return;
      }

      try {
        const cloudText = await cloudAsr(blob);
        if (cloudText) {
          writeText(cloudText, '');
          setIdleUi('云端转写完成，可点发送');
          return;
        }
      } catch (err) {
        if (metaLine) metaLine.textContent = '云端转写失败：' + err.message;
      }

      messageInput.value = baseText;
      autoGrow();
      setIdleUi('未获取到语音文字：请按住后清晰说话，并确认麦克风权限');
    }

    if (window.PointerEvent) {
      voiceBtn.addEventListener('pointerdown', function (e) {
        if (e.pointerType === 'mouse' && e.button !== 0) return;
        try { voiceBtn.setPointerCapture(e.pointerId); } catch (err) {}
        startRec(e);
      });
      voiceBtn.addEventListener('pointerup', stopRec);
      voiceBtn.addEventListener('pointercancel', stopRec);
    } else {
      voiceBtn.addEventListener('mousedown', startRec);
      voiceBtn.addEventListener('mouseup', stopRec);
      voiceBtn.addEventListener('touchstart', startRec, { passive: false });
      voiceBtn.addEventListener('touchend', stopRec);
    }
    voiceBtn.addEventListener('click', function (e) { e.preventDefault(); });
  }

  function setupDnD() {
    if (!composerDropzone) return;
    ['dragenter', 'dragover'].forEach(function (ev) {
      composerDropzone.addEventListener(ev, function (e) {
        e.preventDefault();
        composerDropzone.classList.add('dragover');
        if (uploadHint) uploadHint.hidden = false;
      });
    });
    ['dragleave', 'drop'].forEach(function (ev) {
      composerDropzone.addEventListener(ev, function (e) {
        e.preventDefault();
        composerDropzone.classList.remove('dragover');
        if (uploadHint) uploadHint.hidden = true;
      });
    });
    composerDropzone.addEventListener('drop', function (e) {
      const f = e.dataTransfer && e.dataTransfer.files && e.dataTransfer.files[0];
      if (f) uploadFile(f);
    });
    if (attachBtn && fileInput) {
      attachBtn.addEventListener('click', function () { fileInput.click(); });
      fileInput.addEventListener('change', function () {
        if (fileInput.files && fileInput.files[0]) uploadFile(fileInput.files[0]);
        fileInput.value = '';
      });
    }
  }

  document.querySelectorAll('.side-tabs .tab').forEach(function (tab) {
    tab.addEventListener('click', function () {
      activateTab(tab.getAttribute('data-tab'));
    });
  });

  if (sendBtn) sendBtn.addEventListener('click', function () { send(); });
  if (messageInput) {
    messageInput.addEventListener('keydown', function (e) {
      if (e.key === 'Enter' && !e.shiftKey) {
        e.preventDefault();
        send();
      }
    });
    messageInput.addEventListener('input', autoGrow);
  }
  if (newSessionBtn) {
    newSessionBtn.addEventListener('click', function () {
      sessionIdInput.value = uid();
      persistActiveSession(sessionIdInput.value);
      showWelcome();
      resetSidePanels();
      renderWorkspace(null);
      metaLine.textContent = '新会话已就绪 · 点击场景或直接输入';
      highlightActiveSession();
      loadSessionList();
      messageInput && messageInput.focus();
    });
  }
  if (refreshSessionsBtn) {
    refreshSessionsBtn.addEventListener('click', function () { loadSessionList(); });
  }
  if (wsBindSalesBtn) {
    wsBindSalesBtn.addEventListener('click', function () {
      putWorkspace({ topic: '本月销售', focusMonth: '2026-07', focusRegion: null, focusCustomer: null, notes: null });
    });
  }
  if (wsClearBtn) {
    wsClearBtn.addEventListener('click', function () { clearWorkspace(); });
  }

  setupDnD();
  setupVoice();
  bindWelcomeChips();
  loadIdentity().then(function () {
    loadHistory();
    loadWorkspace();
    loadSessionList();
    refreshNotifications();
  });
  setInterval(refreshNotifications, 15000);

  try {
    const q = new URLSearchParams(location.search).get('q');
    if (q) {
      setTimeout(function () { send(decodeURIComponent(q)); }, 400);
    }
  } catch (e) {}
})();
