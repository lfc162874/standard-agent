import type { ClauseVo } from '@/api/contracts';

export interface AssistantMessage {
  id: string;
  role: 'user' | 'assistant';
  content: string;
  createdAt: string;
  references?: ClauseVo[];
}

export interface AssistantSession {
  id: string;
  title: string;
  updatedAt: string;
  messages: AssistantMessage[];
}

export interface AssistantModelOption {
  value: string;
  label: string;
  vendor: string;
}
