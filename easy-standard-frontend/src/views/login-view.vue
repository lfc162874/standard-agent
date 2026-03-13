<template>
  <main class="auth-page">
    <div class="bg-shape shape-left" />
    <div class="bg-shape shape-right" />

    <section class="auth-card" aria-label="用户登录">
      <aside class="auth-aside">
        <div class="badge">Easy Standard Agent</div>
        <h1>欢迎回来</h1>
        <p>
          登录后即可进入标准智能体工作台，进行条款问答、差异分析、标准草案生成和实施建议编排。
        </p>
        <ul class="feature-list">
          <li>条款级可追溯问答</li>
          <li>结构化多标准差异分析</li>
          <li>标准草案与实施建议联动</li>
        </ul>
      </aside>

      <div class="auth-main">
        <div class="auth-title-row">
          <h2>登录</h2>
          <span class="auth-subtitle">使用你的企业账号访问系统</span>
        </div>

        <div class="mode-switch" role="tablist" aria-label="登录方式">
          <button
            class="mode-button"
            :class="{ active: activeMode === 'password' }"
            type="button"
            role="tab"
            :aria-selected="activeMode === 'password'"
            @click="switchMode('password')"
          >
            账号密码登录
          </button>
          <button
            class="mode-button"
            :class="{ active: activeMode === 'phone' }"
            type="button"
            role="tab"
            :aria-selected="activeMode === 'phone'"
            @click="switchMode('phone')"
          >
            手机号登录
          </button>
        </div>

        <el-form
          v-if="activeMode === 'password'"
          ref="passwordFormRef"
          class="auth-form"
          :model="passwordForm"
          :rules="passwordRules"
          label-position="top"
        >
          <el-form-item label="账号" prop="username">
            <el-input
              v-model="passwordForm.username"
              placeholder="请输入账号"
              autocomplete="username"
              clearable
            />
          </el-form-item>
          <el-form-item label="密码" prop="password">
            <el-input
              v-model="passwordForm.password"
              placeholder="请输入密码"
              type="password"
              autocomplete="current-password"
              show-password
            />
          </el-form-item>
        </el-form>

        <el-form
          v-else
          ref="phoneFormRef"
          class="auth-form"
          :model="phoneForm"
          :rules="phoneRules"
          label-position="top"
        >
          <el-form-item label="手机号" prop="phone">
            <div class="phone-row">
              <el-select v-model="phoneForm.areaCode" class="area-code-select" aria-label="区号">
                <el-option label="+86" value="+86" />
                <el-option label="+852" value="+852" />
                <el-option label="+853" value="+853" />
                <el-option label="+1" value="+1" />
              </el-select>
              <el-input
                v-model="phoneForm.phone"
                class="phone-number-input"
                placeholder="请输入手机号"
                autocomplete="tel"
                clearable
              />
            </div>
          </el-form-item>
          <el-form-item label="短信验证码" prop="smsCode">
            <div class="sms-row">
              <el-input
                v-model="phoneForm.smsCode"
                placeholder="请输入验证码"
                inputmode="numeric"
                autocomplete="one-time-code"
              />
              <el-button class="sms-button" :disabled="smsCountdown > 0" @click="onRequestSmsCode">
                {{ smsCountdown > 0 ? `${smsCountdown}s 后重试` : '获取验证码' }}
              </el-button>
            </div>
          </el-form-item>
        </el-form>

        <el-checkbox v-model="agreementChecked" class="agreement-check">
          勾选即代表您已阅读并同意
          <a href="#" @click.prevent>《用户协议》</a>
          与
          <a href="#" @click.prevent>《隐私政策》</a>
        </el-checkbox>

        <el-button class="submit-button" type="primary" :loading="submitting" @click="onSubmitLogin">
          登录
        </el-button>
      </div>
    </section>
  </main>
</template>

<script setup lang="ts">
import { onBeforeUnmount, reactive, ref } from 'vue';
import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
import { useRoute, useRouter } from 'vue-router';
import { useAuthStore } from '@/store/modules/auth';

const router = useRouter();
const route = useRoute();
const authStore = useAuthStore();

const activeMode = ref<'password' | 'phone'>('password');
const agreementChecked = ref(false);
const submitting = ref(false);
const smsCountdown = ref(0);

const passwordFormRef = ref<FormInstance>();
const phoneFormRef = ref<FormInstance>();

const passwordForm = reactive({
  username: '',
  password: ''
});

const phoneForm = reactive({
  areaCode: '+86',
  phone: '',
  smsCode: ''
});

const passwordRules: FormRules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
};

const phoneRules: FormRules = {
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    {
      pattern: /^\d{6,15}$/,
      message: '请输入有效手机号',
      trigger: 'blur'
    }
  ],
  smsCode: [
    { required: true, message: '请输入验证码', trigger: 'blur' },
    {
      pattern: /^\d{4,6}$/,
      message: '验证码格式错误',
      trigger: 'blur'
    }
  ]
};

let timer: number | null = null;

function switchMode(mode: 'password' | 'phone'): void {
  activeMode.value = mode;
}

function startSmsCountdown(): void {
  smsCountdown.value = 60;
  timer = window.setInterval(() => {
    if (smsCountdown.value <= 1) {
      stopSmsCountdown();
      return;
    }
    smsCountdown.value -= 1;
  }, 1000);
}

function stopSmsCountdown(): void {
  if (timer !== null) {
    window.clearInterval(timer);
    timer = null;
  }
  smsCountdown.value = 0;
}

async function onRequestSmsCode(): Promise<void> {
  const form = phoneFormRef.value;
  if (!form) {
    return;
  }

  const isPhoneValid = await form.validateField('phone').then(() => true).catch(() => false);
  if (!isPhoneValid) {
    return;
  }

  ElMessage.success(`验证码已发送至 ${phoneForm.areaCode} ${phoneForm.phone}`);
  startSmsCountdown();
}

async function onSubmitLogin(): Promise<void> {
  if (!agreementChecked.value) {
    ElMessage.warning('请先勾选用户协议与隐私政策');
    return;
  }

  const form = activeMode.value === 'password' ? passwordFormRef.value : phoneFormRef.value;
  if (!form) {
    return;
  }

  const isValid = await form.validate().then(() => true).catch(() => false);
  if (!isValid) {
    return;
  }

  if (activeMode.value === 'phone') {
    ElMessage.info('当前接口文档仅提供账号密码登录，手机号短信登录接口待后端开放');
    return;
  }

  submitting.value = true;

  try {
    await authStore.loginByPassword({
      username: passwordForm.username.trim(),
      password: passwordForm.password
    });
    await authStore.fetchCurrentUser().catch(() => {
      // 登录响应已含用户信息，me 请求失败时保留当前会话并继续进入业务页。
    });

    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/assistant';
    ElMessage.success('登录成功');
    await router.push(redirect);
  } finally {
    submitting.value = false;
  }
}

onBeforeUnmount(() => {
  stopSmsCountdown();
});
</script>

<style scoped src="@/styles/login-view.scss" lang="scss"></style>
