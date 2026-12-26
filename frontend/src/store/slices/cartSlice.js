import { createSelector, createSlice } from '@reduxjs/toolkit';

import { STORAGE_KEYS } from '@/config/constants';
import storage from '@/utils/storage';

// Cart lines are { product, qty }; persisted (see store/index.js) so a page refresh keeps the cart
const cartSlice = createSlice({
  name: 'cart',
  initialState: () => ({ lines: storage.get(STORAGE_KEYS.CART, []) }),
  reducers: {
    addToCart: (state, { payload: { product, qty = 1 } }) => {
      const line = state.lines.find((l) => l.product.id === product.id);
      if (line) line.qty += qty;
      else state.lines.push({ product, qty });
    },
    setQty: (state, { payload: { productId, qty } }) => {
      if (qty <= 0) state.lines = state.lines.filter((l) => l.product.id !== productId);
      else {
        const line = state.lines.find((l) => l.product.id === productId);
        if (line) line.qty = qty;
      }
    },
    // Saved carts can be days old: take over current prices and stock
    refreshCart: (state, { payload: products }) => {
      state.lines.forEach((line) => {
        line.product = products.find((p) => p.id === line.product.id) ?? line.product;
      });
    },
    clearCart: (state) => {
      state.lines = [];
    },
  },
});

export const { addToCart, setQty, refreshCart, clearCart } = cartSlice.actions;

export const selectCartLines = (state) => state.cart.lines;
export const selectCartSummary = createSelector([selectCartLines], (lines) => ({
  count: lines.reduce((t, l) => t + l.qty, 0),
  totals: {
    mrp: lines.reduce((t, l) => t + l.product.mrp * l.qty, 0),
    dp: lines.reduce((t, l) => t + l.product.dp * l.qty, 0),
    bv: lines.reduce((t, l) => t + l.product.bv * l.qty, 0),
  },
}));

export default cartSlice.reducer;
