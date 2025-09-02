# FlowPay USSD Offline (Android)

End-to-end UPI payments over USSD using a React + TypeScript frontend and Android native automation. Builds a composed USSD string and automates dialogs via an Accessibility Service. PIN is encrypted using Android Keystore (AES-GCM).

## Features

- React 18 + Vite + Tailwind + shadcn/ui
- Capacitor 6 Android app wrapper
- USSD dialing via native plugin, dual-SIM support
- Accessibility Service automation of USSD dialogs
- Android Keystore–backed PIN encryption (AES-GCM)
- Real-time USSD event bridge to React UI

## Prerequisites

- Node.js 18+ and npm
- Android Studio (SDK + platform tools)

## Setup

```bash
cd flow-ussd-offline
npm install
npm run build
npx cap sync android
```

Open Android in Android Studio:

```bash
npx cap open android
```

Run on a device, then in the app:
- Complete setup and enable the “FlowPay USSD Accessibility Service” in system Accessibility settings when prompted.

## Development

```bash
npm run dev        # start Vite dev server
npx cap sync android
npx cap open android
```

## Publishing to GitHub

Initialize and push to your repo (HTTPS):

```bash
git init
git branch -M main
git add .
git commit -m "Initial commit: FlowPay USSD Offline"
git remote add origin https://github.com/kabeermalhotra77/Flowpay_v1.git
git push -u origin main
```

If the remote already has commits, either merge:

```bash
git pull origin main --allow-unrelated-histories
# resolve conflicts if any
git push
```

…or force push (overwrites remote):

```bash
git push -u origin main -f
```

## Security Notes

- Do not commit signing keys or keystores (`*.keystore`, `*.jks`).
- PIN is never stored in plaintext; it is encrypted with a hardware-backed key when available (AES-GCM in Android Keystore).
- Enable FLAG_SECURE for sensitive screens is supported by the SecureUi plugin.

## License

Add a license of your choice (MIT/Apache-2.0). If you want, I can add MIT by default.
