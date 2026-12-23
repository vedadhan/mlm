import { createAsyncThunk, createSlice } from '@reduxjs/toolkit';

import { STORAGE_KEYS } from '@/config/constants';
import authService from '@/services/authService';
import storage from '@/utils/storage';

// Services reject with { status, message }; rejectWithValue keeps that shape for `unwrap()` callers
const thunk = (type, request) =>
  createAsyncThunk(type, async (arg, { rejectWithValue }) => {
    try {
      return await request(arg);
    } catch (error) {
      return rejectWithValue(error);
    }
  });

export const login = thunk('auth/login', (credentials) => authService.login(credentials));
export const adminLogin = thunk('auth/adminLogin', (credentials) => authService.adminLogin(credentials));
// Re-reads the signed-in user, so restrictions or a password reset by the admin apply without a re-login
export const refreshSession = thunk('auth/refreshSession', () => authService.getSession());

const authSlice = createSlice({
  name: 'auth',
  initialState: () => ({ session: storage.get(STORAGE_KEYS.SESSION) }),
  reducers: {
    logout: (state) => {
      state.session = null;
    },
    updateUser: (state, { payload }) => {
      if (state.session) Object.assign(state.session.user, payload);
    },
  },
  extraReducers: (builder) => {
    const signIn = (state, { payload }) => {
      state.session = payload;
    };
    builder
      .addCase(login.fulfilled, signIn)
      .addCase(adminLogin.fulfilled, signIn)
      .addCase(refreshSession.fulfilled, signIn)
      .addCase(refreshSession.rejected, (state, { payload }) => {
        if (payload?.status === 401) state.session = null;
      });
  },
});

export const { logout, updateUser } = authSlice.actions;
export const selectSession = (state) => state.auth.session;
export default authSlice.reducer;
