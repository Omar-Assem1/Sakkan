import { expect, test } from '@playwright/test';

test.describe('Arabic RTL core page smoke tests', () => {
  test('switches sign-in to Arabic and applies RTL document direction', async ({ page }) => {
    await page.goto('/auth/sign-in');

    await page.getByTestId('lang-toggle').click();

    await expect(page.locator('html')).toHaveAttribute('lang', 'ar');
    await expect(page.locator('html')).toHaveAttribute('dir', 'rtl');
    await expect(page.getByRole('heading', { name: 'تسجيل الدخول' })).toBeVisible();
    await expect(page.getByText('اسم المستخدم', { exact: true })).toBeVisible();
    await expect(page.locator('main')).toHaveCSS('direction', 'rtl');
    await expect(page.locator('main')).toHaveCSS('text-align', 'start');

    await page.goto('/auth/sign-up');
    await expect(page.getByRole('heading', { name: 'إنشاء حساب' })).toBeVisible();

    await page.goto('/auth/admin-sign-in');
    await expect(page.getByRole('heading', { name: 'تسجيل دخول المسؤول' })).toBeVisible();

    await page.goto('/auth/google/callback');
    await expect(page.getByRole('heading', { name: 'تعذر تسجيل الدخول عبر Google' })).toBeVisible();
  });

  test('renders browse, property form, and viewing pages in the saved Arabic RTL locale', async ({ page }) => {
    await page.addInitScript(() => {
      localStorage.setItem('sakan_lang', 'ar');
      localStorage.setItem('sakan_roles', JSON.stringify(['OWNER']));
      localStorage.setItem(
        'sakan_token',
        'e30.eyJzdWIiOiIxIiwidXNlcm5hbWUiOiJydGwtc21va2UiLCJyb2xlcyI6WyJPV05FUiJdfQ.sig',
      );
    });

    await page.goto('/listings');
    await expect(page.locator('html')).toHaveAttribute('dir', 'rtl');
    await expect(page.getByRole('heading', { name: 'العقارات المعروضة' })).toBeVisible();

    await page.goto('/properties/new');
    await expect(page.getByTestId('form-title')).toHaveText('إضافة عقار جديد');
    await expect(page.locator('main')).toHaveCSS('direction', 'rtl');
    await expect(page.locator('main')).toHaveCSS('text-align', 'start');

    await page.goto('/viewings');
    await expect(page.getByRole('heading', { name: 'معايناتي' })).toBeVisible();
    await expect(page.locator('main')).toHaveCSS('direction', 'rtl');
    await expect(page.locator('main')).toHaveCSS('text-align', 'start');
  });
});
