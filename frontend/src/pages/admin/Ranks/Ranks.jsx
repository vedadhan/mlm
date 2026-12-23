import Badge from '@/components/common/Badge/Badge';
import Card from '@/components/common/Card/Card';
import DataTable from '@/components/common/DataTable/DataTable';
import useApi from '@/hooks/useApi';
import adminService from '@/services/adminService';
import { formatCurrency, formatIndianShort } from '@/utils/format';

const COLUMNS = [
  {
    key: 'level',
    header: 'Level',
    render: (r) => <Badge tone="brand">L{r.level}</Badge>,
    value: (r) => r.level,
  },
  {
    key: 'name',
    header: 'Rank',
    render: (r) => <span className="cell-strong">{r.name}</span>,
    value: (r) => r.name,
  },
  {
    key: 'promoBv',
    header: 'Promotion BV (each side)',
    align: 'right',
    value: (r) => formatIndianShort(r.promoBv),
  },
  { key: 'maintBv', header: 'Maintenance BV', align: 'right', value: (r) => formatIndianShort(r.maintBv) },
  { key: 'growthBonus', header: 'Growth bonus', align: 'right', value: (r) => formatCurrency(r.growthBonus) },
  { key: 'gift', header: 'Gift' },
  {
    key: 'achievers',
    header: 'Achievers',
    align: 'right',
    render: (r) => <strong>{r.achievers.length}</strong>,
    value: (r) => r.achievers.length,
  },
  {
    key: 'names',
    header: 'Members',
    render: (r) => (
      <span className="cell-wrap">
        {r.achievers.length
          ? r.achievers
              .slice(0, 4)
              .map((m) => m.name)
              .join(', ')
          : '—'}
        {r.achievers.length > 4 && ` +${r.achievers.length - 4} more`}
      </span>
    ),
    value: (r) => r.achievers.map((m) => m.id).join(' '),
  },
];

export default function AdminRanks() {
  const { data, loading } = useApi(() => adminService.getRankAchievers());

  return (
    <Card title="Rank achievers" subtitle="Members at each rank level and the rewards they are entitled to.">
      <DataTable
        columns={COLUMNS}
        rows={data}
        loading={loading}
        rowKey="level"
        pageSize={15}
        exportName="rank-achievers"
      />
    </Card>
  );
}
