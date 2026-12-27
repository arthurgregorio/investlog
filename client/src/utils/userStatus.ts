import type { UserRole, UserStatus } from '@/types'

export const statusTagType: Record<UserStatus, string> = {
  APPROVED: 'is-success',
  BLOCKED: 'is-danger',
  PENDING: 'is-warning',
}

export const statusLabel: Record<UserStatus, string> = {
  APPROVED: 'Aprovado',
  BLOCKED: 'Bloqueado',
  PENDING: 'Pendente',
}

export const roleLabel: Record<UserRole, string> = {
  ADMIN: 'Administrador',
  USER: 'Usuário',
}
