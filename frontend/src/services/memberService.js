import { get, patch, path, upload } from '@/services/api/request';

const memberService = {
  getProfile: (id) => get(path`/members/${id}`),
  updateProfile: (id, changes) => patch(path`/members/${id}`, changes),
  uploadKyc: (id, documentId, file) => upload(path`/members/${id}/kyc/${documentId}`, file),
  getDashboard: (id) => get(path`/members/${id}/dashboard`),
  getRankProgress: (id) => get(path`/members/${id}/rank-progress`),
};

export default memberService;
