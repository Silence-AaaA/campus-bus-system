<template>
  <main class="boarding-hall">
    <div class="ticket-wrap">
      <div class="paper-ticket transit-enter">
        <section class="poster">
          <div class="printer">
            <img src="@/assets/brand.svg" width="34" alt="" />
            <strong>校途班车</strong>
            <span>河南科技学院</span>
          </div>
          <h1>准点，从容出发。</h1>
          <p>校园班车预约与乘车服务</p>
          <img class="scene" src="@/assets/campus-bus.svg" alt="" />
        </section>
        <section class="signin" aria-label="登录与注册">
          <transition name="stub-swap" mode="out-in">
            <!-- 登录表单 -->
            <div v-if="!showRegister" key="login" class="stub-body">
              <div class="stub-top">
                <h2>欢迎回来</h2>
                <div class="role-tabs" role="tablist" aria-label="登录身份切换">
                  <button
                    type="button"
                    role="tab"
                    :aria-selected="form.role === 'PASSENGER'"
                    class="role-tab"
                    :class="{ active: form.role === 'PASSENGER' }"
                    @click="switchRole('PASSENGER')"
                  >
                    乘客登录
                  </button>
                  <button
                    type="button"
                    role="tab"
                    :aria-selected="form.role === 'ADMIN'"
                    class="role-tab"
                    :class="{ active: form.role === 'ADMIN' }"
                    @click="switchRole('ADMIN')"
                  >
                    管理员登录
                  </button>
                </div>

                <el-form
                  ref="formRef"
                  :model="form"
                  :rules="rules"
                  label-position="top"
                  class="stub-form"
                  @submit.prevent="handleLogin"
                >
                  <el-form-item :label="form.role === 'ADMIN' ? '管理员账号' : '账号'" prop="account">
                    <el-input
                      v-model="form.account"
                      :placeholder="form.role === 'ADMIN' ? '请输入账号' : '学号 / 工号 / QQ 邮箱'"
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
                    native-type="submit"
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
                  <div class="role-tabs">
                    <button type="button" class="role-tab" :class="{ active: !accountStep }" @click="accountStep = false">01　基本信息</button>
                    <button type="button" class="role-tab" :class="{ active: accountStep }" @click="nextStep">02　账号设置</button>
                  </div>
                  <div v-show="!accountStep">
                    <div class="reg-grid">
                      <el-form-item label="学号 / 工号" prop="studentNo">
                        <el-input v-model="regForm.studentNo" placeholder="4-20 位字母或数字" clearable autocomplete="off" />
                      </el-form-item>
                      <el-form-item label="真实姓名" prop="name">
                        <el-input v-model="regForm.name" placeholder="请输入姓名" clearable autocomplete="off" />
                      </el-form-item>
                    </div>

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
                  </div>
                  <div v-show="accountStep">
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
                        />
                      </el-form-item>
                    </div>
                  </div>
                  <el-button
                    type="primary"
                    size="large"
                    class="stub-submit reg-submit"
                    :loading="regSubmitting"
                    native-type="submit"
                  >
                    <span>{{ accountStep ? '确认注册' : '下一步' }}</span>
                    <el-icon v-if="!regSubmitting" class="submit-arrow"><ArrowRight /></el-icon>
                  </el-button>
                </el-form>
              </div>
            </div>
          </transition>
        </section>
      </div>
    </div>
  </main>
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
  if (!formRef.value || submitting.value) return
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

const accountStep = ref(false)

async function nextStep() {
  const fields = ['studentNo', 'name', 'phone', 'identityType', 'gender']
  accountStep.value = await regFormRef.value.validateField(fields).catch(() => false)
}

