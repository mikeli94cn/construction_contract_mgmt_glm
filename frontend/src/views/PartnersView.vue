<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import StatusTag from '../components/StatusTag.vue'
import { createPartner, searchPartners, PARTNER_STATUSES, PARTNER_TYPES } from '../api/partners'
import type { Partner, PartnerStatus, PartnerType } from '../api/partners'
import { errorMessage } from '../utils/errors'
import { formatDate } from '../utils/format'

const { t, te } = useI18n()
const router = useRouter()
const auth = useAuthStore()

const partners = ref<Partner[]>([])
const total = ref(0)
// el-pagination is 1-based; the API page index is 0-based
const currentPage = ref(1)
const pageSize = ref(20)
const keyword = ref('')
const type = ref<PartnerType | ''>('')
const status = ref<PartnerStatus | ''>('')
const loading = ref(false)

const canCreate = computed(() => {
  const roles = auth.user?.roles ?? []
  return roles.includes('ADMIN') || roles.includes('CONTRACT_MANAGER')
})

function typeLabel(value?: string | null): string {
  if (!value) return '—'
  const key = `partnerType.${value}`
  return te(key) ? t(key) : value
}

async function load(): Promise<void> {
  loading.value = true
  try {
    const result = await searchPartners({
      keyword: keyword.value,
      type: type.value || undefined,
      status: status.value || undefined,
      page: currentPage.value - 1,
      size: pageSize.value
    })
    partners.value = result.content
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

function open(partner: Partner): void {
  router.push({ name: 'partner-detail', params: { id: partner.id } })
}

// -- create dialog -----------------------------------------------------------------------

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const createForm = reactive({
  code: '',
  name: '',
  type: 'SUPPLIER' as PartnerType,
  taxNo: '',
  legalRep: '',
  contactPhone: '',
  address: '',
  bankName: '',
  bankAccount: ''
})

const rules = computed<FormRules>(() => ({
  code: [
    { required: true, message: t('partners.codeRequired'), trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_.-]+$/, message: t('projects.codeHint'), trigger: 'blur' }
  ],
  name: [{ required: true, message: t('partners.nameRequired'), trigger: 'blur' }],
  type: [{ required: true, message: t('partners.type'), trigger: 'change' }]
}))

function openCreate(): void {
  Object.assign(createForm, {
    code: '',
    name: '',
    type: 'SUPPLIER',
    taxNo: '',
    legalRep: '',
    contactPhone: '',
    address: '',
    bankName: '',
    bankAccount: ''
  })
  dialogVisible.value = true
}

async function onCreate(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().then(() => true).catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    const created = await createPartner({
      code: createForm.code.trim(),
      name: createForm.name.trim(),
      type: createForm.type,
      taxNo: createForm.taxNo || null,
      legalRep: createForm.legalRep || null,
      contactPhone: createForm.contactPhone || null,
      address: createForm.address || null,
      bankName: createForm.bankName || null,
      bankAccount: createForm.bankAccount || null
    })
    dialogVisible.value = false
    ElMessage.success(t('partners.created'))
    router.push({ name: 'partner-detail', params: { id: created.id } })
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
      <h3>{{ t('partners.title') }}</h3>
      <div class="toolbar-actions">
        <el-input
          v-model="keyword"
          :placeholder="t('common.search')"
          clearable
          style="width: 200px"
          @keyup.enter="search"
          @clear="search"
        />
        <el-select v-model="type" clearable :placeholder="t('partners.type')" style="width: 150px" @change="search">
          <el-option v-for="value in PARTNER_TYPES" :key="value" :value="value" :label="typeLabel(value)" />
        </el-select>
        <el-select
          v-model="status"
          clearable
          :placeholder="t('partners.status')"
          style="width: 130px"
          @change="search"
        >
          <el-option v-for="value in PARTNER_STATUSES" :key="value" :value="value" :label="t(`partnerStatus.${value}`)" />
        </el-select>
        <el-button v-if="canCreate" type="primary" @click="openCreate">{{ t('partners.newPartner') }}</el-button>
      </div>
    </div>

    <el-table v-loading="loading" :data="partners" border stripe style="cursor: pointer" @row-click="open">
      <el-table-column prop="code" :label="t('partners.code')" min-width="120" />
      <el-table-column prop="name" :label="t('partners.name')" min-width="180" />
      <el-table-column :label="t('partners.type')" min-width="130">
        <template #default="{ row }">{{ typeLabel(row.type) }}</template>
      </el-table-column>
      <el-table-column prop="legalRep" :label="t('partners.legalRep')" min-width="120" />
      <el-table-column prop="contactPhone" :label="t('partners.contactPhone')" min-width="130" />
      <el-table-column :label="t('partners.status')" width="115" align="center">
        <template #default="{ row }">
          <StatusTag kind="partner" :status="row.status" />
        </template>
      </el-table-column>
      <el-table-column :label="t('partners.registeredOn')" min-width="120">
        <template #default="{ row }">{{ formatDate(row.createdAt?.slice(0, 10)) }}</template>
      </el-table-column>
      <template #empty>
        <el-empty :description="t('partners.noPartners')" :image-size="80" />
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

    <el-dialog v-model="dialogVisible" :title="t('partners.newPartner')" width="640px">
      <el-form ref="formRef" :model="createForm" :rules="rules" label-width="150px">
        <el-form-item :label="t('partners.code')" prop="code">
          <el-input v-model="createForm.code" maxlength="32" :placeholder="t('projects.codeHint')" />
        </el-form-item>
        <el-form-item :label="t('partners.name')" prop="name">
          <el-input v-model="createForm.name" maxlength="128" />
        </el-form-item>
        <el-form-item :label="t('partners.type')" prop="type">
          <el-select v-model="createForm.type" style="width: 100%">
            <el-option v-for="value in PARTNER_TYPES" :key="value" :value="value" :label="typeLabel(value)" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('partners.taxNo')">
          <el-input v-model="createForm.taxNo" maxlength="32" />
        </el-form-item>
        <el-form-item :label="t('partners.legalRep')">
          <el-input v-model="createForm.legalRep" maxlength="64" />
        </el-form-item>
        <el-form-item :label="t('partners.contactPhone')">
          <el-input v-model="createForm.contactPhone" maxlength="32" />
        </el-form-item>
        <el-form-item :label="t('partners.address')">
          <el-input v-model="createForm.address" maxlength="255" />
        </el-form-item>
        <el-form-item :label="t('partners.bankName')">
          <el-input v-model="createForm.bankName" maxlength="128" />
        </el-form-item>
        <el-form-item :label="t('partners.bankAccount')">
          <el-input v-model="createForm.bankAccount" maxlength="64" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">{{ t('common.cancel') }}</el-button>
        <el-button type="primary" :loading="submitting" @click="onCreate">{{ t('common.create') }}</el-button>
      </template>
    </el-dialog>
  </el-card>
</template>
