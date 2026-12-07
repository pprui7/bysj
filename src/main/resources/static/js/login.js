(() => {
  'use strict';

  const byId = (id) => document.getElementById(id);
  const form = byId('login-form');
  const password = byId('password');
  const status = byId('status');
  const badge = byId('session-badge');
  let access = null;
  let busy = false;
  let refreshInFlight = null;

  class ApiError extends Error {
    constructor(message, statusCode) {
      super(message);
      this.statusCode = statusCode;
    }
  }

  async function request(path, options = {}) {
    let response;
    try {
      response = await fetch(`/api/auth/${path}`, {
        ...options, credentials: 'same-origin', cache: 'no-store',
        signal: AbortSignal.timeout(12000)
      });
    } catch (error) {
      throw new ApiError(error.name === 'TimeoutError'
        ? '请求超时，请检查服务状态后重试。' : '无法连接服务器，请检查网络或确认后端已启动。', 0);
    }
    let body;
    try { body = await response.json(); }
    catch { throw new ApiError('服务器返回了无法识别的响应，请稍后重试。', response.status); }
    if (!response.ok || body.code !== 'SUCCESS') {
      throw new ApiError(body.message || `请求失败（${response.status}）`, response.status);
    }
    return body.data;
  }

  // Serialize cookie-changing operations across tabs where Web Locks is available.
  function authPost(path, body) {
    const send = async () => {
      const csrf = await request('csrf');
      return request(path, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', [csrf.headerName]: csrf.token },
        ...(body === undefined ? {} : { body: JSON.stringify(body) })
      });
    };
    return navigator.locks ? navigator.locks.request('bysj-auth-cookie', send) : send();
  }

  function refreshAccess() {
    if (!refreshInFlight) {
      refreshInFlight = authPost('refresh')
        .then((token) => { access = token; })
        .catch((error) => { access = null; throw error; })
        .finally(() => { refreshInFlight = null; });
    }
    return refreshInFlight;
  }

  async function loadUser(retry = true) {
    try {
      const user = await request('me', { headers: { Authorization: `Bearer ${access}` } });
      renderUser(user);
    } catch (error) {
      if (error.statusCode !== 401 || !retry) throw error;
      await refreshAccess();
      await loadUser(false);
    }
  }

  function renderUser(user) {
    byId('login-panel').hidden = Boolean(user);
    byId('account-panel').hidden = !user;
    badge.textContent = user ? '已登录' : '未登录';
    badge.classList.toggle('signed-in', Boolean(user));
    document.title = `${user ? '登录验证成功' : '登录'} · 计算概论教学平台`;
    byId('real-name').textContent = user?.realName || '';
    byId('avatar').textContent = user ? (user.realName || user.username).slice(0, 1) : '';
    byId('role').textContent = user ? ({ STUDENT: '学生', TEACHER: '教师' }[user.role] || user.role) : '';
    byId('account-name').textContent = user?.username || '';
    byId('user-id').textContent = user?.id ?? '';
    byId('verified-at').textContent = user ? new Date().toLocaleTimeString('zh-CN', { hour12: false }) : '';
  }

  function message(text, tone = 'info') {
    status.textContent = text;
    status.dataset.tone = tone;
  }

  function record(label, failed = false) {
    const list = byId('activity-list');
    list.querySelector('.empty-activity')?.remove();
    const item = document.createElement('li');
    if (failed) item.className = 'failed';
    const text = document.createElement('span');
    text.textContent = label;
    const time = document.createElement('time');
    const now = new Date();
    time.dateTime = now.toISOString();
    time.textContent = now.toLocaleTimeString('zh-CN', { hour12: false });
    item.append(text, time);
    list.prepend(item);
    while (list.children.length > 4) list.lastElementChild.remove();
  }

  async function run(label, action) {
    if (busy) return;
    busy = true;
    byId('login-fields').disabled = true;
    document.querySelectorAll('#account-panel button').forEach((button) => { button.disabled = true; });
    document.querySelector('main').setAttribute('aria-busy', 'true');
    message(`${label}…`);
    try { await action(); }
    catch (error) {
      if (error.statusCode === 401) { access = null; renderUser(null); }
      message(error.message, 'error');
      record(`${label}失败`, true);
    } finally {
      busy = false;
      byId('login-fields').disabled = false;
      document.querySelectorAll('#account-panel button').forEach((button) => { button.disabled = false; });
      document.querySelector('main').setAttribute('aria-busy', 'false');
    }
  }

  byId('toggle-password').addEventListener('click', () => {
    const visible = password.type === 'password';
    password.type = visible ? 'text' : 'password';
    byId('toggle-password').textContent = visible ? '隐藏' : '显示';
    byId('toggle-password').setAttribute('aria-pressed', String(visible));
  });

  form.addEventListener('submit', (event) => {
    event.preventDefault();
    const username = byId('username').value.trim();
    if (!username) { message('请输入账号。', 'error'); byId('username').focus(); return; }
    const submittedPassword = password.value;
    run('登录', async () => {
      access = await authPost('login', { username, password: submittedPassword });
      password.value = '';
      password.type = 'password';
      byId('toggle-password').textContent = '显示';
      byId('toggle-password').setAttribute('aria-pressed', 'false');
      await loadUser();
      message('登录成功，已验证当前用户身份。', 'success');
      record('账号登录与身份验证成功');
      byId('account-title').focus();
    });
  });

  byId('check-user').addEventListener('click', () => run('验证当前用户', async () => {
    if (!access) await refreshAccess();
    await loadUser();
    message('身份验证通过，当前登录有效。', 'success');
    record('当前用户验证成功');
  }));

  byId('refresh-session').addEventListener('click', () => run('刷新登录状态', async () => {
    await refreshAccess();
    await loadUser(false);
    message('登录状态已刷新，当前用户身份验证通过。', 'success');
    record('登录状态刷新成功');
  }));

  byId('logout').addEventListener('click', () => run('退出登录', async () => {
    try { await authPost('logout'); }
    catch (error) { throw new ApiError(`退出未完成：${error.message} 请重试退出。`, error.statusCode); }
    access = null;
    renderUser(null);
    password.value = '';
    message('已退出登录，可以重新登录或切换账号。', 'success');
    record('退出登录成功');
    // The fieldset is re-enabled by run() before focus is moved.
    setTimeout(() => byId('username').focus(), 0);
  }));

  run('检查登录状态', async () => {
    try {
      await refreshAccess();
      await loadUser(false);
      message('已恢复登录，当前用户身份验证通过。', 'success');
      record('恢复登录成功');
    } catch (error) {
      renderUser(null);
      if (error.statusCode !== 401) throw error;
      message('请输入账号和密码开始验证。');
    }
  });
})();
