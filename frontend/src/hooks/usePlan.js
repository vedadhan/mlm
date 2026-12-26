import { useMemo } from 'react';

import { INCENTIVE_TYPES } from '@/config/company';
import { useGetConfigQuery } from '@/store/api';

const NONE = [];
const RECHECK_SECONDS = 300;

// Product categories, ranks, activation packages and rates, as set by the admin. The lists are empty and the
// rates undefined until they arrive; screens that show an amount to pay wait for `loading`.
export default function usePlan() {
  const { data, error, isLoading, refetch } = useGetConfigQuery(undefined, {
    refetchOnMountOrArgChange: RECHECK_SECONDS,
  });

  return useMemo(() => {
    const categories = data?.categories ?? NONE;
    const ranks = data?.ranks ?? NONE;
    return {
      ...data,
      loading: isLoading,
      error: data ? null : (error ?? null),
      reload: refetch,
      categories,
      ranks,
      incentives: INCENTIVE_TYPES.filter(
        (type) => !type.optional || data?.incentiveTypes?.some((t) => t.id === type.id),
      ),
      packages: data?.activationPackages ?? NONE,
      categoryById: (id) => categories.find((c) => c.id === id) ?? null,
      rankName: (level) => ranks.find((r) => r.level === level)?.name ?? null,
    };
  }, [data, error, isLoading, refetch]);
}
