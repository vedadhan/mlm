import { PERMISSIONS as P } from '@/config/permissions';
import { db } from '@/mocks/db';
import { authorize } from '@/services/authz';
import { ApiError, mockRequest } from '@/services/mock';
import { getMember, walletBalance } from '@/services/memberService';

const shopService = {
  getProducts: ({ category, q, bestSeller } = {}) =>
    mockRequest(() => {
      const query = q?.trim().toLowerCase();
      return db.products.filter(
        (p) =>
          p.isActive &&
          (!category || p.category === category) &&
          (!bestSeller || p.bestSeller) &&
          (!query || p.name.toLowerCase().includes(query)),
      );
    }),

  getProduct: (id) =>
    mockRequest(() => {
      const item = db.products.find((p) => p.id === id);
      if (!item) throw new ApiError('Product not found', 404);
      return item;
    }),

  getOrders: (memberId) =>
    mockRequest(() => {
      authorize(P.SHOP_ORDER, { memberId });
      return db.orders
        .filter((o) => o.memberId === memberId)
        .sort((a, b) => new Date(b.date) - new Date(a.date));
    }),

  // items: [{ productId, qty }]
  placeOrder: (memberId, { items, paymentMode, address }) =>
    mockRequest(() => {
      authorize(P.SHOP_ORDER, { memberId });
      if (!items.length) throw new ApiError('Your cart is empty', 422);
      const member = getMember(memberId);
      const lines = items.map(({ productId, qty }) => {
        const item = db.products.find((p) => p.id === productId);
        if (!item || item.stock < qty)
          throw new ApiError(`${item?.name ?? 'A product'} is out of stock`, 422);
        return { productId, name: item.name, qty, dp: item.dp, mrp: item.mrp, bv: item.bv };
      });
      const totalDp = lines.reduce((t, l) => t + l.dp * l.qty, 0);
      const totalBv = lines.reduce((t, l) => t + l.bv * l.qty, 0);
      if (paymentMode === 'Wallet' && totalDp > walletBalance(memberId)) {
        throw new ApiError('Insufficient wallet balance. Add funds or choose another payment mode.', 422);
      }
      lines.forEach((l) => {
        db.products.find((p) => p.id === l.productId).stock -= l.qty;
      });
      const order = {
        id: `ORD${7500 + db.admin.orders.length}`,
        memberId,
        memberName: member.name,
        date: new Date().toISOString(),
        items: lines,
        totalDp,
        totalBv,
        paymentMode,
        status: 'processing',
        address,
      };
      // Self repurchase BV counts towards rank qualification
      member.selfBv += totalBv;
      member.selfDp = (member.selfDp ?? 0) + totalDp;
      if (member.status !== 'active') {
        member.status = 'active';
        member.activatedAt = order.date;
      }
      db.orders.unshift(order);
      db.admin.orders.unshift(order);
      db.rebuildLedger();
      return order;
    }),
};

export default shopService;
