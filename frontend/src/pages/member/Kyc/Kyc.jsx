import { Info } from 'lucide-react';

import Card from '@/components/common/Card/Card';
import FileDrop from '@/components/common/FileDrop/FileDrop';
import Loader from '@/components/common/Loader/Loader';
import useAsyncAction from '@/hooks/useAsyncAction';
import useAuth from '@/hooks/useAuth';
import useToast from '@/hooks/useToast';
import { KYC_DOCUMENTS } from '@/mocks/company';
import { queryState, useGetProfileQuery, useUploadKycMutation } from '@/store/api';

import styles from './Kyc.module.scss';

export default function Kyc() {
  const { user } = useAuth();
  const toast = useToast();
  const { data: member, loading } = queryState(useGetProfileQuery(user.id));
  const [uploadKyc] = useUploadKycMutation();
  const { run, pending } = useAsyncAction();

  if (loading) return <Loader />;

  const upload = async (doc, file) => {
    // Mock upload — only the file name is stored. Swap for a multipart request when the API exists.
    await run(
      () => uploadKyc({ id: user.id, documentId: doc.id, fileName: file.name }).unwrap(),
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
      <div className={styles.grid}>
        {KYC_DOCUMENTS.map((doc) => {
          const state = member.kyc?.[doc.id] ?? { status: 'not_uploaded' };
          return (
            <FileDrop
              key={doc.id}
              title={doc.name}
              purpose={doc.purpose}
              status={state.status}
              fileName={state.fileName}
              disabled={pending}
              onSelect={(file) => upload(doc, file)}
              onError={toast.error}
            />
          );
        })}
      </div>
    </Card>
  );
}
