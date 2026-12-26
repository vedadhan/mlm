import { get } from '@/services/api/request';

const healthService = {
  check: () => get('/health'),
};

export default healthService;
