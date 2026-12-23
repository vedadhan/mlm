import { createSlice } from '@reduxjs/toolkit';

const TOAST_MS = 4000;
let toastSeq = 0;

const toastSlice = createSlice({
  name: 'toast',
  initialState: { items: [] },
  reducers: {
    toastAdded: (state, { payload }) => {
      state.items.push(payload);
    },
    dismissToast: (state, { payload: id }) => {
      state.items = state.items.filter((t) => t.id !== id);
    },
  },
});

export const { toastAdded, dismissToast } = toastSlice.actions;

// Thunk: shows a toast and removes it after a few seconds
export const showToast = (message, type) => (dispatch) => {
  const id = ++toastSeq;
  dispatch(toastAdded({ id, message, type }));
  setTimeout(() => dispatch(dismissToast(id)), TOAST_MS);
};

export const selectToasts = (state) => state.toast.items;
export default toastSlice.reducer;
