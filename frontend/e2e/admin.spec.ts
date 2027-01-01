import { expect, test } from '@playwright/test';
import { call, createPerson, DEMO_PASSWORD, logIn, uniqueName } from './helpers';

test('a report leads to removal and an entry in the history', async ({ page, request }) => {
  const author = await createPerson(request, 'author');
  const reporter = await createPerson(request, 'reporter');
  const text = `Buy cheap things ${uniqueName('p')}`;
  const { id } = await call(request, author, 'POST', '/posts', { content: text });

  await logIn(page, reporter.username);
  await page.goto(`/post/${id}`);
  await page.getByRole('button', { name: /More options/ }).click();
  await page.getByRole('menuitem', { name: 'Report post' }).click();
  await page.getByLabel('Spam').check();
  await page.getByRole('button', { name: 'Send report' }).click();
  await expect(page.getByText('Report sent')).toBeVisible();
  await page.getByRole('button', { name: 'Log out' }).click();
  await expect(page.getByRole('heading', { name: 'Log in' })).toBeVisible();

  await logIn(page, 'demo_admin', DEMO_PASSWORD);
  await page.getByRole('link', { name: 'Admin', exact: true }).click();
  const report = page.getByRole('article').filter({ hasText: text });
  await report.getByRole('button', { name: 'Remove post' }).click();
  await page.getByLabel('Note for the history').fill('Advertising');
  await page.getByRole('dialog').getByRole('button', { name: 'Remove post' }).click();
  await expect(report).toHaveCount(0);
  await page.getByRole('button', { name: 'History' }).click();
  await expect(page.getByText(`removed a post by @${author.username}`)).toBeVisible();
  await page.goto(`/post/${id}`);
  await expect(page.getByText('This post does not exist')).toBeVisible();
});

test('a suspended account loses access at once', async ({ page, request, browser }) => {
  const troll = await createPerson(request, 'troll');
  const context = await browser.newContext();
  const trollPage = await context.newPage();
  await logIn(trollPage, troll.username);

  await logIn(page, 'demo_admin', DEMO_PASSWORD);
  await page.goto('/admin?tab=users');
  await page.getByLabel('Find a user').fill(troll.username);
  await page.getByRole('button', { name: `Suspend @${troll.username}` }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Suspend account' }).click();
  await expect(page.getByRole('button', { name: `Reinstate @${troll.username}` })).toBeVisible();

  await trollPage.getByRole('link', { name: 'Bookmarks' }).click();
  await expect(trollPage.getByRole('heading', { name: 'Log in' })).toBeVisible();
  await context.close();
});
