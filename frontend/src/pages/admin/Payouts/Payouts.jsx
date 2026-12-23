import { BadgePercent, Clock, IndianRupee, Landmark, Send } from 'lucide-react';
import { useState } from 'react';

import { StatusBadge } from '@/components/common/Badge/Badge';
import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import { SelectField } from '@/components/common/Form/Form';
import StatCard from '@/components/common/StatCard/StatCard';
import useApi from '@/hooks/useApi';
import useAsyncAction from '@/hooks/useAsyncAction';
import { INCENTIVE_TYPES } from '@/mocks/company';
import adminService from '@/services/adminService';
import { formatCurrency, formatDate } from '@/utils/format';

import styles from './Payouts.module.scss';

const COLUMNS = [
  { key: 'id', header: 'Ref' },
  { key: 'date', header: 'Date', value: (i) => formatDate(i.date) },
  {
    key: 'member',
    header: 'Member',
    render: (i) => (
      <>
        <span className="cell-strong">{i.memberName}</span>
        <span className="cell-sub">{i.memberId}</span>
      </>
    ),
    value: (i) => `${i.memberName} (${i.memberId})`,
  },
  { key: 'type', header: 'Income type', value: (i) => INCENTIVE_TYPES.find((t) => t.id === i.type)?.name },
  { key: 'gross', header: 'Gross', align: 'right', value: (i) => formatCurrency(i.gross) },
  { key: 'tds', header: 'TDS', align: 'right', value: (i) => formatCurrency(i.tds) },
  { key: 'adminCharge', header: 'Admin', align: 'right', value: (i) => formatCurrency(i.adminCharge) },
  { key: 'net', header: 'Net', align: 'right', value: (i) => formatCurrency(i.net) },
  {
    key: 'status',
    header: 'Status',
    render: (i) => <StatusBadge status={i.status} />,
    value: (i) => i.status,
  },
];

export default function AdminPayouts() {
  const { data, loading, reload } = useApi(() => adminService.getPayouts());
  const { run, pending } = useAsyncAction();
  const [type, setType] = useState('');

  const release = async () => {
    const result = await run(
      () => adminService.releasePayouts(),
      'Unpaid payouts released to member wallets',
    );
    if (result) reload();
  };

  const totals = data?.totals;
  const rows = (data?.incomes ?? []).filter((i) => !type || i.type === type);

  return (
    <>
      <div className="grid-stats">
        <StatCard
          label="Gross income"
          value={totals ? formatCurrency(totals.gross) : '…'}
          icon={IndianRupee}
        />
        <StatCard
          label="TDS collected"
          value={totals ? formatCurrency(totals.tds) : '…'}
          icon={Landmark}
          tone="blue"
        />
        <StatCard
          label="Admin charges"
          value={totals ? formatCurrency(totals.adminCharge) : '…'}
          icon={BadgePercent}
          tone="gold"
        />
        <StatCard
          label="Unpaid (this week)"
          value={totals ? formatCurrency(totals.unpaid) : '…'}
          icon={Clock}
          tone="red"
        />
      </div>
      <Card
        title="Income & payouts"
        subtitle="Incentives calculated for members. Releasing credits unpaid incomes to member wallets."
        actions={
          <Button icon={Send} size="sm" loading={pending} disabled={!totals?.unpaid} onClick={release}>
            Release unpaid payouts
          </Button>
        }
      >
        <DataTable
          columns={COLUMNS}
          rows={rows}
          loading={loading}
          searchKeys={['id', 'memberId', 'memberName']}
          exportName="payouts"
          toolbar={
            <div className={styles.filter}>
              <SelectField
                aria-label="Income type"
                value={type}
                onChange={(e) => setType(e.target.value)}
                options={[
                  { value: '', label: 'All income types' },
                  ...INCENTIVE_TYPES.map((t) => ({ value: t.id, label: t.name })),
                ]}
              />
            </div>
          }
        />
      </Card>
    </>
  );
}
