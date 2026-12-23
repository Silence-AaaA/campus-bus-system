<template>
  <div class="login-page">
    <main class="ticket-slab transit-enter" aria-label="校途班车登录">
      <!-- 左联：留白纸面 + 极简几何轨线 -->
      <section class="ticket-main">
        <div class="brand-lockup">
          <span class="brand-logo" aria-hidden="true">
            <svg viewBox="0 0 32 32" width="20" height="20" fill="none">
              <rect x="4" y="6" width="24" height="16" rx="4" fill="#FFFFFF" />
              <rect x="7" y="9" width="18" height="7" rx="1.8" fill="#134E4A" />
              <circle cx="9.5" cy="24.5" r="2.5" fill="#E85D04" />
              <circle cx="22.5" cy="24.5" r="2.5" fill="#E85D04" />
            </svg>
          </span>
          <div class="brand-copy">
            <span class="brand-name">校途</span>
            <span class="brand-sub mono-num">CAMPUS TRANSIT</span>
          </div>
        </div>

        <div class="art-wrap" aria-hidden="true">
          <svg viewBox="0 0 380 200" class="transit-art">
            <circle cx="255" cy="96" r="78" fill="#F1F4F0" />
            <circle cx="255" cy="96" r="54" fill="none" stroke="#DCE5DF" stroke-width="1.2" />
            <path
              d="M 16 156 C 95 156, 125 62, 222 62 C 292 62, 315 112, 366 112"
              fill="none"
              stroke="#134E4A"
              stroke-width="2.5"
              stroke-linecap="round"
            />
            <path
              d="M 16 118 C 110 118, 150 152, 240 152 C 306 152, 326 48, 366 48"
              fill="none"
              stroke="#B7C9C2"
              stroke-width="1.5"
              stroke-dasharray="6 6"
              stroke-linecap="round"
            />
            <path d="M 46 176 L 334 176" stroke="#DCE5DF" stroke-width="1" />
            <circle cx="222" cy="62" r="5.5" fill="#FFFEFB" stroke="#134E4A" stroke-width="2.5" />
            <circle cx="255" cy="96" r="10" fill="#E85D04" class="signal-dot" />
            <circle cx="96" cy="136" r="4" fill="#134E4A" />
          </svg>
        </div>

        <div class="brand-tagline">
          <h1 class="tagline-title">准点，从容出发。</h1>
          <p class="tagline-sub">校园班车在线预约与乘车凭证平台</p>
        </div>
      </section>

      <!-- 右联：票根存根（登录 / 内联注册） -->
      <section class="ticket-stub" aria-label="账号登录与注册">
        <span class="ticket-notch notch-top" aria-hidden="true"></span>
        <span class="ticket-notch notch-bottom" aria-hidden="true"></span>

        <transition name="stub-swap" mode="out-in">
          <!-- 登录表单 -->
          <div v-if="!showRegister" key="login" class="stub-body">
            <div class="stub-top">
              <div class="role-tabs" role="tablist" aria-label="登录身份切换">
                <button
                  type="button"
                  role="tab"
                  :aria-selected="form.role === 'PASSENGER'"
                  class="role-tab"
                  :class="{ active: form.role === 'PASSENGER' }"
                  @click="switchRole('PASSENGER')"
                >
                  乘客
                </button>
                <button
                  type="button"
                  role="tab"
                  :aria-selected="form.role === 'ADMIN'"
                  class="role-tab"
                  :class="{ active: form.role === 'ADMIN' }"
                  @click="switchRole('ADMIN')"
                >
                  管理员
                </button>
              </div>

              <div class="stub-head">
                <h2 class="stub-title">{{ form.role === 'ADMIN' ? '管理登录' : '登录' }}</h2>
                <p class="stub-desc">
                  {{ form.role === 'ADMIN' ? '请输入管理员凭证' : '使用学号、工号或 QQ 邮箱继续' }}
                </p>
              </div>

              <el-form
                ref="formRef"
                :model="form"
                :rules="rules"
                label-position="top"
                class="stub-form"
                @submit.prevent="handleLogin"
              >
                <el-form-item :label="form.role === 'ADMIN' ? '管理员账号' : '学号 / 工号 / QQ 邮箱'" prop="account">
                  <el-input
                    v-model="form.account"
                    :placeholder="form.role === 'ADMIN' ? '请输入账号' : '请输入学号、工号或 QQ 邮箱'"
                    size="large"
                    clearable
                    autocomplete="username"
                  >
                    <template #prefix>
                      <el-icon><User /></el-icon>
                    </template>
                  </el-input>
                </el-form-item>

                <el-form-item label="密码" prop="password">
                  <el-input
                    v-model="form.password"
                    type="password"
                    placeholder="请输入密码"
                    size="large"
                    show-password
                    autocomplete="current-password"
                    @keyup.enter="handleLogin"
                  >
                    <template #prefix>
                      <el-icon><Lock /></el-icon>
                    </template>
                  </el-input>
                </el-form-item>

                <el-button
                  type="primary"
                  size="large"
                  class="stub-submit"
                  :loading="submitting"
                  @click="handleLogin"
                >
                  <span>登录</span>
                  <el-icon v-if="!submitting" class="submit-arrow"><ArrowRight /></el-icon>
                </el-button>
              </el-form>
            </div>

            <div class="stub-footer">
              <template v-if="form.role === 'PASSENGER'">
                <span>没有账号？</span>
                <button type="button" class="stub-link" @click="openRegister">
                  注册账号
                </button>
              </template>
              <span v-else class="admin-note">账号由学校统一分配</span>
            </div>
          </div>

          <!-- 内联注册表单 -->
          <div v-else key="register" class="stub-body">
            <div class="stub-top">
              <div class="reg-head">
                <div>
                  <h2 class="stub-title">注册账号</h2>
                  <p class="stub-desc">完成 QQ 邮箱验证后即可登录使用</p>
                </div>
                <button type="button" class="back-link" @click="closeRegister">
                  ← 返回登录
                </button>
              </div>

              <el-form
                ref="regFormRef"
                :model="regForm"
                :rules="regRules"
                label-position="top"
                class="stub-form reg-form"
                @submit.prevent="handleRegister"
              >
                <div class="reg-grid">
                  <el-form-item label="学号 / 工号" prop="studentNo">
                    <el-input v-model="regForm.studentNo" placeholder="4-20 位字母或数字" clearable autocomplete="off" />
                  </el-form-item>
                  <el-form-item label="真实姓名" prop="name">
                    <el-input v-model="regForm.name" placeholder="请输入姓名" clearable autocomplete="off" />
                  </el-form-item>
                </div>

                <el-form-item label="QQ 邮箱" prop="email">
                  <el-input
                    v-model="regForm.email"
                    placeholder="例如 123456789@qq.com"
                    maxlength="64"
                    clearable
                    autocomplete="email"
                  >
                    <template #prefix>
                      <el-icon><Message /></el-icon>
                    </template>
                  </el-input>
                </el-form-item>

                <el-form-item label="邮箱验证码" prop="emailCode">
                  <div class="code-row">
                    <el-input
                      v-model="regForm.emailCode"
                      placeholder="6 位数字验证码"
                      maxlength="6"
                      clearable
                      autocomplete="off"
                    />
                    <el-button
                      type="default"
                      class="code-btn"
                      :loading="sendingCode"
                      :disabled="codeCooldown > 0"
                      @click="handleSendCode"
                    >
                      {{ codeCooldown > 0 ? `${codeCooldown}s 后重发` : '获取验证码' }}
                    </el-button>
                  </div>
                </el-form-item>

                <div class="reg-grid">
                  <el-form-item label="手机号" prop="phone">
                    <el-input v-model="regForm.phone" placeholder="11 位手机号" clearable />
                  </el-form-item>
                  <el-form-item label="身份类型" prop="identityType">
                    <div class="seg-control" role="radiogroup" aria-label="身份类型">
                      <button
                        type="button"
                        class="seg-btn"
                        :class="{ active: regForm.identityType === 'STUDENT' }"
                        :aria-pressed="regForm.identityType === 'STUDENT'"
                        @click="regForm.identityType = 'STUDENT'"
                      >
                        学生
                      </button>
                      <button
                        type="button"
                        class="seg-btn"
                        :class="{ active: regForm.identityType === 'STAFF' }"
                        :aria-pressed="regForm.identityType === 'STAFF'"
                        @click="regForm.identityType = 'STAFF'"
                      >
                        教职工
                      </button>
                    </div>
                  </el-form-item>
                </div>

                <el-form-item label="性别" prop="gender" class="compact-item">
                  <div class="seg-control three-col" role="radiogroup" aria-label="性别">
                    <button
                      v-for="opt in genderOptions"
                      :key="opt.value"
                      type="button"
                      class="seg-btn"
                      :class="{ active: regForm.gender === opt.value }"
                      :aria-pressed="regForm.gender === opt.value"
                      @click="regForm.gender = opt.value"
                    >
                      {{ opt.label }}
                    </button>
                  </div>
                </el-form-item>

                <div class="reg-grid">
                  <el-form-item label="密码" prop="password">
                    <el-input
                      v-model="regForm.password"
                      type="password"
                      show-password
                      placeholder="6-64 位密码"
                      autocomplete="new-password"
                    />
                  </el-form-item>
                  <el-form-item label="确认密码" prop="confirmPassword">
                    <el-input
                      v-model="regForm.confirmPassword"
                      type="password"
                      show-password
                      placeholder="再次输入密码"
                      autocomplete="new-password"
                      @keyup.enter="handleRegister"
                    />
                  </el-form-item>
                </div>

                <el-button
                  type="primary"
                  size="large"
                  class="stub-submit reg-submit"
                  :loading="regSubmitting"
                  @click="handleRegister"
                >
                  <span>确认注册</span>
                  <el-icon v-if="!regSubmitting" class="submit-arrow"><ArrowRight /></el-icon>
                </el-button>
              </el-form>
            </div>
          </div>
        </transition>
      </section>
    </main>
  </div>
