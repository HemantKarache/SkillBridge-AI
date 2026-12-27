import tailwindcss from '@tailwindcss/vite';
import { defineConfig } from 'vite';

// Keep the path and browser Host header intact for Spring's same-origin checks.
const proxy = { '^/api(?:/|$)': { target: 'http://127.0.0.1:8080' } };

export default defineConfig({
  plugins: [tailwindcss()],
  esbuild: { jsx: 'automatic' },
  test: {
    environment: 'jsdom',
    testTimeout: 15_000,
    setupFiles: ['./test/setup.js'],
  },
  server: { host: '127.0.0.1', port: 5173, strictPort: true, cors: false, proxy },
  preview: { host: '127.0.0.1', port: 4173, strictPort: true, cors: false, proxy },
});
