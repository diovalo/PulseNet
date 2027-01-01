import type { ReactNode } from 'react';
import { Link } from 'react-router';
import { Logo } from '../components/Logo';

export function AuthLayout({
  title,
  children,
  footer,
}: {
  title: string;
  children: ReactNode;
  footer: ReactNode;
}) {
  return (
    <main className="grid min-h-dvh lg:grid-cols-[1fr_minmax(28rem,38rem)]">
      <div className="relative hidden flex-col justify-between overflow-hidden bg-[#28349f] p-12 text-white lg:flex">
        <span className="font-display text-2xl font-bold">PulseNet</span>
        <svg
          viewBox="0 0 800 260"
          aria-hidden
          preserveAspectRatio="none"
          className="absolute inset-x-0 top-1/2 h-72 w-full -translate-y-1/2 opacity-45"
        >
          <path
            d="M0 150h150l28-30 26 30h70l34-120 58 210 40-140 24 50h100l22-26 20 26h228"
            fill="none"
            stroke="#aab4ff"
            strokeWidth="5"
            strokeLinejoin="round"
            strokeLinecap="round"
            vectorEffect="non-scaling-stroke"
          />
        </svg>
        <p className="relative max-w-md font-display text-4xl leading-tight font-semibold text-balance">
          Short posts from people you chose to listen to.
        </p>
      </div>
      <div className="flex flex-col justify-center bg-surface px-6 py-10 sm:px-14">
        <div className="mx-auto w-full max-w-sm">
          <div className="mb-10 lg:hidden">
            <Logo />
          </div>
          <h1 className="mb-6 text-3xl">{title}</h1>
          {children}
          <div className="mt-6 text-muted">{footer}</div>
          <p className="mt-2 text-muted">
            Or{' '}
            <Link to="/explore" className="font-semibold link">
              look around first
            </Link>
          </p>
        </div>
      </div>
    </main>
  );
}
