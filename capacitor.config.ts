import { CapacitorConfig } from '@capacitor/cli';

const config: CapacitorConfig = {
  appId: 'com.flowpay.upi.offline',
  appName: 'FlowPay',
  webDir: 'dist',
  plugins: {
    Camera: {
      permissions: ['camera']
    },
    Preferences: {
      group: 'FlowPayApp'
    },
    USSDPlugin: {},
    SecureUi: {},
    AccessibilityPlugin: {}
  }
};

export default config;