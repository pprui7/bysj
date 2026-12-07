
(() => {
  'use strict';

  const byId = (id) => document.getElementById(id);
  const form = byId('login-form');
  const password = byId('password');
  const status = byId('status');
  const badge = byId('session-badge');

  // 两个 Token 都只保存在 JavaScript 内存中
  let access = null;
  let refresh = null;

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
      response = await fetch(`/auth/${path}`, {
        ...options,
        credentials: 'omit',
        cache: 'no-store',
        signal: AbortSignal.timeout(12000)
      });
    } catch (error) {
      throw new ApiError(
          error.name === 'TimeoutError'
              ? '请求超时，请稍后重试。'
              : '无法连接服务器，请检查网络后重试。',
          0
      );
    }

    let body;

    try {
      body = await response.json();
    } catch {
      throw new ApiError(
          response.status === 401
              ? '登录已失效，请重新登录。'
              : '服务器返回了无法识别的响应，请稍后重试。',
          response.status
      );
    }

    if (!response.ok || body?.code !== '200') {
      throw new ApiError(
          body?.message || `请求失败（${response.status}）`,
          response.ok ? Number(body?.code) || 500 : response.status
      );
    }

    return body.data;
  }

  // 登录
  function loginRequest(username, password) {
    return request('login', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json'
      },
      body: JSON.stringify({ username, password })
    });
  }

  // 保存两个 Token
  function saveTokens(data) {
    if (
        typeof data?.accessToken !== 'string' ||
        !data.accessToken ||
        typeof data?.refreshToken !== 'string' ||
        !data.refreshToken
    ) {
      throw new ApiError('登录响应不完整，请重新登录。', 401);
    }

    access = data.accessToken;
    refresh = data.refreshToken;
  }

  // 刷新 Access Token
  function refreshAccess() {
    if (!refreshInFlight) {
      refreshInFlight = request('refresh', {
        method: 'POST',
        headers: {
          Authorization: `Bearer ${refresh}`
        }
      })
          .then(saveTokens)
          .finally(() => {
            refreshInFlight = null;
          });
    }

    return refreshInFlight;
  }

  // 获取用户信息
  async function loadUser(retry = true) {
    try {
      const user = await request('info', {
        headers: {
          Authorization: `Bearer ${access}`
        }
      });

      if (!user || typeof user.username !== 'string') {
        throw new ApiError(
            '暂时无法获取个人信息，请点击“更新个人信息”重试。',
            500
        );
      }

      renderUser(user);
    } catch (error) {
      if (error.statusCode !== 401 || !retry) throw error;

      await refreshAccess();
      await loadUser(false);
    }
  }

  // 清空两个 Token
  function clearTokens() {
    access = null;
    refresh = null;
  }

  function renderUser(user) {
    const signedIn = Boolean(access);

    byId('login-panel').hidden = signedIn;
    byId('account-panel').hidden = !signedIn;

    badge.textContent = signedIn ? '已登录' : '未登录';
    badge.classList.toggle('signed-in', signedIn);

    document.title =
        `${signedIn ? '个人账号' : '登录'} · 计算概论`;

    byId('real-name').textContent =
        user?.realName || user?.username || '正在获取个人信息';

    byId('avatar').textContent =
        (user?.realName || user?.username || '·').slice(0, 1);

    byId('role').textContent = user
        ? ({ STUDENT: '学生', TEACHER: '教师' }[user.role] || '课程用户')
        : '';

    byId('account-name').textContent = user?.username || '—';
    byId('user-id').textContent = user?.id ?? '—';

    byId('verified-at').textContent = user
        ? new Date().toLocaleTimeString('zh-CN', { hour12: false })
        : '—';
  }

  function message(text, tone = 'info') {
    status.hidden = false;
    status.textContent = text;
    status.dataset.tone = tone;
  }

  function record(label, failed = false) {
    byId('activity').hidden = false;

    const list = byId('activity-list');
    const item = document.createElement('li');

    if (failed) item.className = 'failed';

    const text = document.createElement('span');
    text.textContent = label;

    const time = document.createElement('time');
    const now = new Date();

    time.dateTime = now.toISOString();
    time.textContent = now.toLocaleTimeString(
        'zh-CN',
        { hour12: false }
    );

    item.append(text, time);
    list.prepend(item);

    while (list.children.length > 4) {
      list.lastElementChild.remove();
    }
  }

  async function run(label, action) {
    if (busy) return;

    busy = true;

    byId('login-fields').disabled = true;

    document.querySelectorAll('#account-panel button')
        .forEach(button => {
          button.disabled = true;
        });

    document.querySelector('main')
        .setAttribute('aria-busy', 'true');

    byId('login-label').textContent = '正在登录…';

    message(`${label}…`);

    try {
      await action();
    } catch (error) {
      if (error.statusCode === 401) {
        clearTokens();
        renderUser(null);
      }

      message(error.message, 'error');
      record(`${label}失败`, true);
    } finally {
      busy = false;

      byId('login-fields').disabled = false;

      document.querySelectorAll('#account-panel button')
          .forEach(button => {
            button.disabled = false;
          });

      document.querySelector('main')
          .setAttribute('aria-busy', 'false');

      byId('login-label').textContent = '登录平台';

      if (!access) byId('username').focus();
    }
  }

  function hidePassword() {
    password.type = 'password';

    byId('toggle-password').textContent = '显示';

    byId('toggle-password')
        .setAttribute('aria-pressed', 'false');
  }

  byId('toggle-password').addEventListener('click', () => {
    const visible = password.type === 'password';

    password.type = visible ? 'text' : 'password';

    byId('toggle-password').textContent =
        visible ? '隐藏' : '显示';

    byId('toggle-password')
        .setAttribute('aria-pressed', String(visible));
  });

  byId('account-help').addEventListener('click', () => {
    const note = byId('help-note');

    note.hidden = !note.hidden;

    byId('account-help')
        .setAttribute('aria-expanded', String(!note.hidden));
  });

  // 登录
  form.addEventListener('submit', event => {
    event.preventDefault();

    const username = byId('username').value.trim();

    if (!username) {
      message('请输入账号。', 'error');
      byId('username').focus();
      return;
    }

    if (!password.value) {
      message('请输入密码。', 'error');
      password.focus();
      return;
    }

    const submittedPassword = password.value;

    return run('登录', async () => {
      saveTokens(
          await loginRequest(username, submittedPassword)
      );

      password.value = '';
      hidePassword();

      renderUser(null);

      await loadUser();

      message('登录成功，欢迎回来。', 'success');
      record('账号登录成功');

      byId('account-title').focus();
    });
  });

  // 更新个人信息
  byId('check-user').addEventListener('click', () =>
      run('更新个人信息', async () => {
        await loadUser();

        message('个人信息已更新，当前登录有效。', 'success');
        record('更新个人信息成功');
      })
  );

  // 刷新登录状态
  byId('refresh-session').addEventListener('click', () =>
      run('刷新登录状态', async () => {
        await refreshAccess();
        await loadUser(false);

        message('登录状态已刷新。', 'success');
        record('刷新登录状态成功');
      })
  );

  // 退出登录
  byId('logout').addEventListener('click', () =>
      run('退出登录', async () => {
        await request('logout', {
          method: 'POST',
          headers: {
            Authorization: `Bearer ${refresh}`
          }
        });

        clearTokens();

        renderUser(null);

        password.value = '';
        hidePassword();

        message('已退出登录，可以重新登录或切换账号。', 'success');
        record('退出登录成功');
      })
  );

  // 页面初始化：内存中没有 Token，因此显示未登录
  clearTokens();
  renderUser(null);

})();
