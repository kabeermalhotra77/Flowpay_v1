import { Capacitor } from '@capacitor/core';
import { PaymentDetails, BankDetails, USSDResponse } from '../types/payment';
import { USSDEventPlugin } from './plugins';
import { FLAGS } from '../constants/flags';

// Native plugin interfaces
interface USSDPlugin {
  dialUSSD(options: { ussdCode: string, simSlot?: number }): Promise<void>;
  getDualSimInfo(): Promise<{ isDualSim: boolean, simCount: number, simInfo: any[] }>;
  selectSIM(options: { simSlot: number }): Promise<void>;
  isUSSDSupported(): Promise<{ supported: boolean, phoneType: number }>;
}

interface SecureUiPlugin {
  enableSecureMode(): Promise<void>;
  disableSecureMode(): Promise<void>;
  setSecureForPin(options: { enabled: boolean }): Promise<void>;
}

interface AccessibilityPlugin {
  isAccessibilityServiceEnabled(): Promise<{ enabled: boolean }>;
  openAccessibilitySettings(): Promise<void>;
  requestAccessibilityPermission(): Promise<{ message: string }>;
  getAccessibilityServiceStatus(): Promise<{ enabled: boolean, serviceName: string, message: string }>;
}

// Get native plugins
const USSDPlugin = Capacitor.isNativePlatform() ? 
  (Capacitor as any).Plugins.USSDPlugin as USSDPlugin : null;

const SecureUi = Capacitor.isNativePlatform() ? 
  (Capacitor as any).Plugins.SecureUi as SecureUiPlugin : null;

const AccessibilityPlugin = Capacitor.isNativePlatform() ? 
  (Capacitor as any).Plugins.AccessibilityPlugin as AccessibilityPlugin : null;

export class NativeUSSDService {
  private static currentStep = 0;
  private static paymentData: PaymentDetails | null = null;
  private static selectedBank: BankDetails | null = null;
  private static selectedSimSlot = 0;

  static async initiatePayment(
    payment: PaymentDetails, 
    bank: BankDetails, 
    upiPin: string
  ): Promise<boolean> {
    try {
      this.paymentData = payment;
      this.selectedBank = bank;
      this.currentStep = 0;

      // Enable secure mode for PIN entry
      await this.enableSecureMode();
      // Always use native USSD flow on Android
      await this.executeNativeUSSDFlow(payment, bank, upiPin);
      
      return true;
    } catch (error) {
      console.error('Native USSD Payment error:', error);
      await this.disableSecureMode();
      return false;
    }
  }

  private static async executeNativeUSSDFlow(
    payment: PaymentDetails,
    bank: BankDetails,
    pin: string
  ): Promise<void> {
    try {
      // Check USSD support
      if (USSDPlugin) {
        const { supported } = await USSDPlugin.isUSSDSupported();
        if (!supported) {
          throw new Error('USSD not supported on this device');
        }
      }

      // Check accessibility service
      if (AccessibilityPlugin) {
        const { enabled } = await AccessibilityPlugin.isAccessibilityServiceEnabled();
        if (!enabled) {
          this.notifyProgress(1, 'Please enable accessibility service for automated USSD');
          await AccessibilityPlugin.requestAccessibilityPermission();
          throw new Error('Accessibility service required');
        }
      }

      // Get SIM info for dual SIM handling
      let simSlot = 0;
      if (USSDPlugin) {
        const simInfo = await USSDPlugin.getDualSimInfo();
        if (simInfo.isDualSim) {
          // Use stored preference or default to first SIM
          simSlot = this.selectedSimSlot;
        }
      }

      // Prime automation: start event stream and send context to service
      try {
        if (Capacitor.isNativePlatform()) {
          await USSDEventPlugin.startListening();
          await USSDEventPlugin.setPaymentContext({
            vpa: payment.vpa,
            amount: String(payment.amount),
            pin,
            bankId: payment.bankId || bank.id,
          });
        }
      } catch (err) {
        console.warn('USSDEventPlugin setup error:', err);
      }

      // Start USSD flow with composed string: *99*1*1*<VPA>*<AMT>*1#
      this.notifyProgress(1, 'Dialing USSD code...');
      const composed = this.buildComposedUSSD(payment.vpa, payment.amount);
      if (USSDPlugin) {
        // Retry with simple exponential backoff
        let attempts = 0;
        let lastError: any = null;
        while (attempts < 3) {
          try {
            await USSDPlugin.dialUSSD({ 
              ussdCode: composed, 
              simSlot: simSlot 
            });
            lastError = null;
            break;
          } catch (err) {
            lastError = err;
            attempts++;
            if (attempts >= 3) break;
            const delay = 500 * Math.pow(2, attempts - 1);
            await new Promise(r => setTimeout(r, delay));
          }
        }
        if (lastError) throw lastError;
      }

      // Wait for accessibility service to handle automation
      await this.waitForUSSDAutomation(payment, pin);

    } catch (error) {
      console.error('Native USSD flow error:', error);
      this.notifyProgress(10, 'Payment failed: ' + error.message, false);
      throw error;
    }
  }

