import { useCallback, useState } from 'react';

import useToast from '@/hooks/useToast';

// Wraps a mutation: tracks pending state and shows a toast on success or failure.
// Resolves with the action's result, or undefined when it failed.
export default function useAsyncAction() {
  const toast = useToast();
  const [pending, setPending] = useState(false);

  const run = useCallback(
    async (action, successMessage) => {
      setPending(true);
      try {
        const result = await action();
        if (successMessage) toast.success(successMessage);
        return result ?? true;
      } catch (error) {
        toast.error(error.message || 'Something went wrong');
        return undefined;
      } finally {
        setPending(false);
      }
    },
    [toast],
  );

  return { run, pending };
}
