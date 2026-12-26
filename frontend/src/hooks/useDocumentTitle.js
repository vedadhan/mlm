import env from '@/config/env';
import useSeo from '@/hooks/useSeo';

// For pages that do not belong in search results. Public pages use useSeo.
export default function useDocumentTitle(title) {
  useSeo({ title: title ? `${title} | ${env.appName}` : env.appName });
}
