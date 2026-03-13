import { describe, expect, it } from 'vitest';
import { formatDateTime } from '@/utils/format-date';
import { deepClone } from '@/utils/deep-clone';

describe('formatDateTime', () => {
  it('returns placeholder when date is invalid', () => {
    expect(formatDateTime('not-a-date')).toBe('--');
  });

  it('formats date in yyyy-mm-dd hh:mm:ss pattern', () => {
    const output = formatDateTime(new Date('2026-01-02T03:04:05Z'));
    expect(output).toMatch(/^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$/);
  });
});

describe('deepClone', () => {
  it('creates independent copy for nested objects', () => {
    const source = { module: { name: 'clauses' } };
    const copied = deepClone(source);

    copied.module.name = 'diff';

    expect(source.module.name).toBe('clauses');
    expect(copied.module.name).toBe('diff');
  });
});
