import { deepEqual, equal, doesNotMatch, match } from 'node:assert/strict';
import { test } from 'node:test';
import { safeSummary, summaryOutputs } from './summary.js';

const data = {
  setup_data: { sessions: [{ cookie: 'fixture-cookie', token: 'fixture-csrf' }] },
  unexpectedExtension: 'fixture-extra-private-value',
  root_group: { name: '', path: '', id: 'root', groups: [],
    checks: [{ name: 'successful response', path: '::successful response', id: 'check', passes: 3, fails: 1 }] },
  metrics: {
    requests: { type: 'counter', values: { count: 4, rate: 2 } },
    errors: { type: 'rate', values: { rate: 0.25, passes: 1, fails: 3 }, thresholds: { 'rate<0.1': { ok: false } } },
    delay: { type: 'trend', values: { 'p(95)': 50, avg: 22 }, thresholds: { 'p(95)<60': { ok: true } } },
  },
};

test('retains checks, flat metrics and the legacy threshold meaning', () => {
  const summary = safeSummary(data);
  deepEqual(summary.metrics.requests, { count: 4, rate: 2 });
  deepEqual(summary.metrics.errors, { value: 0.25, passes: 1, fails: 3, thresholds: { 'rate<0.1': true } });
  deepEqual(summary.metrics.delay, { 'p(95)': 50, avg: 22, thresholds: { 'p(95)<60': false } });
  equal(summary.root_group.checks['successful response'].passes, 3);
});

test('allowlists summary fields and omits setup credentials from both outputs', () => {
  const outputs = summaryOutputs(data, '/results/summary.json');
  for (const output of Object.values(outputs)) doesNotMatch(output, /fixture-cookie|fixture-csrf|fixture-extra-private-value|setup_data/);
  deepEqual(JSON.parse(outputs['/results/summary.json']), safeSummary(data));
  match(outputs.stdout, /requests:/);
  deepEqual(Object.keys(summaryOutputs(data)), ['stdout']);
});