</template>

<script setup>
import { onBeforeUnmount, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowRight, Lock, Message, User } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { registerApi, sendEmailCodeApi } from '@/api/auth'

const QQ_EMAIL_REGEX = /^(?!.*\.\.)[A-Za-z0-9][A-Za-z0-9._-]{1,40}[A-Za-z0-9]@[Qq][Qq]\.[Cc][Oo][Mm]$/
const ACCOUNT_REGEX = /^[A-Za-z0-9_]{4,20}$/

const router = useRouter()
const auth = useAuthStore()

const genderOptions = [
  { label: '男', value: 1 },
  { label: '女', value: 2 },
  { label: '保密', value: 0 }
]

const formRef = ref(null)
const submitting = ref(false)
const showRegister = ref(false)
const form = reactive({
  role: 'PASSENGER',
  account: '',
  password: ''
})

const rules = {
  account: [
    { required: true, message: '请输入账号', trigger: 'blur' },
    {
      validator: (_rule, val, cb) => {
        const trimmed = (val || '').trim()
        if (form.role === 'ADMIN') {
          if (!ACCOUNT_REGEX.test(trimmed)) {
            cb(new Error('账号须为 4-20 位字母、数字或下划线'))
            return
          }
        } else if (!ACCOUNT_REGEX.test(trimmed) && !(trimmed.length <= 64 && QQ_EMAIL_REGEX.test(trimmed))) {
          cb(new Error('请输入 4-20 位学号/工号或有效 QQ 邮箱'))
          return
        }
        cb()
      },
      trigger: 'blur'
    }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 64, message: '密码长度须为 6-64 位', trigger: 'blur' }
  ]
}

