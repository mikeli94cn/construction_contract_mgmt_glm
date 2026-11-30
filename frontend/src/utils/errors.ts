import type { ApiError } from '../api/http'
import { i18n } from '../i18n'

/** Stable server error code of a failed API call, if any. */
export function errorCode(error: unknown): string | undefined {
  return (error as ApiError | undefined)?.code
}

/**
 * Human-readable message for a failed API call: localized text for the stable
 * error code, else the first field error, else the server detail, else a generic text.
 */
export function errorMessage(error: unknown): string {
  const apiError = error as ApiError | undefined
  const { t, te } = i18n.global
  const code = apiError?.code
  if (code && te(`errors.${code}`)) {
    return t(`errors.${code}`)
  }
  const firstField = apiError?.errors ? Object.values(apiError.errors)[0] : undefined
  return firstField ?? apiError?.detail ?? t('errors.INTERNAL_ERROR')
}
