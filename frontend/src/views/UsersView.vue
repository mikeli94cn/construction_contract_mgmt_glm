<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useI18n } from 'vue-i18n'
import StatusTag from '../components/StatusTag.vue'
import * as usersApi from '../api/users'
import type { ApiError } from '../api/http'
import type { Organization, Role, User } from '../api/users'

const { t } = useI18n()

const users = ref<User[]>([])
const total = ref(0)
const page = ref(1) // el-pagination is 1-based; the API page index is 0-based
const size = ref(20)
const keyword = ref('')
const loading = ref(false)

const roles = ref<Role[]>([])
const organizations = ref<Organization[]>([])

const dialogVisible = ref(false)
const submitting = ref(false)

const createForm = reactive({
  username: '',
  password: '',
  fullName: '',
  email: '',
  phone: '',
  organizationId: null as number | null,
  roleCodes: [] as string[]
})

function errorMessage(error: unknown): string {
  const apiError = error as ApiError
  return t(`errors.${apiError.code}`, apiError.code)
}

async function load(): Promise<void> {
  loading.value = true
  try {
    const result = await usersApi.searchUsers(keyword.value || null, page.value - 1, size.value)
    users.value = result.content
    total.value = result.totalElements
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    loading.value = false
  }
}

async function onCreate(): Promise<void> {
  submitting.value = true
  try {
    await usersApi.createUser({
      username: createForm.username.trim(),
      password: createForm.password,
      fullName: createForm.fullName.trim(),
      email: createForm.email || undefined,
      phone: createForm.phone || undefined,
      organizationId: createForm.organizationId,
      roleCodes: createForm.roleCodes
    })
    dialogVisible.value = false
    ElMessage.success('User created')
    await load()
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    submitting.value = false
  }
}

async function onToggleStatus(user: User): Promise<void> {
  const deactivate = user.status === 'ACTIVE'
  try {
    if (deactivate) {
      await ElMessageBox.confirm(t('common.confirmDeactivate'), t('users.deactivate'), {
        type: 'warning'
      })
    }
    const updated = await usersApi.updateUserStatus(user.id, deactivate ? 'INACTIVE' : 'ACTIVE')
    ElMessage.success(`User ${user.username} is now ${updated.status}`)
    await load()
  } catch (error) {
    if (error !== 'cancel') ElMessage.error(errorMessage(error))
  }
}

onMounted(async () => {
  await load()
  roles.value = await usersApi.listRoles()
  const orgs = await usersApi.listOrganizations()
  organizations.value = orgs.content
})
</script>

<template>
  <el-card class="page-card">
    <div style="display: flex; justify-content: space-between; margin-bottom: 12px">
      <h3 style="margin: 0">{{ t('users.title') }}</h3>
      <div style="display: flex; gap: 8px">
        <el-input
          v-model="keyword"
          :placeholder="t('common.search')"
          clearable
          style="width: 220px"
          @keyup.enter="load"
          @clear="load"
        />
        <el-button type="primary" @click="dialogVisible = true">{{ t('users.newUser') }}</el-button>
      </div>
    </div>

    <el-table v-loading="loading" :data="users" border stripe>
      <el-table-column prop="username" :label="t('users.username')" min-width="120" />
      <el-table-column prop="fullName" :label="t('users.fullName')" min-width="150" />
      <el-table-column prop="email" :label="t('users.email')" min-width="160" />
      <el-table-column :label="t('users.organization')" min-width="120">
        <template #default="{ row }">{{ row.organizationName }}</template>
      </el-table-column>
      <el-table-column :label="t('users.roles')" min-width="160">
        <template #default="{ row }">
          <el-tag v-for="role in row.roles" :key="role" size="small" style="margin-right: 4px">
            {{ role }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('users.status')" width="100" align="center">
        <template #default="{ row }">
          <StatusTag :status="row.status" />
        </template>
      </el-table-column>
      <el-table-column :label="t('common.actions')" width="140" align="center">
        <template #default="{ row }">
          <el-button
            v-if="row.status === 'ACTIVE'"
            size="small"
            type="danger"
            text
            @click="onToggleStatus(row)"
          >
            {{ t('users.deactivate') }}
          </el-button>
          <el-button v-else size="small" type="success" text @click="onToggleStatus(row)">
            {{ t('users.activate') }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-model:current-page="page"
      v-model:page-size="size"
      :total="total"
      layout="total, prev, pager, next"
      style="margin-top: 12px; justify-content: flex-end"
      @current-change="load"
    />

    <el-dialog v-model="dialogVisible" :title="t('users.newUser')" width="520px">
      <el-form label-width="110px" @submit.prevent="onCreate">
        <el-form-item :label="t('users.username')" required>
          <el-input v-model="createForm.username" />
        </el-form-item>
        <el-form-item label="Password" required>
          <el-input v-model="createForm.password" type="password" show-password />
        </el-form-item>
        <el-form-item :label="t('users.fullName')" required>
          <el-input v-model="createForm.fullName" />
        </el-form-item>
        <el-form-item :label="t('users.email')">
          <el-input v-model="createForm.email" />
        </el-form-item>
        <el-form-item :label="t('users.phone')">
          <el-input v-model="createForm.phone" />
        </el-form-item>
        <el-form-item :label="t('users.organization')" required>
          <el-select v-model="createForm.organizationId" style="width: 100%">
            <el-option
              v-for="org in organizations"
              :key="org.id"
              :value="org.id"
              :label="`${org.name} (${org.code})`"
            />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('users.roles')" required>
          <el-select v-model="createForm.roleCodes" multiple style="width: 100%">
            <el-option v-for="role in roles" :key="role.code" :value="role.code" :label="role.name" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">{{ t('common.cancel') }}</el-button>
        <el-button type="primary" :loading="submitting" @click="onCreate">
          {{ t('common.save') }}
        </el-button>
      </template>
    </el-dialog>
  </el-card>
</template>
