/** 金额和汇率按十进制原文传输，避免浮点精度损失。 */
export type DecimalString = string
export type LocalDateString = string // YYYY-MM-DD
export type InstantString = string // ISO 8601 UTC

export interface ApiError {
  code: string
  message: string
}

export interface PageQuery {
  page?: number
  size?: number
}

export interface PageResult<T> {
  items: T[]
  total: number
  page: number
  size: number
}
