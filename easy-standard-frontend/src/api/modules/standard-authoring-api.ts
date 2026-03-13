import axios from 'axios';
import http, { unwrapResponse } from '@/api/http';
import type {
  ApiResponse,
  LoginVo,
  StandardAuthoringAgentTraceItem,
  StandardAuthoringCancelTaskResponse,
  StandardAuthoringCreateTaskRequest,
  StandardAuthoringCreateTaskResponse,
  StandardAuthoringExportRecord,
  StandardAuthoringSectionAggregate,
  StandardAuthoringSectionDetail,
  StandardAuthoringSectionSummary,
  StandardAuthoringTaskDetail,
  StandardAuthoringTaskStreamEndEvent,
  StandardAuthoringTaskStreamErrorEvent,
  StandardAuthoringTaskStreamStartEvent
} from '@/api/contracts';
import {
  clearAuthSession,
  getAccessToken,
  getRefreshToken,
  getTokenType,
  persistAuthSession
} from '@/utils/token-storage';

const LIST_TIMEOUT = 30000;
const DETAIL_TIMEOUT = 60000;
const ACTION_TIMEOUT = 120000;

interface ParsedSseEvent {
  event: string;
  dataText: string;
}

interface StandardAuthoringStreamHandlers {
  onOpen?: () => void;
  onStart?: (payload: StandardAuthoringTaskStreamStartEvent) => void;
  onProgress?: (payload: StandardAuthoringTaskDetail) => void;
  onSection?: (payload: StandardAuthoringSectionAggregate) => void;
  onAgentTrace?: (trace: StandardAuthoringAgentTraceItem) => void;
  onEnd?: (payload: StandardAuthoringTaskStreamEndEvent) => void;
  onError?: (message: string, payload?: StandardAuthoringTaskStreamErrorEvent) => void;
}

export interface StandardAuthoringTaskStreamRuntime {
  controller: AbortController;
  done: Promise<void>;
}

function parseSseEvent(rawEvent: string): ParsedSseEvent | null {
  const lines = rawEvent.split(/\r?\n/);
  let eventName = 'message';
  const dataLines: string[] = [];

  for (const line of lines) {
    if (line.startsWith('event:')) {
      eventName = line.slice(6).trim();
      continue;
    }
    if (line.startsWith('data:')) {
      dataLines.push(line.slice(5).trimStart());
    }
  }

  if (dataLines.length === 0) {
    return null;
  }

  return {
    event: eventName,
    dataText: dataLines.join('\n')
  };
}

function parseJson<T>(text: string): T | null {
  try {
    return JSON.parse(text) as T;
  } catch {
    return null;
  }
}

function buildAuthHeaders(accessToken: string): Headers {
  const headers = new Headers();
  headers.set('Accept', 'text/event-stream');
  const tokenType = getTokenType() || 'Bearer';
  headers.set('Authorization', `${tokenType} ${accessToken}`);
  return headers;
}

async function extractErrorMessage(response: Response): Promise<string> {
  const fallback = `标准编写SSE请求失败（HTTP ${response.status}）`;
  const contentType = response.headers.get('content-type') || '';

  if (contentType.includes('application/json')) {
    const json = parseJson<ApiResponse<unknown>>(await response.text());
    if (json?.message) {
      return json.message;
    }
    return fallback;
  }

  const text = (await response.text()).trim();
  return text || fallback;
}

async function refreshAccessTokenForStream(): Promise<string> {
  const refreshToken = getRefreshToken();
  if (!refreshToken) {
    clearAuthSession();
    throw new Error('未认证或认证已失效');
  }

  try {
    const response = await axios.post<ApiResponse<LoginVo>>('/agent-backend/auth/refresh', { refreshToken });
    const payload = response.data;
    if (!payload.success || !payload.data?.accessToken) {
      clearAuthSession();
      throw new Error(payload.message || '未认证或认证已失效');
    }
    persistAuthSession(payload.data);
    return payload.data.accessToken;
  } catch {
    clearAuthSession();
    throw new Error('未认证或认证已失效');
  }
}

async function openTaskStream(taskNo: string, accessToken: string, signal: AbortSignal): Promise<Response> {
  return fetch(`/agent-backend/standard-authoring/tasks/${encodeURIComponent(taskNo)}/stream`, {
    method: 'GET',
    headers: buildAuthHeaders(accessToken),
    signal
  });
}

function resolveStreamErrorMessage(payload: unknown, fallback: string): string {
  if (!payload || typeof payload !== 'object') {
    return fallback;
  }
  const message = (payload as { message?: unknown }).message;
  if (typeof message === 'string' && message.trim()) {
    return message;
  }
  return fallback;
}

function handleSseEvent(parsed: ParsedSseEvent, handlers: StandardAuthoringStreamHandlers): boolean {
  const eventPayload = parseJson<Record<string, unknown>>(parsed.dataText);

  if (parsed.event === 'start') {
    handlers.onStart?.((eventPayload || {}) as StandardAuthoringTaskStreamStartEvent);
    return false;
  }

  if (parsed.event === 'progress') {
    handlers.onProgress?.((eventPayload || {}) as StandardAuthoringTaskDetail);
    return false;
  }

  if (parsed.event === 'section') {
    handlers.onSection?.((eventPayload || {}) as StandardAuthoringSectionAggregate);
    return false;
  }

  if (parsed.event === 'agent_trace') {
    const trace = (eventPayload as { trace?: unknown } | null)?.trace;
    if (trace && typeof trace === 'object') {
      handlers.onAgentTrace?.(trace as StandardAuthoringAgentTraceItem);
    }
    return false;
  }

  if (parsed.event === 'end') {
    handlers.onEnd?.((eventPayload || {}) as StandardAuthoringTaskStreamEndEvent);
    return true;
  }

  if (parsed.event === 'error') {
    const message = resolveStreamErrorMessage(eventPayload, '标准编写任务流异常');
    const payload = eventPayload as StandardAuthoringTaskStreamErrorEvent;
    handlers.onError?.(message, payload);
    throw new Error(message);
  }

  return false;
}

