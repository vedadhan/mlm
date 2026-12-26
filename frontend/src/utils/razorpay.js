const SCRIPT = 'https://checkout.razorpay.com/v1/checkout.js';

let loading;
function loadCheckout() {
  loading ??= new Promise((resolve, reject) => {
    const script = document.createElement('script');
    script.src = SCRIPT;
    script.onload = resolve;
    script.onerror = () => {
      script.remove();
      loading = undefined; // try again on the next click
      reject(new Error('The payment page could not be loaded. Check your connection and try again.'));
    };
    document.head.append(script);
  });
  return loading;
}

// Opens Razorpay for an order from POST /payments/create-order. Resolves with the fields that
// POST /payments/verify needs; rejects if the member closes the window without paying.
export default async function payWithRazorpay(order, { name, email, mobile }) {
  // Local development without a Razorpay account: the backend supplies the "payment" itself
  if (order.mock) return order.mockPayment;

  await loadCheckout();
  return new Promise((resolve, reject) => {
    new window.Razorpay({
      key: order.keyId,
      order_id: order.razorpayOrderId,
      amount: order.amount,
      currency: order.currency,
      name: 'Ayuvexa Lifecare',
      description: `Order ${order.id}`,
      prefill: { name, email, contact: mobile },
      handler: resolve,
      modal: {
        ondismiss: () => reject(new Error('Payment was not completed. Your cart has been kept.')),
      },
    }).open();
  });
}
