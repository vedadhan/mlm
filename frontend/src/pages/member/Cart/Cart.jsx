import { Minus, Plus, ShoppingBag, Trash2 } from 'lucide-react';
import { useState } from 'react';
import { useNavigate } from 'react-router';

import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import EmptyState from '@/components/common/EmptyState/EmptyState';
import { SelectField, TextAreaField } from '@/components/common/Form/Form';
import Loader from '@/components/common/Loader/Loader';
import ProductImage from '@/components/product/ProductImage/ProductImage';
import { ROUTES } from '@/config/constants';
import useAsyncAction from '@/hooks/useAsyncAction';
import useAuth from '@/hooks/useAuth';
import useCart from '@/hooks/useCart';
import { formatCurrency, formatNumber } from '@/utils/format';
import { queryState, useGetProfileQuery, useGetWalletSummaryQuery, usePlaceOrderMutation } from '@/store/api';

import styles from './Cart.module.scss';

export default function Cart() {
  const { user } = useAuth();
  const cart = useCart();
  const navigate = useNavigate();
  const { run, pending } = useAsyncAction();
  const profile = queryState(useGetProfileQuery(user.id));
  const wallet = queryState(useGetWalletSummaryQuery(user.id));
  const [submitOrder] = usePlaceOrderMutation();
  const [paymentMode, setPaymentMode] = useState('Wallet');
  const [address, setAddress] = useState(null);

  if (profile.loading) return <Loader />;

  const m = profile.data;
  const defaultAddress = [m.address, m.city, m.state, m.pincode].filter(Boolean).join(', ');
  const shippingAddress = address ?? defaultAddress;
  const balance = wallet.data?.balance ?? 0;
  const walletShort = paymentMode === 'Wallet' && cart.totals.dp > balance;

  if (!cart.lines.length) {
    return (
      <Card>
        <EmptyState
          icon={ShoppingBag}
          title="Your cart is empty"
          text="Add products to your cart to place a repurchase order."
          action={<Button to={ROUTES.MEMBER_SHOP}>Order now</Button>}
        />
      </Card>
    );
  }

  const placeOrder = async () => {
    const order = await run(
      () =>
        submitOrder({
          memberId: user.id,
          order: {
            items: cart.lines.map((l) => ({ productId: l.product.id, qty: l.qty })),
            paymentMode,
            address: shippingAddress,
          },
        }).unwrap(),
      'Order placed successfully',
    );
    if (order) {
      cart.clear();
      navigate(ROUTES.MEMBER_ORDERS);
    }
  };

  return (
    <div className="grid-main-side">
      <Card title="Cart items" subtitle={`${cart.count} items`} flush>
        <ul className={styles.lines}>
          {cart.lines.map(({ product, qty }) => (
            <li key={product.id}>
              <ProductImage product={product} size="sm" />
              <div className={styles.lineInfo}>
                <strong>{product.name}</strong>
                <span>
                  DP {formatCurrency(product.dp)} · MRP {formatCurrency(product.mrp)} · {product.bv} BV
                </span>
              </div>
              <div className={styles.qty} role="group" aria-label={`Quantity of ${product.name}`}>
                <button type="button" onClick={() => cart.setQty(product.id, qty - 1)} aria-label="Decrease">
                  <Minus size={14} />
                </button>
                <span>{qty}</span>
                <button type="button" onClick={() => cart.setQty(product.id, qty + 1)} aria-label="Increase">
                  <Plus size={14} />
                </button>
              </div>
              <strong className={styles.lineTotal}>{formatCurrency(product.dp * qty)}</strong>
              <button
                type="button"
                className={styles.remove}
                onClick={() => cart.remove(product.id)}
                aria-label={`Remove ${product.name}`}
              >
                <Trash2 size={16} />
              </button>
            </li>
          ))}
        </ul>
      </Card>

      <Card title="Order summary">
        <dl className={styles.summary}>
          <div>
            <dt>Total MRP</dt>
            <dd>{formatCurrency(cart.totals.mrp)}</dd>
          </div>
          <div>
            <dt>Your savings (MRP − DP)</dt>
            <dd className="amount-credit">− {formatCurrency(cart.totals.mrp - cart.totals.dp)}</dd>
          </div>
          <div>
            <dt>Business volume</dt>
            <dd>{formatNumber(cart.totals.bv)} BV</dd>
          </div>
          <div className={styles.total}>
            <dt>Payable (DP)</dt>
            <dd>{formatCurrency(cart.totals.dp)}</dd>
          </div>
        </dl>

        <div className={styles.checkout}>
          <SelectField
            label="Payment mode"
            value={paymentMode}
            onChange={(e) => setPaymentMode(e.target.value)}
            options={[
              { value: 'Wallet', label: `Income wallet (balance ${formatCurrency(balance)})` },
              { value: 'UPI', label: 'UPI' },
              { value: 'Card', label: 'Debit / Credit card' },
            ]}
            error={
              walletShort ? 'Insufficient income wallet balance — choose another payment mode' : undefined
            }
          />
          <TextAreaField
            label="Delivery address"
            rows={3}
            value={shippingAddress}
            onChange={(e) => setAddress(e.target.value)}
          />
          <Button
            size="lg"
            fullWidth
            loading={pending}
            disabled={walletShort || !shippingAddress.trim()}
            onClick={placeOrder}
          >
            Place order · {formatCurrency(cart.totals.dp)}
          </Button>
          <p className="table-note">The BV from this order counts towards your self repurchase and rank.</p>
        </div>
      </Card>
    </div>
  );
}
