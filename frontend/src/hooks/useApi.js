import { useCallback, useEffect, useState } from 'react';

// Runs an async loader on mount and whenever `deps` change.
// Returns { data, loading, error, reload }. `loading` is derived: true until the response for the
// current deps arrives (previous data stays available meanwhile, so reloads don't flash empty).
export default function useApi(loader, deps = []) {
  const [version, setVersion] = useState(0);
  const key = JSON.stringify([...deps, version]);
  const [state, setState] = useState({ key: null, data: null, error: null });

  useEffect(() => {
    let cancelled = false;
    loader()
      .then((data) => !cancelled && setState({ key, data, error: null }))
      .catch((error) => !cancelled && setState({ key, data: null, error }));
    return () => {
      cancelled = true;
    };
    // `key` captures deps + reload version; callers control re-runs through `deps`
    // oxlint-disable-next-line react/exhaustive-deps, react/exhaustive-effect-dependencies
  }, [key]);

  const reload = useCallback(() => setVersion((v) => v + 1), []);

  return { data: state.data, error: state.error, loading: state.key !== key, reload };
}
