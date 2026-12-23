import { useEffect } from 'react';

import env from '@/config/env';

export default function useDocumentTitle(title) {
  useEffect(() => {
    document.title = title ? `${title} | ${env.appName}` : env.appName;
  }, [title]);
}
