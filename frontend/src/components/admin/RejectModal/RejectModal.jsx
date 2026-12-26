import { useState } from 'react';

import Button from '@/components/common/Button/Button';
import { TextAreaField } from '@/components/common/Form/Form';
import Modal from '@/components/common/Modal/Modal';

// Asks for the reason before a request is rejected. `request` is null while closed.
export default function RejectModal({ request, pending, onClose, onReject }) {
  const [remark, setRemark] = useState('');

  const close = () => {
    setRemark('');
    onClose();
  };
  const reject = async () => {
    if (await onReject(request, remark.trim())) close();
  };

  return (
    <Modal
      open={Boolean(request)}
      title={`Reject ${request?.id}`}
      size="sm"
      onClose={close}
      footer={
        <>
          <Button variant="ghost" onClick={close}>
            Cancel
          </Button>
          <Button variant="danger" loading={pending} disabled={!remark.trim()} onClick={reject}>
            Reject request
          </Button>
        </>
      }
    >
      <TextAreaField
        label="Reason (shown to the member)"
        value={remark}
        onChange={(e) => setRemark(e.target.value)}
        maxLength={255}
        rows={3}
        required
      />
    </Modal>
  );
}
