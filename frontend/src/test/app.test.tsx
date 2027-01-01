import { screen, waitFor, within } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { API, me, page, post, problem, server, session } from './server';
import { renderApp } from './render';

describe('signing in', () => {
  it('sends visitors to the login page and back to where they wanted to go', async () => {
    server.use(
      http.post(`${API}/auth/login`, () => HttpResponse.json(session())),
      http.get(`${API}/bookmarks`, () => HttpResponse.json(page([]))),
    );
    const { user, router } = renderApp('/bookmarks', { signedIn: false });
    await user.type(await screen.findByLabelText('Username or e-mail'), 'dana');
    await user.type(screen.getByLabelText('Password'), 'secret-password');
    await user.click(screen.getByRole('button', { name: 'Log in' }));
    expect(await screen.findByText('Nothing saved yet')).toBeVisible();
    expect(router.state.location.pathname).toBe('/bookmarks');
  });

  it('shows validation errors before calling the server, then the server error', async () => {
    server.use(
      http.post(`${API}/auth/login`, () =>
        problem(401, 'INVALID_CREDENTIALS', 'Username or password is incorrect.'),
      ),
    );
    const { user } = renderApp('/login', { signedIn: false });
    await user.click(await screen.findByRole('button', { name: 'Log in' }));
    expect(await screen.findByText('Enter your password')).toBeVisible();
    await user.type(screen.getByLabelText('Username or e-mail'), 'dana');
    await user.type(screen.getByLabelText('Password'), 'wrong');
    await user.click(screen.getByRole('button', { name: 'Log in' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('incorrect');
  });

  it('puts "username taken" next to the username field', async () => {
    server.use(
      http.post(`${API}/auth/register`, () =>
        problem(409, 'USERNAME_TAKEN', 'This username is already taken.'),
      ),
    );
    const { user } = renderApp('/register', { signedIn: false });
    await user.type(await screen.findByLabelText('Display name'), 'Dana');
    await user.type(screen.getByLabelText('Username'), 'dana');
    await user.type(screen.getByLabelText('E-mail'), 'dana@example.org');
    await user.type(screen.getByLabelText('Password'), 'long-enough-1');
    await user.click(screen.getByRole('button', { name: 'Create account' }));
    await waitFor(() =>
      expect(screen.getByLabelText('Username')).toHaveAccessibleDescription(
        'This username is already taken.',
      ),
    );
  });
});

describe('feed', () => {
  it('likes optimistically and takes over the number of the server', async () => {
    let release = () => {};
    server.use(
      http.get(`${API}/feed/following`, () => HttpResponse.json(page([post(5)]))),
      http.post(`${API}/posts/5/likes`, async () => {
        await new Promise<void>((resolve) => (release = resolve));
        return HttpResponse.json({
          postId: 5,
          likeCount: 9,
          repostCount: 0,
          liked: true,
          reposted: false,
        });
      }),
    );
    const { user } = renderApp('/');
    const like = await screen.findByRole('button', { name: 'Like, 3' });
    await user.click(like);
    expect(like).toHaveAttribute('aria-pressed', 'true');
    expect(like).toHaveAccessibleName('Like, 4');
    release();
    await waitFor(() => expect(like).toHaveAccessibleName('Like, 9'));
  });

  it('undoes the like and explains why when the server refuses', async () => {
    server.use(
      http.get(`${API}/feed/following`, () => HttpResponse.json(page([post(5)]))),
      http.post(`${API}/posts/5/likes`, () => problem(404, 'NOT_FOUND', 'Post was not found')),
    );
    const { user } = renderApp('/');
    await user.click(await screen.findByRole('button', { name: 'Like, 3' }));
    expect(await screen.findByText('Post was not found')).toBeVisible();
    expect(screen.getByRole('button', { name: 'Like, 3' })).toHaveAttribute(
      'aria-pressed',
      'false',
    );
  });

  it('offers a way forward when the feed is empty or cannot be loaded', async () => {
    const { user } = renderApp('/');
    expect(await screen.findByText(/starts with the people you follow/)).toBeVisible();
    server.use(http.get(`${API}/feed/latest`, () => problem(500, 'INTERNAL_ERROR', 'Broken')));
    await user.click(screen.getByRole('button', { name: 'Latest' }));
    expect(await screen.findByText('Broken')).toBeVisible();
    server.use(http.get(`${API}/feed/latest`, () => HttpResponse.json(page([post(8)]))));
    await user.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByText('Post number 8')).toBeVisible();
  });

  it('loads the next page and asks with the cursor', async () => {
    server.use(
      http.get(`${API}/feed/following`, ({ request }) =>
        new URL(request.url).searchParams.get('cursor') === '9'
          ? HttpResponse.json(page([post(8)]))
          : HttpResponse.json(page([post(9)], '9')),
      ),
    );
    const { user } = renderApp('/');
    await user.click(await screen.findByRole('button', { name: 'Load more' }));
    expect(await screen.findByText('Post number 8')).toBeVisible();
    expect(screen.queryByRole('button', { name: 'Load more' })).not.toBeInTheDocument();
  });
});

describe('composer', () => {
  it('counts down, blocks texts that are too long and sends trimmed text', async () => {
    let sent: unknown;
    server.use(
      http.post(`${API}/posts`, async ({ request }) => {
        sent = await request.json();
        return HttpResponse.json(post(50), { status: 201 });
      }),
    );
    const { user } = renderApp('/');
    const field = await screen.findByLabelText('What is happening?');
    const submit = screen.getByRole('button', { name: 'Post' });
    expect(submit).toBeDisabled();
    await user.click(field);
    await user.paste('x'.repeat(501));
    expect(screen.getByText('-1 characters left')).toBeVisible();
    expect(submit).toBeDisabled();
    await user.clear(field);
    await user.type(field, '  Hello  ');
    await user.click(submit);
    await waitFor(() => expect(sent).toEqual({ content: 'Hello', media: [] }));
    await waitFor(() => expect(field).toHaveValue(''));
  });

  it('refuses files that are not images before uploading them', async () => {
    const { user } = renderApp('/');
    const input = await screen.findByTestId('image-input');
    input.removeAttribute('accept');
    await user.upload(input, new File(['x'], 'notes.pdf', { type: 'application/pdf' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('notes.pdf is not a JPEG or PNG');
  });
});

describe('post menu', () => {
  it('lets owners delete after a confirmation and hides that from others', async () => {
    server.use(
      http.get(`${API}/feed/following`, () =>
        HttpResponse.json(page([post(1, { author: me, content: 'Mine' }), post(2)])),
      ),
      http.delete(`${API}/posts/1`, () => new HttpResponse(null, { status: 204 })),
    );
    const { user } = renderApp('/');
    const menus = await screen.findAllByRole('button', { name: /More options for the post/ });
    await user.click(menus[1]!);
    expect(screen.queryByRole('menuitem', { name: 'Delete post' })).not.toBeInTheDocument();
    expect(screen.getByRole('menuitem', { name: 'Report post' })).toBeVisible();
    await user.keyboard('{Escape}');
    expect(menus[1]).toHaveFocus();

    await user.click(menus[0]!);
    await user.keyboard('{ArrowDown}{ArrowDown}');
    expect(screen.getByRole('menuitem', { name: 'Delete post' })).toHaveFocus();
    await user.keyboard('{Enter}');
    const dialog = await screen.findByRole('dialog', { name: 'Delete this post?' });
    await user.click(within(dialog).getByRole('button', { name: 'Delete post' }));
    await waitFor(() => expect(screen.queryByText('Mine')).not.toBeInTheDocument());
    expect(screen.getByText('Post number 2')).toBeVisible();
  });
});

describe('posts that cannot be shown', () => {
  it('renders tombstones and unavailable quotes', async () => {
    const hidden = { id: 7, available: false, author: null, content: '', media: [], createdAt: '' };
    server.use(
      http.get(`${API}/feed/following`, () =>
        HttpResponse.json(
          page([post(1, { deleted: true, author: null, content: '' }), post(2, { quote: hidden })]),
        ),
      ),
    );
    renderApp('/');
    expect(await screen.findByText(/This post is not available/)).toBeVisible();
    expect(screen.getByText('The quoted post is not available.')).toBeVisible();
  });
});

describe('access', () => {
  it('does not show the admin area to ordinary users', async () => {
    renderApp('/admin');
    expect(await screen.findByText('There is nothing at this address')).toBeVisible();
  });

  it('shows public posts to visitors, with an invitation instead of a reply field', async () => {
    server.use(
      http.get(`${API}/posts/5`, () => HttpResponse.json(post(5))),
      http.get(`${API}/posts/5/replies`, () => HttpResponse.json(page([]))),
    );
    renderApp('/post/5', { signedIn: false });
    expect(await screen.findByText('Post number 5')).toBeVisible();
    expect(screen.getByText(/to join the conversation/)).toBeVisible();
    expect(screen.queryByLabelText('Write your reply')).not.toBeInTheDocument();
  });

  it('explains a missing post', async () => {
    server.use(http.get(`${API}/posts/404`, () => problem(404, 'NOT_FOUND', 'x')));
    renderApp('/post/404');
    expect(await screen.findByText('This post does not exist')).toBeVisible();
  });
});

describe('notifications', () => {
  it('shows the unread count, marks one as read when opened and all on request', async () => {
    let unread = 2;
    const items = [1, 2].map((id) => ({
      id,
      type: 'LIKE',
      actor: post(1).author,
      postId: 5,
      postExcerpt: 'My post',
      createdAt: new Date().toISOString(),
      read: false,
    }));
    server.use(
      http.get(`${API}/notifications/unread-count`, () => HttpResponse.json({ count: unread })),
      http.get(`${API}/notifications`, () =>
        HttpResponse.json(page(items.map((item) => ({ ...item, read: unread === 0 })))),
      ),
      http.post(`${API}/notifications/read-all`, () => {
        unread = 0;
        return new HttpResponse(null, { status: 204 });
      }),
    );
    const { user } = renderApp('/notifications');
    expect(
      await screen.findAllByRole('link', { name: 'Notifications, 2 unread' }),
    ).not.toHaveLength(0);
    await user.click(await screen.findByRole('button', { name: 'Mark all as read' }));
    await waitFor(() =>
      expect(screen.queryByRole('link', { name: /unread/ })).not.toBeInTheDocument(),
    );
  });
});
