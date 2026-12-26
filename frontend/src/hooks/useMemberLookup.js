import { useLookupMemberQuery } from '@/store/api';

const ID_LENGTH = 9; // e.g. AYU100245

// Looks up a member by ID as it is typed (cached in the Redux store). Returns { name, error } for the
// current ID; nothing is requested until the ID is complete.
export default function useMemberLookup(memberId) {
  const id = memberId.trim().toUpperCase();
  const { currentData, error } = useLookupMemberQuery(id, { skip: id.length < ID_LENGTH });
  if (id.length < ID_LENGTH) return { name: '', error: '' };
  return {
    name: currentData?.name ?? '',
    error: error?.status === 404 ? 'Member ID not found' : (error?.message ?? ''),
  };
}
