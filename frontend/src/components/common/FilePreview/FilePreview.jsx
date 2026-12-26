import { useEffect, useState } from 'react';

import EmptyState from '@/components/common/EmptyState/EmptyState';
import Loader from '@/components/common/Loader/Loader';
import { getBlob } from '@/services/api/request';

import styles from './FilePreview.module.scss';

// Shows a private picture or PDF. `url` is relative to the API. Mount it with key={url} to change the file.
// The file stays out of the Redux store: it is large, personal, and dropped as soon as the preview closes.
export default function FilePreview({ url, title }) {
  const [file, setFile] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    let objectUrl;
    let closed = false;
    getBlob(url).then(
      (blob) => {
        if (closed) return;
        objectUrl = URL.createObjectURL(blob);
        setFile({ src: objectUrl, isPdf: blob.type === 'application/pdf' });
      },
      ({ status, message }) => {
        if (!closed) setError(status === 404 ? 'This file is not available.' : message);
      },
    );
    return () => {
      closed = true;
      if (objectUrl) URL.revokeObjectURL(objectUrl);
    };
  }, [url]);

  if (error) return <EmptyState title="Nothing to show" text={error} />;
  if (!file) return <Loader />;
  // Browsers do not show PDFs in a sandboxed frame. The type is checked, so this can never be a web page.
  return file.isPdf ? (
    // oxlint-disable-next-line react/iframe-missing-sandbox
    <iframe className={styles.pdf} src={file.src} title={title} />
  ) : (
    <img className={styles.picture} src={file.src} alt={title} />
  );
}
