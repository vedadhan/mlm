import { combineReducers, configureStore, createListenerMiddleware } from '@reduxjs/toolkit';

import { STORAGE_KEYS } from '@/config/constants';
import storage from '@/utils/storage';

import { api } from './api';
import authReducer from './slices/authSlice';
import cartReducer from './slices/cartSlice';
import toastReducer from './slices/toastSlice';
import uiReducer from './slices/uiSlice';

const rootReducer = combineReducers({
  auth: authReducer,
  cart: cartReducer,
  toast: toastReducer,
  ui: uiReducer,
  [api.reducerPath]: api.reducer,
});

const identity = (session) => (session ? `${session.role}:${session.user?.id}` : null);

// Side effects of state changes live here, not in reducers:
// - the session, cart and UI preferences are saved to localStorage (the API client reads the token there)
// - when the signed-in user changes (login / logout / switching panels) the API cache is dropped, so one
//   user never sees another user's cached data
function persistence() {
  const listener = createListenerMiddleware();
  listener.startListening({
    predicate: (_action, current, previous) =>
      current.auth !== previous.auth || current.cart !== previous.cart || current.ui !== previous.ui,
    effect: (_action, { getState, getOriginalState, dispatch }) => {
      const state = getState();
      const before = getOriginalState();
      if (state.auth !== before.auth) {
        const { session } = state.auth;
        if (session) {
          storage.set(STORAGE_KEYS.SESSION, session);
          storage.set(STORAGE_KEYS.AUTH_TOKEN, session.token);
        } else {
          storage.remove(STORAGE_KEYS.SESSION);
          storage.remove(STORAGE_KEYS.AUTH_TOKEN);
        }
        if (identity(session) !== identity(before.auth.session)) dispatch(api.util.resetApiState());
      }
      if (state.cart !== before.cart) storage.set(STORAGE_KEYS.CART, state.cart.lines);
      if (state.ui !== before.ui) storage.set(STORAGE_KEYS.UI, state.ui);
    },
  });
  return listener.middleware;
}

// Factory so tests get an isolated store; the app uses the default instance below
export function makeStore(preloadedState) {
  return configureStore({
    reducer: rootReducer,
    preloadedState,
    middleware: (getDefault) => getDefault().prepend(persistence()).concat(api.middleware),
  });
}

const store = makeStore();
export default store;