const regFormRef = ref(null)
const regSubmitting = ref(false)
const sendingCode = ref(false)
const codeCooldown = ref(0)
let cooldownTimer = null

const regForm = reactive({
  studentNo: '',
  name: '',
  email: '',
  emailCode: '',
  identityType: 'STUDENT',
  gender: 1,
  phone: '',
  password: '',
  confirmPassword: ''
})

const regRules = {
  studentNo: [
    { required: true, message: '请输入学号/工号', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_]{4,20}$/, message: '须为 4-20 位字母、数字或下划线', trigger: 'blur' }
  ],
  name: [{ required: true, message: '请输入真实姓名', trigger: 'blur' }],
  email: [
    { required: true, message: '请输入 QQ 邮箱', trigger: 'blur' },
    { max: 64, message: '邮箱长度不能超过 64 位', trigger: 'blur' },
    { pattern: QQ_EMAIL_REGEX, message: '请输入有效的 QQ 邮箱（仅支持 @qq.com）', trigger: 'blur' }
  ],
  emailCode: [
    { required: true, message: '请输入邮箱验证码', trigger: 'blur' },
    { pattern: /^\d{6}$/, message: '验证码须为 6 位数字', trigger: 'blur' }
  ],
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: /^1[3-9]\d{9}$/, message: '手机号格式不正确', trigger: 'blur' }
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 64, message: '密码长度须为 6-64 位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请确认密码', trigger: 'blur' },
    {
      validator: (_rule, val, cb) => {
        if (val !== regForm.password) {
          cb(new Error('两次输入的密码不一致'))
        } else {
          cb()
        }
      },
      trigger: 'blur'
    }
  ]
}

