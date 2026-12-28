# Pulso — Autenticador 2FA 100% Offline

**Pulso** es la aplicación oficial de autenticación en dos pasos (TOTP / HOTP) del ecosistema **Noctua Security**, inspirada en la filosofía de transparencia y privacidad local de Aegis Authenticator.

## Invariantes de seguridad
- **Cero permiso `INTERNET`** en `AndroidManifest.xml`.
- **Cero telemetría, cero rastreadores, cero anuncios, cero nube.**
- **Bóveda local cifrada** con `AES-256-GCM` y llave protegida por `AndroidKeyStore` (`pulso_vault_master_v1`, AAD vinculado).
- **Respaldos portables `.noctua2fa`** cifrados con `PBKDF2-HMAC-SHA256` (310,000 iteraciones) + `AES-256-GCM`.
- **Escaneo QR 100% offline** con `CameraX` + `ZXing Core` (sin subir imágenes).
- **Protección contra miradas**: códigos ocultos por defecto (`••• •••`), limpieza automática del portapapeles (`30s / 45s / 60s`), `FLAG_SECURE`, bloqueo biométrico y auto-bloqueo por inactividad.
- **Compatibilidad de migración**: importación de `otpauth://` y JSON plano de **Aegis Authenticator** (`db.entries`).
- **3 personalidades visuales** de `noctua-core`: Clásico, Manga y Táctico, con 4 temas (Obsidian, Midnight, Slate, Paper) y soporte bilingüe ES/EN en vivo.

## Estándares implementados
- **RFC 4648** Base32
- **RFC 4226** HOTP (SHA-1 / SHA-256 / SHA-512, 6 y 8 dígitos)
- **RFC 6238** TOTP (verificado contra los vectores oficiales de 8 dígitos)

## Permisos declarados
- `android.permission.CAMERA` (opcional, bajo demanda para escanear QR `otpauth://` localmente)
- `android.permission.VIBRATE` (retroalimentación háptica)
- `android.permission.USE_BIOMETRIC` / `USE_FINGERPRINT` (incorporados por `androidx.biometric` para bloqueo local)

## Compilación
```bash
./gradlew testDebugUnitTest assembleDebug
```

## Privacidad y soporte
- Política de Privacidad (LFPDPPP México): https://racostam4.github.io/Pulso/privacy.html
- Repositorio: https://github.com/RacostaM4/Pulso
- Soporte: soporte@noctuasecurity.org
- Privacidad / ARCO: privacidad@noctuasecurity.org
