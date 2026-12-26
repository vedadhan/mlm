import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';

import { AxiosError } from 'axios';

import apiClient from '@/services/api/client';

// Answers API calls in tests with the backend's own sample data (what MOCK_DATA=true serves), so a test
// fails when a service calls an endpoint the backend does not have.
const MOCK_DIR = resolve(process.cwd(), '../backend/ayuvexa-backend/src/main/resources/mock');
const json = (file) => JSON.parse(readFileSync(resolve(MOCK_DIR, file), 'utf8'));

export const MEMBER = Object.freeze({ userId: 'AYU100245', password: 'demo@123' });
export const ADMIN = Object.freeze({ username: 'ADMIN', password: '12345' });

const session = (role, user) => ({
  role,
  token: `token-of-${user.id}`,
  user,
  restrictions: role === 'member' ? { login: false, payout: false, withdrawal: false } : null,
  mustChangePassword: false,
});
const MEMBER_SESSION = session('member', {
  id: MEMBER.userId,
  name: 'Arjun Mehta',
  email: 'arjun.mehta@example.com',
});
const ADMIN_SESSION = session('admin', { id: 'ADMIN', name: 'Administrator', email: 'admin@ayuvexa.com' });

export class Fail {
  constructor(status, message) {
    Object.assign(this, { status, body: { status, message } });
  }
}

// These always run for real on the server, so they have no sample data
const REAL = {
  'POST /auth/login': ({ body }) =>
    body.password === MEMBER.password ? MEMBER_SESSION : new Fail(401, 'Invalid Member ID or password'),
  'POST /auth/admin/login': ({ body }) =>
    body.password === ADMIN.password ? ADMIN_SESSION : new Fail(401, 'Invalid admin credentials'),
  'GET /auth/session': () => MEMBER_SESSION,
  'POST /auth/logout': () => null,
  'POST /auth/change-password': () => ({ message: 'Password updated successfully' }),
  'POST /auth/forgot-password': () => ({ message: 'Sent' }),
  'GET /health': () => ({ status: 'UP' }),
};

const routes = json('routes.json');
const patterns = [...Object.keys(REAL), ...Object.keys(routes)].map((endpoint) => ({
  endpoint,
  names: [...endpoint.matchAll(/\{(\w+)\}/g)].map((m) => m[1]),
  regex: new RegExp(`^${endpoint.replace(/\{\w+\}/g, '([^/]+)')}$`),
}));

// Fixed paths win over variables, e.g. /admin/genealogy/roots over /admin/genealogy/{memberId}
function match(call) {
  const [found] = patterns.filter((p) => p.regex.test(call)).sort((a, b) => a.names.length - b.names.length);
  if (!found) return null;
  const values = found.regex.exec(call).slice(1).map(decodeURIComponent);
  return { endpoint: found.endpoint, params: Object.fromEntries(found.names.map((n, i) => [n, values[i]])) };
}

function sample(route, { method, params }) {
  if (route.file) return new Blob(['picture'], { type: 'image/png' });
  if (route.tree) return json('data/team.json')[0];
  let data = json(`data/${route.data}.json`);
  if (route.part) data = data[route.part.replace(/^\{(\w+)\}$/, (_, name) => params[name])];
  if (!Array.isArray(data)) return data;
  if (route.id) {
    return (
      data.find((row) => String(row[route.key ?? 'id']) === params[route.id]) ??
      new Fail(404, 'Member not found')
    );
  }
  return method === 'GET' || route.list ? data : data[0];
}

// Installs the fake. `overrides` maps an endpoint ("POST /members/{memberId}/withdrawals") to a function
// that receives the call and returns the reply, a Fail, or throws to simulate a lost connection.
// Returns the list of calls made so far.
export default function fakeApi(overrides = {}) {
  const calls = [];
  apiClient.defaults.adapter = async (config) => {
    const method = config.method.toUpperCase();
    const url = config.url.split('?')[0];
    const found = match(`${method} ${url}`);
    if (!found) throw new Error(`The backend has no endpoint ${method} ${url}`);
    const call = {
      ...found,
      method,
      url,
      query: config.params ?? {},
      body: typeof config.data === 'string' ? JSON.parse(config.data) : config.data,
      headers: config.headers,
    };
    calls.push(call);

    const answer = overrides[found.endpoint] ?? REAL[found.endpoint];
    let data;
    try {
      data = structuredClone(answer ? await answer(call) : sample(routes[found.endpoint], call));
    } catch (error) {
      throw new AxiosError(error.message, AxiosError.ERR_NETWORK, config);
    }
    const failed = answer && data?.body?.status >= 400 && data.status === data.body.status;
    const response = {
      data: failed ? data.body : data,
      status: failed ? data.status : 200,
      headers: {},
      config,
    };
    if (failed) throw new AxiosError('failed', AxiosError.ERR_BAD_REQUEST, config, null, response);
    return response;
  };
  return calls;
}
