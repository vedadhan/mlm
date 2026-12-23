import { db } from '@/mocks/db';

// Simulates an API round-trip against the in-memory mock db.
// Resolves with a deep copy (so components can't mutate the store) or rejects with the same
// normalized error shape the real axios client produces: { status, message }.
const LATENCY_MS = import.meta.env.MODE === 'test' ? 0 : 250;

export class ApiError extends Error {
  constructor(message, status = 400) {
    super(message);
    this.status = status;
  }
}

export function mockRequest(handler) {
  return new Promise((resolve, reject) => {
    setTimeout(() => {
      try {
        const result = structuredClone(handler());
        db.persist();
        resolve(result);
      } catch (error) {
        reject({ status: error.status ?? 500, message: error.message || 'Something went wrong' });
      }
    }, LATENCY_MS);
  });
}
