import { useState } from 'react';

import styles from './BarChart.module.scss';

// Single-series column chart built in HTML so it stays responsive. data: [{ label, value }]
// Hover/focus shows a tooltip; the latest bar is direct-labeled; a hidden table backs screen readers.
export default function BarChart({ data, format = String, title, height = 200 }) {
  const [active, setActive] = useState(null);
  const max = Math.max(...data.map((d) => d.value), 1);
  const last = data.length - 1;

  return (
    <figure className={styles.chart}>
      <div className={styles.plot} style={{ height }} onMouseLeave={() => setActive(null)} aria-hidden="true">
        {[0.5, 1].map((line) => (
          <span key={line} className={styles.grid} style={{ bottom: `${line * 100}%` }}>
            <span>{format(Math.round(max * line))}</span>
          </span>
        ))}
        {data.map((d, index) => (
          <div
            key={d.label}
            className={styles.column}
            onMouseEnter={() => setActive(index)}
            onFocus={() => setActive(index)}
            onBlur={() => setActive(null)}
            tabIndex={-1}
          >
            {(active === index || (active === null && index === last)) && (
              <span className={styles.tooltip} style={{ bottom: `${(d.value / max) * 100}%` }}>
                <strong>{format(d.value)}</strong>
                <span>{d.label}</span>
              </span>
            )}
            <span
              className={styles.bar}
              data-active={active === index || undefined}
              style={{ height: `${Math.max((d.value / max) * 100, d.value > 0 ? 2 : 0)}%` }}
            />
          </div>
        ))}
      </div>
      <div className={styles.labels} aria-hidden="true">
        {data.map((d) => (
          <span key={d.label}>{d.label}</span>
        ))}
      </div>
      <table className="visually-hidden">
        {title && <caption>{title}</caption>}
        <tbody>
          {data.map((d) => (
            <tr key={d.label}>
              <th scope="row">{d.label}</th>
              <td>{format(d.value)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </figure>
  );
}
