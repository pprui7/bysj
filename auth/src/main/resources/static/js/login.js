
(() => {
  'use strict';

  const $ = (id) => document.getElementById(id);

  const form = $('login-form');
  const loginFields = $('login-fields');
  const loginButton = $('login-button');
  const loginLabel = $('login-label');
  const statusBox = $('status');
  const loginPanel = $('login-panel');
  const accountPanel = $('account-panel');
  const sessionBadge = $('session-badge');
  const activity = $('activity');
  const activityList = $('activity-list');

  if (!form) {
    console.error('登录页面缺少 #login-form');
    return;
  }

  function showStatus(message, tone = 'info') {
    if (!statusBox) return;
    statusBox.textContent = message;
    statusBox.dataset.tone = tone;
    statusBox.hidden = false;
  }

  function clearStatus() {
    if (!statusBox) return;
    statusBox.textContent = '';
    statusBox.hidden = true;
    delete statusBox.dataset.tone;
  }

  function addActivity(message, failed = false) {
    if (!activity || !activityList) return;

    const item = document.createElement('li');
    if (failed) item.classList.add('failed');

    const text = document.createElement('span');
    text.textContent = message;

    const time = document.createElement('time');
    time.dateTime = new Date().toISOString();
    time.textContent = new Date().toLocaleTimeString();

    item.append(text, time);
    activityList.prepend(item);
    activity.hidden = false;
  }

  function setBusy(busy, label) {
    if (loginButton) loginButton.disabled = busy;
    if (loginFields) loginFields.disabled = busy;
    if (loginLabel) {
      loginLabel.textContent =
          label || (busy ? '正在登录…' : '登录平台');
    }
  }

  async function readResponse(response) {
    const raw = await response.text();
    let body = null;

    if (raw) {
      try {
        body = JSON.parse(raw);
      } catch {
        body = null;
      }
    }

    if (!response.ok) {
      const message =
          body?.message ||
          body?.msg ||
          body?.error_description ||
          (response.status === 401
              ? '登录状态已失效，请重新登录。'
              : response.status === 403
                  ? '当前账号没有访问权限。'
                  : `请求失败（HTTP ${response.status}）`);

      throw new Error(message);
    }

    if (raw && body === null) {
      throw new Error(
          '服务器返回内容不是有效 JSON，请检查接口响应。'
      );
    }

    if (
        body &&
        (
            body.success === false ||
            body.code === 'UNAUTHORIZED' ||
            body.code === 401
        )
    ) {
      throw new Error(
          body.message || body.msg || '认证失败，请重新登录。'
      );
    }

    return body;
  }

  async function api(url, options = {}) {
    const response = await fetch(url, {
      method: options.method || 'GET',
      credentials: 'same-origin',
      cache: 'no-store',

      headers: {
        Accept: 'application/json',

        ...(options.body
            ? { 'Content-Type': 'application/json' }
            : {}),

        ...(options.headers || {})
      },

      ...(options.body
          ? { body: JSON.stringify(options.body) }
          : {})
    });

    return readResponse(response);
  }

  function unwrap(payload) {
    if (!payload || typeof payload !== 'object') {
      return payload;
    }

    if (payload.data !== undefined) {
      return payload.data;
    }

    if (payload.result !== undefined) {
      return payload.result;
    }

    return payload;
  }

  function firstValue(object, keys, fallback = '') {
    for (const key of keys) {
      if (
          object?.[key] !== undefined &&
          object[key] !== null &&
          object[key] !== ''
      ) {
        return object[key];
      }
    }

    return fallback;
  }

  function showAccount(payload) {
    const user = unwrap(payload) || {};

    const username = firstValue(
        user,
        ['username', 'userName', 'account'],
        $('username')?.value || '已登录'
    );

    const realName = firstValue(
        user,
        ['realName', 'name', 'nickname', 'displayName'],
        username
    );

    const userId = firstValue(
        user,
        ['id', 'userId', 'uid'],
        '—'
    );

    const roleValue = firstValue(
        user,
        ['role', 'userRole', 'roleName'],
        '用户'
    );

    const role = Array.isArray(roleValue)
        ? roleValue.join('、')
        : String(roleValue);

    if ($('real-name')) {
      $('real-name').textContent = String(realName);
    }

    if ($('account-name')) {
      $('account-name').textContent = String(username);
    }

    if ($('user-id')) {
      $('user-id').textContent = String(userId);
    }

    if ($('role')) {
      $('role').textContent = role;
    }

    if ($('avatar')) {
      $('avatar').textContent =
          String(realName).trim().charAt(0) || 'U';
    }

    if ($('verified-at')) {
      $('verified-at').textContent =
          new Date().toLocaleString();
    }

    if (loginPanel) loginPanel.hidden = true;
    if (accountPanel) accountPanel.hidden = false;

    if (sessionBadge) {
      sessionBadge.textContent = '已登录';
      sessionBadge.classList.add('signed-in');
    }
  }

  function showLogin() {
    if (loginPanel) loginPanel.hidden = false;
    if (accountPanel) accountPanel.hidden = true;

    if (sessionBadge) {
      sessionBadge.textContent = '未登录';
      sessionBadge.classList.remove('signed-in');
    }
  }

  async function loadCurrentUser() {
    const payload = await api('/auth/info');
    showAccount(payload);
    return payload;
  }

  async function refreshAndLoadUser() {
    await api('/auth/refresh', {
      method: 'POST'
    });

    return loadCurrentUser();
  }

  // 登录
  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    clearStatus();

    const username = $('username')?.value.trim();
    const password = $('password')?.value;

    if (!username || !password) {
      showStatus('请输入账号和密码。', 'error');
      return;
    }

    setBusy(true, '正在登录…');

    try {
      await api('/auth/login', {
        method: 'POST',
        body: {
          username,
          password
        }
      });

      // 登录成功后验证 Cookie 是否生效
      await loadCurrentUser();

      if ($('password')) {
        $('password').value = '';
      }

      showStatus('登录成功，欢迎回来。', 'success');
      addActivity('登录成功');

    } catch (error) {
      showLogin();

      showStatus(
          error.message || '登录失败，请稍后重试。',
          'error'
      );

      addActivity(
          error.message || '登录失败',
          true
      );

    } finally {
      setBusy(false, '登录平台');
    }
  });

  // 显示 / 隐藏密码
  $('toggle-password')?.addEventListener('click', () => {
    const input = $('password');
    const button = $('toggle-password');

    if (!input || !button) return;

    const visible = input.type === 'password';

    input.type = visible ? 'text' : 'password';
    button.textContent = visible ? '隐藏' : '显示';

    button.setAttribute(
        'aria-pressed',
        String(visible)
    );
  });

  // 忘记密码提示
  $('account-help')?.addEventListener('click', () => {
    const note = $('help-note');
    const button = $('account-help');

    if (!note || !button) return;

    note.hidden = !note.hidden;

    button.setAttribute(
        'aria-expanded',
        String(!note.hidden)
    );
  });

  // 更新个人信息
  $('check-user')?.addEventListener('click', async () => {
    clearStatus();

    try {
      await loadCurrentUser();

      showStatus('个人信息已更新。', 'success');
      addActivity('更新个人信息成功');

    } catch (error) {
      showStatus(
          error.message || '获取个人信息失败。',
          'error'
      );

      addActivity('更新个人信息失败', true);
    }
  });

  // 刷新登录状态
  $('refresh-session')?.addEventListener(
      'click',
      async () => {
        clearStatus();

        try {
          await refreshAndLoadUser();

          showStatus('登录状态已刷新。', 'success');
          addActivity('刷新登录状态成功');

        } catch (error) {
          showLogin();

          showStatus(
              error.message || '刷新登录状态失败，请重新登录。',
              'error'
          );

          addActivity('刷新登录状态失败', true);
        }
      }
  );

  // 退出登录
  $('logout')?.addEventListener('click', async () => {
    clearStatus();

    try {
      await api('/auth/logout', {
        method: 'POST'
      });

      showLogin();
      showStatus('已退出登录。', 'success');
      addActivity('退出登录成功');

    } catch (error) {
      showLogin();

      showStatus(
          error.message || '退出请求未成功，请稍后重试。',
          'error'
      );

      addActivity('退出登录请求失败', true);
    }
  });

  // 页面加载时恢复登录状态
  (async () => {
    try {
      await loadCurrentUser();
      addActivity('已恢复现有登录状态');

    } catch (error) {
      try {
        await refreshAndLoadUser();

        addActivity('已通过刷新令牌恢复登录状态');

      } catch {
        showLogin();
      }
    }
  })();

})();
