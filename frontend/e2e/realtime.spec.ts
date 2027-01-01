import { expect, test } from '@playwright/test';
import { call, createPerson, logIn } from './helpers';

test('a like arrives without reloading and can be marked as read', async ({ page, request }) => {
  const me = await createPerson(request, 'me');
  const fan = await createPerson(request, 'fan');
  const { id } = await call(request, me, 'POST', '/posts', { content: 'Waiting for reactions' });

  // Registered before the page opens the socket, otherwise the frame could already be gone.
  const connected = new Promise<void>((resolve) =>
    page.on('websocket', (socket) =>
      socket.on('framereceived', ({ payload }) => {
        if (String(payload).startsWith('CONNECTED')) resolve();
      }),
    ),
  );
  await logIn(page, me.username);
  await connected;
  await page.waitForTimeout(300); // the subscription follows the CONNECTED frame

  await call(request, fan, 'POST', `/posts/${id}/likes`);
  await expect(page.getByText(`${fan.name} liked your post`)).toBeVisible();
  await expect(page.getByRole('link', { name: 'Notifications, 1 unread' })).toBeVisible();

  await page.getByRole('link', { name: 'Notifications, 1 unread' }).click();
  await page.getByRole('button', { name: 'Mark all as read' }).click();
  await expect(page.getByRole('link', { name: 'Notifications', exact: true })).toBeVisible();
});

test('missed notifications appear after the connection returns', async ({
  page,
  request,
  context,
}) => {
  const me = await createPerson(request, 'me');
  const fan = await createPerson(request, 'fan');
  await logIn(page, me.username);
  await context.setOffline(true);
  await call(request, fan, 'POST', `/users/${me.id}/follow`);
  await context.setOffline(false);
  await page.reload();
  await expect(page.getByRole('link', { name: 'Notifications, 1 unread' })).toBeVisible();
});
