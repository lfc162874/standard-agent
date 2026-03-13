const TASK_HISTORY_STORAGE_KEY = 'easy_standard_authoring_recent_tasks';
const DEFAULT_MAX_TASKS = 30;

function canUseStorage(): boolean {
  return typeof window !== 'undefined' && Boolean(window.localStorage);
}

function normalizeTaskNo(taskNo: string): string {
  return taskNo.trim();
}

export function loadStandardAuthoringTaskHistory(maxSize = DEFAULT_MAX_TASKS): string[] {
  if (!canUseStorage()) {
    return [];
  }

  try {
    const raw = window.localStorage.getItem(TASK_HISTORY_STORAGE_KEY);
    if (!raw) {
      return [];
    }

    const parsed = JSON.parse(raw);
    if (!Array.isArray(parsed)) {
      return [];
    }

    return parsed
      .filter((item) => typeof item === 'string')
      .map((item) => normalizeTaskNo(item))
      .filter((item) => Boolean(item))
      .slice(0, Math.max(1, maxSize));
  } catch {
    return [];
  }
}

export function saveStandardAuthoringTaskHistory(taskNo: string, maxSize = DEFAULT_MAX_TASKS): string[] {
  if (!canUseStorage()) {
    return [];
  }

  const normalized = normalizeTaskNo(taskNo);
  if (!normalized) {
    return loadStandardAuthoringTaskHistory(maxSize);
  }

  const next = [normalized, ...loadStandardAuthoringTaskHistory(maxSize).filter((item) => item !== normalized)].slice(
    0,
    Math.max(1, maxSize)
  );
  window.localStorage.setItem(TASK_HISTORY_STORAGE_KEY, JSON.stringify(next));
  return next;
}

export function removeStandardAuthoringTaskHistory(taskNo: string, maxSize = DEFAULT_MAX_TASKS): string[] {
  if (!canUseStorage()) {
    return [];
  }
  const normalized = normalizeTaskNo(taskNo);
  const next = loadStandardAuthoringTaskHistory(maxSize).filter((item) => item !== normalized);
  window.localStorage.setItem(TASK_HISTORY_STORAGE_KEY, JSON.stringify(next));
  return next;
}

export function clearStandardAuthoringTaskHistory(): void {
  if (!canUseStorage()) {
    return;
  }
  window.localStorage.removeItem(TASK_HISTORY_STORAGE_KEY);
}
