import { expect, test } from '@playwright/test';
import { createPerson, logIn } from './helpers';

test('search people and keep the search history', async ({ page, request }) => {
  const target = await createPerson(request, 'findme');
  await logIn(page, (await createPerson(request)).username);
  await page.goto('/explore');
  const box = page.getByRole('searchbox', { name: 'Search PulseNet' });
  await box.fill(target.username.slice(0, -1));
  await expect(page.getByRole('link', { name: new RegExp(`@${target.username}`) })).toBeVisible();
  await box.press('Enter');
  await page.getByRole('button', { name: 'People' }).click();
  await expect(page.getByRole('main').getByText(`@${target.username}`)).toBeVisible();

  await page.goto('/explore');
  await box.click();
  await expect(page.getByText('Recent searches')).toBeVisible();
  await page.getByRole('button', { name: 'Clear all' }).click();
  await expect(page.getByText('Recent searches')).toBeHidden();
});

test('search posts and show an empty result', async ({ page, request }) => {
  await logIn(page, (await createPerson(request)).username);
  await page.goto('/search?q=index');
  await expect(page.getByRole('article').first()).toContainText(/index/i);
  await page.goto('/search?q=qqzzxxnothing');
  await expect(page.getByText('No posts found for "qqzzxxnothing"')).toBeVisible();
});

test('the feed loads more while scrolling', async ({ page, request }) => {
  await logIn(page, (await createPerson(request)).username);
  await page.getByRole('button', { name: 'Latest' }).click();
  await expect(page.getByRole('article').first()).toBeVisible();
  const before = await page.getByRole('article').count();
  await page.mouse.wheel(0, 20_000);
  await expect.poll(() => page.getByRole('article').count()).toBeGreaterThan(before);
});

test('visitors can read but are asked to log in to take part', async ({ page }) => {
  await page.goto('/explore');
  const first = page.getByRole('article').first();
  await expect(first).toBeVisible();
  await first.getByRole('button', { name: 'Like' }).click();
  await expect(page.getByRole('heading', { name: 'Log in' })).toBeVisible();
});