async function consumeSseStream(response: Response, handlers: StandardAuthoringStreamHandlers): Promise<void> {
  if (!response.body) {
    throw new Error('标准编写SSE响应为空');
  }

  const reader = response.body.getReader();
  const decoder = new TextDecoder('utf-8');
  let buffer = '';

  while (true) {
    const { done, value } = await reader.read();
    if (done) {
      break;
    }

    buffer += decoder.decode(value, { stream: true });
    const events = buffer.split(/\r?\n\r?\n/);
    buffer = events.pop() ?? '';

    for (const rawEvent of events) {
      const parsed = parseSseEvent(rawEvent);
      if (!parsed) {
        continue;
      }
      if (handleSseEvent(parsed, handlers)) {
        return;
      }
    }
  }

  if (buffer.trim()) {
    const parsed = parseSseEvent(buffer);
    if (parsed && handleSseEvent(parsed, handlers)) {
      return;
    }
  }
}

export const standardAuthoringApi = {
  createTask(payload: StandardAuthoringCreateTaskRequest): Promise<StandardAuthoringCreateTaskResponse> {
    return http
      .post<ApiResponse<StandardAuthoringCreateTaskResponse>>('/standard-authoring/tasks', payload, { timeout: ACTION_TIMEOUT })
      .then(unwrapResponse);
  },
  getTask(taskNo: string): Promise<StandardAuthoringTaskDetail> {
    return http
      .get<ApiResponse<StandardAuthoringTaskDetail>>(`/standard-authoring/tasks/${encodeURIComponent(taskNo)}`, { timeout: DETAIL_TIMEOUT })
      .then(unwrapResponse);
  },
  listSections(taskNo: string): Promise<StandardAuthoringSectionSummary[]> {
    return http
      .get<ApiResponse<StandardAuthoringSectionSummary[]>>(`/standard-authoring/tasks/${encodeURIComponent(taskNo)}/sections`, {
        timeout: LIST_TIMEOUT
      })
      .then(unwrapResponse);
  },
  getSectionDetail(taskNo: string, sectionNo: string): Promise<StandardAuthoringSectionDetail> {
    return http
      .get<ApiResponse<StandardAuthoringSectionDetail>>(
        `/standard-authoring/tasks/${encodeURIComponent(taskNo)}/sections/${encodeURIComponent(sectionNo)}`,
        { timeout: DETAIL_TIMEOUT }
      )
      .then(unwrapResponse);
  },
  triggerExport(taskNo: string): Promise<StandardAuthoringExportRecord> {
    return http
      .post<ApiResponse<StandardAuthoringExportRecord>>(`/standard-authoring/tasks/${encodeURIComponent(taskNo)}/export-word`, null, {
        timeout: ACTION_TIMEOUT
      })
      .then(unwrapResponse);
  },
  getExport(taskNo: string): Promise<StandardAuthoringExportRecord> {
    return http
      .get<ApiResponse<StandardAuthoringExportRecord>>(`/standard-authoring/tasks/${encodeURIComponent(taskNo)}/export`, {
        timeout: DETAIL_TIMEOUT
      })
      .then(unwrapResponse);
  },
  cancelTask(taskNo: string): Promise<StandardAuthoringCancelTaskResponse> {
    return http
      .post<ApiResponse<StandardAuthoringCancelTaskResponse>>(`/standard-authoring/tasks/${encodeURIComponent(taskNo)}/cancel`, null, {
        timeout: ACTION_TIMEOUT
      })
      .then(unwrapResponse);
  },
  listAgentTraces(taskNo: string): Promise<StandardAuthoringAgentTraceItem[]> {
    return http
      .get<ApiResponse<StandardAuthoringAgentTraceItem[]>>(`/standard-authoring/tasks/${encodeURIComponent(taskNo)}/agent-traces`, {
        timeout: DETAIL_TIMEOUT
      })
      .then(unwrapResponse);
  },
  subscribeTaskStream(taskNo: string, handlers: StandardAuthoringStreamHandlers): StandardAuthoringTaskStreamRuntime {
    const controller = new AbortController();
    const done = (async () => {
      let accessToken = getAccessToken();
      if (!accessToken) {
        throw new Error('未认证或认证已失效');
      }

      let response = await openTaskStream(taskNo, accessToken, controller.signal);
      if (response.status === 401) {
        accessToken = await refreshAccessTokenForStream();
        response = await openTaskStream(taskNo, accessToken, controller.signal);
      }

      if (!response.ok) {
        throw new Error(await extractErrorMessage(response));
      }

      handlers.onOpen?.();
      await consumeSseStream(response, handlers);
    })();

    return {
      controller,
      done
    };
  }
};