function switchRole(role) {
  form.role = role
  form.account = ''
  form.password = ''
  showRegister.value = false
  formRef.value?.clearValidate()
}

async function handleLogin() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    await auth.login({
      role: form.role,
      account: form.account.trim(),
      password: form.password.trim()
    })
    ElMessage.success('登录成功')
    router.push(auth.homePath)
  } finally {
    submitting.value = false
  }
}

function startCooldown(seconds) {
  clearInterval(cooldownTimer)
  codeCooldown.value = Math.max(1, Number(seconds) || 60)
  cooldownTimer = setInterval(() => {
    codeCooldown.value -= 1
    if (codeCooldown.value <= 0) {
      codeCooldown.value = 0
      clearInterval(cooldownTimer)
      cooldownTimer = null
    }
  }, 1000)
}

onBeforeUnmount(() => {
  if (cooldownTimer) {
    clearInterval(cooldownTimer)
    cooldownTimer = null
  }
})

async function handleSendCode() {
  if (!regFormRef.value || sendingCode.value || codeCooldown.value > 0) return
  const valid = await regFormRef.value.validateField('email').then(() => true).catch(() => false)
  if (!valid) return
  sendingCode.value = true
  try {
    const email = regForm.email.trim().toLowerCase()
    regForm.email = email
    const res = await sendEmailCodeApi({ email })
    const mins = Math.max(1, Math.round((res?.expireSeconds || 300) / 60))
    ElMessage.success(`验证码已发送至 QQ 邮箱，${mins} 分钟内有效`)
    startCooldown(res?.cooldownSeconds || 60)
  } finally {
    sendingCode.value = false
  }
}

function openRegister() {
  Object.assign(regForm, {
    studentNo: '',
    name: '',
    email: '',
    emailCode: '',
    identityType: 'STUDENT',
    gender: 1,
    phone: '',
    password: '',
    confirmPassword: ''
  })
  showRegister.value = true
  regFormRef.value?.clearValidate()
}

function closeRegister() {
  showRegister.value = false
  regFormRef.value?.clearValidate()
}

async function handleRegister() {
  if (!regFormRef.value) return
  const valid = await regFormRef.value.validate().catch(() => false)
  if (!valid) return
  regSubmitting.value = true
  try {
    const accountNo = regForm.studentNo.trim()
    await registerApi({
      studentNo: accountNo,
      name: regForm.name.trim(),
      email: regForm.email.trim().toLowerCase(),
      emailCode: regForm.emailCode.trim(),
      identityType: regForm.identityType,
      gender: regForm.gender,
      phone: regForm.phone.trim(),
      password: regForm.password.trim(),
      confirmPassword: regForm.confirmPassword.trim()
    })
    ElMessage.success('注册成功，请登录')
    form.role = 'PASSENGER'
    form.account = accountNo
    form.password = ''
    showRegister.value = false
  } finally {
    regSubmitting.value = false
  }
}
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 32px 24px;
  background-color: #F2F1EC;
  background-image:
    linear-gradient(to right, rgba(19, 78, 74, 0.038) 1px, transparent 1px),
    linear-gradient(to bottom, rgba(19, 78, 74, 0.038) 1px, transparent 1px);
  background-size: 40px 40px;
}

.ticket-slab {
  width: 100%;
  max-width: 920px;
  display: grid;
  grid-template-columns: 56% 44%;
  background-color: #FFFEFB;
  border: 1px solid #CFD8D2;
  border-radius: 20px;
  box-shadow:
    0 22px 50px rgba(17, 34, 31, 0.08),
    0 2px 6px rgba(17, 34, 31, 0.03);
}

/* 左联：极简几何轨线 + 充足留白 */
.ticket-main {
  min-height: 500px;
  padding: 40px 42px 42px;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  min-width: 0;
}

.brand-lockup {
  display: flex;
  align-items: center;
  gap: 12px;
}

.brand-logo {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 38px;
  height: 38px;
  border-radius: 10px;
  background-color: var(--brand-pine);
  flex-shrink: 0;
}

