// Single source of truth for environment variables. Import from here instead of using import.meta.env directly.
const env = {
  appName: import.meta.env.VITE_APP_NAME || 'Ayuvexa Lifecare',
  appEnv: import.meta.env.VITE_APP_ENV || import.meta.env.MODE,
  apiBaseUrl: import.meta.env.VITE_API_BASE_URL || '/api',
  apiTimeout: Number(import.meta.env.VITE_API_TIMEOUT) || 15000,
  isDev: import.meta.env.DEV,
  isProd: import.meta.env.PROD,
};

export default Object.freeze(env);
