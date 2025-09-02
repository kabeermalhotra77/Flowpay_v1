import { registerPlugin } from '@capacitor/core';

// Typed proxies for native plugins
export type USSDPluginType = {
  checkPermissions(): Promise<{ call: boolean; phoneState: boolean }>
  requestPermissions(): Promise<{ call: boolean; phoneState: boolean }>
  isUSSDSupported(): Promise<{ supported: boolean; phoneType?: number }>
  getDualSimInfo(): Promise<{ isDualSim: boolean; simCount: number; simInfo: any[] }>
  selectSIM(options: { simSlot: number }): Promise<void>
  dialUSSD(options: { ussdCode: string; simSlot?: number }): Promise<void>
};

export type AccessibilityPluginType = {
  isAccessibilityServiceEnabled(): Promise<{ enabled: boolean }>
  requestAccessibilityPermission(): Promise<{ message: string }>
  openAccessibilitySettings(): Promise<void>
  getAccessibilityServiceStatus(): Promise<{ enabled: boolean; serviceName: string; message: string }>
};

export type SecureUiPluginType = {
  enableSecureMode(): Promise<void>
  disableSecureMode(): Promise<void>
  setSecureForPin(options: { enabled: boolean }): Promise<void>
};

export const USSDPlugin = registerPlugin<USSDPluginType>('USSDPlugin');
export const AccessibilityPlugin = registerPlugin<AccessibilityPluginType>('AccessibilityPlugin');
export const SecureUi = registerPlugin<SecureUiPluginType>('SecureUi');

// USSD event stream + context bridge
export type USSDEventPluginType = {
  startListening(): Promise<{ success: boolean; message: string }>
  setPaymentContext(options: { vpa: string; amount: string; pin: string; bankId: string }): Promise<{ success: boolean }>
  resetSession(): Promise<{ success: boolean }>
  setSecurePIN(options: { encryptedPIN: string }): Promise<{ success: boolean }>
  addListener(eventName: 'ussdEvent', listener: (data: any) => void): Promise<{ remove: () => void }>
};

export const USSDEventPlugin = registerPlugin<USSDEventPluginType>('USSDEventPlugin');
