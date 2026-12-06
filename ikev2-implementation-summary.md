# خلاصه پیاده‌سازی IKEv2

## فایل‌های جدید ایجاد شده:
1. **IKEv2Fmt.kt** - Parser و formatter برای URI های IKEv2
   - Format: `ikev2://[username:password@]server[:port][#remarks]`
   - Parse و export URIs

2. **IKEv2Manager.kt** - مدیریت سرورهای IKEv2
   - دریافت لیست سرورها از URL خارجی
   - Parse کردن JSON
   - تبدیل به URI

3. **IKEv2CoreManager.kt** - مدیریت اتصال IKEv2
   - استفاده از strongSwan برای اتصالات IKEv2/IPsec
   - ساخت فایل‌های پیکربندی (ipsec.conf, ipsec.secrets)
   - مدیریت lifecycle

4. **IKEv2ServerList.kt** - DTO برای لیست سرورها
   - Structure: username, password, servers[]

## فایل‌های تغییر یافته:

1. **EConfigType.kt**
   - اضافه شدن: `IKEV2(501, AppConfig.IKEV2)`

2. **AppConfig.kt**
   - اضافه شدن: `const val IKEV2 = "ikev2://"`
   - اضافه شدن: تنظیمات URL سرور IKEv2

3. **AngConfigManager.kt**
   - اضافه شدن IKEv2Fmt به parsers map
   - اضافه شدن IKEv2 به shareConfig when statement

4. **CoreServiceManager.kt**
   - اضافه شدن `launchIKEv2Core()` - تابع اختصاصی برای راه‌اندازی IKEv2
   - چک کردن config type در `launchCore()`
   - اضافه شدن `IKEv2CoreManager.stop()` در `stopCoreLoop()`

5. **build.gradle.kts**
   - اضافه شدن dependency: strongSwan Android library

6. **strings.xml**
   - اضافه شدن: `ikev2_start_failed` message

## معماری:

IKEv2 از معماری متفاوتی نسبت به پروتکل‌های دیگر استفاده می‌کند:
- به جای استفاده از Xray به عنوان proxy، مستقیماً VPN interface را مدیریت می‌کند
- از strongSwan (charon daemon) برای پیاده‌سازی IKEv2/IPsec استفاده می‌کند
- وقتی یک پروفایل IKEv2 انتخاب می‌شود، Xray اصلاً اجرا نمی‌شود

## نیازمندی‌ها:

برای کار کردن این implementation، نیاز است که:
1. Native libraries strongSwan (libcharon.so, libstrongswan.so) در jniLibs قرار گیرند
2. این فایل‌ها باید از پروژه strongSwan Android build شوند یا از release های رسمی دانلود شوند

## مراحل بعدی:

1. ساخت UI برای نمایش لیست سرورهای IKEv2
2. افزودن قابلیت import/export پروفایل‌های IKEv2
3. تست اتصال IKEv2 با سرورهای واقعی
4. بهینه‌سازی و debugging

## توجه:

این یک implementation اولیه است. برای production نیاز به:
- تست‌های بیشتر
- Error handling بهتر
- UI مناسب
- مدیریت reconnection و failover
