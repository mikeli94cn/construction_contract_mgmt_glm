<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'
import StatusTag from '../components/StatusTag.vue'
import * as projectsApi from '../api/projects'
import { PROJECT_ROLES } from '../api/projects'
import { searchUserDirectory, type UserDirectoryEntry } from '../api/users'
import { errorCode, errorMessage } from '../utils/errors'
import { formatDate, formatDateTime, formatMoney } from '../utils/format'
import type { Project, ProjectMember, ProjectRole } from '../api/projects'

const route = useRoute()
const router = useRouter()
const { t, te } = useI18n()

const projectId = computed(() => String(route.params.id))

const project = ref<Project | null>(null)
const members = ref<ProjectMember[]>([])
const notFound = ref(false)
const loading = ref(false)
const saving = ref(false)

// -- details form ------------------------------------------------------------------------

const formRef = ref<FormInstance>()
const form = reactive({
  name: '',
  owner: '',
  location: '',
  startDate: '',
  plannedEndDate: '',
  budgetAmount: null as number | null,
  budgetCurrency: 'CNY',
  description: ''
})

const rules = computed<FormRules>(() => ({
  name: [{ required: true, message: t('projects.nameRequired'), trigger: 'blur' }]
}))

const editable = computed(() => !!project.value && project.value.canEdit && project.value.status === 'ACTIVE')
const statusLabel = computed(() => t(`projectStatus.${project.value?.status ?? 'ACTIVE'}`))

function fillForm(p: Project): void {
  form.name = p.name
  form.owner = p.owner ?? ''
  form.location = p.location ?? ''
  form.startDate = p.startDate ?? ''
  form.plannedEndDate = p.plannedEndDate ?? ''
  form.budgetAmount = p.budgetAmount ?? null
  form.budgetCurrency = p.budgetCurrency ?? 'CNY'
  form.description = p.description ?? ''
}

async function load(): Promise<void> {
  loading.value = true
  notFound.value = false
  try {
    const [p, m] = await Promise.all([
      projectsApi.getProject(projectId.value),
      projectsApi.listMembers(projectId.value)
    ])
    project.value = p
    members.value = m
    fillForm(p)
  } catch (error) {
    if (errorCode(error) === 'NOT_FOUND') {
      notFound.value = true
    } else {
      ElMessage.error(errorMessage(error))
    }
  } finally {
    loading.value = false
  }
}

/** Refreshes project + members without discarding unsaved edits in the details form. */
async function refresh(): Promise<void> {
  const [p, m] = await Promise.all([
    projectsApi.getProject(projectId.value),
    projectsApi.listMembers(projectId.value)
  ])
  project.value = p
  members.value = m
}

async function save(): Promise<void> {
  if (!formRef.value || !project.value) return
  const valid = await formRef.value.validate().then(() => true).catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    project.value = await projectsApi.updateProject(projectId.value, {
      code: project.value.code,
      name: form.name.trim(),
      owner: form.owner || null,
      location: form.location || null,
      startDate: form.startDate || null,
      plannedEndDate: form.plannedEndDate || null,
      budgetAmount: form.budgetAmount,
      budgetCurrency: form.budgetAmount !== null ? form.budgetCurrency.trim().toUpperCase() : null,
      description: form.description || null,
      // optimistic locking: send back the version this page loaded
      version: project.value.version
    })
    ElMessage.success(t('projects.saved'))
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    saving.value = false
  }
}

// -- status ------------------------------------------------------------------------------

async function setStatus(status: 'ACTIVE' | 'COMPLETED'): Promise<void> {
  try {
    project.value = await projectsApi.updateProjectStatus(projectId.value, status)
    ElMessage.success(t(status === 'COMPLETED' ? 'projects.completed' : 'projects.reopened'))
  } catch (error) {
    ElMessage.error(errorMessage(error))
  }
}

async function cancelProject(): Promise<void> {
  try {
    await ElMessageBox.confirm(t('projects.confirmCancel'), t('projects.cancel'), {
      type: 'warning',
      confirmButtonClass: 'el-button--danger'
    })
    await projectsApi.cancelProject(projectId.value)
    ElMessage.success(t('projects.cancelled'))
    project.value = await projectsApi.getProject(projectId.value)
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') ElMessage.error(errorMessage(error))
  }
}

// -- members -----------------------------------------------------------------------------

