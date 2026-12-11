import type { Locator, Page } from '@playwright/test'

export function requiredLabel(page: Page, label: string): Locator
