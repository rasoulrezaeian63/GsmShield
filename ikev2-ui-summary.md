# خلاصه پیاده‌سازی UI برای IKEv2

## فایل‌های جدید:
1. **ServerIKEv2Activity.kt** - صفحه ویرایش/ایجاد پروفایل IKEv2
   - فرم ساده برای server, username, password
   - دکمه "Load IKEv2 Servers" برای دریافت لیست از سرور
   - استفاده از IKEv2Manager.fetchServerList()
   - بعد از دریافت، اولین سرور را به فرم می‌ریزد

## فایل‌های تغییر یافته:

1. **MainActivity.kt**
   - اضافه شدن import برای ServerIKEv2Activity
   - اضافه شدن routing به ServerIKEv2Activity در importManually()
   - اضافه شدن routing در editServer()

2. **AndroidManifest.xml**
   - ثبت ServerIKEv2Activity

3. **strings.xml**
   - اضافه شدن: ikev2_load_servers (دکمه دریافت سرورها)
   - اضافه شدن: menu_item_import_config_manually_ikev2 (منوی Add)

## نحوه استفاده:

### اضافه کردن پروفایل IKEv2:
1. در منوی اصلی، گزینه "Add Config" را بزنید
2. "Add [IKEv2]" را انتخاب کنید
3. یا دستی server/username/password وارد کنید
4. یا دکمه "Load IKEv2 Servers" را بزنید تا از https://netlixy.ir/ikv.json لیست دریافت شود
5. ذخیره کنید

### ویرایش پروفایل موجود:
1. روی یک پروفایل IKEv2 کلیک کنید
2. "Edit" را انتخاب کنید
3. تغییرات را انجام دهید و ذخیره کنید

## توجه:

- این UI یک پیاده‌سازی اولیه است
- فعلاً فقط اولین سرور از لیست را load می‌کند
- برای نمایش لیست کامل سرورها و انتخاب، نیاز به یک dialog یا صفحه جداگانه است
- strongSwan native libraries هنوز نیاز است که اضافه شود

## مراحل بعدی برای UI:

1. ✅ Activity برای ویرایش پروفایل IKEv2
2. ⬜ Dialog برای نمایش و انتخاب از لیست سرورها
3. ⬜ نمایش وضعیت اتصال IKEv2 در UI اصلی
4. ⬜ آیکن مخصوص برای پروفایل‌های IKEv2
5. ⬜ تست و debugging

## فایل‌های مرتبط:
- Core: IKEv2CoreManager.kt, IKEv2Manager.kt
- Format: IKEv2Fmt.kt
- DTO: IKEv2ServerList.kt
- UI: ServerIKEv2Activity.kt
- Integration: CoreServiceManager.kt, AngConfigManager.kt
