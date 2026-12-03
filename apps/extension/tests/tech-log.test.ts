import { describe, expect, it } from 'vitest';
import { appendTechLog, statusOf, TECH_LOG_MAX, type TechLogEntry } from '@sulo/core/net/tech-log';

const e = (at: number): TechLogEntry => ({ at, fn: 'core_session_time_remaining', status: 'ok' });

describe('technical log', () => {
  it('keeps the newest 300, newest first', () => {
    let log: TechLogEntry[] = [];
    for (let i = 0; i < TECH_LOG_MAX + 20; i += 1) log = appendTechLog(log, e(i));
    expect(log).toHaveLength(300);
    expect(log[0]?.at).toBe(TECH_LOG_MAX + 19);
  });
  it('holds only time, function names and status', () => {
    expect(Object.keys(e(1)).sort()).toEqual(['at', 'fn', 'status']);
    expect(statusOf({ kind: 'refused', reason: 'BACKING_OFF' })).toBe('refused:BACKING_OFF');
    expect(statusOf({ kind: 'ok' })).toBe('ok');
  });
  it('an HTTP error carries its status code, and nothing else', () => {
    expect(statusOf({ kind: 'http_error', status: 403 })).toBe('http_error 403');
    expect(statusOf({ kind: 'http_error' })).toBe('http_error');
    // Only a whole number of an HTTP status ever joins the line.
    expect(statusOf({ kind: 'http_error', status: Number.NaN })).toBe('http_error');
    expect(statusOf({ kind: 'http_error', status: 40_300 })).toBe('http_error');
    expect(statusOf({ kind: 'ok', status: 200 })).toBe('ok');
  });
});
