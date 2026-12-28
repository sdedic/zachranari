import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  base: '/web/',
  plugins: [react()],
  // Static media is served by the backend from separate public/private directories.
  publicDir: false,
  build: { outDir: 'dist/web', assetsDir: 'assets' },
  server: {
    host: '127.0.0.1',
    proxy: {
      '^/web/(?:resources|private)(?:/|$)': 'http://localhost:8080',
      '^/(?:auth|users|public|games)(?:/|[?]|$)': 'http://localhost:8080',
      '/api': 'http://localhost:8080',
      '/swagger-ui': 'http://localhost:8080',
      '/v3/api-docs': 'http://localhost:8080',
    },
  },
});
