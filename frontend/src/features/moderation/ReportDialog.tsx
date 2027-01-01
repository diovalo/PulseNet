import { useMutation } from '@tanstack/react-query';
import { useState } from 'react';
import { posts, users } from '../../api/endpoints';
import type { ReportReason } from '../../api/types';
import { Button, Dialog, FormError, TextAreaField } from '../../components/ui';
import { showToast } from '../../lib/toast';

const REASONS: { value: ReportReason; label: string }[] = [
  { value: 'SPAM', label: 'Spam' },
  { value: 'HARASSMENT', label: 'Harassment or bullying' },
  { value: 'HATE', label: 'Hate' },
  { value: 'MISINFORMATION', label: 'False information' },
  { value: 'OTHER', label: 'Something else' },
];

export function ReportDialog({
  target,
  onClose,
}: {
  target: { kind: 'post' | 'user'; id: number };
  onClose: () => void;
}) {
  const [reason, setReason] = useState<ReportReason | null>(null);
  const [details, setDetails] = useState('');
  const report = useMutation({
    mutationFn: (chosen: ReportReason) =>
      (target.kind === 'post' ? posts : users).report(target.id, chosen, details),
    onSuccess: () => {
      showToast('Report sent. A moderator will look at it.');
      onClose();
    },
  });
  return (
    <Dialog title={target.kind === 'post' ? 'Report post' : 'Report account'} onClose={onClose}>
      <form
        className="space-y-4"
        onSubmit={(event) => {
          event.preventDefault();
          if (reason) report.mutate(reason);
        }}
      >
        <fieldset>
          <legend className="mb-1 font-semibold">What is wrong?</legend>
          {REASONS.map(({ value, label }) => (
            <label key={value} className="flex min-h-10 cursor-pointer items-center gap-3">
              <input
                type="radio"
                name="reason"
                className="size-4 accent-accent"
                checked={reason === value}
                onChange={() => setReason(value)}
              />
              {label}
            </label>
          ))}
        </fieldset>
        <TextAreaField
          label="Details (optional)"
          rows={3}
          maxLength={500}
          value={details}
          onChange={(event) => setDetails(event.target.value)}
        />
        <FormError error={report.error} />
        <div className="flex justify-end">
          <Button type="submit" busy={report.isPending} disabled={!reason}>
            Send report
          </Button>
        </div>
      </form>
    </Dialog>
  );
}
