import { RouterProvider } from 'react-router/dom';

import AuthProvider from '@/context/AuthProvider';
import CartProvider from '@/context/CartProvider';
import ToastProvider from '@/context/ToastProvider';
import router from '@/routes';

export default function App() {
  return (
    <ToastProvider>
      <AuthProvider>
        <CartProvider>
          <RouterProvider router={router} />
        </CartProvider>
      </AuthProvider>
    </ToastProvider>
  );
}
