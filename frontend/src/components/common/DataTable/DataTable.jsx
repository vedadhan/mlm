import { ChevronLeft, ChevronRight, Download, Search } from 'lucide-react';
import { useMemo, useState } from 'react';

import EmptyState from '@/components/common/EmptyState/EmptyState';
import Loader from '@/components/common/Loader/Loader';
import cx from '@/utils/cx';

import styles from './DataTable.module.scss';

const valueOf = (row, column) => (column.value ? column.value(row) : row[column.key]);

function downloadCsv(filename, columns, rows) {
  const exportable = columns.filter((c) => c.header && c.export !== false);
  const escape = (v) => {
    // Excel runs text that starts like a formula, and names are typed by strangers. The apostrophe makes it plain text.
    const safe = typeof v === 'string' && /^\s*[=+\-@]/.test(v) ? `'${v}` : v;
    return `"${String(safe ?? '').replaceAll('"', '""')}"`;
  };
  const lines = [
    exportable.map((c) => escape(c.header)).join(','),
    ...rows.map((row) => exportable.map((c) => escape(valueOf(row, c))).join(',')),
  ];
  const url = URL.createObjectURL(new Blob([lines.join('\n')], { type: 'text/csv;charset=utf-8' }));
  const link = Object.assign(document.createElement('a'), { href: url, download: `${filename}.csv` });
  link.click();
  URL.revokeObjectURL(url);
}

/**
 * On phones each row is shown as a card (header label + value per line), so no column is off-screen.
 *
 * columns: [{ key, header, render?(row, index), value?(row) (for search/export), align?, export? }]
 * searchKeys: row keys matched by the search box; omit to hide search
 */
export default function DataTable({
  columns,
  rows,
  loading = false,
  searchKeys,
  searchPlaceholder = 'Search…',
  pageSize = 10,
  emptyTitle = 'No records found',
  emptyText,
  toolbar,
  exportName,
  rowKey = 'id',
}) {
  const [query, setQuery] = useState('');
  const [page, setPage] = useState(1);

  const filtered = useMemo(() => {
    const list = rows ?? [];
    const q = query.trim().toLowerCase();
    if (!q || !searchKeys) return list;
    return list.filter((row) =>
      searchKeys.some((key) =>
        String(row[key] ?? '')
          .toLowerCase()
          .includes(q),
      ),
    );
  }, [rows, query, searchKeys]);

  const pageCount = Math.max(1, Math.ceil(filtered.length / pageSize));
  const currentPage = Math.min(page, pageCount);
  const start = (currentPage - 1) * pageSize;
  const visible = filtered.slice(start, start + pageSize);

  const showToolbar = searchKeys || toolbar || exportName;

  return (
    <div className={styles.wrapper}>
      {showToolbar && (
        <div className={styles.toolbar}>
          {searchKeys && (
            <label className={styles.search}>
              <Search size={16} aria-hidden="true" />
              <input
                type="search"
                value={query}
                placeholder={searchPlaceholder}
                aria-label={searchPlaceholder}
                onChange={(event) => {
                  setQuery(event.target.value);
                  setPage(1);
                }}
              />
            </label>
          )}
          <div className={styles.toolbarExtra}>
            {toolbar}
            {exportName && (
              <button
                type="button"
                className={styles.export}
                onClick={() => downloadCsv(exportName, columns, filtered)}
                disabled={!filtered.length}
              >
                <Download size={15} aria-hidden="true" /> Export
              </button>
            )}
          </div>
        </div>
      )}

      {loading ? (
        <Loader />
      ) : !filtered.length ? (
        <EmptyState title={emptyTitle} text={query ? `Nothing matches “${query}”.` : emptyText} />
      ) : (
        <div className={styles.scroller}>
          <table className={styles.table}>
            <thead>
              <tr>
                {columns.map((column) => (
                  <th key={column.key} className={cx(column.align && styles[column.align])} scope="col">
                    {column.header}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {visible.map((row, index) => (
                <tr key={row[rowKey] ?? index}>
                  {columns.map((column) => (
                    <td
                      key={column.key}
                      className={cx(column.align && styles[column.align])}
                      data-label={column.header || undefined}
                    >
                      <div className={styles.cell}>
                        {column.render ? column.render(row, start + index) : valueOf(row, column)}
                      </div>
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {!loading && filtered.length > pageSize && (
        <div className={styles.pagination}>
          <span>
            Showing {start + 1}–{Math.min(start + pageSize, filtered.length)} of {filtered.length}
          </span>
          <div className={styles.pager}>
            <button
              type="button"
              onClick={() => setPage(currentPage - 1)}
              disabled={currentPage === 1}
              aria-label="Previous page"
            >
              <ChevronLeft size={16} />
            </button>
            <span>
              {currentPage} / {pageCount}
            </span>
            <button
              type="button"
              onClick={() => setPage(currentPage + 1)}
              disabled={currentPage === pageCount}
              aria-label="Next page"
            >
              <ChevronRight size={16} />
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
