import apiClient from './client';

const data = (response) => response.data;

// Path from user input or IDs: path`/members/${id}/wallet` escapes every value
export const path = (parts, ...values) =>
  parts.reduce((url, part, i) => url + encodeURIComponent(values[i - 1]) + part);

export const get = (url, params) => apiClient.get(url, { params }).then(data);
export const post = (url, body) => apiClient.post(url, body).then(data);
export const put = (url, body) => apiClient.put(url, body).then(data);
export const patch = (url, body) => apiClient.patch(url, body).then(data);
export const upload = (url, file) => {
  const form = new FormData();
  form.append('file', file);
  return apiClient.postForm(url, form).then(data);
};

// Pictures and documents need the token, so an <img src> cannot load them. `url` is relative to the API.
export const getBlob = (url) => apiClient.get(url, { responseType: 'blob' }).then(data);

// Requests whose outcome is unknown: the connection was lost, or the first attempt is still running
const unsettled = new Map();
const FORGET_AFTER_MS = 10 * 60 * 1000;
const isUnsettled = ({ status }) => status === 0 || status === 409 || status >= 500;

// For requests that move money. If the reply never arrived, pressing the button again sends the same key,
// and the server returns the first result instead of paying twice.
export async function postOnce(url, body) {
  const request = `${url} ${JSON.stringify(body)}`;
  const earlier = unsettled.get(request);
  const attempt =
    earlier && Date.now() - earlier.at < FORGET_AFTER_MS
      ? earlier
      : { key: crypto.randomUUID(), at: Date.now() };
  unsettled.set(request, attempt);
  try {
    const response = await apiClient.post(url, body, { headers: { 'Idempotency-Key': attempt.key } });
    unsettled.delete(request);
    return response.data;
  } catch (error) {
    if (!isUnsettled(error)) unsettled.delete(request);
    throw error;
  }
}
