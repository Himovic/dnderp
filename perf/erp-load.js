// D&D ERP — load test of the key user journeys (k6). Thresholds are parameters (environment variables), not code.
//
//   k6 run -e ERP_API_URL=http://localhost:8080 -e ERP_TOKEN=<access token> -e ERP_COMPANY_ID=<uuid> perf/erp-load.js
//
// Authentication (no credential in this file): the tokens of a user signed in through Keycloak — `node perf/get-token.mjs`
// prints ERP_TOKEN, ERP_REFRESH_TOKEN and ERP_COMPANY_ID for the read-only demo user "auditeur" —, renewed with the
// refresh token before the access token expires (OIDC_TOKEN_URL); or the key of an API client (ERP_API_KEY).
import http from 'k6/http';
import { check, group, sleep } from 'k6';

const API = __ENV.ERP_API_URL || 'http://localhost:8080';
const COMPANY = __ENV.ERP_COMPANY_ID;
const P95_LIST = Number(__ENV.P95_LIST_MS || 800);      // paginated lists
const P95_SEARCH = Number(__ENV.P95_SEARCH_MS || 1000); // global search
const P95_KPI = Number(__ENV.P95_KPI_MS || 2000);       // dashboards (KPI computed on the business tables)
const VUS = Number(__ENV.VUS || 50);

export const options = {
  scenarios: {
    office: {
      executor: 'ramping-vus',
      startVUs: 1,
      stages: [
        { duration: __ENV.RAMP || '1m', target: VUS },
        { duration: __ENV.HOLD || '5m', target: VUS },
        { duration: '30s', target: 0 },
      ],
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    'http_req_duration{journey:list}': [`p(95)<${P95_LIST}`],
    'http_req_duration{journey:search}': [`p(95)<${P95_SEARCH}`],
    'http_req_duration{journey:kpi}': [`p(95)<${P95_KPI}`],
    checks: ['rate>0.99'],
  },
};

const TOKEN_URL = __ENV.OIDC_TOKEN_URL || 'http://localhost:8180/realms/dd-erp/protocol/openid-connect/token';
const CLIENT_ID = __ENV.OIDC_CLIENT_ID || 'dd-erp-web';
const REFRESH_EVERY_S = Number(__ENV.REFRESH_EVERY_S || 240);
let token = __ENV.ERP_TOKEN;
let refreshedAt = Date.now();

/** Renews the access token of this virtual user with the refresh token (Keycloak access tokens last 5 minutes). */
function currentToken() {
  if (__ENV.ERP_REFRESH_TOKEN && Date.now() - refreshedAt > REFRESH_EVERY_S * 1000) {
    const res = http.post(TOKEN_URL, { grant_type: 'refresh_token', client_id: CLIENT_ID,
      refresh_token: __ENV.ERP_REFRESH_TOKEN }, { tags: { journey: 'auth' } });
    if (check(res, { 'token refreshed': (r) => r.status === 200 })) {
      token = res.json('access_token');
      refreshedAt = Date.now();
    }
  }
  return token;
}

function headers() {
  const h = { Accept: 'application/json', 'Accept-Language': 'fr' };
  if (__ENV.ERP_TOKEN) h.Authorization = `Bearer ${currentToken()}`;
  if (__ENV.ERP_API_KEY) h['X-Api-Key'] = __ENV.ERP_API_KEY;
  return { headers: h };
}

function get(path, journey) {
  const res = http.get(`${API}${path}`, Object.assign(headers(), { tags: { journey } }));
  check(res, { [`${journey} 200`]: (r) => r.status === 200 });
  return res;
}

export function setup() {
  if (!COMPANY) throw new Error('ERP_COMPANY_ID is required');
  if (!__ENV.ERP_TOKEN && !__ENV.ERP_API_KEY) throw new Error('ERP_TOKEN or ERP_API_KEY is required');
}

const dashboards = (__ENV.DASHBOARDS || 'FINANCE,SALES,PURCHASING,WMS').split(',');
const terms = ['steak', 'agneau', 'surgel', 'CMD', 'FAC', 'INALCA', 'lot'];

export default function () {
  const year = new Date().getFullYear();
  group('paginated lists', () => {
    const page = Math.floor(Math.random() * 5);
    get(`/api/v1/masterdata/items?companyId=${COMPANY}&page=${page}&size=50&sort=code`, 'list');
    get(`/api/v1/sales/companies/${COMPANY}/orders?page=${page}&size=50`, 'list');
    get(`/api/v1/finance/entries?companyId=${COMPANY}&from=${year}-01-01&to=${year}-12-31&page=${page}&size=50`, 'list');
  });
  group('global search', () => {
    get(`/api/v1/platform/search?q=${encodeURIComponent(terms[Math.floor(Math.random() * terms.length)])}&limit=20`,
      'search');
  });
  group('dashboards', () => {
    const month = `${year}-${String(new Date().getMonth() + 1).padStart(2, '0')}-01`;
    const dashboard = dashboards[Math.floor(Math.random() * dashboards.length)];
    get(`/api/v1/bi/companies/${COMPANY}/dashboards/${dashboard}?month=${month}`, 'kpi');
  });
  sleep(Number(__ENV.THINK_TIME_S || 1));
}