.brand-copy {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
}

.brand-name {
  font-size: 15px;
  font-weight: 700;
  color: var(--text-primary);
  letter-spacing: 0.04em;
}

.brand-sub {
  margin-top: 2px;
  font-size: 11px;
  color: #8A9A96;
  letter-spacing: 0.12em;
}

.art-wrap {
  margin: 18px 0;
  display: flex;
  align-items: center;
  justify-content: center;
}

.transit-art {
  width: 100%;
  max-width: 360px;
  height: auto;
  display: block;
}

.signal-dot {
  animation: dot-float 4.2s ease-in-out infinite;
}

.tagline-title {
  margin: 0;
  font-size: clamp(26px, 3vw, 31px);
  font-weight: 700;
  line-height: 1.3;
  letter-spacing: -0.02em;
  color: var(--text-primary);
}

.tagline-sub {
  margin: 8px 0 0;
  font-size: 13px;
  color: #7A8B87;
  letter-spacing: 0.03em;
}

/* 右联：存根 + 撕票孔 */
.ticket-stub {
  position: relative;
  min-height: 500px;
  padding: 40px 36px 32px;
  border-left: 2px dashed #CBD5CE;
  border-radius: 0 20px 20px 0;
  background-color: #FCFCFA;
  display: flex;
  flex-direction: column;
}

.ticket-notch {
  position: absolute;
  left: -1px;
  transform: translateX(-50%);
  width: 24px;
  height: 24px;
  border-radius: 50%;
  background-color: #F2F1EC;
  border: 1px solid #CFD8D2;
  z-index: 4;
  pointer-events: none;
}

.notch-top {
  top: -13px;
  clip-path: inset(12px 0 0 0);
}

.notch-bottom {
  bottom: -13px;
  clip-path: inset(0 0 12px 0);
}

.stub-body {
  flex: 1;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
}

.stub-top {
  display: flex;
  flex-direction: column;
}

.role-tabs {
  display: flex;
  align-items: center;
  gap: 26px;
  border-bottom: 1px solid #E3E8E5;
  margin-bottom: 26px;
}

.role-tab {
  position: relative;
  padding: 0 0 11px;
  border: none;
  background: transparent;
  font-family: var(--font-sans);
  font-size: 14px;
  font-weight: 600;
  color: #8A9A96;
  cursor: pointer;
  transition: color 0.18s ease;
}

.role-tab:hover {
  color: var(--text-secondary);
}

.role-tab.active {
  color: var(--brand-pine);
}

.role-tab.active::after {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  bottom: -1px;
  height: 2px;
  border-radius: 999px;
  background-color: var(--accent-amber);
}

.role-tab:focus-visible,
.stub-link:focus-visible,
.back-link:focus-visible,
.seg-btn:focus-visible {
  outline: 2px solid var(--accent-amber);
  outline-offset: 2px;
}

.stub-head {
  margin-bottom: 22px;
}

.stub-title {
  margin: 0;
  font-size: 24px;
  font-weight: 700;
  color: var(--text-primary);
  letter-spacing: -0.02em;
}

.stub-desc {
  margin: 6px 0 0;
  font-size: 13px;
  color: #7A8B87;
}

.stub-form :deep(.el-form-item) {
  margin-bottom: 18px;
}

.stub-form :deep(.el-form-item__label) {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text-secondary);
  line-height: 1.3;
  padding-bottom: 6px;
}

.stub-form :deep(.el-form-item__error) {
  position: static;
  width: 100%;
  padding-top: 4px;
  font-size: 11.5px;
  line-height: 1.35;
}

.stub-form :deep(.el-input__wrapper) {
  border-radius: 10px;
  background-color: #F6F7F4;
  box-shadow: 0 0 0 1px #CBD5CE inset;
  padding: 2px 12px;
}

.stub-form :deep(.el-input__wrapper:hover) {
  box-shadow: 0 0 0 1px #9FB2A9 inset;
}

.stub-form :deep(.el-input__wrapper.is-focus) {
  background-color: #FFFFFF;
  box-shadow: 0 0 0 1px var(--brand-pine) inset, 0 0 0 3px rgba(19, 78, 74, 0.11);
}

.stub-submit {
  width: 100%;
  height: 44px;
  margin-top: 6px;
  border-radius: 10px;
  font-size: 14.5px;
  font-weight: 600;
  letter-spacing: 0.02em;
}

