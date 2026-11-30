/** Shared API envelope types. */
export interface PageDTO<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}
