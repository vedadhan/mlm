import { fileURLToPath, URL } from 'node:url';

import react from '@vitejs/plugin-react';
import { loadEnv } from 'vite';
import { defineConfig } from 'vitest/config';

import seoPlugin from './seoPlugin.js';

const srcPath = fileURLToPath(new URL('./src', import.meta.url));
const stylesPath = fileURLToPath(new URL('./src/styles', import.meta.url));

// https://vite.dev/config/
export default defineConfig(({ mode, isSsrBuild }) => {
  const env = loadEnv(mode, process.cwd(), '');

  return {
    plugins: [react(), seoPlugin({ hidden: mode === 'staging', apiUrl: env.SEO_API_URL })],

    resolve: {
      alias: {
        '@': srcPath,
      },
    },

    dev: {
      sourcemap: { css: true },
    },

    css: {
      modules: {
        // Readable class names in dev, short hashed names in production
        generateScopedName: mode === 'production' ? '[hash:base64:6]' : '[name]__[local]__[hash:base64:4]',
      },
      preprocessorOptions: {
        scss: {
          loadPaths: [stylesPath],
          // Variables, mixins and functions are available in every .scss file without importing
          additionalData: '@use "abstracts" as *;\n',
        },
      },
    },

    server: {
      port: Number(env.VITE_DEV_PORT) || 3000,
      open: true,
      proxy: env.VITE_API_PROXY_TARGET
        ? {
            '/api': {
              target: env.VITE_API_PROXY_TARGET,
              changeOrigin: true,
            },
          }
        : undefined,
    },

    preview: {
      port: 4173,
    },

    build: {
      outDir: 'dist',
      sourcemap: mode !== 'production',
      target: 'es2022',
      chunkSizeWarningLimit: 600,
      rolldownOptions: isSsrBuild
        ? {}
        : {
            output: {
              codeSplitting: {
                // Libraries change rarely, so visitors keep them in the browser cache when the website is updated
                groups: [
                  {
                    name: 'vendor',
                    test: /node_modules[\\/](react|react-dom|react-router|react-redux|scheduler|@reduxjs|redux|redux-thunk|immer|reselect|axios)[\\/]/,
                  },
                ],
              },
            },
          },
    },

    test: {
      environment: 'jsdom',
      globals: true,
      setupFiles: './src/test/setup.js',
      css: { modules: { classNameStrategy: 'non-scoped' } },
      coverage: {
        reporter: ['text', 'html'],
        include: ['src/**/*.{js,jsx}'],
        exclude: ['src/main.jsx', 'src/test/**'],
      },
    },
  };
});
