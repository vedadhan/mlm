import { useState } from 'react';

import { formatNumber, percent } from '@/utils/format';

import styles from './DonutChart.module.scss';

const SIZE = 180;
const STROKE = 22;
const RADIUS = (SIZE - STROKE) / 2;
const CIRCUMFERENCE = 2 * Math.PI * RADIUS;
const GAP = 2; // surface gap between segments

// Part-to-whole donut for up to 4 categories + "Other" (fixed color order, Other always gray).
// data: [{ label, value }]. The legend carries labels and values, so identity never relies on color alone.
export default function DonutChart({ data, format = formatNumber, totalLabel = 'Total', title }) {
  const [active, setActive] = useState(null);
  const total = data.reduce((t, d) => t + d.value, 0);

  // Each segment starts where the previous ones end
  const lengths = data.map((d) => (total ? (d.value / total) * CIRCUMFERENCE : 0));
  const segments = data.map((d, index) => ({
    ...d,
    index,
    length: lengths[index],
    offset: lengths.slice(0, index).reduce((t, l) => t + l, 0),
    tone: d.label === 'Other' ? 'other' : `c${index + 1}`,
  }));
  const focus = active === null ? null : data[active];

  return (
    <figure className={styles.chart}>
      <div className={styles.ring}>
        <svg viewBox={`0 0 ${SIZE} ${SIZE}`} aria-hidden="true">
          <circle className={styles.track} cx={SIZE / 2} cy={SIZE / 2} r={RADIUS} />
          {segments.map((s) => (
            <circle
              key={s.label}
              className={styles.segment}
              data-tone={s.tone}
              data-dim={(active !== null && active !== s.index) || undefined}
              cx={SIZE / 2}
              cy={SIZE / 2}
              r={RADIUS}
              strokeDasharray={`${Math.max(s.length - GAP, 0)} ${CIRCUMFERENCE}`}
              strokeDashoffset={-s.offset}
              onPointerEnter={() => setActive(s.index)}
              onPointerLeave={() => setActive(null)}
            />
          ))}
        </svg>
        <div className={styles.center}>
          <strong>{format(focus ? focus.value : total)}</strong>
          <span>{focus ? `${focus.label} · ${percent(focus.value, total)}%` : totalLabel}</span>
        </div>
      </div>
      <ul className={styles.legend}>
        {segments.map((s) => (
          <li
            key={s.label}
            data-dim={(active !== null && active !== s.index) || undefined}
            onPointerEnter={() => setActive(s.index)}
            onPointerLeave={() => setActive(null)}
          >
            <i className={styles.swatch} data-tone={s.tone} aria-hidden="true" />
            <span className={styles.label}>{s.label}</span>
            <span className={styles.value}>
              {format(s.value)} <small>({percent(s.value, total)}%)</small>
            </span>
          </li>
        ))}
      </ul>
      {title && <figcaption className="visually-hidden">{title}</figcaption>}
    </figure>
  );
}
