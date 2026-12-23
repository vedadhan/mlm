import { Provider } from 'react-redux';
import { RouterProvider } from 'react-router/dom';

import Toaster from '@/components/common/Toaster/Toaster';
import useSessionSync from '@/hooks/useSessionSync';
import router from '@/routes';
import store from '@/store';

function Root() {
  useSessionSync();
  return (
    <>
      <RouterProvider router={router} />
      <Toaster />
    </>
  );
}

// All app state lives in the Redux store: auth, cart, toasts, UI preferences and (via RTK Query) server data
export default function App() {
  return (
    <Provider store={store}>
      <Root />
    </Provider>
  );
}
