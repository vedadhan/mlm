import { useMatches } from 'react-router';

// The `handle` of the deepest matched route (e.g. { title, variant } from routes/index.jsx)
export default function useRouteHandle() {
  const matches = useMatches();
  return matches.at(-1)?.handle ?? {};
}
