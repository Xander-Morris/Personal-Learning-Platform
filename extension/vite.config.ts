import { defineConfig } from 'vitest/config'

export default defineConfig({
  build: {
    // Readable output makes it easy to check what the extension does.
    minify: false,
    modulePreload: false,
    rollupOptions: {
      input: { popup: 'popup.html', background: 'src/background.ts', bridge: 'src/bridge.ts' },
      output: { entryFileNames: '[name].js' },
    },
  },
  test: { environment: 'node' },
})
