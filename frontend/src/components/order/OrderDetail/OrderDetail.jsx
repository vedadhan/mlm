import { StatusBadge } from '@/components/common/Badge/Badge';
import { formatCurrency, formatDateTime, formatNumber } from '@/utils/format';

import styles from './OrderDetail.module.scss';

// Line items + totals for one order; shown in a modal by member and admin order pages
export default function OrderDetail({ order }) {
  return (
    <div className={styles.detail}>
      <dl className={styles.meta}>
        <div>
          <dt>Order</dt>
          <dd>{order.id}</dd>
        </div>
        <div>
          <dt>Placed</dt>
          <dd>{formatDateTime(order.date)}</dd>
        </div>
        <div>
          <dt>Payment</dt>
          <dd>{order.paymentMode}</dd>
        </div>
        {order.shoppingAmount > 0 && (
          <div>
            <dt>From shopping wallet</dt>
            <dd>{formatCurrency(order.shoppingAmount)}</dd>
          </div>
        )}
        <div>
          <dt>Status</dt>
          <dd>
            <StatusBadge status={order.status} />
          </dd>
        </div>
      </dl>
      <div className={styles.itemsScroll}>
        <table className={styles.items}>
          <thead>
            <tr>
              <th scope="col">Product</th>
              <th scope="col">Qty</th>
              <th scope="col">DP</th>
              <th scope="col">BV</th>
              <th scope="col">Total</th>
            </tr>
          </thead>
          <tbody>
            {order.items.map((item) => (
              <tr key={item.productId}>
                <td>{item.name}</td>
                <td>{item.qty}</td>
                <td>{formatCurrency(item.dp)}</td>
                <td>{item.bv * item.qty}</td>
                <td>{formatCurrency(item.dp * item.qty)}</td>
              </tr>
            ))}
          </tbody>
          <tfoot>
            <tr>
              <th scope="row" colSpan={3}>
                Total
              </th>
              <td>{formatNumber(order.totalBv)}</td>
              <td>{formatCurrency(order.totalDp)}</td>
            </tr>
          </tfoot>
        </table>
      </div>
      <p className={styles.address}>
        <strong>Delivery address:</strong> {order.address}
      </p>
    </div>
  );
}
