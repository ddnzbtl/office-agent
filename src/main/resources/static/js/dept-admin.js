(function () {
  const modal = document.getElementById('deptModal');
  const form = document.getElementById('deptForm');
  const flash = document.getElementById('flash');

  function toast(msg, ok) {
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

  async function api(url, method, body) {
    const res = await fetch(url, {
      method: method,
      headers: body ? { 'Content-Type': 'application/json' } : undefined,
      body: body ? JSON.stringify(body) : undefined
    });
    const data = await res.json().catch(function () { return {}; });
    if (!res.ok) throw new Error(data.message || ('HTTP ' + res.status));
    return data;
  }

  document.getElementById('btnCreate').addEventListener('click', function () {
    document.getElementById('deptId').value = '';
    document.getElementById('code').value = '';
    document.getElementById('name').value = '';
    document.getElementById('parentId').value = '';
    document.getElementById('region').value = '';
    openModal('新建部门');
  });
  document.getElementById('btnCancel').addEventListener('click', closeModal);
  modal.addEventListener('click', function (e) {
    if (e.target === modal) closeModal();
  });

  document.querySelectorAll('.btn-edit').forEach(function (btn) {
    btn.addEventListener('click', async function () {
      try {
        const d = await api('/api/admin/org/depts/' + btn.getAttribute('data-id'), 'GET');
        document.getElementById('deptId').value = d.id;
        document.getElementById('code').value = d.code || '';
        document.getElementById('name').value = d.name || '';
        document.getElementById('parentId').value = d.parentId == null ? '' : d.parentId;
        document.getElementById('region').value = d.region || '';
        openModal('编辑部门 · ' + d.name);
      } catch (err) {
        toast(err.message, false);
      }
    });
  });

  form.addEventListener('submit', async function (e) {
    e.preventDefault();
    const id = document.getElementById('deptId').value;
    const parentRaw = document.getElementById('parentId').value;
    const payload = {
      code: document.getElementById('code').value.trim(),
      name: document.getElementById('name').value.trim(),
      parentId: parentRaw ? Number(parentRaw) : null,
      region: document.getElementById('region').value.trim()
    };
    try {
      if (id) {
        await api('/api/admin/org/depts/' + id, 'PUT', payload);
        toast('已保存', true);
      } else {
        await api('/api/admin/org/depts', 'POST', payload);
        toast('已创建', true);
      }
      closeModal();
      setTimeout(function () { location.reload(); }, 500);
    } catch (err) {
      toast(err.message, false);
    }
  });
})();