  private static async waitForUSSDAutomation(
    payment: PaymentDetails,
    pin: string
  ): Promise<void> {
    return new Promise((resolve, reject) => {
      let step = 1;
      const maxSteps = 10;
      let timeoutId: any;
      let eventSub: { remove: () => void } | null = null;

      const cleanup = (handler?: any) => {
        try {
          if (typeof window !== 'undefined' && handler) {
            window.removeEventListener('ussd-response', handler as any);
          }
          if (eventSub && typeof eventSub.remove === 'function') {
            try { eventSub.remove(); } catch {}
            eventSub = null;
          }

          if (timeoutId) clearTimeout(timeoutId);
        } catch {}
      };

      // Listen for accessibility service responses
      const handleUSSDResponse = (event: any) => {
        // event.detail may be a JSON string or object; native may also pass a plain string
        let raw = (event && event.detail !== undefined) ? event.detail : (event && event.message !== undefined ? event.message : event);
        let payload: any;
        try {
          payload = typeof raw === 'string' ? JSON.parse(raw) : raw;
        } catch {
          payload = { message: raw };
        }
        const code = payload?.message ?? payload;

        step++;
        switch (code) {
          case 'VPA_INPUT_REQUIRED':
            this.notifyProgress(step, `Entering VPA: ${payment.vpa}`);
            break;

          case 'AMOUNT_INPUT_REQUIRED':
            this.notifyProgress(step, `Entering amount: ₹${payment.amount}`);
            break;

          case 'PIN_INPUT_REQUIRED':
            this.notifyProgress(step, 'Entering UPI PIN...');
            break;

          case 'TRANSACTION_SUCCESS': {
            const txn = payload?.transactionId || payload?.txnId || payload?.ref || '';
            this.notifyProgress(maxSteps, 'Payment completed successfully!', true, {
              transactionRef: String(txn || '')
            });
            cleanup(handleUSSDResponse);
            resolve();
            break;
          }

          case 'TRANSACTION_FAILED':
            this.notifyProgress(maxSteps, 'Payment failed', false);
            cleanup(handleUSSDResponse);
            reject(new Error('Transaction failed'));
            break;

          default:
            // Any intermediate text/status from USSD dialogs
            this.notifyProgress(step, String(code ?? ''));
        }
      };

      // Set up event listener (web only); on native we rely on USSDEventPlugin
      if (!Capacitor.isNativePlatform() && typeof window !== 'undefined') {
        window.addEventListener('ussd-response', handleUSSDResponse as any);
      }

      // Also listen via native USSDEventPlugin
      try {
        if (Capacitor.isNativePlatform()) {
          USSDEventPlugin.addListener('ussdEvent', (evt: any) => {
            try {
              const type = evt?.type;
              const data = evt?.data || {};
              const wrapped = { message: type, ...data };
              handleUSSDResponse({ detail: wrapped });
            } catch {}
          }).then(sub => { eventSub = sub; }).catch(() => {});
        }
      } catch {}

      // Timeout after 60 seconds
      timeoutId = setTimeout(() => {
        cleanup(handleUSSDResponse);
        reject(new Error('USSD automation timeout'));
      }, 60000);
    });
  }

  // Simulated USSD flow removed for production

  private static notifyProgress(
    step: number, 
    message: string, 
    success: boolean = false, 
    data?: any
  ): void {
    if (this.onProgress) {
      this.onProgress({
        step,
        message,
        success,
        data
      });
    }
  }

  private static generateTransactionRef(): string {
    return `UPI${Date.now()}${Math.random().toString(36).substr(2, 6).toUpperCase()}`;
  }

  private static buildComposedUSSD(vpa: string, amount: number): string {
    // NPCI generic UPI via *99#: *99*1*1*<VPA>*<AMOUNT>*1#
    // sanitize VPA/amount
    const cleanVpa = String(vpa).trim();
    // Keep two decimals; native side encodes the full string for dialing
    const cleanAmt = Number(amount).toFixed(2);
    return `*99*1*1*${cleanVpa}*${cleanAmt}*1#`;
  }

  static onProgress: ((response: USSDResponse) => void) | null = null;

  static setProgressCallback(callback: (response: USSDResponse) => void): void {
    this.onProgress = callback;
  }

  static getCurrentStep(): number {
    return this.currentStep;
  }

  static async reset(): Promise<void> {
    this.currentStep = 0;
    this.paymentData = null;
    this.selectedBank = null;
    this.onProgress = null;
    await this.disableSecureMode();
  }

  // Security methods
  static async enableSecureMode(): Promise<void> {
    if (FLAGS.PIN_SECURE_UI_V2 && SecureUi && Capacitor.isNativePlatform()) {
      try {
        await SecureUi.enableSecureMode();
      } catch (error) {
        console.warn('Failed to enable secure mode:', error);
      }
    }
  }

  static async disableSecureMode(): Promise<void> {
    if (SecureUi && Capacitor.isNativePlatform()) {
      try {
        await SecureUi.disableSecureMode();
      } catch (error) {
        console.warn('Failed to disable secure mode:', error);
      }
    }
  }

  // SIM management
  static async getDualSimInfo(): Promise<any> {
    if (USSDPlugin && Capacitor.isNativePlatform()) {
      return await USSDPlugin.getDualSimInfo();
    }
    return { isDualSim: false, simCount: 1, simInfo: [] };
  }

  static async selectSIM(simSlot: number): Promise<void> {
    this.selectedSimSlot = simSlot;
    if (USSDPlugin && Capacitor.isNativePlatform()) {
      await USSDPlugin.selectSIM({ simSlot });
    }
  }

  // Device capability checks
  static async isUSSDSupported(): Promise<boolean> {
    if (USSDPlugin && Capacitor.isNativePlatform()) {
      const { supported } = await USSDPlugin.isUSSDSupported();
      return supported;
    }
    return false; // Web/simulation mode
  }

  static async isAccessibilityEnabled(): Promise<boolean> {
    if (AccessibilityPlugin && Capacitor.isNativePlatform()) {
      const { enabled } = await AccessibilityPlugin.isAccessibilityServiceEnabled();
      return enabled;
    }
    return false;
  }

}
