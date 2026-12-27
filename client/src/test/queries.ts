import type { DOMWrapper, VueWrapper } from '@vue/test-utils'

type Searchable = VueWrapper | DOMWrapper<Element>

export function buttonByText(root: Searchable, text: string): DOMWrapper<HTMLButtonElement> {
  const button = root.findAll('button').find((candidate) => candidate.text() === text)
  if (!button) {
    throw new Error(`No button reads "${text}"`)
  }
  return button
}

export function fieldByLabel<TElement extends Element = HTMLInputElement>(
  root: Searchable,
  text: string,
): Omit<DOMWrapper<TElement>, 'exists'> {
  const label = root.findAll('label').find((candidate) => candidate.text() === text)
  if (!label) {
    throw new Error(`No label reads "${text}"`)
  }
  return root.get<TElement>(`[id="${label.attributes('for')}"]`)
}
