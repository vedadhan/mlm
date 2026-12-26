import apiClient from '@/services/api/client';
import { get, post } from '@/services/api/request';

const authService = {
  login: ({ userId, password }) => post('/auth/login', { userId, password }),
  adminLogin: ({ username, password }) => post('/auth/admin/login', { username, password }),
  // Returns the signed-in user with a fresh token, so restrictions or a password reset apply without a re-login
  getSession: () => get('/auth/session'),
  // The token is passed in because it has already left localStorage when the request goes out
  logout: (token) => apiClient.post('/auth/logout', null, { headers: { Authorization: `Bearer ${token}` } }),

  // Public sign-up. Creates no login: the admin reviews the request and issues the Member ID and password.
  submitJoinRequest: (form) => post('/join-requests', form),
  // Passwords are managed by the admin, so a reset request becomes a support ticket in the admin panel
  forgotPassword: ({ userId }) => post('/auth/forgot-password', { userId }),
  changePassword: ({ memberId, currentPassword, newPassword }) =>
    post('/auth/change-password', { memberId, currentPassword, newPassword }),
};

export default authService;
