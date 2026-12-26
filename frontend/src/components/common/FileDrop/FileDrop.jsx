import { FileCheck2, Upload } from 'lucide-react';
import { useId } from 'react';

import { StatusBadge } from '@/components/common/Badge/Badge';

import styles from './FileDrop.module.scss';

const ACCEPT = '.jpg,.jpeg,.png,.pdf';
const MAX_BYTES = 2 * 1024 * 1024;

// KYC document tile. Calls onSelect(file) for valid files and onError(message) otherwise.
export default function FileDrop({ title, purpose, status, fileName, remark, onSelect, onError, disabled }) {
  const id = useId();
  const locked = disabled || status === 'approved';

  const handleFile = (file) => {
    if (!file) return;
    if (!/\.(jpe?g|png|pdf)$/i.test(file.name)) return onError?.('Upload a JPG, PNG or PDF file');
    if (file.size > MAX_BYTES) return onError?.('File must be smaller than 2 MB');
    return onSelect(file);
  };

  return (
    <label htmlFor={id} className={styles.drop} data-locked={locked || undefined}>
      <input
        id={id}
        type="file"
        accept={ACCEPT}
        disabled={locked}
        className="visually-hidden"
        onChange={(event) => handleFile(event.target.files?.[0])}
      />
      <span className={styles.icon}>{fileName ? <FileCheck2 size={22} /> : <Upload size={22} />}</span>
      <span className={styles.title}>{title}</span>
      <span className={styles.purpose}>{purpose}</span>
      <span className={styles.file}>{fileName ?? 'JPG, PNG or PDF · max 2 MB'}</span>
      <StatusBadge status={status} />
      {status === 'rejected' && (
        <span className={styles.remark}>
          {remark ? `Reason: ${remark}. ` : ''}Choose a new file to upload it again.
        </span>
      )}
    </label>
  );
}
