import { useEffect, useState } from 'react';

import teamService from '@/services/teamService';

const ID_LENGTH = 9; // e.g. AYU100245

// Looks up a member by ID as it is typed. Returns { name, error } for the current ID.
export default function useMemberLookup(memberId) {
  const id = memberId.trim().toUpperCase();
  const [result, setResult] = useState({ id: '', name: '', error: '' });

  useEffect(() => {
    if (id.length < ID_LENGTH) return undefined;
    let cancelled = false;
    teamService
      .lookupMember(id)
      .then((m) => !cancelled && setResult({ id, name: m.name, error: '' }))
      .catch(() => !cancelled && setResult({ id, name: '', error: 'Member ID not found' }));
    return () => {
      cancelled = true;
    };
  }, [id]);

  return result.id === id ? result : { name: '', error: '' };
}
