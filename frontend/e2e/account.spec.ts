import { expect, test } from '@playwright/test';
import { createPerson, logIn, PASSWORD, uniqueName } from './helpers';

test('register, stay logged in after a reload, log out', async ({ page }) => {
  const username = uniqueName('newcomer');
  await page.goto('/register');
  await page.getByLabel('Display name').fill('New Comer');
  await page.getByLabel('Username').fill(username);
  await page.getByLabel('E-mail').fill(`${username}@e2e.local`);
  await page.getByLabel('Password').fill(PASSWORD);
  await page.getByRole('button', { name: 'Create account' }).click();
  await expect(page.getByText('Your feed starts with the people you follow')).toBeVisible();

  await page.reload();
  await expect(page.getByRole('heading', { name: 'Home' })).toBeVisible();

  await page.getByRole('button', { name: 'Log out' }).click();
  await expect(page.getByRole('heading', { name: 'Log in' })).toBeVisible();
  await page.goto('/bookmarks');
  await expect(page.getByRole('heading', { name: 'Log in' })).toBeVisible();
});

test('registration explains what is wrong', async ({ page, request }) => {
  const existing = await createPerson(request);
  await page.goto('/register');
  await page.getByRole('button', { name: 'Create account' }).click();
  await expect(page.getByText('Enter a valid e-mail address')).toBeVisible();
  await expect(page.getByText('Use at least 10 characters')).toBeVisible();

  await page.getByLabel('Display name').fill('Copy Cat');
  await page.getByLabel('Username').fill(existing.username);
  await page.getByLabel('E-mail').fill(`${uniqueName('copy')}@e2e.local`);
  await page.getByLabel('Password').fill(PASSWORD);
  await page.getByRole('button', { name: 'Create account' }).click();
  await expect(page.getByText('This username is already taken.')).toBeVisible();
});

test('wrong password is refused', async ({ page, request }) => {
  const person = await createPerson(request);
  await page.goto('/login');
  await page.getByLabel('Username or e-mail').fill(person.username);
  await page.getByLabel('Password').fill('not-the-password');
  await page.getByRole('button', { name: 'Log in' }).click();
  await expect(page.getByRole('alert')).toHaveText('Username or password is incorrect.');
});

test('edit the profile, including a new picture', async ({ page, request }) => {
  const person = await createPerson(request);
  await logIn(page, person.username);
  await page.goto('/settings/profile');
  await page.getByLabel('Website').fill('not a link');
  await page.getByRole('button', { name: 'Save changes' }).click();
  await expect(page.getByText('Start with http:// or https://')).toBeVisible();

  await page.getByTestId('avatar-input').setInputFiles({
    name: 'me.png',
    mimeType: 'image/png',
    buffer: Buffer.from(
      'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==',
      'base64',
    ),
  });
  await expect(page.getByText('Profile picture updated')).toBeVisible();

  await page.getByLabel('Display name').fill('Renamed Person');
  await page.getByLabel('Biography').fill('Writes tests for a living.');
  await page.getByLabel('Location').fill('Leipzig');
  await page.getByLabel('Website').fill('https://example.org');
  await page.getByRole('button', { name: 'Save changes' }).click();
  await expect(page.getByRole('heading', { name: 'Renamed Person', level: 2 })).toBeVisible();
  await expect(page.getByText('Writes tests for a living.')).toBeVisible();
  await expect(page.getByText('Leipzig')).toBeVisible();
  await expect(page.getByRole('link', { name: 'example.org' })).toBeVisible();
});

test('settings: theme, preferences, password and devices', async ({ page, request }) => {
  const person = await createPerson(request);
  await logIn(page, person.username);
  await page.goto('/settings');
  await page.getByLabel('Dark', { exact: true }).check();
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'dark');
  const likes = page.getByLabel('Likes on your posts');
  await expect(likes).toBeChecked();
  const saved = page.waitForResponse((r) => r.url().endsWith('/notifications/preferences'));
  await likes.uncheck();
  await saved;
  await page.reload();
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'dark');
  await expect(page.getByLabel('Likes on your posts')).not.toBeChecked();

  // The API login that created the account counts as a second device.
  const devices = page.getByRole('region', { name: 'Devices' });
  await expect(devices.getByText('This device')).toBeVisible();
  await expect(devices.getByRole('listitem')).toHaveCount(2);
  await page.getByLabel('Current password').fill(PASSWORD);
  await page.getByLabel('New password').fill('another-long-password');
  await page.getByRole('button', { name: 'Change password' }).click();
  await expect(page.getByText('Password changed. Other devices were logged out.')).toBeVisible();
  await expect(devices.getByRole('listitem')).toHaveCount(1);
});