const managerCount = computed(() => members.value.filter((m) => m.projectRole === 'MANAGER').length)

const addDialogVisible = ref(false)
const addSubmitting = ref(false)
const addForm = reactive<{ userId: number | undefined; projectRole: ProjectRole }>({
  userId: undefined,
  projectRole: 'VIEWER'
})
const directory = ref<UserDirectoryEntry[]>([])
const searching = ref(false)

function roleLabel(role: ProjectRole): string {
  const key = `projectRole.${role}`
  return te(key) ? t(key) : role
}

function isLastManager(member: ProjectMember): boolean {
  return member.projectRole === 'MANAGER' && managerCount.value <= 1
}

function isMember(userId: number): boolean {
  return members.value.some((m) => m.userId === userId)
}

async function searchDirectory(query: string): Promise<void> {
  searching.value = true
  try {
    directory.value = (await searchUserDirectory(query, 50)).content
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    searching.value = false
  }
}

async function openAddMember(): Promise<void> {
  addForm.userId = undefined
  addForm.projectRole = 'VIEWER'
  addDialogVisible.value = true
  await searchDirectory('')
}

async function onAddMember(): Promise<void> {
  if (!addForm.userId) {
    ElMessage.warning(t('projects.selectUser'))
    return
  }
  addSubmitting.value = true
  try {
    await projectsApi.addMember(projectId.value, addForm.userId, addForm.projectRole)
    addDialogVisible.value = false
    ElMessage.success(t('projects.memberAdded'))
    await refresh()
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    addSubmitting.value = false
  }
}

async function onRoleChange(member: ProjectMember): Promise<void> {
  try {
    await projectsApi.changeMemberRole(projectId.value, member.userId, member.projectRole)
    ElMessage.success(t('projects.memberUpdated'))
  } catch (error) {
    ElMessage.error(errorMessage(error))
  }
  // the server is the source of truth (e.g. a rejected demotion of the last manager)
  await refresh().catch((error) => ElMessage.error(errorMessage(error)))
}

async function onRemoveMember(member: ProjectMember): Promise<void> {
  try {
    await projectsApi.removeMember(projectId.value, member.userId)
    ElMessage.success(t('projects.memberRemoved'))
    await refresh()
  } catch (error) {
    ElMessage.error(errorMessage(error))
  }
}

onMounted(load)
</script>

