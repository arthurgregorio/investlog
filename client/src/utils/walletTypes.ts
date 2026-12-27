import type { WalletKind, WalletResponse, WalletTypeMeta } from '@/types'

export const WALLET_TYPES: Record<WalletKind, WalletTypeMeta> = {
  STOCKS: { label: 'Ações', accent: 'var(--wt-stocks)', icon: 'trending-up' },
  CRYPTO: { label: 'Cripto', accent: 'var(--wt-crypto)', icon: 'bitcoin' },
  FUNDS: { label: 'Fundos', accent: 'var(--wt-funds)', icon: 'office-building-outline' },
}

export const WALLET_KINDS = Object.keys(WALLET_TYPES) as WalletKind[]

export function walletOptionLabel(wallet: WalletResponse): string {
  return `${wallet.name} · ${WALLET_TYPES[wallet.kind].label} · ${wallet.currency}`
}

export function badgeColor(ticker: string | null | undefined, kind: WalletKind): string {
  if (!ticker) return kind === 'FUNDS' ? 'var(--ticker-fallback-funds)' : 'var(--ticker-fallback)'
  let hash = 0
  for (let index = 0; index < ticker.length; index++) {
    hash = (hash * 31 + ticker.charCodeAt(index)) >>> 0
  }
  const kindOffset = kind === 'STOCKS' ? 0 : kind === 'CRYPTO' ? 60 : 120
  const hue = (hash % 200) + kindOffset
  return `hsl(${hue}, 55%, 30%)`
}
