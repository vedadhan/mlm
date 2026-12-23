import { Info } from 'lucide-react';

import Card from '@/components/common/Card/Card';
import FileDrop from '@/components/common/FileDrop/FileDrop';
import Loader from '@/components/common/Loader/Loader';
import useApi from '@/hooks/useApi';
import useAsyncAction from '@/hooks/useAsyncAction';
import useAuth from '@/hooks/useAuth';
import useToast from '@/hooks/useToast';
import { KYC_DOCUMENTS } from '@/mocks/company';
import memberService from '@/services/memberService';

import styles from './Kyc.module.scss';

export default function Kyc() {
  const { user } = useAuth();
  const toast = useToast();
  const { data: member, loading, reload } = useApi(() => memberService.getProfile(user.id), [user.id]);
  const { run, pending } = useAsyncAction();

  if (loading) return <Loader />;

  const upload = async (doc, file) => {
    // Mock upload — only the file name is stored. Swap for a multipart request when the API exists.
    const ok = await run(
      () => memberService.uploadKyc(user.id, doc.id, file.name),
      `${doc.name} uploaded — pending verification`,
    );
    if (ok) reload();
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
