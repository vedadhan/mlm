import { useMemo } from 'react';
import { useDispatch, useSelector } from 'react-redux';

import {
  addToCart,
  clearCart,
  refreshCart,
  selectCartLines,
  selectCartSummary,
  setQty,
} from '@/store/slices/cartSlice';

// Cart state from the Redux store
export default function useCart() {
  const lines = useSelector(selectCartLines);
  const { count, totals } = useSelector(selectCartSummary);
  const dispatch = useDispatch();

  return useMemo(
    () => ({
      lines,
      count,
      totals,
      add: (product, qty = 1) => dispatch(addToCart({ product, qty })),
      setQty: (productId, qty) => dispatch(setQty({ productId, qty })),
      remove: (productId) => dispatch(setQty({ productId, qty: 0 })),
      refresh: (products) => dispatch(refreshCart(products)),
      clear: () => dispatch(clearCart()),
    }),
    [lines, count, totals, dispatch],
  );
}
