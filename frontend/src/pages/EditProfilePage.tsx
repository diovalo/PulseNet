import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useRef } from 'react';
import { useForm } from 'react-hook-form';
import { useNavigate } from 'react-router';
import { z } from 'zod';
import { ApiError, messageOf } from '../api/client';
import { posts, users } from '../api/endpoints';
import type { Profile } from '../api/types';
import { useAuth } from '../auth/AuthProvider';
import { Avatar } from '../components/Avatar';
import {
  Button,
  ErrorState,
  FormError,
  PageHeader,
  Skeleton,
  TextAreaField,
  TextField,
} from '../components/ui';
import { showToast } from '../lib/toast';

const schema = z.object({
  displayName: z
    .string()
    .trim()
    .min(1, 'Enter a display name')
    .max(50, 'Use at most 50 characters'),
  bio: z.string().trim().max(280, 'Use at most 280 characters'),
  location: z.string().trim().max(60, 'Use at most 60 characters'),
  website: z
    .string()
    .trim()
    .max(200, 'Use at most 200 characters')
    .regex(/^$|^https?:\/\/[^\s<>"]+$/, 'Start with http:// or https://'),
});
type Values = z.infer<typeof schema>;

export default function EditProfilePage() {
  const { user } = useAuth();
  const username = user?.username ?? '';
  const { data, error, refetch } = useQuery({
    queryKey: ['profile', username],
    queryFn: () => users.profile(username),
  });
  return (
    <>
      <PageHeader title="Edit profile" back />
      {data ? (
        <ProfileForm profile={data} />
      ) : error ? (
        <ErrorState error={error} onRetry={() => void refetch()} />
      ) : (
        <Skeleton rows={2} />
      )}
    </>
  );
}

function ProfileForm({ profile }: { profile: Profile }) {
  const client = useQueryClient();
  const navigate = useNavigate();
  const { updateUser } = useAuth();
  const form = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: {
      displayName: profile.displayName,
      bio: profile.bio,
      location: profile.location,
      website: profile.website,
    },
  });
  const { errors } = form.formState;

  const store = (next: Profile) => {
    client.setQueryData(['profile', next.username], next);
    updateUser({ displayName: next.displayName, avatarUrl: next.avatarUrl });
    void client.invalidateQueries({ queryKey: ['posts'] });
  };
  const save = useMutation({
    mutationFn: users.update,
    onSuccess: (next) => {
      store(next);
      showToast('Profile saved');
      void navigate(`/u/${next.username}`);
    },
    onError: (error) => {
      if (!(error instanceof ApiError)) return;
      for (const [name, message] of Object.entries(error.fields)) {
        if (name in schema.shape) form.setError(name as keyof Values, { message });
      }
    },
  });

  return (
    <div className="space-y-6 px-4 py-5 sm:px-5">
      <ImageField label="Cover image" kind="cover" url={profile.coverUrl} onChange={store}>
        {profile.coverUrl ? (
          <img
            src={profile.coverUrl}
            alt=""
            className="aspect-[3/1] w-full rounded-lg object-cover"
          />
        ) : (
          <div className="aspect-[4/1] w-full rounded-lg bg-accent-soft" />
        )}
      </ImageField>
      <ImageField label="Profile picture" kind="avatar" url={profile.avatarUrl} onChange={store}>
        <Avatar user={profile} size="xl" />
      </ImageField>
      <form
        noValidate
        className="space-y-4"
        onSubmit={form.handleSubmit((values) => save.mutate(values))}
      >
        <TextField
          label="Display name"
          error={errors.displayName?.message}
          {...form.register('displayName')}
        />
        <TextAreaField
          label="Biography"
          rows={4}
          error={errors.bio?.message}
          {...form.register('bio')}
        />
        <TextField
          label="Location"
          error={errors.location?.message}
          {...form.register('location')}
        />
        <TextField
          label="Website"
          type="url"
          placeholder="https://"
          error={errors.website?.message}
          {...form.register('website')}
        />
        <FormError error={save.error} />
        <Button type="submit" busy={save.isPending}>
          Save changes
        </Button>
      </form>
    </div>
  );
}

/** Pictures are stored as soon as they are chosen, independent of the text fields. */
function ImageField({
  label,
  kind,
  url,
  onChange,
  children,
}: {
  label: string;
  kind: 'avatar' | 'cover';
  url: string | null;
  onChange: (profile: Profile) => void;
  children: React.ReactNode;
}) {
  const input = useRef<HTMLInputElement>(null);
  const change = useMutation({
    mutationFn: async (file: File | null) =>
      users.setImage(kind, file ? (await posts.upload(file)).id : null),
    onSuccess: (profile) => {
      onChange(profile);
      showToast(`${label} updated`);
    },
    onError: (error) => showToast(messageOf(error), { tone: 'error' }),
  });
  return (
    <div role="group" aria-label={label}>
      <p className="mb-1.5 text-sm font-semibold">{label}</p>
      {children}
      <div className="mt-2 flex gap-2">
        <input
          ref={input}
          type="file"
          accept="image/jpeg,image/png"
          hidden
          data-testid={`${kind}-input`}
          onChange={(event) => {
            const file = event.target.files?.[0];
            if (file) change.mutate(file);
            event.target.value = '';
          }}
        />
        <Button
          variant="outline"
          busy={change.isPending}
          onClick={() => input.current?.click()}
          aria-label={`Change ${label.toLowerCase()}`}
        >
          Change
        </Button>
        {url && (
          <Button
            variant="quiet"
            disabled={change.isPending}
            onClick={() => change.mutate(null)}
            aria-label={`Remove ${label.toLowerCase()}`}
          >
            Remove
          </Button>
        )}
      </div>
    </div>
  );
}
