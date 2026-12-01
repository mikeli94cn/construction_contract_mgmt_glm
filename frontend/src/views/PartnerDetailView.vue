<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'
import StatusTag from '../components/StatusTag.vue'
import * as partnersApi from '../api/partners'
import { PARTNER_TYPES } from '../api/partners'
import { errorCode, errorMessage } from '../utils/errors'
import { formatDate, formatDateTime } from '../utils/format'
import type { Partner, PartnerContact, PartnerStatus } from '../api/partners'

const route = useRoute()
const router = useRouter()
const { t, te } = useI18n()

const partnerId = computed(() => String(route.params.id))

const partner = ref<Partner | null>(null)
const contacts = ref<PartnerContact[]>([])
const notFound = ref(false)
const loading = ref(false)
const saving = ref(false)

// -- details form ------------------------------------------------------------------------

const formRef = ref<FormInstance>()
const form = reactive({
  name: '',
  type: 'SUPPLIER' as partnersApi.PartnerType,
  taxNo: '',
  legalRep: '',
  contactPhone: '',
  address: '',
  bankName: '',
  bankAccount: ''
})

const rules = computed<FormRules>(() => ({
  name: [{ required: true, message: t('partners.nameRequired'), trigger: 'blur' }],
  type: [{ required: true, message: t('partners.type'), trigger: 'change' }]
}))

const editable = computed(() => !!partner.value && partner.value.canEdit && partner.value.status !== 'BLACKLISTED')

function typeLabel(value?: string | null): string {
  if (!value) return '—'
  const key = `partnerType.${value}`
  return te(key) ? t(key) : value
}

function statusLabel(status: PartnerStatus): string {
  const key = `partnerStatus.${status}`
  return te(key) ? t(key) : status
}

function fillForm(p: Partner): void {
  form.name = p.name
  form.type = p.type
  form.taxNo = p.taxNo ?? ''
  form.legalRep = p.legalRep ?? ''
  form.contactPhone = p.contactPhone ?? ''
  form.address = p.address ?? ''
  form.bankName = p.bankName ?? ''
  form.bankAccount = p.bankAccount ?? ''
}

