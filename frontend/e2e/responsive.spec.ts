import AxeBuilder from '@axe-core/playwright';
import { expect, test } from '@playwright/test';
import { call, createPerson, logIn } from './helpers';

const PAGES = [
  '/',
  '/explore',
  '/search?q=index',
  '/notifications',
  '/bookmarks',
  '/settings',
  '/settings/profile',
  '/u/demo',
];

test('no page scrolls sideways or has serious accessibility problems', async ({
  page,
  request,
}) => {
  test.setTimeout(120_000);
  const me = await createPerson(request);
  const demo = await (await request.get('/api/v1/users/demo')).json();
  await call(request, me, 'POST', `/users/${demo.id}/follow`);
  await logIn(page, me.username);
  for (const theme of ['light', 'dark']) {
    await page.evaluate((value) => localStorage.setItem('pulsenet.theme', value), theme);
    for (const path of PAGES) {
      await page.goto(path);
      await expect(page.getByRole('main')).toBeVisible();
      await page.waitForLoadState('networkidle');
      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
      expect(overflow, `${path} is wider than the screen`).toBeLessThanOrEqual(0);
      const { violations } = await new AxeBuilder({ page }).analyze();
      const serious = violations.filter((v) => v.impact === 'serious' || v.impact === 'critical');
      expect(
        serious.map((v) => `${theme} ${path}: ${v.id} ${v.nodes[0]?.html}`),
        'accessibility',
      ).toEqual([]);
    }
  }
});

test('the main navigation works with the keyboard', async ({ page, request, isMobile }) => {
  test.skip(isMobile, 'keyboard only');
  await logIn(page, (await createPerson(request)).username);
  await page.reload();
  await expect(page.getByRole('heading', { name: 'Home' })).toBeVisible();
  await page.keyboard.press('Tab');
  await expect(page.getByRole('link', { name: 'Skip to content' })).toBeFocused();
  await page.keyboard.press('Enter');
  await expect(page.getByRole('main')).toBeFocused();
});

test('phones get the bottom bar and the floating button', async ({ page, request, isMobile }) => {
  test.skip(!isMobile, 'phones only');
  await logIn(page, (await createPerson(request)).username);
  await expect(page.getByRole('navigation', { name: 'Main, mobile' })).toBeVisible();
  await page.getByRole('button', { name: 'Create post' }).click();
  await page.getByRole('dialog').getByRole('textbox').fill('Posted from a phone');
  await page.getByRole('dialog').getByRole('button', { name: 'Post' }).click();
  await expect(page.getByRole('article').filter({ hasText: 'Posted from a phone' })).toBeVisible();
});
