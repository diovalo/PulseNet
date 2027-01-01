import { expect, test } from '@playwright/test';
import { call, createPerson, logIn, postBy, uniqueName } from './helpers';

test('create, edit and delete a post', async ({ page, request }) => {
  const person = await createPerson(request);
  await logIn(page, person.username);
  const text = `First thoughts ${uniqueName('p')}`;
  await page.getByLabel('What is happening?').fill(`${text} #playwright`);
  await page.getByRole('button', { name: 'Post', exact: true }).click();
  const post = postBy(page, text);
  await expect(post).toBeVisible();
  await expect(post.getByRole('link', { name: '#playwright' })).toBeVisible();

  await post.getByRole('button', { name: /More options/ }).click();
  await page.getByRole('menuitem', { name: 'Edit post' }).click();
  const dialog = page.getByRole('dialog', { name: 'Edit post' });
  await dialog.getByRole('textbox').fill(`${text} changed`);
  await dialog.getByRole('button', { name: 'Save changes' }).click();
  await expect(postBy(page, `${text} changed`)).toContainText('(edited)');

  await post.getByRole('button', { name: /More options/ }).click();
  await page.getByRole('menuitem', { name: 'Delete post' }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Delete post' }).click();
  await expect(page.getByText('Post deleted')).toBeVisible();
  await expect(page.getByRole('article')).toHaveCount(0);
});

test('a post that is too long cannot be sent', async ({ page, request }) => {
  await logIn(page, (await createPerson(request)).username);
  await page.getByLabel('What is happening?').fill('x'.repeat(501));
  await expect(page.getByText('-1 characters left')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Post', exact: true })).toBeDisabled();
});

test('attach an image with a description', async ({ page, request }) => {
  await logIn(page, (await createPerson(request)).username);
  await page
    .getByTestId('image-input')
    .first()
    .setInputFiles({
      name: 'dot.png',
      mimeType: 'image/png',
      buffer: Buffer.from(
        'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==',
        'base64',
      ),
    });
  await page.getByLabel('Image description').fill('A single coloured dot');
  await page.getByRole('button', { name: 'Post', exact: true }).click();
  await expect(page.getByRole('img', { name: 'A single coloured dot' })).toBeVisible();
});

test('follow, like, reply and bookmark', async ({ page, request }) => {
  const author = await createPerson(request, 'author');
  const reader = await createPerson(request, 'reader');
  const text = `Worth reading ${uniqueName('p')}`;
  await call(request, author, 'POST', '/posts', { content: text });

  await logIn(page, reader.username);
  await page.goto(`/u/${author.username}`);
  await page.getByRole('button', { name: `Follow @${author.username}` }).click();
  await expect(page.getByRole('button', { name: `Following @${author.username}` })).toBeVisible();
  await expect(page.getByRole('link', { name: '1 Followers' })).toBeVisible();

  await page.getByRole('link', { name: 'Home', exact: true }).click();
  const post = postBy(page, text);
  await post.getByRole('button', { name: 'Like' }).click();
  await expect(post.getByRole('button', { name: 'Like, 1' })).toHaveAttribute(
    'aria-pressed',
    'true',
  );
  await post.getByRole('button', { name: 'Bookmark' }).click();

  await post.getByRole('button', { name: 'Reply' }).click();
  await page.getByLabel('Write your reply').fill('I agree completely');
  await page.getByRole('button', { name: 'Reply', exact: true }).last().click();
  await expect(postBy(page, 'I agree completely')).toContainText(`Replying to @${author.username}`);

  await page.getByRole('link', { name: 'Bookmarks' }).click();
  const saved = postBy(page, text);
  await expect(saved.getByRole('button', { name: 'Reply, 1' })).toBeVisible();
  await saved.getByRole('button', { name: 'Bookmark' }).click();
  await page.reload();
  await expect(page.getByText('Nothing saved yet')).toBeVisible();
});

test('repost and quote', async ({ page, request }) => {
  const author = await createPerson(request, 'author');
  const sharer = await createPerson(request, 'sharer');
  const text = `Please share ${uniqueName('p')}`;
  const { id } = await call(request, author, 'POST', '/posts', { content: text });
  await logIn(page, sharer.username);
  await page.goto(`/post/${id}`);
  await page.getByRole('button', { name: 'Repost' }).click();
  await expect(page.getByRole('button', { name: 'Repost, 1' })).toBeVisible();
  await page.getByRole('button', { name: 'Quote' }).click();
  const dialog = page.getByRole('dialog', { name: 'Quote post' });
  await expect(dialog).toContainText(text);
  await dialog.getByRole('textbox').fill('Everybody should see this');
  await dialog.getByRole('button', { name: 'Quote' }).click();
  await page.goto(`/u/${sharer.username}`);
  await expect(postBy(page, 'Everybody should see this')).toContainText(text);
  await expect(page.getByText(`${sharer.name} reposted`)).toBeVisible();
});

test('blocking hides an account until it is unblocked', async ({ page, request }) => {
  const other = await createPerson(request, 'noisy');
  const text = `Noise ${uniqueName('p')}`;
  await call(request, other, 'POST', '/posts', { content: text });
  await logIn(page, (await createPerson(request)).username);
  await page.goto(`/u/${other.username}`);
  await expect(postBy(page, text)).toBeVisible();
  await page.getByRole('button', { name: 'More options for this account' }).click();
  await page.getByRole('menuitem', { name: 'Block account' }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Block account' }).click();
  await expect(page.getByText(`You blocked @${other.username}`)).toBeVisible();
  await page.getByRole('button', { name: 'Unblock' }).click();
  await expect(postBy(page, text)).toBeVisible();
});

test('the dialog can be typed into right away, to create, edit and quote', async ({
  page,
  request,
}) => {
  await logIn(page, (await createPerson(request)).username);
  const text = `Typed in the dialog ${uniqueName('p')}`;
  const dialog = page.getByRole('dialog');
  const field = dialog.getByRole('textbox');

  // Typing on the keyboard instead of fill(), which also works on a field nobody can see.
  const type = async (words: string) => {
    await expect(field).toBeFocused();
    expect((await field.boundingBox())!.height).toBeGreaterThan(40);
    await page.keyboard.type(words);
  };

  await page.getByRole('button', { name: 'Create post' }).click();
  await type(text);
  await dialog.getByRole('button', { name: 'Post', exact: true }).click();
  await expect(dialog).toBeHidden();
  const post = page.getByRole('article').filter({ hasText: text });
  await expect(post).toBeVisible();

  await post.getByRole('button', { name: /More options/ }).click();
  await page.getByRole('menuitem', { name: 'Edit post' }).click();
  await type(' and edited');
  await dialog.getByRole('button', { name: 'Save changes' }).click();
  await expect(post).toContainText(`${text} and edited`);

  await post.getByRole('button', { name: 'Quote' }).click();
  await type('My comment');
  await dialog.getByRole('button', { name: 'Quote', exact: true }).click();
  await expect(page.getByRole('article').filter({ hasText: 'My comment' })).toBeVisible();
});
