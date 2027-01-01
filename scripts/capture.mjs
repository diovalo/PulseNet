// Records the documentation screenshots and the demo video from the running application with
// fresh demo data:  node scripts/capture.mjs [screenshots|video]
// Needs `npm ci` in frontend/. CHROMIUM_PATH can point to an installed browser.
import { mkdirSync, readdirSync, renameSync, rmSync } from 'node:fs';
import { createRequire } from 'node:module';

const { chromium, devices } = createRequire(new URL('../frontend/package.json', import.meta.url))('@playwright/test');
const BASE = process.env.PULSENET_URL ?? 'http://localhost:3080';
const PASSWORD = process.env.SEED_PASSWORD ?? 'pulse-demo-2026';
const OUT = 'docs/screenshots';
const what = process.argv[2];
mkdirSync(OUT, { recursive: true });

const browser = await chromium.launch({ executablePath: process.env.CHROMIUM_PATH || undefined });

async function token(login) {
  const response = await fetch(`${BASE}/api/v1/auth/login`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ login, password: PASSWORD }),
  });
  if (!response.ok) throw new Error(`login ${login}: ${response.status}`);
  return (await response.json()).accessToken;
}
async function api(accessToken, method, path, body) {
  const response = await fetch(`${BASE}/api/v1${path}`, {
    method,
    headers: { Authorization: `Bearer ${accessToken}`, 'Content-Type': 'application/json' },
    body: body && JSON.stringify(body),
  });
  const text = await response.text();
  return text ? JSON.parse(text) : null;
}
async function logIn(page, user, type = (locator, text) => locator.fill(text)) {
  await page.goto('/login');
  await type(page.getByLabel('Username or e-mail'), user);
  await type(page.getByLabel('Password'), PASSWORD);
  await page.getByRole('button', { name: 'Log in' }).click();
  await page.getByRole('heading', { name: 'Home' }).waitFor();
}

async function screenshots() {
  const demo = await token('demo');
  const feed = await api(demo, 'GET', '/feed/trending?limit=50');
  const thread = feed.items.toSorted((a, b) => b.replyCount - a.replyCount)[0];
  const photographer = (await api(demo, 'GET', '/feed/latest?limit=50')).items.find((p) => p.media.length).author.username;

  async function series(prefix, options, user, pages) {
    const context = await browser.newContext({ baseURL: BASE, ...options });
    const page = await context.newPage();
    if (user) await logIn(page, user);
    for (const [name, path] of pages) {
      await page.goto(path);
      await page.waitForLoadState('networkidle');
      await page.waitForTimeout(400);
      await page.screenshot({ path: `${OUT}/${prefix}-${name}.png` });
    }
    await context.close();
  }
  const desktop = { viewport: { width: 1360, height: 850 } };
  const { defaultBrowserType: _, ...phone } = devices['Pixel 7'];
  await series('desktop', desktop, 'demo', [
    ['home', '/?feed=trending'],
    ['explore', '/explore'],
    ['profile', `/u/${photographer}`],
    ['thread', `/post/${thread.id}`],
    ['notifications', '/notifications'],
    ['search', '/search?q=coffee'],
    ['bookmarks', '/bookmarks'],
    ['edit-profile', '/settings/profile'],
    ['settings', '/settings'],
  ]);
  await series('desktop-dark', { ...desktop, colorScheme: 'dark' }, 'demo', [['home', '/?feed=trending']]);
  await series('desktop', desktop, 'demo_admin', [
    ['admin-reports', '/admin'],
    ['admin-statistics', '/admin?tab=statistics'],
  ]);
  await series('desktop', desktop, null, [
    ['login', '/login'],
    ['register', '/register'],
  ]);
  await series('mobile', phone, 'demo', [
    ['home', '/?feed=trending'],
    ['profile', `/u/${photographer}`],
    ['notifications', '/notifications'],
    ['thread', `/post/${thread.id}`],
  ]);
}

