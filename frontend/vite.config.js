import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// The Spring Boot API runs on :8080. Proxying /api keeps the browser on one origin in development.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
  // ISS-02 (Hardening): split third-party libraries into their own cached chunks so no single
  // JavaScript file exceeds the 500 kB advisory limit. The QR scanner/generator libraries are large
  // and change rarely, so keeping them apart also lets browsers cache them between deployments.
  build: {
    rolldownOptions: {
      output: {
        codeSplitting: {
          groups: [
            { name: 'vendor-react', test: /node_modules[\/](react|react-dom|react-router|react-router-dom|scheduler)[\/]/ },
            { name: 'vendor-qr-scanner', test: /node_modules[\/]html5-qrcode[\/]/ },
            { name: 'vendor-qr-code', test: /node_modules[\/](qrcode|dijkstrajs|pngjs)[\/]/ },
            { name: 'vendor', test: /node_modules[\/]/ },
          ],
        },
      },
    },
  },
})
