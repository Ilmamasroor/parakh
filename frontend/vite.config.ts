import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'
import { VitePWA } from 'vite-plugin-pwa'

export default defineConfig({
  plugins: [
    react(),
    tailwindcss(),
    VitePWA({
      registerType: 'autoUpdate',
      manifest: {
        name: 'Parakh',
        short_name: 'Parakh',
        description: 'Right hospital, right price, no surprises',
        theme_color: '#0F766E',
        background_color: '#ffffff',
        display: 'standalone',
        icons: [],
      },
    }),
  ],
})
