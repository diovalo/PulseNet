import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation } from '@tanstack/react-query';
import { useForm } from 'react-hook-form';
import { Link, Navigate } from 'react-router';
import { z } from 'zod';
import { ApiError } from '../api/client';
import { auth } from '../api/endpoints';
import { useAuth } from '../auth/AuthProvider';
import { Button, FormError, TextField } from '../components/ui';
import { AuthLayout } from './AuthLayout';

const schema = z.object({
  displayName: z
    .string()
    .trim()
    .min(1, 'Enter a display name')
    .max(50, 'Use at most 50 characters'),
  username: z
    .string()
    .trim()
    .regex(/^[A-Za-z0-9_]{3,30}$/, 'Use 3-30 letters, digits or underscores'),
  email: z.email('Enter a valid e-mail address'),
  password: z.string().min(10, 'Use at least 10 characters').max(72, 'Use at most 72 characters'),
});
type Values = z.infer<typeof schema>;

const FIELD_OF_CODE: Record<string, keyof Values> = {
  USERNAME_TAKEN: 'username',
  EMAIL_TAKEN: 'email',
};

export default function RegisterPage() {
  const { user, signIn } = useAuth();
  const form = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: { displayName: '', username: '', email: '', password: '' },
  });
  const register = useMutation({
    mutationFn: auth.register,
    onSuccess: signIn,
    onError: (error) => {
      if (!(error instanceof ApiError)) return;
      const field = FIELD_OF_CODE[error.code];
      if (field) form.setError(field, { message: error.message }, { shouldFocus: true });
      for (const [name, message] of Object.entries(error.fields)) {
        if (name in schema.shape) form.setError(name as keyof Values, { message });
      }
    },
  });
  const { errors } = form.formState;
  const handled = register.error instanceof ApiError && register.error.code in FIELD_OF_CODE;

  if (user) return <Navigate to="/" replace />;
  return (
    <AuthLayout
      title="Create an account"
      footer={
        <>
          Already have one?{' '}
          <Link to="/login" className="font-semibold link">
            Log in
          </Link>
        </>
      }
    >
      <form
        noValidate
        className="space-y-4"
        onSubmit={form.handleSubmit((values) => register.mutate(values))}
      >
        <TextField
          label="Display name"
          autoComplete="name"
          error={errors.displayName?.message}
          {...form.register('displayName')}
        />
        <TextField
          label="Username"
          autoComplete="username"
          autoCapitalize="none"
          hint="Letters, digits and underscores. It cannot be changed later."
          error={errors.username?.message}
          {...form.register('username')}
        />
        <TextField
          label="E-mail"
          type="email"
          autoComplete="email"
          error={errors.email?.message}
          {...form.register('email')}
        />
        <TextField
          label="Password"
          type="password"
          autoComplete="new-password"
          hint="At least 10 characters"
          error={errors.password?.message}
          {...form.register('password')}
        />
        {!handled && <FormError error={register.error} />}
        <Button type="submit" className="w-full" busy={register.isPending}>
          Create account
        </Button>
      </form>
    </AuthLayout>
  );
}
