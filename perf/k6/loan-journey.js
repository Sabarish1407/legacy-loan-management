import http from 'k6/http';
import { check } from 'k6';

const BASE = __ENV.BASE_URL;
const AUTH = __ENV.NEURO_AUTHORIZATION;

function call(method, path, label, body) {
  const headers = { Authorization: AUTH };
  if (body) headers['Content-Type'] = 'application/json';
  return http.request(method, BASE + path, body ? JSON.stringify(body) : null,
                      { headers, tags: { endpoint: label } });
}

export default function () {
  const u = `${__VU}${__ITER}${Date.now()}`;

  const c = call('POST', '/api/customers', 'POST /api/customers', {
    firstName: 'Perf', lastName: 'User', email: `perf${u}@example.com`,
    phone: '+911234567890', nationalId: `NID${u}`.slice(0, 50), address: '1 Test Street',
    dateOfBirth: '1990-01-01', monthlyIncome: 80000, employmentType: 'SALARIED', creditScore: 750 });
  if (!check(c, { 'customer created': r => r.status === 201 })) return;
  const customerId = c.json('data.id');

  const a = call('POST', '/api/loans/applications', 'POST /api/loans/applications', {
    customerId, loanType: 'PERSONAL', requestedAmount: 100000, interestRate: 12,
    tenureMonths: 24, employmentType: 'SALARIED', monthlyIncome: 80000 });
  if (!check(a, { 'application submitted': r => r.status === 201 })) return;
  const appId = a.json('data.id');

  const ap = call('PATCH', `/api/loans/applications/${appId}/approve`,
                  'PATCH /api/loans/applications/:id/approve', { reviewNotes: 'perf' });
  if (!check(ap, { 'approved': r => r.status === 200 })) return;

  const d = call('POST', `/api/loans/${appId}/disburse`, 'POST /api/loans/:loanId/disburse', {});
  if (!check(d, { 'disbursed': r => r.status === 201 })) return;
  const accountId = d.json('data.loanAccountId');

  const p = call('POST', `/api/loans/${accountId}/repayments`, 'POST /api/loans/:loanId/repayments',
                 { idempotencyKey: `perf-${u}`, amount: 1000 });
  check(p, { 'repayment accepted': r => r.status === 201 });

  call('GET', `/api/loans/${accountId}/balance`, 'GET /api/loans/:loanId/balance');
}
