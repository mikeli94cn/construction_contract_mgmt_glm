<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import StatusTag from '../components/StatusTag.vue'
import { createProject, searchProjects } from '../api/projects'
import type { Project, ProjectStatus } from '../api/projects'
import { errorMessage } from '../utils/errors'
import { formatDate, formatMoney } from '../utils/format'

const { t, te } = useI18n()
const router = useRouter()
const auth = useAuthStore()

const PROJECT_STATUSES: ProjectStatus[] = ['ACTIVE', 'COMPLETED', 'CANCELLED']

const projects = ref<Project[]>([])
const total = ref(0)
// el-pagination is 1-based; the API page index is 0-based
const currentPage = ref(1)
const pageSize = ref(20)
const keyword = ref('')
const status = ref<ProjectStatus | ''>('')
const loading = ref(false)

const canCreate = computed(() => {
  const roles = auth.user?.roles ?? []
  return roles.includes('ADMIN') || roles.includes('CONTRACT_MANAGER')
})

async function load(): Promise<void> {
  loading.value = true
  try {
    const result = await searchProjects({
      keyword: keyword.value,
      status: status.value || undefined,
      page: currentPage.value - 1,
      size: pageSize.value
    })
    projects.value = result.content
    total.value = result.totalElements
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    loading.value = false
  }
}

function search(): void {
  currentPage.value = 1
  load()
}

function open(project: Project): void {
  router.push({ name: 'project-detail', params: { id: project.id } })
}

function roleLabel(role?: string | null): string {
  if (!role) return '—'
  const key = `projectRole.${role}`
  return te(key) ? t(key) : role
}

// -- create dialog -----------------------------------------------------------------------

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const createForm = reactive({
  code: '',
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
  code: [
    { required: true, message: t('projects.codeRequired'), trigger: 'blur' },
    {
      pattern: /^[A-Za-z0-9_.-]+$/,
      message: t('projects.codeHint'),
      trigger: 'blur'
    }
  ],
  name: [{ required: true, message: t('projects.nameRequired'), trigger: 'blur' }]
}))

function openCreate(): void {
  Object.assign(createForm, {
    code: '',
    name: '',
    owner: '',
    location: '',
    startDate: '',
    plannedEndDate: '',
    budgetAmount: null,
    budgetCurrency: 'CNY',
    description: ''
  })
  dialogVisible.value = true
}

async function onCreate(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().then(() => true).catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    const created = await createProject({
      code: createForm.code.trim(),
      name: createForm.name.trim(),
      owner: createForm.owner || null,
      location: createForm.location || null,
      startDate: createForm.startDate || null,
      plannedEndDate: createForm.plannedEndDate || null,
      budgetAmount: createForm.budgetAmount,
      budgetCurrency: createForm.budgetAmount !== null ? createForm.budgetCurrency.trim().toUpperCase() : null,
      description: createForm.description || null
    })
    dialogVisible.value = false
    ElMessage.success(t('projects.created'))
    router.push({ name: 'project-detail', params: { id: created.id } })
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    submitting.value = false
  }
}

onMounted(load)
</script>

<template>
  <el-card class="page-card">
    <div class="toolbar" style="margin-bottom: 12px">
      <h3>{{ t('projects.title') }}</h3>
      <div class="toolbar-actions">
        <el-input
          v-model="keyword"
          :placeholder="t('common.search')"
          clearable
          style="width: 220px"
          @keyup.enter="search"
          @clear="search"
        />
        <el-select
          v-model="status"
          clearable
          :placeholder="t('projects.status')"
          style="width: 150px"
          @change="search"
        >
          <el-option
            v-for="s in PROJECT_STATUSES"
            :key="s"
            :value="s"
            :label="t(`projectStatus.${s}`)"
          />
        </el-select>
        <el-button v-if="canCreate" type="primary" @click="openCreate">
          {{ t('projects.newProject') }}
        </el-button>
      </div>
    </div>

    <el-table v-loading="loading" :data="projects" border stripe style="cursor: pointer" @row-click="open">
      <el-table-column prop="code" :label="t('projects.code')" min-width="130" />
      <el-table-column prop="name" :label="t('projects.name')" min-width="180" />
      <el-table-column prop="owner" :label="t('projects.owner')" min-width="140" />
      <el-table-column :label="t('projects.plannedEnd')" width="120">
        <template #default="{ row }">{{ formatDate(row.plannedEndDate) }}</template>
      </el-table-column>
      <el-table-column :label="t('projects.budget')" min-width="150" align="right">
        <template #default="{ row }">{{ formatMoney(row.budgetAmount, row.budgetCurrency) }}</template>
      </el-table-column>
      <el-table-column :label="t('projects.status')" width="115" align="center">
        <template #default="{ row }">
          <StatusTag kind="project" :status="row.status" />
        </template>
      </el-table-column>
      <el-table-column :label="t('projects.myRole')" min-width="140">
        <template #default="{ row }">{{ roleLabel(row.myRole) }}</template>
      </el-table-column>
      <template #empty>
        <el-empty :description="t('projects.noProjects')" :image-size="80" />
      </template>
    </el-table>

    <el-pagination
      v-model:current-page="currentPage"
      v-model:page-size="pageSize"
      :total="total"
      :page-sizes="[10, 20, 50]"
      layout="total, sizes, prev, pager, next"
      style="margin-top: 12px; justify-content: flex-end"
      @current-change="load"
      @size-change="search"
    />

    <el-dialog v-model="dialogVisible" :title="t('projects.newProject')" width="640px">
      <el-form ref="formRef" :model="createForm" :rules="rules" label-width="130px">
        <el-form-item :label="t('projects.code')" prop="code">
          <el-input v-model="createForm.code" maxlength="32" :placeholder="t('projects.codeHint')" />
        </el-form-item>
        <el-form-item :label="t('projects.name')" prop="name">
          <el-input v-model="createForm.name" maxlength="128" />
        </el-form-item>
        <el-form-item :label="t('projects.owner')">
          <el-input v-model="createForm.owner" maxlength="128" />
        </el-form-item>
        <el-form-item :label="t('projects.location')">
          <el-input v-model="createForm.location" maxlength="255" />
        </el-form-item>
        <el-form-item :label="t('projects.startDate')">
          <el-date-picker
            v-model="createForm.startDate"
            type="date"
            value-format="YYYY-MM-DD"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item :label="t('projects.plannedEnd')">
          <el-date-picker
            v-model="createForm.plannedEndDate"
            type="date"
            value-format="YYYY-MM-DD"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item :label="t('projects.budgetAmount')">
          <el-input-number
            v-model="createForm.budgetAmount"
            :min="0"
            :precision="2"
            :controls="false"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item :label="t('projects.budgetCurrency')">
          <el-input v-model="createForm.budgetCurrency" maxlength="3" :placeholder="t('projects.budgetHint')" />
        </el-form-item>
        <el-form-item :label="t('projects.description')">
          <el-input v-model="createForm.description" type="textarea" :rows="3" maxlength="1000" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">{{ t('common.cancel') }}</el-button>
        <el-button type="primary" :loading="submitting" @click="onCreate">{{ t('common.create') }}</el-button>
      </template>
    </el-dialog>
  </el-card>
</template>
