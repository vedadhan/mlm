import { useEffect, useMemo, useState } from 'react';

import { STORAGE_KEYS } from '@/config/constants';
import { CartContext } from '@/context/contexts';
import storage from '@/utils/storage';

// Cart lines are { product, qty }; persisted so a page refresh keeps the cart
export default function CartProvider({ children }) {
  const [lines, setLines] = useState(() => storage.get(STORAGE_KEYS.CART, []));

  useEffect(() => {
    storage.set(STORAGE_KEYS.CART, lines);
  }, [lines]);

  const value = useMemo(() => {
    const setQty = (productId, qty) =>
      setLines((current) =>
        qty <= 0
          ? current.filter((l) => l.product.id !== productId)
          : current.map((l) => (l.product.id === productId ? { ...l, qty } : l)),
      );

    return {
      lines,
      count: lines.reduce((t, l) => t + l.qty, 0),
      totals: {
        mrp: lines.reduce((t, l) => t + l.product.mrp * l.qty, 0),
        dp: lines.reduce((t, l) => t + l.product.dp * l.qty, 0),
        bv: lines.reduce((t, l) => t + l.product.bv * l.qty, 0),
      },
      add: (product, qty = 1) =>
        setLines((current) => {
          const existing = current.find((l) => l.product.id === product.id);
          return existing
            ? current.map((l) => (l.product.id === product.id ? { ...l, qty: l.qty + qty } : l))
            : [...current, { product, qty }];
        }),
      setQty,
      remove: (productId) => setQty(productId, 0),
      clear: () => setLines([]),
    };
  }, [lines]);

  return <CartContext.Provider value={value}>{children}</CartContext.Provider>;
}
