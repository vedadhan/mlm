import { useState } from 'react';

// Invisible to people and screen readers. See hooks/useBotTrap.
export default function BotTrap({ ref }) {
  const [since] = useState(() => Date.now());
  return (
    <div className="visually-hidden" aria-hidden="true">
      <label>
        Leave this empty
        <input ref={ref} type="text" name="company_fax" tabIndex={-1} autoComplete="off" data-since={since} />
      </label>
    </div>
  );
}
