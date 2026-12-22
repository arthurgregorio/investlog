import { expect, vi } from 'vitest'

export async function waitForDialogToClose() {
  await vi.waitFor(() => expect(document.body.querySelector('.dialog')).toBeNull())
}
