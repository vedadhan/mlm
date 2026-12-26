import { get, path, post, postOnce } from '@/services/api/request';

const shopService = {
  // Categories, ranks, packages and rates (see hooks/usePlan)
  getConfig: () => get('/config'),
  getProducts: ({ category, q, bestSeller } = {}) => get('/products', { category, q, bestSeller }),
  getProduct: (id) => get(path`/products/${id}`),
  getOrders: (memberId) => get(path`/members/${memberId}/orders`),

  // order: { items: [{ productId, qty }], paymentMethod, walletAmount?, shoppingAmount?, address }. The member comes from the
  // token. A reply with `razorpayOrderId` still has to be paid (utils/razorpay) and then verified.
  placeOrder: (order) => postOnce('/payments/create-order', order),
  // payment: what Razorpay's checkout returns, unchanged
  verifyPayment: (payment) => post('/payments/verify', payment),
};

export default shopService;
