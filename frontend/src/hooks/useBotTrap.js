import { useCallback, useRef } from 'react';

const MIN_MS = 2000;

// For public forms. Render <BotTrap ref={trapRef} /> in the form and stop if isBot() is true: a script fills in the
// field people cannot see, or sends the form faster than anyone can type.
export default function useBotTrap() {
  const trapRef = useRef(null);
  const isBot = useCallback(() => {
    const trap = trapRef.current;
    return Boolean(trap && (trap.value || Date.now() - Number(trap.dataset.since) < MIN_MS));
  }, []);
  return { trapRef, isBot };
}

export const BOT_MESSAGE = 'This could not be sent. Please wait a few seconds and try again.';
