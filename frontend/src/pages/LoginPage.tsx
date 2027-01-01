import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation } from '@tanstack/react-query';
import { useForm } from 'react-hook-form';
import { Link, Navigate, useLocation } from 'react-router';
import { z } from 'zod';
import { auth } from '../api/endpoints';
import { useAuth } from '../auth/AuthProvider';
import { Button, FormError, TextField } from '../components/ui';
import { AuthLayout } from './AuthLayout';

const schema = z.object({
  login: z.string().trim().min(1, 'Enter your username or e-mail address'),
  password: z.string().min(1, 'Enter your password'),
});

export default function LoginPage() {
  const { user, signIn } = useAuth();
  const location = useLocation();
  const form = useForm<z.infer<typeof schema>>({
    resolver: zodResolver(schema),
    defaultValues: { login: '', password: '' },
  });
  const login = useMutation({ mutationFn: auth.login, onSuccess: signIn });
  const { errors } = form.formState;

  if (user) return <Navigate to={location.state?.from ?? '/'} replace />;
  return (
    <AuthLayout
      title="Log in"
      footer={
        <>
          New here?{' '}
          <Link to="/register" className="font-semibold link">
            Create an account
          </Link>
        </>
      }
    >
      <form
        noValidate
        className="space-y-4"
        onSubmit={form.handleSubmit((values) => login.mutate(values))}
      >
        <TextField
          label="Username or e-mail"
          autoComplete="username"
          autoCapitalize="none"
          error={errors.login?.message}
          {...form.register('login')}
        />
        <TextField
          label="Password"
          type="password"
          autoComplete="current-password"
          error={errors.password?.message}
          {...form.register('password')}
        />
        <FormError error={login.error} />
        <Button type="submit" className="w-full" busy={login.isPending}>
          Log in
        </Button>
      </form>
    </AuthLayout>
  );
}
