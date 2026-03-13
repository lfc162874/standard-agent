import axios from 'axios';
import http, { unwrapResponse } from '@/api/http';
import type {
  AgentQueryStreamRequest,
  ApiResponse,
  AskRequest,
  AskResponse,
  LoginVo,
  RagAskRequest,
  RagReferenceItem
} from '@/api/contracts';
import {
  clearAuthSession,
  getAccessToken,
  getRefreshToken,
  getTokenType,
  persistAuthSession
} from '@/utils/token-storage';

interface AskStreamHandlers {
  onStart?: (question: string) => void;
  onDelta: (chunk: string) => void;
  onReferences?: (references: RagReferenceItem[]) => void;
  onEnd?: () => void;
  onError?: (message: string) => void;
}

interface ParsedSseEvent {
  event: string;
  dataText: string;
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

function resolveStreamMessage(payload: unknown, fallback: string): string {
  if (!payload || typeof payload !== 'object') {
    return fallback;
  }

  const rawMessage = (payload as { message?: unknown }).message;
  if (typeof rawMessage === 'string' && rawMessage.trim()) {
    return rawMessage;
  }

  return fallback;
}

async function extractErrorMessage(response: Response): Promise<string> {
  const fallback = `流式问答请求失败（HTTP ${response.status}）`;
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

function buildAuthHeaders(accessToken: string): Headers {
  const headers = new Headers();
  headers.set('Content-Type', 'application/json');
  headers.set('Accept', 'text/event-stream');

  const tokenType = getTokenType() || 'Bearer';
  headers.set('Authorization', `${tokenType} ${accessToken}`);

  return headers;
}

async function refreshAccessTokenForStream(): Promise<string> {
  const refreshToken = getRefreshToken();
  if (!refreshToken) {
    clearAuthSession();
    throw new Error('未认证或认证已失效');
  }

  try {
    const response = await axios.post<ApiResponse<LoginVo>>('/agent-backend/auth/refresh', {
      refreshToken
    });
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

async function openAskStream(payload: AskRequest, accessToken: string): Promise<Response> {
  return fetch('/agent-backend/chat/ask-stream', {
    method: 'POST',
    headers: buildAuthHeaders(accessToken),
    body: JSON.stringify(payload)
  });
}

async function openRagAskStream(payload: RagAskRequest, accessToken: string): Promise<Response> {
  return fetch('/agent-backend/chat/rag-ask-stream', {
    method: 'POST',
    headers: buildAuthHeaders(accessToken),
    body: JSON.stringify(payload)
  });
}

async function openAgentQueryStream(payload: AgentQueryStreamRequest, accessToken: string): Promise<Response> {
  return fetch('/agent-backend/agent/query-stream', {
    method: 'POST',
    headers: buildAuthHeaders(accessToken),
    body: JSON.stringify(payload)
  });
}

function normalizeRagReferences(payload: unknown): RagReferenceItem[] {
  if (!payload || typeof payload !== 'object') {
    return [];
  }

  const rawReferences = (payload as { references?: unknown }).references;
  if (!Array.isArray(rawReferences)) {
    return [];
  }

  return rawReferences
    .map((item) => {
      if (!item || typeof item !== 'object') {
        return null;
      }

      const source = item as Record<string, unknown>;
      const scoreRaw = source.score;
      const scoreValue =
        typeof scoreRaw === 'number' && Number.isFinite(scoreRaw)
          ? scoreRaw
          : typeof scoreRaw === 'string' && scoreRaw.trim() && Number.isFinite(Number(scoreRaw))
          ? Number(scoreRaw)
          : 0;

      const standard =
        typeof source.standard === 'string'
          ? source.standard
          : typeof source.fileName === 'string'
          ? source.fileName
          : '';
      const clause =
        typeof source.clause === 'string'
          ? source.clause
          : typeof source.pageNo === 'number' && Number.isFinite(source.pageNo)
          ? String(source.pageNo)
          : typeof source.pageNo === 'string'
          ? source.pageNo
          : '';
      const text = typeof source.text === 'string' ? source.text : typeof source.content === 'string' ? source.content : '';
      const sourceType = typeof source.sourceType === 'string' && source.sourceType.trim() ? source.sourceType : 'FILE';
      const sourceId =
        typeof source.sourceId === 'string' && source.sourceId.trim()
          ? source.sourceId
          : typeof source.fileId === 'number' && Number.isFinite(source.fileId)
          ? String(source.fileId)
          : typeof source.chunkId === 'string'
          ? source.chunkId
          : '';

      return {
        standard,
        clause,
        text,
        sourceType,
        sourceId,
        score: scoreValue
      } satisfies RagReferenceItem;
    })
    .filter((item): item is RagReferenceItem => Boolean(item));
}

function handleSseEvent(parsed: ParsedSseEvent, handlers: AskStreamHandlers): boolean {
  const eventPayload = parseJson<Record<string, unknown>>(parsed.dataText);

  if (parsed.event === 'start') {
    handlers.onStart?.(typeof eventPayload?.question === 'string' ? eventPayload.question : '');
    return false;
  }

  if (parsed.event === 'delta') {
    if (typeof eventPayload?.content === 'string' && eventPayload.content) {
      handlers.onDelta(eventPayload.content);
    }
    return false;
  }

  if (parsed.event === 'references') {
    const references = normalizeRagReferences(eventPayload);
    if (references.length > 0) {
      handlers.onReferences?.(references);
    }
    return false;
  }

  if (parsed.event === 'end') {
    handlers.onEnd?.();
    return true;
  }

  if (parsed.event === 'error') {
    const message = resolveStreamMessage(eventPayload, '流式问答处理异常');
    handlers.onError?.(message);
    throw new Error(message);
  }

  return false;
}

async function consumeAskStream(response: Response, handlers: AskStreamHandlers): Promise<void> {
  if (!response.body) {
    throw new Error('流式响应为空');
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

  handlers.onEnd?.();
}

async function askStreamWithPath(
  path: '/agent-backend/chat/ask-stream' | '/agent-backend/chat/rag-ask-stream' | '/agent-backend/agent/query-stream',
  payload: AskRequest | RagAskRequest | AgentQueryStreamRequest,
  handlers: AskStreamHandlers
): Promise<void> {
  let accessToken = getAccessToken();
  if (!accessToken) {
    throw new Error('未认证或认证已失效');
  }

  let response: Response;
  if (path === '/agent-backend/chat/rag-ask-stream') {
    response = await openRagAskStream(payload as RagAskRequest, accessToken);
  } else if (path === '/agent-backend/agent/query-stream') {
    response = await openAgentQueryStream(payload as AgentQueryStreamRequest, accessToken);
  } else {
    response = await openAskStream(payload as AskRequest, accessToken);
  }

  if (response.status === 401) {
    accessToken = await refreshAccessTokenForStream();
    if (path === '/agent-backend/chat/rag-ask-stream') {
      response = await openRagAskStream(payload as RagAskRequest, accessToken);
    } else if (path === '/agent-backend/agent/query-stream') {
      response = await openAgentQueryStream(payload as AgentQueryStreamRequest, accessToken);
    } else {
      response = await openAskStream(payload as AskRequest, accessToken);
    }
  }

  if (!response.ok) {
    throw new Error(await extractErrorMessage(response));
  }

  await consumeAskStream(response, handlers);
}

export const chatApi = {
  ask(payload: AskRequest): Promise<AskResponse> {
    return http.post<ApiResponse<AskResponse>>('/chat/ask', payload, { timeout: 120000 }).then(unwrapResponse);
  },
  async askStream(payload: AskRequest, handlers: AskStreamHandlers): Promise<void> {
    await askStreamWithPath('/agent-backend/chat/ask-stream', payload, handlers);
  },
  async ragAskStream(payload: RagAskRequest, handlers: AskStreamHandlers): Promise<void> {
    await askStreamWithPath('/agent-backend/chat/rag-ask-stream', payload, handlers);
  },
  async agentQueryStream(payload: AgentQueryStreamRequest, handlers: AskStreamHandlers): Promise<void> {
    await askStreamWithPath('/agent-backend/agent/query-stream', payload, handlers);
  }
};
