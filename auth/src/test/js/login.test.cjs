const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');

const staticRoot = path.join(__dirname, '../../main/resources/static');
const script = fs.readFileSync(path.join(staticRoot, 'js/login.js'), 'utf8');
const html = fs.readFileSync(path.join(staticRoot, 'index.html'), 'utf8');

// Lightweight DOM boundary; run the actual page script and only stub HTTP responses.
function page(responses, bootstrap = noSession) {
  responses = [...bootstrap, ...responses];
  const elements = new Map();
  function element() {
    return { value: '', type: 'password', hidden: false, disabled: false, textContent: '',
      dataset: {}, children: [], listeners: {}, attributes: {}, classList: { toggle() {} },
      setAttribute(key, value) { this.attributes[key] = value; },
      addEventListener(name, fn) { this.listeners[name] = fn; }, focus() {},
      append(...items) { this.children.push(...items); },
      prepend(item) { item.parent = this; this.children.unshift(item); },
      remove() { this.parent.children.pop(); },
      get lastElementChild() { return this.children.at(-1); }
    };
  }
  for (const match of html.matchAll(/id="([^"]+)"/g)) elements.set(match[1], element());
  const main = element();
  const calls = [];
  const document = {
    getElementById(id) { assert.ok(elements.has(id), `Missing DOM id: ${id}`); return elements.get(id); },
    createElement: element,
    querySelector: () => main,
    querySelectorAll: () => ['check-user', 'refresh-session', 'logout'].map(id => elements.get(id))
  };
  vm.runInNewContext(script, { document, AbortSignal, Date, navigator: {},
    async fetch(url, options) {
      calls.push({ url, options });
      const next = responses.shift();
      assert.ok(next, `Unexpected request: ${url}`);
      assert.equal(url, next.path);
      if (next.check) next.check(options);
      if (next.error) throw next.error;
      return { status: next.status || 200, ok: !next.status || next.status < 400,
        json: async () => next.body };
    }
  });
  const get = id => elements.get(id);
  const ready = new Promise(setImmediate);
  return { get, calls, ready, async click(id) { await get(id).listeners.click(); },
    async login() {
      await ready;
      get('username').value = ' student01 ';
      get('password').value = 'test-password';
      await get('login-form').listeners.submit({ preventDefault() {} });
    }
  };
}
const ok = data => ({ code: '200', message: '操作成功', data });
const tokenResponse = n => ok({ accessToken: `access-${n}` });
const csrf = n => ({ path: '/auth/csrf', body: ok({ headerName: 'X-XSRF-TOKEN', token: `csrf-${n}` }) });
const noSession = [csrf(0), { path: '/auth/refresh', status: 401,
  body: { code: '401', message: '登录已失效', data: null } }];
const info = role => ({ path: '/auth/info', body: ok({ id: 7, username: 'student01', realName: '测试用户', role }) });
const login = { path: '/auth/login', body: tokenResponse(1), check: options => {
  assert.equal(options.method, 'POST');
  assert.equal(options.credentials, 'same-origin');
  assert.equal(options.headers['X-XSRF-TOKEN'], 'csrf-1');
  assert.deepEqual(JSON.parse(options.body), { username: 'student01', password: 'test-password' });
}};
const cookiePost = csrfValue => options => {
  assert.equal(options.credentials, 'same-origin');
  assert.equal(options.headers['X-XSRF-TOKEN'], csrfValue);
  assert.equal(options.headers.Authorization, undefined);
  assert.equal(options.body, undefined);
};

for (const role of ['STUDENT', 'TEACHER']) test(`login displays ${role} without a refresh token in JSON`, async () => {
  const p = page([csrf(1), login, info(role)]);
  await p.login();
  assert.equal(p.get('account-panel').hidden, false);
  assert.equal(p.get('role').textContent, role === 'STUDENT' ? '学生' : '教师');
  assert.equal(p.get('password').value, '');
  assert.equal(p.get('login-fields').disabled, false);
});

