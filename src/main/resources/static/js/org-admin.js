(function () {
  const modal = document.getElementById('empModal');
  const form = document.getElementById('empForm');
  const flash = document.getElementById('flash');
  const keyword = document.getElementById('keyword');
  const showInactive = document.getElementById('showInactive');

  function toast(msg, ok) {
    if (!flash) return;
    flash.style.display = 'block';
    flash.className = 'flash ' + (ok ? 'ok' : 'err');
    flash.textContent = msg;
    setTimeout(function () { flash.style.display = 'none'; }, 3500);
  }

  function openModal(title) {
    document.getElementById('modalTitle').textContent = title;
    modal.classList.add('open');
  }
  function closeModal() { modal.classList.remove('open'); }

  function fillForm(e) {
    document.getElementById('empId').value = e.id || '';
    document.getElementById('empNo').value = e.empNo || '';
    document.getElementById('name').value = e.name || '';
    document.getElementById('title').value = e.title || '';
    document.getElementById('deptId').value = e.deptId || '';
    document.getElementById('email').value = e.email || '';
    document.getElementById('phone').value = e.phone || '';
    document.getElementById('roleCode').value = e.roleCode || 'EMPLOYEE';
    document.getElementById('status').value = e.status || 'ACTIVE';
    document.getElementById('feishuOpenId').value = e.feishuOpenId || '';
  }

  function readForm() {
    return {
      empNo: document.getElementById('empNo').value.trim(),
      name: document.getElementById('name').value.trim(),
      title: document.getElementById('title').value.trim(),
      deptId: Number(document.getElementById('deptId').value),
      email: document.getElementById('email').value.trim(),
      phone: document.getElementById('phone').value.trim(),
      roleCode: document.getElementById('roleCode').value,
      status: document.getElementById('status').value,
      feishuOpenId: document.getElementById('feishuOpenId').value.trim()
    };
  }

  async function api(url, method, body) {
    const res = await fetch(url, {
      method: method,
      headers: body ? { 'Content-Type': 'application/json' } : undefined,
      body: body ? JSON.stringify(body) : undefined
    });
    const data = await res.json().catch(function () { return {}; });
    if (!res.ok) {
      throw new Error(data.message || ('HTTP ' + res.status));
    }
    return data;
  }

  document.getElementById('btnCreate').addEventListener('click', function () {
    fillForm({ roleCode: 'EMPLOYEE', status: 'ACTIVE' });
    openModal('新建人员');
  });
  document.getElementById('btnCancel').addEventListener('click', closeModal);
  modal.addEventListener('click', function (e) {
    if (e.target === modal) closeModal();
  });

  document.querySelectorAll('.btn-edit').forEach(function (btn) {
    btn.addEventListener('click', async function () {
      try {
        const e = await api('/api/admin/org/employees/' + btn.getAttribute('data-id'), 'GET');
        fillForm(e);
        openModal('编辑人员 · ' + (e.name || ''));
      } catch (err) {
        toast(err.message, false);
      }
    });
  });

  document.querySelectorAll('.btn-off').forEach(function (btn) {
    btn.addEventListener('click', async function () {
      if (!confirm('确认停用该人员？停用后通讯录将不再解析到此人。')) return;
      try {
        await api('/api/admin/org/employees/' + btn.getAttribute('data-id'), 'DELETE');
        toast('已停用', true);
        setTimeout(function () { location.reload(); }, 500);
      } catch (err) {
        toast(err.message, false);
      }
    });
  });

  document.querySelectorAll('.btn-off-on').forEach(function (btn) {
    btn.addEventListener('click', async function () {
      try {
        await api('/api/admin/org/employees/' + btn.getAttribute('data-id') + '/activate', 'POST');
        toast('已启用', true);
        setTimeout(function () { location.reload(); }, 500);
      } catch (err) {
        toast(err.message, false);
      }
    });
  });

  form.addEventListener('submit', async function (e) {
    e.preventDefault();
    const id = document.getElementById('empId').value;
    const payload = readForm();
    try {
      if (id) {
        await api('/api/admin/org/employees/' + id, 'PUT', payload);
        toast('已保存', true);
      } else {
        await api('/api/admin/org/employees', 'POST', payload);
        toast('已创建', true);
      }
      closeModal();
      setTimeout(function () { location.reload(); }, 500);
    } catch (err) {
      toast(err.message, false);
    }
  });

  function applyFilter() {
    const q = (keyword.value || '').trim().toLowerCase();
    const includeInactive = showInactive.checked;
    document.querySelectorAll('#empTable tbody tr').forEach(function (tr) {
      const status = tr.getAttribute('data-status') || '';
      const text = tr.textContent.toLowerCase();
      const statusOk = includeInactive || status === 'ACTIVE';
      const kwOk = !q || text.indexOf(q) >= 0;
      tr.style.display = statusOk && kwOk ? '' : 'none';
    });
  }
  if (keyword) keyword.addEventListener('input', applyFilter);
  if (showInactive) showInactive.addEventListener('change', applyFilter);
  applyFilter();
})();
