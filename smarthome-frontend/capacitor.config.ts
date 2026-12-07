import type { CapacitorConfig } from '@capacitor/cli';

const config: CapacitorConfig = {
  appId: 'com.smarthome.ai',
  appName: 'SMART HOME',
  webDir: 'dist/smarthome-frontend/browser',
  server: {
    androidScheme: 'https',
    cleartext: true,
  },
};

export default config;
