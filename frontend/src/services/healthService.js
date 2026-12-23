import apiClient from '@/services/api/client';

// Example service — one file per backend resource keeps API calls out of components.
const healthService = {
  check: (options) => apiClient.get('/health', options).then((res) => res.data),
};

export default healthService;
