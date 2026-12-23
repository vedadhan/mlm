import { useEffect, useId, useRef, useState } from 'react';

import styles from './AreaChart.module.scss';

const PAD = { top: 16, right: 16, bottom: 30, left: 52 };

// Rounds the axis maximum up to 1 / 2 / 5 × 10ⁿ so gridline labels stay readable
function niceMax(value) {
  const power = 10 ** Math.floor(Math.log10(value));
  const step = [1, 2, 5, 10].find((s) => s * power >= value);
  return step * power;
}

// Cubic segments with horizontal tangents: smooth, and never overshoots below zero
const smoothPath = (points) =>
  points.reduce((path, [x, y], index) => {
    if (index === 0) return `M${x},${y}`;
    const [px, py] = points[index - 1];
    const mid = (px + x) / 2;
    return `${path} C${mid},${py} ${mid},${y} ${x},${y}`;
  }, '');

// Single-series area chart. data: [{ label, value }]. Hover/touch shows a crosshair + tooltip;
// a hidden table backs screen readers.
export default function AreaChart({ data, format = String, axisFormat = format, title, height = 260 }) {
  const gradientId = useId();
  const plotRef = useRef(null);
  const [width, setWidth] = useState(640);
  const [active, setActive] = useState(null);

  useEffect(() => {
    const element = plotRef.current;
    const observer = new ResizeObserver(([entry]) => setWidth(entry.contentRect.width));
    observer.observe(element);
    return () => observer.disconnect();
  }, []);

  const max = niceMax(Math.max(...data.map((d) => d.value), 1));
  const innerWidth = Math.max(width - PAD.left - PAD.right, 10);
  const innerHeight = height - PAD.top - PAD.bottom;
  const baseline = PAD.top + innerHeight;
  const x = (index) =>
    PAD.left + (data.length > 1 ? (index * innerWidth) / (data.length - 1) : innerWidth / 2);
  const y = (value) => PAD.top + innerHeight - (value / max) * innerHeight;
  const points = data.map((d, index) => [x(index), y(d.value)]);
  const line = smoothPath(points);
  const area = `${line} L${x(data.length - 1)},${baseline} L${x(0)},${baseline} Z`;

  const track = (event) => {
    const box = event.currentTarget.getBoundingClientRect();
    const ratio = (event.clientX - box.left - PAD.left) / innerWidth;
    setActive(Math.min(data.length - 1, Math.max(0, Math.round(ratio * (data.length - 1)))));
  };

  const shown = active ?? data.length - 1;
  const tooltipLeft = Math.min(Math.max(points[shown][0], 60), width - 60);

  return (
    <figure className={styles.chart}>
      <div ref={plotRef} className={styles.plot} style={{ height }} aria-hidden="true">
        <svg
          width={width}
          height={height}
          onPointerMove={track}
          onPointerDown={track}
          onPointerLeave={() => setActive(null)}
        >
          <defs>
            <linearGradient id={gradientId} x1="0" y1="0" x2="0" y2="1">
              <stop offset="0%" stopColor="var(--chart-1)" stopOpacity="0.28" />
              <stop offset="100%" stopColor="var(--chart-1)" stopOpacity="0.02" />
            </linearGradient>
          </defs>
          {[0, 0.5, 1].map((tick) => (
            <g key={tick}>
              <line
                className={styles.grid}
                x1={PAD.left}
                x2={width - PAD.right}
                y1={y(max * tick)}
                y2={y(max * tick)}
              />
              <text
                className={styles.axis}
                x={PAD.left - 8}
                y={y(max * tick)}
                textAnchor="end"
                dominantBaseline="middle"
              >
                {axisFormat(max * tick)}
              </text>
            </g>
          ))}
          {data.map((d, index) => (
            <text key={d.label} className={styles.axis} x={x(index)} y={height - 8} textAnchor="middle">
              {d.label}
            </text>
          ))}
          <path d={area} fill={`url(#${gradientId})`} />
          <path d={line} className={styles.line} />
          {active !== null && (
            <line
              className={styles.crosshair}
              x1={points[active][0]}
              x2={points[active][0]}
              y1={PAD.top}
              y2={baseline}
            />
          )}
          <circle className={styles.marker} cx={points[shown][0]} cy={points[shown][1]} r={5} />
        </svg>
        <div className={styles.tooltip} style={{ left: tooltipLeft }}>
          <strong>{format(data[shown].value)}</strong>
          <span>{data[shown].label}</span>
        </div>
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
