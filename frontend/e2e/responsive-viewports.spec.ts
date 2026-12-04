import { expect, test } from '@playwright/test';

const viewports = [
  { name: 'small mobile', width: 320, height: 740 },
  { name: 'mobile', width: 375, height: 812 },
  { name: 'tablet', width: 768, height: 1024 },
  { name: 'desktop', width: 1280, height: 900 },
];

const corePages = [
  { name: 'property listings', path: '/listings', roles: [], selector: 'app-property-search-bar' },
  { name: 'sign in', path: '/auth/sign-in', roles: [], selector: 'form' },
  {
    name: 'my properties',
    path: '/properties/mine',
    roles: ['OWNER'],
    selector: '[data-testid="page-title"]',
  },
  { name: 'property form', path: '/properties/new', roles: ['OWNER'], selector: 'form' },
  { name: 'leads inbox', path: '/leads', roles: ['OWNER'], selector: 'h1' },
  { name: 'maintenance tickets', path: '/maintenance', roles: ['OWNER'], selector: 'h1' },
  { name: 'my viewings', path: '/viewings', roles: ['OWNER'], selector: 'h1' },
  { name: 'offers', path: '/offers', roles: ['OWNER'], selector: 'h1' },
  { name: 'admin users', path: '/admin/users', roles: ['ADMIN'], selector: 'h1' },
];

for (const viewport of viewports) {
  for (const corePage of corePages) {
    test(`${corePage.name} fits the ${viewport.name} viewport`, async ({ page }) => {
      await page.setViewportSize({ width: viewport.width, height: viewport.height });
      await page.addInitScript((roles: string[]) => {
        if (roles.length > 0) {
          localStorage.setItem('sakan_token', 'responsive-test-token');
          localStorage.setItem('sakan_roles', JSON.stringify(roles));
        }
      }, corePage.roles);

      await page.goto(corePage.path);
      await expect(page.locator(corePage.selector).first()).toBeVisible();

      const dimensions = await page.evaluate(() => ({
        viewportWidth: document.documentElement.clientWidth,
        contentWidth: document.documentElement.scrollWidth,
      }));
      expect(
        dimensions.contentWidth,
        `${corePage.name} has horizontal overflow at ${viewport.width}px`,
      ).toBeLessThanOrEqual(dimensions.viewportWidth);
    });
  }
}
