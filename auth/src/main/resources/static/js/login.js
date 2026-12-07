
(() => {
  'use strict';

  // 前后端同源时保持空字符串。
  // 如果后端是 localhost:8080，而前端是 localhost:8000，
  // 则改为：http://localhost:8080
  const API_BASE = '';

  const AUTH = '/auth';

  // Access Token 仅存放在当前 JS 内存
  let accessToken = null;

  // 避免多个请求同时刷新 Token
  let refreshPromise = null;

  const $ = (id) => document.getElementById(id);

  const el = {
    loginPanel: $('login-panel'),
    accountPanel: $('account-panel'),
    loginForm: $('login-form'),
    loginFields: $('login-fields'),

    username: $('username'),
    password: $('password'),
    loginButton: $('login-button'),
    loginLabel: $('login-label'),

    togglePassword: $('toggle-password'),
    accountHelp: $('account-help'),
    helpNote: $('help-note'),

    status: $('status'),
    sessionBadge: $('session-badge'),

    realName: $('real-name'),
    role: $('role'),
    avatar: $('avatar'),
    accountName: $('account-name'),
    userId: $('user-id'),
    verifiedAt: $('verified-at'),

    checkUser: $('check-user'),
    refreshSession: $('refresh-session'),
    logout: $('logout'),

    activity: $('activity'),
    activityList: $('activity-list')
  };

  // -------------------------
  // 响应数据解析
  // -------------------------

  function unwrapData(result) {
    let data = result;

    for (let i = 0; i < 6; i++) {
      if (!data || typeof data !== 'object') {
        break;
      }

      if (
          Object.prototype.hasOwnProperty.call(data, 'accessToken') ||
          Object.prototype.hasOwnProperty.call(data, 'refreshToken') ||
          Object.prototype.hasOwnProperty.call(data, 'username') ||
          Object.prototype.hasOwnProperty.call(data, 'realName') ||
          Object.prototype.hasOwnProperty.call(data, 'userId') ||
          Object.prototype.hasOwnProperty.call(data, 'id')
      ) {
        return data;
      }

      if (data.data != null) {
        data = data.data;
      } else if (data.result != null) {
        data = data.result;
      } else if (data.payload != null) {
        data = data.payload;
      } else {
        break;
      }
    }

    return data;
  }

  function getErrorMessage(data, fallback) {
    return (
        data?.message ||
        data?.msg ||
        data?.error ||
        fallback
    );
  }

  // -------------------------
  // 页面提示
  // -------------------------

  function showStatus(message, type = 'info') {
    el.status.textContent = message;
    el.status.dataset.type = type;
    el.status.hidden = false;
  }

  function hideStatus() {
    el.status.hidden = true;
    el.status.textContent = '';
  }

  function setBadge(loggedIn) {
    el.sessionBadge.textContent =
        loggedIn ? '已登录' : '未登录';

    el.sessionBadge.dataset.loggedIn =
        String(loggedIn);
  }

  function showLoginPanel() {
    el.loginPanel.hidden = false;
    el.accountPanel.hidden = true;
    setBadge(false);
  }

  function showAccountPanel() {
    el.loginPanel.hidden = true;
    el.accountPanel.hidden = false;
    setBadge(true);
  }

  function setLoginLoading(loading) {
    el.loginButton.disabled = loading;
    el.loginFields.disabled = loading;

    el.loginLabel.textContent =
        loading ? '正在登录...' : '登录平台';
  }

  // -------------------------
  // 操作记录
  // -------------------------

  function addActivity(message) {
    const item = document.createElement('li');
    const time = new Date().toLocaleTimeString('zh-CN');

    item.textContent = `${time} · ${message}`;

    el.activityList.prepend(item);
    el.activity.hidden = false;
  }

  // -------------------------
  // 统一 HTTP 请求
  // -------------------------

  async function request(path, options = {}, config = {}) {
    const {
      useAccessToken = true,
      retry = true
    } = config;

    const headers = new Headers(options.headers || {});

    headers.set('Accept', 'application/json');

    // 普通业务接口携带 Access Token
    if (useAccessToken && accessToken) {
      headers.set(
          'Authorization',
          `Bearer ${accessToken}`
      );
    }

    let response;

    try {
      response = await fetch(`${API_BASE}${path}`, {
        ...options,
        headers,

        // 浏览器自动携带 HttpOnly Cookie
        credentials: 'same-origin',

        cache: 'no-store'
      });
    } catch (error) {
      throw new Error('无法连接服务器，请检查网络和后端服务');
    }

    // Access Token 失效，自动刷新后重试一次
    if (
        response.status === 401 &&
        useAccessToken &&
        retry &&
        path !== `${AUTH}/refresh`
    ) {
      const refreshed = await refreshAccessToken();

      if (refreshed) {
        return request(
            path,
            options,
            {
              useAccessToken: true,
              retry: false
            }
        );
      }

      accessToken = null;
    }

    const responseText = await response.text();

    let result = null;

    if (responseText) {
      try {
        result = JSON.parse(responseText);
      } catch {
        if (response.ok) {
          throw new Error('服务器返回的不是有效 JSON');
        }
      }
    }

    if (!response.ok) {
      throw new Error(
          getErrorMessage(
              result,
              `请求失败，HTTP ${response.status}`
          )
      );
    }

    // 如果后端使用业务状态码，按常见约定判断
    if (
        result &&
        result.code != null &&
        ![0, 200, '0', '200'].includes(result.code)
    ) {
      throw new Error(
          getErrorMessage(result, '服务器处理请求失败')
      );
    }

    return result;
  }

  // -------------------------
  // 保存 Access Token
  // -------------------------

  function saveAccessToken(result) {
    const data = unwrapData(result);

    if (
        !data ||
        typeof data.accessToken !== 'string' ||
        !data.accessToken.trim()
    ) {
      console.error('登录或刷新接口返回内容：', result);

      throw new Error(
          '服务器没有返回 Access Token，请检查后端响应'
      );
    }

    accessToken = data.accessToken;

    return data;
  }

  // -------------------------
  // 登录
  // -------------------------

  async function login(username, password) {
    const result = await request(
        `${AUTH}/login`,
        {
          method: 'POST',

          headers: {
            'Content-Type': 'application/json'
          },

          // 账号密码只放在 POST 请求体中
          // 不使用 URL 参数
          body: JSON.stringify({
            username: username,
            password: password
          })
        },
        {
          useAccessToken: false,
          retry: false
        }
    );

    saveAccessToken(result);

    addActivity('账号登录成功');

    return true;
  }

  // -------------------------
  // 刷新 Access Token
  // -------------------------

  async function refreshAccessToken() {
    if (refreshPromise) {
      return refreshPromise;
    }

    refreshPromise = (async () => {
      try {
        const result = await request(
            `${AUTH}/refresh`,
            {
              method: 'POST'
            },
            {
              useAccessToken: false,
              retry: false
            }
        );

        saveAccessToken(result);

        return true;

      } catch (error) {
        accessToken = null;

        console.warn(
            '刷新 Access Token 失败：',
            error.message
        );

        return false;

      } finally {
        refreshPromise = null;
      }
    })();

    return refreshPromise;
  }

  // -------------------------
  // 获取用户信息
  // -------------------------

  async function getUserInfo() {
    const result = await request(
        `${AUTH}/info`,
        {
          method: 'GET'
        }
    );

    return unwrapData(result);
  }

  // -------------------------
  // 显示用户信息
  // -------------------------

  function displayUser(user) {
    if (!user || typeof user !== 'object') {
      throw new Error('无法获取用户信息');
    }

    const name =
        user.realName ||
        user.username ||
        user.name ||
        '用户';

    const username =
        user.username ||
        user.account ||
        '—';

    const id =
        user.id ??
        user.userId ??
        '—';

    const role =
        user.role ||
        user.userRole ||
        '用户';

    el.realName.textContent = name;
    el.role.textContent = role;
    el.accountName.textContent = username;
    el.userId.textContent = String(id);

    el.avatar.textContent =
        String(name).trim().charAt(0) || 'U';

    el.verifiedAt.textContent =
        new Date().toLocaleString('zh-CN');

    showAccountPanel();
  }

  // -------------------------
  // 登录表单提交
  // -------------------------

  el.loginForm.addEventListener('submit', async (event) => {
    event.preventDefault();

    hideStatus();

    const username = el.username.value.trim();
    const password = el.password.value;

    if (!username || !password) {
      showStatus('请输入账号和密码', 'error');
      return;
    }

    setLoginLoading(true);

    try {
      // 先登录
      await login(username, password);

      // 再获取用户信息
      const user = await getUserInfo();

      displayUser(user);

      // 登录成功后清空密码输入框
      el.password.value = '';

      showStatus(
          `欢迎回来，${user.realName || user.username || ''}`,
          'success'
      );

    } catch (error) {
      accessToken = null;

      showStatus(error.message, 'error');

      addActivity('登录失败：' + error.message);

    } finally {
      setLoginLoading(false);
    }
  });

  // -------------------------
  // 显示 / 隐藏密码
  // -------------------------

  el.togglePassword.addEventListener('click', () => {
    const visible = el.password.type === 'text';

    el.password.type = visible ? 'password' : 'text';

    el.togglePassword.textContent =
        visible ? '显示' : '隐藏';

    el.togglePassword.setAttribute(
        'aria-pressed',
        String(!visible)
    );
  });

  // -------------------------
  // 忘记密码提示
  // -------------------------

  el.accountHelp.addEventListener('click', () => {
    const expanded =
        el.accountHelp.getAttribute('aria-expanded') === 'true';

    el.accountHelp.setAttribute(
        'aria-expanded',
        String(!expanded)
    );

    el.helpNote.hidden = expanded;
  });

  // -------------------------
  // 更新个人信息
  // -------------------------

  el.checkUser.addEventListener('click', async () => {
    el.checkUser.disabled = true;

    try {
      const user = await getUserInfo();

      displayUser(user);

      showStatus('个人信息更新成功', 'success');

      addActivity('更新个人信息成功');

    } catch (error) {
      showStatus(error.message, 'error');

    } finally {
      el.checkUser.disabled = false;
    }
  });

  // -------------------------
  // 手动刷新登录状态
  // -------------------------

  el.refreshSession.addEventListener('click', async () => {
    el.refreshSession.disabled = true;

    try {
      const refreshed = await refreshAccessToken();

      if (!refreshed) {
        throw new Error('登录状态已失效，请重新登录');
      }

      const user = await getUserInfo();

      displayUser(user);

      showStatus('登录状态刷新成功', 'success');

      addActivity('刷新登录状态成功');

    } catch (error) {
      accessToken = null;

      showLoginPanel();

      showStatus(error.message, 'error');

    } finally {
      el.refreshSession.disabled = false;
    }
  });

  // -------------------------
  // 退出登录
  // -------------------------

  el.logout.addEventListener('click', async () => {
    el.logout.disabled = true;

    try {
      await request(
          `${AUTH}/logout`,
          {
            method: 'POST'
          },
          {
            useAccessToken: false,
            retry: false
          }
      );

      showStatus('退出登录成功', 'success');

      addActivity('退出登录成功');

    } catch (error) {
      showStatus(
          '退出请求失败：' + error.message,
          'error'
      );

    } finally {
      // 清除内存中的 Access Token
      accessToken = null;

      el.logout.disabled = false;

      showLoginPanel();
    }
  });

  // -------------------------
  // 页面初始化：恢复登录
  // -------------------------

  async function initialize() {
    showLoginPanel();
    hideStatus();
    setLoginLoading(false);

    try {
      // 浏览器自动携带 Refresh Token Cookie
      const refreshed = await refreshAccessToken();

      if (!refreshed) {
        accessToken = null;
        return;
      }

      // 获取当前用户信息
      const user = await getUserInfo();

      displayUser(user);

      showStatus('已自动恢复登录状态', 'success');

      addActivity('通过 Refresh Token Cookie 恢复登录');

    } catch (error) {
      accessToken = null;

      showLoginPanel();

      console.warn('自动恢复登录失败：', error.message);
    }
  }

  // 启动
  initialize();

})();