<template>
  <el-card v-loading="loading" class="page-card">
    <template #header>
      <div class="toolbar">
        <div>
          <el-button text @click="router.push({ name: 'projects' })">
            &larr; {{ t('projects.backToList') }}
          </el-button>
          <h3 style="display: inline; margin-left: 8px">
            <template v-if="project">{{ project.code }} &middot; {{ project.name }}</template>
          </h3>
          <StatusTag v-if="project" kind="project" :status="project.status" style="margin-left: 8px" />
        </div>
        <div v-if="project" class="toolbar-actions">
          <template v-if="project.canEdit && project.status === 'ACTIVE'">
            <el-button type="success" plain @click="setStatus('COMPLETED')">
              {{ t('projects.complete') }}
            </el-button>
            <el-button type="danger" plain @click="cancelProject">{{ t('projects.cancel') }}</el-button>
          </template>
          <el-button v-else-if="project.canEdit && project.status === 'COMPLETED'" @click="setStatus('ACTIVE')">
            {{ t('projects.reopen') }}
          </el-button>
          <el-button @click="load">{{ t('common.reload') }}</el-button>
        </div>
      </div>
    </template>

    <el-alert
      v-if="notFound"
      :title="t('projects.notFound')"
      type="warning"
      show-icon
      :closable="false"
    />

    <template v-else-if="project">
      <el-alert
        v-if="project.status !== 'ACTIVE'"
        :title="t('projects.readOnly', { status: statusLabel })"
        type="info"
        show-icon
        :closable="false"
        style="margin-bottom: 16px"
      />

      <el-form ref="formRef" :model="form" :rules="rules" label-width="140px" :disabled="!editable">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item :label="t('projects.code')">
              <el-input v-model="project.code" disabled />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="t('projects.name')" prop="name">
              <el-input v-model="form.name" maxlength="128" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="t('projects.owner')">
              <el-input v-model="form.owner" maxlength="128" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="t('projects.location')">
              <el-input v-model="form.location" maxlength="255" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="t('projects.startDate')">
              <el-date-picker
                v-model="form.startDate"
                type="date"
                value-format="YYYY-MM-DD"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="t('projects.plannedEnd')">
              <el-date-picker
                v-model="form.plannedEndDate"
                type="date"
                value-format="YYYY-MM-DD"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="t('projects.budgetAmount')">
              <el-input-number
                v-model="form.budgetAmount"
                :min="0"
                :precision="2"
                :controls="false"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="t('projects.budgetCurrency')">
              <el-input v-model="form.budgetCurrency" maxlength="3" :placeholder="t('projects.budgetHint')" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item :label="t('projects.description')">
          <el-input v-model="form.description" type="textarea" :rows="3" maxlength="1000" show-word-limit />
        </el-form-item>
        <div v-if="editable" style="text-align: right">
          <el-button type="primary" :loading="saving" @click="save">{{ t('common.save') }}</el-button>
        </div>
      </el-form>
    </template>
  </el-card>

  <el-card v-if="project && !notFound" class="section-card">
    <template #header>
      <div class="toolbar">
        <h3>{{ t('projects.members') }}</h3>
        <el-button v-if="editable" type="primary" @click="openAddMember">
          {{ t('projects.addMember') }}
        </el-button>
      </div>
    </template>

    <el-table :data="members" border stripe>
      <el-table-column :label="t('projects.memberUser')" min-width="220">
        <template #default="{ row }">
          {{ row.fullName ?? '—' }} <span class="muted">({{ row.username }})</span>
        </template>
      </el-table-column>
      <el-table-column :label="t('projects.memberRole')" width="190">
        <template #default="{ row }">
          <el-select
            v-if="editable"
            v-model="row.projectRole"
            size="small"
            :disabled="isLastManager(row)"
            @change="onRoleChange(row)"
          >
            <el-option v-for="role in PROJECT_ROLES" :key="role" :value="role" :label="roleLabel(role)" />
          </el-select>
          <span v-else>{{ roleLabel(row.projectRole) }}</span>
        </template>
      </el-table-column>
      <el-table-column :label="t('projects.userStatus')" width="110" align="center">
        <template #default="{ row }">
          <StatusTag v-if="row.userStatus" :status="row.userStatus" />
        </template>
      </el-table-column>
      <el-table-column :label="t('projects.joinedAt')" width="170">
        <template #default="{ row }">{{ formatDateTime(row.joinedAt) }}</template>
      </el-table-column>
      <el-table-column v-if="editable" :label="t('common.actions')" width="110" align="center">
        <template #default="{ row }">
          <el-tooltip
            :disabled="!isLastManager(row)"
            :content="t('projects.lastManagerHint')"
            placement="top"
          >
            <span>
              <el-popconfirm :title="t('projects.confirmRemoveMember')" @confirm="onRemoveMember(row)">
                <template #reference>
                  <el-button size="small" type="danger" text :disabled="isLastManager(row)">
                    {{ t('projects.removeMember') }}
                  </el-button>
                </template>
              </el-popconfirm>
            </span>
          </el-tooltip>
        </template>
      </el-table-column>
    </el-table>
  </el-card>

  <el-dialog
    v-model="addDialogVisible"
    :title="t('projects.addMember')"
    width="480px"
    :close-on-click-modal="false"
  >
    <el-form label-width="110px" @submit.prevent="onAddMember">
      <el-form-item :label="t('projects.memberUser')" required>
        <el-select
          v-model="addForm.userId"
          filterable
          remote
          :remote-method="searchDirectory"
          :loading="searching"
          :placeholder="t('projects.searchUser')"
          style="width: 100%"
        >
          <el-option
            v-for="user in directory"
            :key="user.id"
            :value="user.id"
            :label="`${user.fullName} (${user.username})`"
            :disabled="isMember(user.id)"
          />
        </el-select>
      </el-form-item>
      <el-form-item :label="t('projects.memberRole')" required>
        <el-select v-model="addForm.projectRole" style="width: 100%">
          <el-option v-for="role in PROJECT_ROLES" :key="role" :value="role" :label="roleLabel(role)" />
        </el-select>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="addDialogVisible = false">{{ t('common.cancel') }}</el-button>
      <el-button type="primary" :loading="addSubmitting" @click="onAddMember">
        {{ t('projects.addMember') }}
      </el-button>
    </template>
  </el-dialog>
</template>
