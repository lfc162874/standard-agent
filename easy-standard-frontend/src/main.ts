import { createApp } from 'vue';
import { createPinia } from 'pinia';
import ElementPlus from 'element-plus';
import 'element-plus/dist/index.css';
import App from './App.vue';
import router from './router';
import { registerGlobalComponents } from './plugins/global-components';
import { useAppStore } from './store/modules/app';
import { useAuthStore } from './store/modules/auth';
import { disableProductionConsoleLog, logger } from './utils/logger';
import './styles/global.scss';

if (import.meta.env.PROD) {
  disableProductionConsoleLog();
}

const app = createApp(App);
const pinia = createPinia();

app.use(pinia);
app.use(router);
app.use(ElementPlus);
registerGlobalComponents(app);

const appStore = useAppStore(pinia);
const authStore = useAuthStore(pinia);
authStore.syncFromStorage();

if (authStore.isAuthenticated && !authStore.user) {
  authStore.fetchCurrentUser().catch(() => {
    authStore.clearSession();
  });
}

app.config.errorHandler = (error, _instance, info) => {
  const message = error instanceof Error ? error.message : String(error);
  appStore.setGlobalError(`${message} (${info})`);
  logger.error('Global error captured:', error, info);
};

if (import.meta.env.DEV) {
  logger.info('Easy 标准智能体前端脚手架已启动（开发模式）');
}

app.mount('#app');
