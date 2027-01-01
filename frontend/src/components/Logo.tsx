/** The pulse line beats once whenever `beatKey` changes, e.g. when a notification arrives. */
export function Logo({ beatKey = 0, wordmark = true }: { beatKey?: number; wordmark?: boolean }) {
  return (
    <span className="inline-flex items-center gap-2.5">
      <svg viewBox="0 0 32 32" aria-hidden className="size-8">
        <rect width="32" height="32" rx="7" className="fill-accent" />
        <path
          key={beatKey}
          d="M4 18h5l3.2-9 5.4 15 3.4-10 1.8 4H28"
          className={beatKey > 0 ? 'beat' : undefined}
          fill="none"
          stroke="#fff"
          strokeWidth="2.6"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
      </svg>
      {wordmark && (
        <span className="font-display text-[1.4rem] font-bold tracking-tight">PulseNet</span>
      )}
    </span>
  );
}
