import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';

import DataTable from './DataTable';

const columns = [
  { key: 'id', header: 'ID' },
  { key: 'name', header: 'Name' },
];
const rows = Array.from({ length: 12 }, (_, i) => ({ id: `AYU${100 + i}`, name: `Member ${i + 1}` }));

describe('DataTable', () => {
  it('paginates rows', async () => {
    render(<DataTable columns={columns} rows={rows} pageSize={5} />);
    expect(screen.getAllByRole('row')).toHaveLength(6); // header + 5
    expect(screen.getByText('Showing 1–5 of 12')).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: 'Next page' }));
    expect(screen.getByText('Member 6')).toBeInTheDocument();
  });

  it('filters by the search keys', async () => {
    render(<DataTable columns={columns} rows={rows} searchKeys={['name']} />);
    await userEvent.type(screen.getByRole('searchbox'), 'Member 12');
    const body = screen.getAllByRole('rowgroup')[1];
    expect(within(body).getAllByRole('row')).toHaveLength(1);
    expect(within(body).getByText('AYU111')).toBeInTheDocument();
  });

  it('exports names that look like formulas as plain text', async () => {
    let csv;
    const { createObjectURL, revokeObjectURL } = URL;
    URL.createObjectURL = (blob) => {
      csv = blob;
      return '#';
    };
    URL.revokeObjectURL = () => {};
    const risky = [
      { id: -5, name: '=HYPERLINK("https://evil.example")' },
      { id: 'AYU1', name: 'Asha' },
    ];
    render(<DataTable columns={columns} rows={risky} exportName="members" />);
    await userEvent.click(screen.getByRole('button', { name: /export|csv/i }));
    expect(await csv.text()).toBe(
      '"ID","Name"\n"-5","\'=HYPERLINK(""https://evil.example"")"\n"AYU1","Asha"',
    );
    Object.assign(URL, { createObjectURL, revokeObjectURL });
  });

  it('shows the empty state when there are no rows', () => {
    render(<DataTable columns={columns} rows={[]} emptyTitle="No members yet" />);
    expect(screen.getByText('No members yet')).toBeInTheDocument();
  });
});
