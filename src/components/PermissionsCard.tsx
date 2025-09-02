import React, { useEffect, useState } from 'react';
import { Capacitor } from '@capacitor/core';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { PermissionService } from '@/services/permissionService';
import { toast } from 'sonner';

type Status = 'granted' | 'denied' | 'unknown';

export interface PermissionsState {
  camera: Status;
  phone: Status;
  accessibility: Status;
}

interface PermissionsCardProps {
  onStatusChange?: (state: PermissionsState) => void;
}

export function PermissionsCard({ onStatusChange }: PermissionsCardProps) {
  const [state, setState] = useState<PermissionsState>({ camera: 'unknown', phone: 'unknown', accessibility: 'unknown' });
  const isNative = Capacitor.isNativePlatform();

  const emit = (next: PermissionsState) => {
    setState(next);
    onStatusChange?.(next);
  };

  const checkAll = async () => {
    if (!isNative) {
      // On web, camera is only relevant and is not pre-granted; mark others as denied
      const cam = await PermissionService.checkCameraPermission();
      emit({ camera: cam ? 'granted' : 'denied', phone: 'denied', accessibility: 'denied' });
      return;
    }
    const res = await PermissionService.checkAllPermissions();
    emit({
      camera: res.camera ? 'granted' : 'denied',
      phone: res.phone ? 'granted' : 'denied',
      accessibility: res.accessibility ? 'granted' : 'denied',
    });
  };

  useEffect(() => {
    checkAll();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const requestCamera = async () => {
    const ok = await PermissionService.requestCameraPermission();
    if (ok) toast.success('Camera permission granted');
    await checkAll();
  };

  const requestPhone = async () => {
    const ok = await PermissionService.requestPhonePermission();
    if (ok) toast.success('Phone permission granted');
    await checkAll();
  };

  const openAccessibility = async () => {
    await PermissionService.requestAccessibilityPermission();
    toast.info('Enable FlowPay USSD Accessibility Service in settings, then return');
    // We cannot know immediately; re-check when user returns to app.
    setTimeout(checkAll, 1500);
  };

  const Pill = ({ s }: { s: Status }) => (
    <Badge variant={s === 'granted' ? 'secondary' : 'outline'}>
      {s === 'granted' ? 'Granted' : s === 'denied' ? 'Not granted' : 'Unknown'}
    </Badge>
  );

  return (
    <Card className="bg-card/95 backdrop-blur-sm">
      <CardHeader>
        <CardTitle>Permissions</CardTitle>
        <CardDescription>Grant required permissions for smooth payments</CardDescription>
      </CardHeader>
      <CardContent className="space-y-4">
        {/* Camera */}
        <div className="flex items-center justify-between gap-3">
          <div>
            <p className="font-medium">Camera</p>
            <p className="text-sm text-muted-foreground">Needed to scan UPI QR codes</p>
          </div>
          <div className="flex items-center gap-2">
            <Pill s={state.camera} />
            <Button size="sm" onClick={requestCamera} variant="outline">Enable</Button>
          </div>
        </div>

        {/* Phone (CALL_PHONE) */}
        {isNative && (
          <div className="flex items-center justify-between gap-3">
            <div>
              <p className="font-medium">Phone</p>
              <p className="text-sm text-muted-foreground">Required to dial USSD (*99#)</p>
            </div>
            <div className="flex items-center gap-2">
              <Pill s={state.phone} />
              <Button size="sm" onClick={requestPhone} variant="outline">Enable</Button>
            </div>
          </div>
        )}

        {/* Accessibility */}
        {isNative && (
          <div className="flex items-center justify-between gap-3">
            <div>
              <p className="font-medium">Accessibility</p>
              <p className="text-sm text-muted-foreground">Recommended for automated USSD steps</p>
            </div>
            <div className="flex items-center gap-2">
              <Pill s={state.accessibility} />
              <Button size="sm" onClick={openAccessibility} variant="outline">Open Settings</Button>
            </div>
          </div>
        )}

        <div className="text-xs text-muted-foreground">
          You can grant permissions now or later. Phone permission is required on Android to complete payments.
        </div>
      </CardContent>
    </Card>
  );
}

