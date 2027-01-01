import { expect, type APIRequestContext, type Page } from '@playwright/test';

export const PASSWORD = 'e2e-test-password';
export const DEMO_PASSWORD = process.env.SEED_PASSWORD ?? 'pulse-demo-2026';
let sequence = 0;

export interface Person {
  username: string;
  name: string;
  id: number;
  token: string;
}

export const uniqueName = (prefix: string) =>
  `${prefix}_${Date.now().toString(36)}${process.pid.toString(36)}${sequence++}`;

/** Creates an account through the API, for tests that are not about registration. */
export async function createPerson(request: APIRequestContext, prefix = 'e2e'): Promise<Person> {
  const username = uniqueName(prefix);
  const name = `${prefix.charAt(0).toUpperCase()}${prefix.slice(1)} Tester`;
  const response = await request.post('/api/v1/auth/register', {
    data: { username, displayName: name, email: `${username}@e2e.local`, password: PASSWORD },
  });
  expect(response.status()).toBe(201);
  const { user, accessToken } = await response.json();
  return { username, name, id: user.id, token: accessToken };
}

export async function call(
  request: APIRequestContext,
  person: Person,
  method: 'POST' | 'DELETE',
  path: string,
  data?: unknown,
) {
  const response = await request.fetch(`/api/v1${path}`, {
    method,
    data: data as Record<string, unknown>,
    headers: { Authorization: `Bearer ${person.token}` },
  });
  expect(response.ok(), `${method} ${path}`).toBeTruthy();
  return response.status() === 204 ? null : await response.json();
}

export async function logIn(page: Page, username: string, password = PASSWORD) {
  await page.goto('/login');
  await page.getByLabel('Username or e-mail').fill(username);
  await page.getByLabel('Password').fill(password);
  await page.getByRole('button', { name: 'Log in' }).click();
  await expect(page.getByRole('heading', { name: 'Home' })).toBeVisible();
}

export const postBy = (page: Page, text: string) =>
  page.getByRole('article').filter({ hasText: text }).first();
