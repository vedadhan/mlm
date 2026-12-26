import { Info } from 'lucide-react';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Card from '@/components/common/Card/Card';
import FileDrop from '@/components/common/FileDrop/FileDrop';
import Loader from '@/components/common/Loader/Loader';
import useAsyncAction from '@/hooks/useAsyncAction';
import useAuth from '@/hooks/useAuth';
import useToast from '@/hooks/useToast';
import { kycDocuments, kycOpenItems } from '@/utils/kyc';
import { queryState, useGetProfileQuery, useUploadKycMutation } from '@/store/api';

import styles from './Kyc.module.scss';

export default function Kyc() {
  const { user } = useAuth();
  const toast = useToast();
  const { data: member, loading } = queryState(useGetProfileQuery(user.id));
  const [uploadKyc] = useUploadKycMutation();
  const { run, pending } = useAsyncAction();

  if (loading) return <Loader />;

  const open = kycOpenItems(member);

  const upload = async (doc, file) => {
    await run(
      () => uploadKyc({ id: user.id, documentId: doc.id, file }).unwrap(),
      `${doc.name} uploaded — pending verification`,
    );
  };

  return (
    <Card title="KYC verification" subtitle="Upload documents securely for account verification.">
      <div className={styles.info}>
        <Info size={18} aria-hidden="true" />
        <span>
          Documents are verified by the admin team within 24–48 hours. Incentives are released only after KYC
          is approved. Approved documents cannot be changed — contact support if you need an update.
        </span>
      </div>
      <div className={styles.summary} role="status">
        {open.length === 0 ? (
          <p>All your documents are approved.</p>
        ) : (
          open.map((group) => (
            <p key={group.status}>
              <StatusBadge status={group.status} /> {group.label}: <strong>{group.names}</strong>
            </p>
          ))
        )}
      </div>
      <div className={styles.grid}>
        {kycDocuments(member).map((doc) => (
          <FileDrop
            key={doc.id}
            title={doc.name}
            purpose={doc.purpose}
            status={doc.status}
            fileName={doc.fileName}
            remark={doc.remark}
            disabled={pending}
            onSelect={(file) => upload(doc, file)}
            onError={toast.error}
          />
        ))}
      </div>
    </Card>
  );
}
