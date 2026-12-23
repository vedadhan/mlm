import { createSlice } from '@reduxjs/toolkit';

import { STORAGE_KEYS } from '@/config/constants';
import storage from '@/utils/storage';

// Layout preferences that outlive a page (persisted in store/index.js)
const uiSlice = createSlice({
  name: 'ui',
  initialState: () => ({ sidebarCollapsed: false, ...storage.get(STORAGE_KEYS.UI, {}) }),
  reducers: {
    toggleSidebar: (state) => {
      state.sidebarCollapsed = !state.sidebarCollapsed;
    },
  },
});

export const { toggleSidebar } = uiSlice.actions;
export const selectSidebarCollapsed = (state) => state.ui.sidebarCollapsed;
export default uiSlice.reducer;