async function load(): Promise<void> {
  loading.value = true
  notFound.value = false
  try {
    const [p, c] = await Promise.all([
      partnersApi.getPartner(partnerId.value),
      partnersApi.listContacts(partnerId.value)
    ])
    partner.value = p
    contacts.value = c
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

async function refresh(): Promise<void> {
  const [p, c] = await Promise.all([
    partnersApi.getPartner(partnerId.value),
    partnersApi.listContacts(partnerId.value)
  ])
  partner.value = p
  contacts.value = c
}

async function save(): Promise<void> {
  if (!formRef.value || !partner.value) return
  const valid = await formRef.value.validate().then(() => true).catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    partner.value = await partnersApi.updatePartner(partnerId.value, {
      code: partner.value.code,
      name: form.name.trim(),
      type: form.type,
      taxNo: form.taxNo || null,
      legalRep: form.legalRep || null,
      contactPhone: form.contactPhone || null,
      address: form.address || null,
      bankName: form.bankName || null,
      bankAccount: form.bankAccount || null,
      // optimistic locking: send back the version this page loaded
      version: partner.value.version
    })
    ElMessage.success(t('partners.saved'))
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    saving.value = false
  }
}

// -- status ------------------------------------------------------------------------------

async function setStatus(status: PartnerStatus, successMessage: string): Promise<void> {
  try {
    partner.value = await partnersApi.updatePartnerStatus(partnerId.value, status)
    ElMessage.success(successMessage)
  } catch (error) {
    ElMessage.error(errorMessage(error))
  }
}

async function blacklist(): Promise<void> {
  try {
    await ElMessageBox.confirm(t('partners.confirmBlacklist'), t('partners.blacklist'), {
      type: 'warning',
      confirmButtonClass: 'el-button--danger'
    })
    await setStatus('BLACKLISTED', t('partners.blacklisted'))
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') ElMessage.error(errorMessage(error))
  }
}

// -- contacts ----------------------------------------------------------------------------

const contactDialogVisible = ref(false)
const contactSubmitting = ref(false)
const editingContactId = ref<number | null>(null)
const contactFormRef = ref<FormInstance>()
const contactForm = reactive({
  name: '',
  position: '',
  phone: '',
  email: '',
  isPrimary: false
})

const contactRules = computed<FormRules>(() => ({
  name: [{ required: true, message: t('partners.contactNameRequired'), trigger: 'blur' }]
}))

function openAddContact(): void {
  editingContactId.value = null
  Object.assign(contactForm, { name: '', position: '', phone: '', email: '', isPrimary: contacts.value.length === 0 })
  contactDialogVisible.value = true
}

function openEditContact(contact: PartnerContact): void {
  editingContactId.value = contact.id
  Object.assign(contactForm, {
    name: contact.name,
    position: contact.position ?? '',
    phone: contact.phone ?? '',
    email: contact.email ?? '',
    isPrimary: contact.isPrimary
  })
  contactDialogVisible.value = true
}

async function onSaveContact(): Promise<void> {
  if (!contactFormRef.value) return
  const valid = await contactFormRef.value.validate().then(() => true).catch(() => false)
  if (!valid) return
  contactSubmitting.value = true
  const payload = {
    name: contactForm.name.trim(),
    position: contactForm.position || null,
    phone: contactForm.phone || null,
    email: contactForm.email || null,
    isPrimary: contactForm.isPrimary
  }
  try {
    if (editingContactId.value === null) {
      await partnersApi.addContact(partnerId.value, payload)
    } else {
      await partnersApi.updateContact(partnerId.value, editingContactId.value, payload)
    }
    contactDialogVisible.value = false
    ElMessage.success(t('partners.contactSaved'))
    await refresh()
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    contactSubmitting.value = false
  }
}

async function onRemoveContact(contact: PartnerContact): Promise<void> {
  try {
    await ElMessageBox.confirm(t('partners.confirmRemoveContact'), t('common.confirm'), { type: 'warning' })
    await partnersApi.removeContact(partnerId.value, contact.id)
    ElMessage.success(t('partners.contactRemoved'))
    await refresh()
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') ElMessage.error(errorMessage(error))
  }
}

onMounted(load)
</script>

<template>
  <el-card v-loading="loading" class="page-card">
    <template #header>
      <div class="toolbar">
        <div>
          <el-button text @click="router.push({ name: 'partners' })">
            &larr; {{ t('partners.title') }}
          </el-button>
          <h3 style="display: inline; margin-left: 8px">
            <template v-if="partner">{{ partner.code }} &middot; {{ partner.name }}</template>
          </h3>
          <StatusTag v-if="partner" kind="partner" :status="partner.status" style="margin-left: 8px" />
        </div>
        <div v-if="partner && partner.canEdit" class="toolbar-actions">
          <template v-if="partner.status === 'ACTIVE'">
            <el-button type="warning" plain @click="setStatus('SUSPENDED', t('partners.suspended'))">
              {{ t('partners.suspend') }}
            </el-button>
            <el-button type="danger" plain @click="blacklist">{{ t('partners.blacklist') }}</el-button>
          </template>
          <el-button v-else-if="partner.status === 'SUSPENDED'" type="success" plain
            @click="setStatus('ACTIVE', t('partners.reactivated'))">
            {{ t('partners.reactivate') }}
          </el-button>
          <el-button v-else-if="partner.status === 'BLACKLISTED'" type="warning" plain
            @click="setStatus('SUSPENDED', t('partners.suspended'))">
            {{ t('partners.reactivate') }}
          </el-button>
          <el-button @click="load">{{ t('common.reload') }}</el-button>
        </div>
      </div>
    </template>

    <el-alert v-if="notFound" :title="t('partners.notFound')" type="warning" show-icon :closable="false" />

    <template v-else-if="partner">
      <el-alert
        v-if="partner.status === 'BLACKLISTED'"
        :title="t('partners.readOnly', { status: statusLabel(partner.status) })"
        type="error"
        show-icon
        :closable="false"
        style="margin-bottom: 16px"
      />

      <el-form ref="formRef" :model="form" :rules="rules" label-width="150px" :disabled="!editable">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item :label="t('partners.code')">
              <el-input v-model="partner.code" disabled />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="t('partners.name')" prop="name">
              <el-input v-model="form.name" maxlength="128" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="t('partners.type')" prop="type">
              <el-select v-model="form.type" style="width: 100%">
                <el-option v-for="value in PARTNER_TYPES" :key="value" :value="value" :label="typeLabel(value)" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="t('partners.taxNo')">
              <el-input v-model="form.taxNo" maxlength="32" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="t('partners.legalRep')">
              <el-input v-model="form.legalRep" maxlength="64" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="t('partners.contactPhone')">
              <el-input v-model="form.contactPhone" maxlength="32" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item :label="t('partners.address')">
              <el-input v-model="form.address" maxlength="255" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="t('partners.bankName')">
              <el-input v-model="form.bankName" maxlength="128" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item :label="t('partners.bankAccount')">
              <el-input v-model="form.bankAccount" maxlength="64" />
            </el-form-item>
          </el-col>
        </el-row>
        <div v-if="editable" style="text-align: right">
          <el-button type="primary" :loading="saving" @click="save">{{ t('common.save') }}</el-button>
        </div>
      </el-form>
    </template>
  </el-card>

  <el-card v-if="partner && !notFound" class="section-card">
    <template #header>
      <div class="toolbar">
        <h3>{{ t('partners.contacts') }}</h3>
        <el-button v-if="editable" type="primary" @click="openAddContact">{{ t('partners.addContact') }}</el-button>
      </div>
    </template>

    <el-table :data="contacts" border stripe>
      <el-table-column :label="t('partners.contactName')" min-width="150">
        <template #default="{ row }">
          {{ row.name }}
          <el-tag v-if="row.isPrimary" size="small" type="primary" style="margin-left: 6px">
            {{ t('partners.primary') }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column :label="t('partners.position')" min-width="120">
        <template #default="{ row }">{{ row.position ?? '—' }}</template>
      </el-table-column>
      <el-table-column :label="t('partners.phone')" min-width="130">
        <template #default="{ row }">{{ row.phone ?? '—' }}</template>
      </el-table-column>
      <el-table-column :label="t('partners.email')" min-width="180">
        <template #default="{ row }">{{ row.email ?? '—' }}</template>
      </el-table-column>
      <el-table-column :label="t('users.createdAt')" width="170">
        <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column v-if="editable" :label="t('common.actions')" width="150" align="center">
        <template #default="{ row }">
          <el-button size="small" type="primary" text @click="openEditContact(row)">
            {{ t('partners.editContact') }}
          </el-button>
          <el-popconfirm :title="t('partners.confirmRemoveContact')" @confirm="onRemoveContact(row)">
            <template #reference>
              <el-button size="small" type="danger" text>{{ t('partners.remove') }}</el-button>
            </template>
          </el-popconfirm>
        </template>
      </el-table-column>
    </el-table>
  </el-card>

  <el-dialog
    v-model="contactDialogVisible"
    :title="editingContactId === null ? t('partners.addContact') : t('partners.editContact')"
    width="480px"
    :close-on-click-modal="false"
  >
    <el-form ref="contactFormRef" :model="contactForm" :rules="contactRules" label-width="130px">
      <el-form-item :label="t('partners.contactName')" prop="name">
        <el-input v-model="contactForm.name" maxlength="128" />
      </el-form-item>
      <el-form-item :label="t('partners.position')">
        <el-input v-model="contactForm.position" maxlength="64" />
      </el-form-item>
      <el-form-item :label="t('partners.phone')">
        <el-input v-model="contactForm.phone" maxlength="32" />
      </el-form-item>
      <el-form-item :label="t('partners.email')">
        <el-input v-model="contactForm.email" maxlength="128" />
      </el-form-item>
      <el-form-item :label="t('partners.isPrimary')">
        <el-switch v-model="contactForm.isPrimary" />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="contactDialogVisible = false">{{ t('common.cancel') }}</el-button>
      <el-button type="primary" :loading="contactSubmitting" @click="onSaveContact">{{ t('common.save') }}</el-button>
    </template>
  </el-dialog>
</template>