async function video() {
  const size = { width: 1280, height: 760 };
  const friend = await token('demo_admin');
  const people = await api(await token('demo'), 'GET', '/users/suggestions?limit=1');
  rmSync(`${OUT}/raw`, { recursive: true, force: true });
  const context = await browser.newContext({ baseURL: BASE, viewport: size, recordVideo: { dir: `${OUT}/raw`, size } });
  // Browsers do not record the pointer, so a dot follows it.
  await context.addInitScript(() => {
    addEventListener('DOMContentLoaded', () => {
      const dot = document.createElement('div');
      dot.style.cssText =
        'position:fixed;z-index:2147483647;width:18px;height:18px;margin:-9px;border-radius:50%;background:#171c3066;border:2px solid #fff;pointer-events:none;left:-50px;top:0;transition:transform .12s';
      document.documentElement.append(dot);
      addEventListener('mousemove', (e) => Object.assign(dot.style, { left: `${e.clientX}px`, top: `${e.clientY}px` }), true);
      addEventListener('mousedown', () => (dot.style.transform = 'scale(.6)'), true);
      addEventListener('mouseup', () => (dot.style.transform = ''), true);
    });
  });
  const page = await context.newPage();
  const pause = (time = 900) => page.waitForTimeout(time);
  const type = async (locator, text) => {
    await click(locator);
    await locator.pressSequentially(text, { delay: 32 });
  };
  const click = async (locator) => {
    await locator.scrollIntoViewIfNeeded();
    const box = await locator.boundingBox();
    await page.mouse.move(box.x + box.width / 2, box.y + box.height / 2, { steps: 18 });
    await pause(180);
    await page.mouse.down();
    await page.mouse.up();
  };

  await logIn(page, 'demo', type);
  await pause(1200);
  await page.mouse.move(600, 500);
  for (let i = 0; i < 14; i++) await page.mouse.wheel(0, 70).then(() => page.waitForTimeout(70));
  await pause();
  await page.evaluate(() => scrollTo({ top: 0, behavior: 'smooth' }));
  await pause();

  await type(page.getByLabel('What is happening?'), 'Recording a small tour of PulseNet today. #java #springboot');
  await click(page.getByRole('button', { name: 'Post', exact: true }));
  const mine = page.getByRole('article').filter({ hasText: 'Recording a small tour' });
  await mine.waitFor();
  await pause();

  await click(page.getByRole('button', { name: `Follow @${people[0].username}` }).first());
  await pause();
  const other = page.getByRole('article').filter({ hasNotText: 'Dana Falk' }).first();
  await click(other.getByRole('button', { name: /^Like/ }));
  await pause(600);
  await click(other.getByRole('button', { name: /^Bookmark/ }));
  await pause(600);
  await click(other.getByRole('button', { name: /^Reply/ }));
  await type(page.getByLabel('Write your reply'), 'Thank you for sharing this!');
  await click(page.getByRole('button', { name: 'Reply', exact: true }).last());
  await pause(1300);

  // Somebody else reacts: the notification arrives over the WebSocket.
  const latest = (await api(friend, 'GET', '/users/demo/posts?limit=1')).items[0];
  await api(friend, 'POST', `/posts/${latest.id}/likes`);
  await api(friend, 'POST', `/posts/${latest.id}/replies`, { content: 'Looking forward to it!' });
  await pause(1800);
  await click(page.getByRole('link', { name: /^Notifications/ }).first());
  await pause(2000);

  await click(page.getByRole('searchbox', { name: 'Search PulseNet' }));
  await page.getByRole('searchbox', { name: 'Search PulseNet' }).pressSequentially('coffee', { delay: 60 });
  await page.keyboard.press('Enter');
  await pause(1700);
  await click(page.getByRole('link', { name: 'Bookmarks' }));
  await pause(1700);
  await click(page.getByRole('link', { name: 'Profile', exact: true }));
  await pause(1200);
  await click(page.getByRole('link', { name: 'Edit profile' }));
  await pause(700);
  const website = page.getByLabel('Website');
  await website.fill('');
  await type(website, 'https://example.org');
  await click(page.getByRole('button', { name: 'Save changes' }));
  await pause(2200);
  await context.close();
  const [file] = readdirSync(`${OUT}/raw`);
  renameSync(`${OUT}/raw/${file}`, `${OUT}/demo.webm`);
  rmSync(`${OUT}/raw`, { recursive: true });
}

if (what !== 'video') await screenshots();
if (what !== 'screenshots') await video();
await browser.close();