function openRegister() {
  accountStep.value = false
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
  if (!regFormRef.value || regSubmitting.value) return
  if (!accountStep.value) return nextStep()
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
.boarding-hall {
  --split: 54%;
  min-height: 100vh;
  padding: 48px 0;
  display: grid;
  place-items: center;
  background: url('@/assets/transit-lines.svg') center/cover, linear-gradient(#668cb309 1px, transparent 1px) 0 0/44px 44px,
    linear-gradient(90deg, #668cb309 1px, transparent 1px) 0 0/44px 44px, radial-gradient(ellipse at 45% 42%, white, #eaf1f9);
}
.ticket-wrap {
  width: min(92%, 972px);
  filter: drop-shadow(0 24px 35px #19376016) drop-shadow(0 0 1px #15335b35);
}
.paper-ticket {
  display: grid;
  grid-template-columns: var(--split) 1fr;
  min-height: 540px;
  border-radius: 19px;
  overflow: hidden;
  background: white;
  mask: radial-gradient(circle 13px at var(--split) 0, transparent 94%, black) top/100% 51% no-repeat,
        radial-gradient(circle 13px at var(--split) 100%, transparent 94%, black) bottom/100% 51% no-repeat;
}
.poster {
  position: relative;
  padding: 39px clamp(27px, 4vw, 46px) 0;
  color: #113879;
  background: linear-gradient(160deg,#f6faff 18%,#deedff 57%,#a8ccff);
}
.printer { display: flex; gap: 10px; align-items: center; font-size: 20px; }
.printer span { margin-left: 5px; padding-left: 15px; border-left: 1px solid #a8c0df; font-size: 14px; color: #435f88; letter-spacing: 1.4px; }
.poster h1 { font: 900 clamp(30px, 4vw, 46px)/1.3 'Songti SC', 'STSong', 'SimSun', serif; margin: 44px 0 12px; letter-spacing: .03em; }
.poster p { margin: 0; letter-spacing: .11em; color: #42608c; position: relative; z-index: 1; }
.scene { position: absolute; bottom: 0; left: 0; width: 100%; max-height: 69%; }
.signin { display: flex; align-items: center; position: relative; padding: 42px clamp(32px,4.4vw,52px); min-width: 0; }
.signin::before { content: ''; position: absolute; inset: 20px auto 20px -1px; width: 1.5px; background: repeating-linear-gradient(#b7c8de 0 5px,transparent 5px 11px); }
.signin h2 { margin: 0 0 20px; font-size: 28px; }
.reg-head .stub-title { margin: 0; font-size: 22px; }
.stub-body { min-width: 0; flex: 1; }

.stub-top {
  display: flex;
  flex-direction: column;
}

.role-tabs {
  display: flex;
  align-items: center;
  gap: 26px;
  border-bottom: 1px solid #e3e8f2;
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
  color: #67758c;
  cursor: pointer;
  transition: color 0.18s ease;
}

.role-tab:hover {
  color: var(--text-secondary);
}

.role-tab.active {
  color: var(--brand-blue);
}

.role-tab.active::after {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  bottom: -1px;
  height: 2px;
  border-radius: 999px;
  background-color: var(--brand-primary);
}

.role-tab:focus-visible,
.stub-link:focus-visible,
.back-link:focus-visible,
.seg-btn:focus-visible {
  outline: 2px solid var(--brand-primary);
  outline-offset: 2px;
}

.stub-desc {
  margin: 6px 0 0;
  font-size: 13px;
  color: #657591;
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
  background-color: #f9fbff;
  box-shadow: 0 0 0 1px #d5dfef inset;
  padding: 2px 12px;
}

.stub-form :deep(.el-input__wrapper:hover) {
  box-shadow: 0 0 0 1px #92abe2 inset;
}

.stub-form :deep(.el-input__wrapper.is-focus) {
  background-color: #FFFFFF;
  box-shadow: 0 0 0 1px var(--brand-blue) inset, 0 0 0 3px rgba(33, 94, 245, 0.11);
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
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  color: #657591;
}

.stub-link {
  border: none;
  background: transparent;
  padding: 0;
  font-family: var(--font-sans);
  font-size: 12.5px;
  font-weight: 700;
  color: var(--brand-primary);
  cursor: pointer;
}

.stub-link:hover {
  text-decoration: underline;
}

.admin-note {
  font-size: 12.5px;
  color: #657591;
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
  color: var(--brand-blue);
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
  border: 1px solid #d5dfef;
  background-color: #FFFFFF;
  color: var(--brand-blue);
}

.code-btn:hover:not(:disabled) {
  border-color: var(--brand-blue);
  background-color: var(--brand-blue-soft);
  color: var(--brand-blue);
}

.code-btn:disabled {
  background-color: #f2f5fb;
  border-color: #e3e8f1;
  color: #67758c;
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
  background-color: #f2f5fb;
  border: 1px solid #d5dfef;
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
  color: var(--brand-blue);
  font-weight: 700;
  box-shadow: 0 1px 3px rgba(19, 32, 58, 0.1);
}

.reg-submit {
  height: 42px;
  margin-top: 4px;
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

</style>
