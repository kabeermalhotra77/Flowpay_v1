import { Device } from '@capacitor/device';
import { PaymentDetails, BankDetails, USSDResponse } from '../types/payment';
import { NativeUSSDService } from './nativeUSSDService';

export class USSDService {
  // Simulation removed; delegate to NativeUSSDService

  static async initiatePayment(
    payment: PaymentDetails, 
    bank: BankDetails, 
    upiPin: string
  ): Promise<boolean> {
    try {
      // Always use native service on Android
      return await NativeUSSDService.initiatePayment(payment, bank, upiPin);
    } catch (error) {
      console.error('USSD Payment error:', error);
      return false;
    }
  }

  // Progress callback delegates to NativeUSSDService
  static setProgressCallback(callback: (response: USSDResponse) => void): void {
    NativeUSSDService.setProgressCallback(callback);
  }

  static getCurrentStep(): number {
    return NativeUSSDService.getCurrentStep();
  }

  static reset(): void {
    // Keep signature sync; delegate and ignore promise
    void NativeUSSDService.reset();
  }

  // Check if device supports USSD (simulation)
  static async isUSSDSupported(): Promise<boolean> {
    // Delegate to native capability check when possible
    try {
      return await NativeUSSDService.isUSSDSupported();
    } catch {
      const info = await Device.getInfo();
      return info.platform === 'android';
    }
  }
}
