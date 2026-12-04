import { expect, test } from '@playwright/test';

declare const process: { env: Record<string, string | undefined> };

/**
 * SCRUM-184 (SCRUM-179 / SKN-46): Playwright E2E flow for Contracts & Payments screens.
 *
 * Credentials come exclusively from environment variables (never hard-coded):
 *   - E2E_USERNAME
 *   - E2E_PASSWORD
 *   - BASE_URL (optional, defaults to http://localhost:4200 in playwright.config.ts)
 */
test.describe('Contracts & Payments E2E (SCRUM-184)', () => {
  test('authenticated user can navigate to My Contracts and Payment History screens with filters', async ({
    page,
    request,
  }) => {
    const username = process.env['E2E_USERNAME'];
    const password = process.env['E2E_PASSWORD'];
    if (!username || !password) {
      throw new Error('E2E_USERNAME and E2E_PASSWORD environment variables must be set');
    }

    const registerResp = await request.post('/api/auth/register', {
      data: {
        username,
        email: `${username}@sakan.test`,
        password,
        phone: '+201012345678',
        role: 'OWNER',
      },
    });
    expect([201, 409]).toContain(registerResp.status());

    // 1. Sign in via /auth/sign-in
    await page.goto('/auth/sign-in');
    await page.getByLabel(/username/i).fill(username);
    await page.getByLabel(/password/i).fill(password);
    await page.getByRole('button', { name: /sign in/i }).click();
    await expect(page).toHaveURL(/\/listings/);

    // 2. Navigate to My Contracts via navbar link
    await expect(page.getByTestId('nav-contracts')).toBeVisible();
    await page.getByTestId('nav-contracts').click();
    await expect(page).toHaveURL(/\/contracts$/);
    await expect(page.getByTestId('filter-status')).toBeVisible();
    await expect(
      page.getByTestId('contracts-list').or(page.getByTestId('contracts-empty')),
    ).toBeVisible();

    // 3. Navigate to Payment History via navbar link
    await expect(page.getByTestId('nav-payments')).toBeVisible();
    await page.getByTestId('nav-payments').click();
    await expect(page).toHaveURL(/\/payments$/);
    await expect(page.getByTestId('filter-status')).toBeVisible();
    await expect(page.getByTestId('filter-from')).toBeVisible();
    await expect(page.getByTestId('filter-to')).toBeVisible();
    await expect(
      page.getByTestId('payments-list').or(page.getByTestId('payments-empty')),
    ).toBeVisible();
  });

  test.fixme(
    'create contract from ACCEPTED offer -> activate -> record simulated payment (blocked by backend StubOfferClient returning 404 on POST /api/contracts)',
    async ({ page }) => {
      const username = process.env['E2E_USERNAME'];
      const password = process.env['E2E_PASSWORD'];
      if (!username || !password) {
        throw new Error('E2E_USERNAME and E2E_PASSWORD environment variables must be set');
      }

      await page.goto('/auth/sign-in');
      await page.getByLabel(/username/i).fill(username);
      await page.getByLabel(/password/i).fill(password);
      await page.getByRole('button', { name: /sign in/i }).click();
      await expect(page).toHaveURL(/\/listings/);

      // From an ACCEPTED offer -> /contracts/new?offerId=...
      await page.getByTestId('nav-offers').click();
      await page.locator('[data-testid^="create-contract-"]').first().click();
      await expect(page).toHaveURL(/\/contracts\/new\?offerId=\d+/);

      await page.getByTestId('start-date-input').fill('2026-12-10');
      await page.getByTestId('end-date-input').fill('2027-12-10');
      await page.getByTestId('submit-contract-btn').locator('button').click();
      await expect(page).toHaveURL(/\/contracts$/);

      // Activate DRAFT contract
      await page.locator('[data-testid^="activate-btn-"]').first().locator('button').click();
      await expect(page.getByTestId('activate-confirm-dialog')).toBeVisible();
      await page.getByTestId('activate-confirm-btn').locator('button').click();
      await expect(page.getByTestId('contracts-toast')).toBeVisible();

      // View payments for the activated contract and record simulated payment
      await page.locator('[data-testid^="view-payments-"]').first().click();
      await expect(page).toHaveURL(/\/payments\?contractId=\d+/);
      await page.locator('[data-testid^="pay-btn-"]').first().locator('button').click();
      await expect(page.getByTestId('pay-confirm-dialog')).toBeVisible();
      await page.getByTestId('pay-confirm-btn').locator('button').click();
      await expect(page.getByTestId('payments-toast')).toBeVisible();
    },
  );
});
