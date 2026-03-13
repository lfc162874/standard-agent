<template>
  <router-view v-if="isStandaloneLayout" />
  <el-container v-else class="app-layout">
    <el-aside class="app-aside">
      <div class="brand-block">
        <h1>Easy标准智能体</h1>
        <p>Vue 3 Frontend Scaffold</p>
      </div>
      <el-menu class="menu-panel" :default-active="activeMenu" router>
        <el-menu-item index="/assistant">标准问答</el-menu-item>
        <el-menu-item index="/clauses">条款问答</el-menu-item>
        <el-menu-item index="/standards/diff">差异分析</el-menu-item>
        <el-menu-item index="/standards/authoring">标准编写</el-menu-item>
        <el-menu-item index="/standards/authoring/tasks">我的标准任务</el-menu-item>
        <el-menu-item index="/implementation">实施建议</el-menu-item>
        <el-menu-item index="/vector/maintenance">向量数据维护</el-menu-item>
        <el-menu-item index="/file/maintenance">文件维护</el-menu-item>
        <el-menu-item index="/kafka/monitor">Kafka监控</el-menu-item>
      </el-menu>
    </el-aside>

    <el-container class="main-layout">
      <el-header class="app-header">
        <div class="header-left">Easy 标准智能体 · 前端开发基线</div>
        <div class="header-right">
          <span class="user-name" v-if="displayName">{{ displayName }}</span>
          <el-button text type="primary" @click="onLogout">退出登录</el-button>
        </div>
      </el-header>
      <el-main class="app-main">
        <GlobalError
          v-if="hasGlobalError"
          :message="errorMessage"
          :timestamp="errorTimestamp"
          @retry="clearError"
        />
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import { ElMessage } from 'element-plus';
import { useRoute, useRouter } from 'vue-router';
import { useAppStore } from '@/store/modules/app';
import { useAuthStore } from '@/store/modules/auth';

const route = useRoute();
const router = useRouter();
const appStore = useAppStore();
const authStore = useAuthStore();

const activeMenu = computed(() => route.path);
const isStandaloneLayout = computed(() => ['auth', 'workspace'].includes(String(route.meta.layout ?? '')));
const hasGlobalError = computed(() => appStore.hasGlobalError);
const errorMessage = computed(() => appStore.globalError ?? '未知异常');
const errorTimestamp = computed(() => appStore.latestErrorAt);
const displayName = computed(() => authStore.displayName);

function clearError(): void {
  appStore.clearGlobalError();
}

async function onLogout(): Promise<void> {
  await authStore.logout();
  ElMessage.success('已退出登录');
  await router.push('/login');
}
</script>

<style scoped lang="scss">
@use '@/styles/variables.scss' as *;

.app-layout {
  min-height: 100vh;
  background:
    radial-gradient(circle at 10% 20%, rgba(46, 111, 237, 0.18), transparent 30%),
    radial-gradient(circle at 90% 10%, rgba(15, 28, 48, 0.2), transparent 35%),
    linear-gradient(160deg, #f4f7fc, #eef4ff 45%, #f6f8fc 100%);
}

.app-aside {
  width: $layout-sidebar-width;
  border-right: 1px solid rgba(15, 28, 48, 0.08);
  background: rgba(255, 255, 255, 0.92);
  backdrop-filter: blur(8px);
}

.brand-block {
  padding: 24px 20px;

  h1 {
    margin: 0;
    font-size: 20px;
    font-weight: 700;
    color: var(--color-text-primary);
  }

  p {
    margin: 8px 0 0;
    font-size: 13px;
    color: var(--color-text-secondary);
  }
}

.menu-panel {
  border-right: none;
  background: transparent;
}

.main-layout {
  min-height: 100vh;
}

.app-header {
  height: $layout-header-height;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
  font-weight: 600;
  letter-spacing: 0.02em;
  color: var(--color-text-primary);
  border-bottom: 1px solid rgba(15, 28, 48, 0.08);
  background: rgba(255, 255, 255, 0.78);
  backdrop-filter: blur(8px);
  position: sticky;
  top: 0;
  z-index: $z-index-header;
}

.header-left {
  color: var(--color-text-primary);
}

.header-right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.user-name {
  font-size: 13px;
  color: var(--color-text-secondary);
}

.app-main {
  padding: 24px;
}

@media (max-width: 960px) {
  .app-layout {
    display: block;
  }

  .app-aside {
    width: 100%;
    border-right: none;
    border-bottom: 1px solid rgba(15, 28, 48, 0.08);
  }

  .app-main {
    padding: 16px;
  }
}
</style>
