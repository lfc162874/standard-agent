import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router';
import { hasAccessToken } from '@/utils/token-storage';

const routes: RouteRecordRaw[] = [
  {
    path: '/',
    redirect: { name: 'auth_login' }
  },
  {
    path: '/login',
    name: 'auth_login',
    component: () => import('@/views/login-view.vue'),
    meta: { title: '登录', layout: 'auth' }
  },
  {
    path: '/assistant',
    name: 'assistant_chat',
    component: () => import('@/views/standard-assistant-view.vue'),
    meta: { title: '标准智能助手', layout: 'workspace', requiresAuth: true }
  },
  {
    path: '/clauses',
    name: 'clauses_list',
    component: () => import('@/views/clauses-view.vue'),
    meta: { title: '条款问答', requiresAuth: true }
  },
  {
    path: '/standards/diff',
    name: 'standards_diff',
    component: () => import('@/views/diff-analysis-view.vue'),
    meta: { title: '差异分析', requiresAuth: true }
  },
  {
    path: '/standards/draft',
    redirect: { name: 'standards_authoring' }
  },
  {
    path: '/standards/authoring',
    name: 'standards_authoring',
    component: () => import('@/views/standard-authoring-view.vue'),
    meta: { title: '标准编写', requiresAuth: true }
  },
  {
    path: '/standards/authoring/tasks',
    name: 'standards_authoring_tasks',
    component: () => import('@/views/standard-authoring-task-list-view.vue'),
    meta: { title: '我的标准编写任务', requiresAuth: true }
  },
  {
    path: '/implementation',
    name: 'implementation_suggestion',
    component: () => import('@/views/implementation-view.vue'),
    meta: { title: '实施建议', requiresAuth: true }
  },
  {
    path: '/vector/maintenance',
    name: 'vector_maintenance',
    component: () => import('@/views/vector-maintenance-view.vue'),
    meta: { title: '向量数据维护', requiresAuth: true }
  },
  {
    path: '/file/maintenance',
    name: 'file_maintenance',
    component: () => import('@/views/file-maintenance-view.vue'),
    meta: { title: '文件维护', requiresAuth: true }
  },
  {
    path: '/kafka/monitor',
    name: 'kafka_monitor',
    component: () => import('@/views/kafka-monitor-view.vue'),
    meta: { title: 'Kafka监控', requiresAuth: true }
  }
];

const router = createRouter({
  history: createWebHistory(),
  routes
});

router.beforeEach((to) => {
  const title = typeof to.meta.title === 'string' ? to.meta.title : 'Easy标准智能体';
  document.title = `${title} - Easy标准智能体`;

  const authenticated = hasAccessToken();
  if (to.meta.layout === 'auth') {
    if (authenticated) {
      return { name: 'assistant_chat' };
    }
    return true;
  }

  if (to.meta.requiresAuth && !authenticated) {
    return {
      name: 'auth_login',
      query: {
        redirect: to.fullPath
      }
    };
  }

  return true;
});

export default router;
