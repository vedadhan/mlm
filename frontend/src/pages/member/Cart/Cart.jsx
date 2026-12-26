import { Minus, Plus, ShoppingBag, Trash2 } from 'lucide-react';
import { useEffect, useEffectEvent, useState } from 'react';
import { useNavigate } from 'react-router';

import Button from '@/components/common/Button/Button';
import Card from '@/components/common/Card/Card';
import EmptyState from '@/components/common/EmptyState/EmptyState';
import { SelectField, TextAreaField, TextField } from '@/components/common/Form/Form';
import Loader from '@/components/common/Loader/Loader';
import ProductImage from '@/components/product/ProductImage/ProductImage';
import { ROUTES } from '@/config/constants';
import useAsyncAction from '@/hooks/useAsyncAction';
import useAuth from '@/hooks/useAuth';
import useCart from '@/hooks/useCart';
import usePlan from '@/hooks/usePlan';
import useToast from '@/hooks/useToast';
import { formatCurrency, formatNumber } from '@/utils/format';
import payWithRazorpay from '@/utils/razorpay';
import {
  queryState,
  useGetProductsQuery,
  useGetProfileQuery,
  useGetShoppingSummaryQuery,
  useGetWalletSummaryQuery,
  usePlaceOrderMutation,
  useVerifyPaymentMutation,
} from '@/store/api';

import styles from './Cart.module.scss';

const WALLET = 'WALLET';
const ONLINE = 'RAZORPAY';
const SPLIT = 'WALLET_PLUS_RAZORPAY';

export default function Cart() {
  const { user } = useAuth();
  const cart = useCart();
  const navigate = useNavigate();
  const toast = useToast();
  const { run, pending } = useAsyncAction();
  const profile = queryState(useGetProfileQuery(user.id));
  const wallet = queryState(useGetWalletSummaryQuery(user.id));
  const shopping = queryState(useGetShoppingSummaryQuery(user.id));
  const { shoppingMaxOrderPercent = 0 } = usePlan();
  const { data: products } = queryState(useGetProductsQuery({}));
  const [submitOrder] = usePlaceOrderMutation();
  const [verifyPayment] = useVerifyPaymentMutation();
  const [paymentMethod, setPaymentMethod] = useState(WALLET);
  const [shoppingPart, setShoppingPart] = useState('');
  const [walletPart, setWalletPart] = useState('');
  // An order whose payment window was closed; the next attempt pays this one instead of ordering twice
  const [unpaid, setUnpaid] = useState(null);
  const [address, setAddress] = useState(null);

  const refreshCart = useEffectEvent((latest) => cart.refresh(latest));
  useEffect(() => {
    if (products) refreshCart(products);
  }, [products]);

  if (profile.loading) return <Loader />;
  if (profile.error) return <EmptyState title="Could not load your cart" text={profile.error.message} />;

  const m = profile.data;
  const defaultAddress = [m.address, m.city, m.state, m.pincode].filter(Boolean).join(', ');
  const shippingAddress = address ?? defaultAddress;
  const balance = wallet.data?.balance ?? 0;
  const shoppingBalance = shopping.data?.balance ?? 0;
  const shoppingMost = Math.floor(cart.totals.dp * shoppingMaxOrderPercent) / 100;
  const shoppingLimit = Math.min(shoppingBalance, shoppingMost);
  const fromShopping = Number(shoppingPart) || 0;
  const shoppingError =
    fromShopping < 0
      ? 'Enter a valid amount'
      : fromShopping > shoppingBalance
        ? 'More than your shopping wallet balance'
        : fromShopping > shoppingMost
          ? `At most ${formatCurrency(shoppingMost)} of this order`
          : undefined;
  // What is left for the chosen payment mode
  const total = cart.totals.dp - (shoppingError ? 0 : fromShopping);
  const fromWallet = paymentMethod === SPLIT ? Number(walletPart) || 0 : 0;
  // Razorpay needs at least ₹1
  const walletError =
    paymentMethod === WALLET && total > balance
      ? 'Insufficient income wallet balance — choose another payment mode'
      : fromWallet > balance
        ? 'More than your income wallet balance'
        : fromWallet > total - 1
          ? 'Leave at least ₹1 to pay online'
          : undefined;
  const incomplete = Boolean(walletError || shoppingError) || (paymentMethod === SPLIT && !(fromWallet > 0));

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

  const checkout = async () => {
    const request = {
      items: cart.lines.map((l) => ({ productId: l.product.id, qty: l.qty })),
      paymentMethod,
      ...(paymentMethod === SPLIT && { walletAmount: fromWallet }),
      ...(fromShopping > 0 && { shoppingAmount: fromShopping }),
      address: shippingAddress.trim(),
    };
    const key = JSON.stringify(request);
    const reusable = unpaid?.key === key && new Date(unpaid.order.expiresAt) > new Date();
    const order = reusable ? unpaid.order : await submitOrder(request).unwrap();
    if (!order.razorpayOrderId) return order;

    setUnpaid({ key, order });
    const payment = await payWithRazorpay(order, m);
    return verifyPayment(payment).unwrap();
  };

  const placeOrder = async () => {
    const order = await run(checkout);
    if (!order) return;
    cart.clear();
    if (order.status === 'pending') {
      // Paid, but the bank has not confirmed it yet; Razorpay informs the server later
      toast.success('Payment received. Your order appears here once the bank confirms it.');
    } else {
      toast.success('Order placed successfully');
    }
    navigate(ROUTES.MEMBER_ORDERS);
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
          {(shoppingLimit > 0 || fromShopping > 0) && (
            <TextField
              label="Use shopping wallet"
              type="number"
              prefix="₹"
              min={0}
              value={shoppingPart}
              onChange={(e) => setShoppingPart(e.target.value)}
              hint={`Balance ${formatCurrency(shoppingBalance)} · up to ${formatCurrency(shoppingLimit)} of this order`}
              error={shoppingError}
            />
          )}
          <SelectField
            label="Payment mode"
            value={paymentMethod}
            onChange={(e) => setPaymentMethod(e.target.value)}
            options={[
              { value: WALLET, label: `Income wallet (balance ${formatCurrency(balance)})` },
              { value: ONLINE, label: 'Card / UPI / Netbanking' },
              { value: SPLIT, label: 'Income wallet + online' },
            ]}
            error={paymentMethod === WALLET ? walletError : undefined}
          />
          {paymentMethod === SPLIT && (
            <TextField
              label="Amount from income wallet"
              type="number"
              prefix="₹"
              min={1}
              value={walletPart}
              onChange={(e) => setWalletPart(e.target.value)}
              hint={`Balance ${formatCurrency(balance)} · ${formatCurrency(Math.max(0, total - fromWallet))} to pay online`}
              error={walletError}
              required
            />
          )}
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
            disabled={incomplete || !shippingAddress.trim()}
            onClick={placeOrder}
          >
            Place order · {formatCurrency(total)}
          </Button>
          <p className="table-note">The BV from this order counts towards your self repurchase and rank.</p>
        </div>
      </Card>
    </div>
  );
}
