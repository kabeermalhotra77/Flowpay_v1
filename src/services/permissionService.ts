import { Capacitor } from '@capacitor/core';
import { Camera } from '@capacitor/camera';
import { toast } from 'sonner';
import { USSDPlugin, AccessibilityPlugin } from './plugins';

// Native plugin interfaces for permissions
// Native plugin proxies are provided by registerPlugin in ./plugins

export interface PermissionStatus {
  camera: boolean;
  phone: boolean;
  accessibility: boolean;
}

export class PermissionService {
  
  static async checkAllPermissions(): Promise<PermissionStatus> {
    const [camera, phone, accessibility] = await Promise.all([
      this.checkCameraPermission(),
      this.checkPhonePermission(),
      this.checkAccessibilityPermission()
    ]);

    return { camera, phone, accessibility };
  }

  static async checkCameraPermission(): Promise<boolean> {
    if (!Capacitor.isNativePlatform()) {
      return true; // Web doesn't need explicit camera permission for getUserMedia
    }

    try {
      const permission = await Camera.checkPermissions();
      return permission.camera === 'granted';
    } catch (error) {
      console.error('Error checking camera permission:', error);
      return false;
    }
  }

  static async requestCameraPermission(): Promise<boolean> {
    if (!Capacitor.isNativePlatform()) {
      return true;
    }

    try {
      const permission = await Camera.requestPermissions();
      const granted = permission.camera === 'granted';
      
      if (!granted) {
        toast.error('Camera permission is required to scan QR codes');
      }
      
      return granted;
    } catch (error) {
      console.error('Error requesting camera permission:', error);
      toast.error('Failed to request camera permission');
      return false;
    }
  }

  static async checkPhonePermission(): Promise<boolean> {
    if (!Capacitor.isNativePlatform()) {
      return false; // Web can't make phone calls
    }

    try {
      const perms = await USSDPlugin.checkPermissions();
      return !!perms.call;
    } catch (error) {
      console.error('Error checking phone permission:', error);
      return false;
    }
  }

  static async requestPhonePermission(): Promise<boolean> {
    if (!Capacitor.isNativePlatform()) {
      toast.error('Phone calls are not supported on web platform');
      return false;
    }

    try {
      const after = await USSDPlugin.requestPermissions();
      const granted = !!after.call;
      if (!granted) {
        toast.error('Phone permission is required for USSD payments');
      }
      return granted;
    } catch (error) {
      console.error('Error requesting phone permission:', error);
      toast.error('Failed to request phone permission');
      return false;
    }
  }

  static async checkAccessibilityPermission(): Promise<boolean> {
    if (!Capacitor.isNativePlatform()) {
      return false; // Web doesn't have accessibility services
    }

    try {
      const result = await AccessibilityPlugin.isAccessibilityServiceEnabled();
      return result.enabled;
    } catch (error) {
      console.error('Error checking accessibility permission:', error);
      return false;
    }
  }

  static async requestAccessibilityPermission(): Promise<boolean> {
    if (!Capacitor.isNativePlatform()) {
      toast.error('Accessibility services are not supported on web platform');
      return false;
    }

    try {
      const result = await AccessibilityPlugin.requestAccessibilityPermission();
      if (result?.message) toast.info(result.message);
      // Open accessibility settings so user can toggle the service
      await AccessibilityPlugin.openAccessibilitySettings();
      return false; // User must enable in settings manually
    } catch (error) {
      console.error('Error requesting accessibility permission:', error);
      toast.error('Failed to request accessibility permission');
      return false;
    }
  }

  static async requestAllPermissions(): Promise<PermissionStatus> {
    const results = await Promise.all([
      this.requestCameraPermission(),
      this.requestPhonePermission(),
      this.requestAccessibilityPermission()
    ]);

    return {
      camera: results[0],
      phone: results[1],
      accessibility: results[2]
    };
  }

  static async validatePermissionsForPayment(): Promise<boolean> {
    const permissions = await this.checkAllPermissions();
    
    if (!permissions.camera) {
      toast.error('Camera permission required for QR scanning');
      return false;
    }

    if (!permissions.phone && Capacitor.isNativePlatform()) {
      toast.error('Phone permission required for USSD payments');
      return false;
    }

    if (!permissions.accessibility && Capacitor.isNativePlatform()) {
      toast.warning('Accessibility service recommended for automatic USSD handling');
      // Don't block payment, just warn
    }

    return true;
  }

  static getPermissionStatusMessage(status: PermissionStatus): string {
    const messages: string[] = [];
    
    if (!status.camera) {
      messages.push('Camera permission needed for QR scanning');
    }
    
    if (!status.phone && Capacitor.isNativePlatform()) {
      messages.push('Phone permission needed for USSD payments');
    }
    
    if (!status.accessibility && Capacitor.isNativePlatform()) {
      messages.push('Accessibility service recommended for automation');
    }

    if (messages.length === 0) {
      return 'All permissions granted';
    }

    return messages.join(', ');
  }
}