.submit-arrow {
  margin-left: 6px;
  transition: transform 0.2s var(--ease-out);
}

.stub-submit:hover .submit-arrow {
  transform: translateX(3px);
}

.stub-footer {
  margin-top: 24px;
  padding-top: 18px;
  border-top: 1px dashed #DCE3DE;
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12.5px;
  color: #7A8B87;
}

.stub-link {
  border: none;
  background: transparent;
  padding: 0;
  font-family: var(--font-sans);
  font-size: 12.5px;
  font-weight: 700;
  color: var(--accent-amber-text);
  cursor: pointer;
}

.stub-link:hover {
  text-decoration: underline;
}

.admin-note {
  font-size: 12.5px;
  color: #7A8B87;
}

/* 内联注册表单 */
.reg-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.back-link {
  border: none;
  background: transparent;
  padding: 4px 0;
  font-family: var(--font-sans);
  font-size: 12.5px;
  font-weight: 600;
  color: var(--brand-pine);
  cursor: pointer;
  white-space: nowrap;
}

.back-link:hover {
  text-decoration: underline;
}

.reg-form :deep(.el-form-item) {
  margin-bottom: 13px;
}

.reg-form :deep(.el-input__wrapper) {
  height: 36px;
}

.code-row {
  display: grid;
  grid-template-columns: 1fr auto;
  gap: 8px;
  width: 100%;
}

.code-btn {
  height: 36px;
  padding: 0 14px;
  border-radius: 10px;
  font-size: 12.5px;
  font-weight: 600;
  white-space: nowrap;
  border: 1px solid #CBD5CE;
  background-color: #FFFFFF;
  color: var(--brand-pine);
}

.code-btn:hover:not(:disabled) {
  border-color: var(--brand-pine);
  background-color: var(--brand-pine-soft);
  color: var(--brand-pine);
}

.code-btn:disabled {
  background-color: #F2F4F0;
  border-color: #DCE3DE;
  color: #8A9A96;
}

.reg-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
  align-items: start;
}

.compact-item {
  margin-bottom: 13px !important;
}

.seg-control {
  width: 100%;
  height: 36px;
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 3px;
  padding: 3px;
  border-radius: 10px;
  background-color: #F2F4F0;
  border: 1px solid #CBD5CE;
}

.seg-control.three-col {
  grid-template-columns: repeat(3, 1fr);
}

.seg-btn {
  border: none;
  border-radius: 7px;
  background: transparent;
  font-family: var(--font-sans);
  font-size: 12.5px;
  font-weight: 500;
  color: var(--text-muted);
  cursor: pointer;
  transition: background-color 0.16s ease, color 0.16s ease, box-shadow 0.16s ease;
}

.seg-btn.active {
  background-color: #FFFFFF;
  color: var(--brand-pine);
  font-weight: 700;
  box-shadow: 0 1px 3px rgba(17, 34, 31, 0.1);
}

.reg-submit {
  height: 42px;
  margin-top: 4px;
}

/* 动效 */
@keyframes dot-float {
  0%, 100% {
    transform: translateY(0);
  }
  50% {
    transform: translateY(-4px);
  }
}

.stub-swap-enter-active,
.stub-swap-leave-active {
  transition: opacity 0.18s ease, transform 0.2s var(--ease-out);
}

.stub-swap-enter-from {
  opacity: 0;
  transform: translateX(8px);
}

.stub-swap-leave-to {
  opacity: 0;
  transform: translateX(-8px);
}

/* 响应式 */
@media (max-width: 820px) {
  .login-page {
    padding: 20px 16px 28px;
  }

  .ticket-slab {
    grid-template-columns: 1fr;
    max-width: 460px;
  }

  .ticket-main {
    min-height: auto;
    padding: 28px 26px 24px;
    gap: 18px;
  }

  .art-wrap {
    margin: 6px 0;
  }

  .transit-art {
    max-width: 260px;
  }

  .tagline-title {
    font-size: 24px;
  }

  .ticket-stub {
    min-height: auto;
    padding: 26px 26px 24px;
    border-left: none;
    border-top: 2px dashed #CBD5CE;
    border-radius: 0 0 20px 20px;
  }

  .ticket-notch {
    display: none;
  }
}

@media (max-width: 440px) {
  .reg-grid {
    grid-template-columns: 1fr;
    gap: 0;
  }
}
</style>