test('refresh and logout use cookies plus fresh CSRF headers, never a token request body', async () => {
  const p = page([csrf(1), login, info('STUDENT'), csrf(2), {
    path: '/auth/refresh', body: tokenResponse(2), check: cookiePost('csrf-2')
  }, { ...info('STUDENT'), check: o => assert.equal(o.headers.Authorization, 'Bearer access-2') }, csrf(3), {
    path: '/auth/logout', body: ok(null), check: cookiePost('csrf-3')
  }]);
  await p.login(); await p.click('refresh-session'); await p.click('logout');
  assert.equal(p.get('account-panel').hidden, true);
  assert.equal(p.get('session-badge').textContent, '未登录');
});

test('business error with HTTP 200 is not treated as successful login', async () => {
  const p = page([csrf(1), { path: '/auth/login', body: { code: '401', message: '账号或密码错误', data: null } }]);
  await p.login();
  assert.equal(p.get('account-panel').hidden, true);
  assert.equal(p.get('status').textContent, '账号或密码错误');
});

test('expired access refreshes once and retries current user', async () => {
  const p = page([csrf(1), login, { path: '/auth/info', status: 401, body: { code: '401', message: '已过期', data: null } },
    csrf(2), { path: '/auth/refresh', body: tokenResponse(2) }, info('STUDENT')]);
  await p.login();
  assert.equal(p.calls.length, 8);
  assert.equal(p.get('role').textContent, '学生');
});

test('expired refresh returns to login without a retry loop', async () => {
  const p = page([csrf(1), login, info('STUDENT'), csrf(2), { path: '/auth/refresh', status: 401,
    body: { code: '401', message: '请重新登录', data: null } }]);
  await p.login(); await p.click('refresh-session');
  assert.equal(p.get('account-panel').hidden, true);
  assert.equal(p.calls.length, 7);
});

test('failed logout retains access for retry and does not claim success', async () => {
  const p = page([csrf(1), login, info('STUDENT'), csrf(2), { path: '/auth/logout', status: 503,
    body: { code: '503', message: '服务暂时不可用', data: null } }, csrf(3),
    { path: '/auth/logout', body: ok(null) }]);
  await p.login(); await p.click('logout');
  assert.equal(p.get('account-panel').hidden, false);
  assert.equal(p.get('status').dataset.tone, 'error');
  await p.click('logout');
  assert.equal(p.get('account-panel').hidden, true);
});

test('CSRF acquisition failure prevents submitting credentials and enables retry', async () => {
  const p = page([{ path: '/auth/csrf', error: new TypeError('network') }]);
  await p.login();
  assert.equal(p.get('login-fields').disabled, false);
  assert.match(p.get('status').textContent, /无法连接服务器/);
  assert.equal(p.calls.filter(c => c.url === '/auth/login').length, 0);
});

test('CSRF rejection is displayed without replaying the POST', async () => {
  const p = page([csrf(1), { path: '/auth/login', status: 403,
    body: { code: '403', message: '请求校验失败', data: null } }]);
  await p.login();
  assert.equal(p.get('status').textContent, '请求校验失败');
  assert.equal(p.calls.filter(c => c.url === '/auth/login').length, 1);
});

test('double submission sends only one login request', async () => {
  const p = page([csrf(1), login, info('STUDENT')]);
  await Promise.all([p.login(), p.login()]);
  assert.equal(p.calls.filter(c => c.url === '/auth/login').length, 1);
});

test('new page silently stays logged out when no refresh cookie exists', async () => {
  const p = page([]);
  await p.ready;
  assert.equal(p.calls.length, 2);
  assert.equal(p.get('account-panel').hidden, true);
  assert.equal(p.get('status').hidden, true);
});

test('new page restores access from HttpOnly cookie and loads the profile', async () => {
  const p = page([], [csrf(0), { path: '/auth/refresh', body: tokenResponse(2), check: cookiePost('csrf-0') }, info('TEACHER')]);
  await p.ready;
  assert.equal(p.get('account-panel').hidden, false);
  assert.equal(p.get('role').textContent, '教师');
  assert.equal(p.get('status').dataset.tone, 'success');
});

test('restore network failure leaves the login form usable', async () => {
  const p = page([], [{ path: '/auth/csrf', error: new TypeError('offline') }]);
  await p.ready;
  assert.equal(p.get('login-fields').disabled, false);
  assert.equal(p.get('account-panel').hidden, true);
  assert.equal(p.get('status').dataset.tone, 'error');
});
